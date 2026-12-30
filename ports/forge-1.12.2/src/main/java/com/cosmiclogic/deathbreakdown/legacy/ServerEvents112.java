package com.cosmiclogic.deathbreakdown.legacy;

import com.cosmiclogic.deathbreakdown.core.DamageLabels;
import com.cosmiclogic.deathbreakdown.core.DamageMath;
import com.cosmiclogic.deathbreakdown.core.Drop;
import com.cosmiclogic.deathbreakdown.core.Gear;
import com.cosmiclogic.deathbreakdown.core.HealthLine;
import com.cosmiclogic.deathbreakdown.core.Hit;
import com.cosmiclogic.deathbreakdown.core.Recap;
import com.cosmiclogic.deathbreakdown.core.RecapCodec;
import com.cosmiclogic.deathbreakdown.core.RecapStore;
import com.cosmiclogic.deathbreakdown.core.RecapText;
import com.cosmiclogic.deathbreakdown.core.Palette;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.MobEffects;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.event.HoverEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

import java.io.File;
import java.util.List;

/** Server side for 1.12.2: records hits, builds the recap on death and sends it (screen or chat). */
public class ServerEvents112 {

    /** LivingHurtEvent gives the damage before armor (after a shield); the parts come from vanilla's formulas. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onHurt(LivingHurtEvent e) {
        if (!(e.getEntityLiving() instanceof EntityPlayerMP)) return;
        EntityPlayerMP p = (EntityPlayerMP) e.getEntityLiving();
        DamageSource src = e.getSource();
        float raw = e.getAmount();
        if (raw <= 0) return;
        float protection = EnchantmentHelper.getEnchantmentModifierDamage(p.getArmorInventoryList(), src);
        PotionEffect res = p.getActivePotionEffect(MobEffects.RESISTANCE);
        boolean bypassArmor = src.isUnblockable();
        boolean bypassMagic = src.isDamageAbsolute();
        DamageMath.Split s = DamageMath.split(raw, p.getTotalArmorValue(),
                (float) p.getEntityAttribute(SharedMonsterAttributes.ARMOR_TOUGHNESS).getAttributeValue(),
                protection, res == null ? -1 : res.getAmplifier(), p.getAbsorptionAmount(),
                bypassArmor, bypassMagic, bypassMagic || src == DamageSource.OUT_OF_WORLD);
        float healthAfter = Math.max(0, p.getHealth() - s.dealt);
        DeathBreakdown112.HITS.add(p.getUniqueID(), new Hit(System.currentTimeMillis(), sourceName(src), weapon(src), kind(src),
                typeId(src), raw, s.armor, s.enchants, s.effects, s.absorbed, 0, s.dealt, healthAfter, false));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onDeath(LivingDeathEvent e) {
        if (e.isCanceled() || !(e.getEntityLiving() instanceof EntityPlayerMP)) return;
        EntityPlayerMP p = (EntityPlayerMP) e.getEntityLiving();
        DamageSource src = e.getSource();
        long now = System.currentTimeMillis();
        Hit fallback = new Hit(now, sourceName(src), weapon(src), kind(src), typeId(src), 0, 0, 0, 0, 0, 0, 0, 0, false);
        String msg = p.getCombatTracker().getDeathMessage().getUnformattedText();
        DeathBreakdown112.HITS.effects(p.getUniqueID(), now, effects(p));
        Recap r = DeathBreakdown112.HITS.onDeath(p.getUniqueID(), p.getName(), msg, now, fallback, gear(p), drops(p));
        if (!p.world.getGameRules().getBoolean("keepInventory")) r.level = p.experienceLevel;
        DeathBreakdown112.STATS.onDeath(p.getUniqueID(), r); // before sending: the recap says which death this was
        send(p, r, true);
        saveHistory(p);
    }

    /** Looks at the player's health ten times a second (1.8.0), so the recap can show healing too. */
    @SubscribeEvent
    public void onTick(net.minecraftforge.fml.common.gameevent.TickEvent.PlayerTickEvent e) {
        if (e.phase != net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END || !(e.player instanceof EntityPlayerMP)) return;
        if (e.player.ticksExisted % 2 == 0 && e.player.isEntityAlive()) sample((EntityPlayerMP) e.player);
    }

    static void sample(EntityPlayerMP p) {
        if (p.isEntityAlive()) DeathBreakdown112.STATS.alive(p.getUniqueID(), p.ticksExisted);
        DeathBreakdown112.HITS.sample(p.getUniqueID(), System.currentTimeMillis(), p.getHealth(), p.getAbsorptionAmount(), p.getFoodStats().getFoodLevel());
        DeathBreakdown112.HITS.effects(p.getUniqueID(), System.currentTimeMillis(), effects(p));
        com.cosmiclogic.deathbreakdown.core.Fight f = DeathBreakdown112.HITS.closeCall(p.getUniqueID(), System.currentTimeMillis(), DeathBreakdown112.config.closePoints());
        if (f != null) onCloseCall(p, f);
    }

    /** 1.10.0: the player got out of a fight with almost no health left. */
    static void onCloseCall(EntityPlayerMP p, com.cosmiclogic.deathbreakdown.core.Fight f) {
        DeathBreakdown112.STATS.onCloseCall(p.getUniqueID(), f);
        p.sendMessage(closeCall(f, DeathBreakdown112.config.hearts));
        saveHistory(p);
    }

    static ITextComponent closeCall(com.cosmiclogic.deathbreakdown.core.Fight f, boolean hearts) {
        Palette p = DeathBreakdown112.config.palette();
        TextComponentString what = col(" [What happened]", p, Palette.Slot.LINK, TextFormatting.AQUA);
        what.getStyle()
                .setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new TextComponentString(f.details(hearts, DeathBreakdown112.config.showTip))))
                .setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/deathbreakdown close"));
        TextComponentString out = col("[" + DeathBreakdown112.NAME + "] ", p, Palette.Slot.TITLE, TextFormatting.GOLD);
        out.appendSibling(col(f.closeCall(hearts), p, Palette.Slot.SUMMARY, TextFormatting.WHITE));
        out.appendSibling(what);
        return out;
    }

    /** 1.11.0: "Steve shared a death: Killed by Zombie: 9❤ in 4 hits. [Open]", with the details on hover. */
    static ITextComponent shared(com.cosmiclogic.deathbreakdown.core.Shares.Share s, boolean hearts) {
        Palette p = DeathBreakdown112.config.palette();
        TextComponentString open = col(" [Open]", p, Palette.Slot.LINK, TextFormatting.AQUA);
        open.getStyle()
                .setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hover(s.recap, hearts)))
                .setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, s.command()));
        TextComponentString out = col("[" + DeathBreakdown112.NAME + "] ", p, Palette.Slot.TITLE, TextFormatting.GOLD);
        out.appendSibling(col(s.line(hearts), p, Palette.Slot.SUMMARY, TextFormatting.WHITE));
        out.appendSibling(open);
        return out;
    }

    static TextComponentString fightLine(com.cosmiclogic.deathbreakdown.core.Fight.Line l) {
        boolean first = l.kind == com.cosmiclogic.deathbreakdown.core.Fight.Kind.TITLE || l.kind == com.cosmiclogic.deathbreakdown.core.Fight.Kind.GOOD;
        return col(first ? l.text : " " + l.text, DeathBreakdown112.config.palette(), l.kind.slot, TextFormatting.valueOf(l.kind.color));
    }

    /** The potion effects someone has (1.9.0). */
    @SuppressWarnings("deprecation")
    static List<com.cosmiclogic.deathbreakdown.core.Effect> effects(EntityLivingBase e) {
        List<com.cosmiclogic.deathbreakdown.core.Effect> out = new java.util.ArrayList<com.cosmiclogic.deathbreakdown.core.Effect>();
        for (PotionEffect i : e.getActivePotionEffects()) {
            try {
                String id = String.valueOf(i.getPotion().getRegistryName());
                String name = id.startsWith("minecraft:") ? null : net.minecraft.util.text.translation.I18n.translateToLocal(i.getEffectName());
                out.add(new com.cosmiclogic.deathbreakdown.core.Effect(id, name, i.getAmplifier() + 1, i.getDuration() * 50L));
            } catch (RuntimeException ex) {
                // A modded effect that can't say what it is must not cost the player their recap.
            }
        }
        return out;
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.player == null) return;
        if (e.player instanceof EntityPlayerMP) saveHistory((EntityPlayerMP) e.player); // 1.13.0: how long they stayed alive so far
        DeathBreakdown112.SHARES.forget(e.player.getUniqueID());
        DeathBreakdown112.HITS.forget(e.player.getUniqueID()); // live hits only; history stays
        DeathBreakdown112.STATS.forget(e.player.getUniqueID()); // read again from the world folder next time
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.player instanceof EntityPlayerMP)) return;
        File dir = DeathBreakdown112.config.saveHistory ? storeDir((EntityPlayerMP) e.player) : null;
        List<Recap> saved = dir == null ? new java.util.ArrayList<Recap>() : RecapStore.load(dir, e.player.getUniqueID());
        DeathBreakdown112.HITS.restore(e.player.getUniqueID(), saved);
        DeathBreakdown112.STATS.join(e.player.getUniqueID(), dir, saved);
    }

    /** Keeps the player's recent recaps in the world folder (deathbreakdown/<uuid>.txt). */
    static void saveHistory(EntityPlayerMP p) {
        if (!DeathBreakdown112.config.saveHistory) return;
        File dir = storeDir(p);
        if (dir == null) return;
        boolean stats = com.cosmiclogic.deathbreakdown.core.DeathStats.save(dir, p.getUniqueID(), DeathBreakdown112.STATS.snapshot(p.getUniqueID()));
        if (!RecapStore.save(dir, p.getUniqueID(), DeathBreakdown112.HITS.history(p.getUniqueID())) || !stats) {
            DeathBreakdown112.LOG.warn("Couldn't save death history to {}", dir);
        }
    }

    static File storeDir(EntityPlayerMP p) {
        try {
            return new File(p.getServerWorld().getSaveHandler().getWorldDirectory(), DeathBreakdown112.MOD_ID);
        } catch (RuntimeException e) {
            DeathBreakdown112.LOG.warn("No world folder for death history: {}", e.toString());
            return null;
        }
    }

    /** A death that just happened. */
    static void send(EntityPlayerMP p, Recap r) { send(p, r, true); }

    /** One of the saved deaths for the list screen (1.12.0); nothing for players without the mod. */
    static void sendForList(EntityPlayerMP p, Recap r) {
        if (DeathBreakdown112.hasMod(p)) DeathBreakdown112.sendRecap(p, RecapCodec.encodeList(r));
    }

    /** death = it just happened; false = asked for again (/deathbreakdown, history). */
    static void send(EntityPlayerMP p, Recap r, boolean death) {
        if (DeathBreakdown112.hasMod(p)) DeathBreakdown112.sendRecap(p, death ? RecapCodec.encodeDeath(r) : RecapCodec.encodeReplay(r));
        else if (!death || DeathBreakdown112.config.chatSummary) p.sendMessage(chatSummary(r, DeathBreakdown112.config.hearts));
    }

    // ---- chat (vanilla clients). 1.12 chat has 16 colors, no RGB. ----

    /** How many hits the chat hover shows; older ones are summed up so it fits on screen. */
    static final int HOVER_HITS = 6;

    static TextComponentString hover(Recap r, boolean hearts) {
        Palette p = DeathBreakdown112.config.palette();
        TextComponentString hover = col(DeathBreakdown112.NAME, p, Palette.Slot.TITLE, TextFormatting.GOLD);
        hover.appendSibling(col("\n" + r.deathMessage, p, Palette.Slot.INFO, TextFormatting.GRAY));
        String tip = DeathBreakdown112.config.showTip ? RecapText.tip(r, DeathBreakdown112.config.hearts) : "";
        if (!tip.isEmpty()) hover.appendSibling(col("\n" + tip, p, Palette.Slot.TIP, TextFormatting.YELLOW));
        String count = DeathBreakdown112.config.showDeathCount ? RecapText.countLine(r) : "";
        if (!count.isEmpty()) hover.appendSibling(col("\n" + count, p, Palette.Slot.INFO, TextFormatting.GRAY));
        String gear = DeathBreakdown112.config.showGear ? RecapText.gearLine(r) : "";
        if (!gear.isEmpty()) hover.appendSibling(col("\n" + gear, p, Palette.Slot.INFO, TextFormatting.GRAY));
        String drops = DeathBreakdown112.config.showDrops ? RecapText.dropsLine(r, RecapText.HOVER_DROPS) : "";
        if (!drops.isEmpty()) hover.appendSibling(col("\n" + drops, p, Palette.Slot.INFO, TextFormatting.GRAY));
        String health = DeathBreakdown112.config.showHealth ? HealthLine.sentence(r, hearts) : "";
        if (!health.isEmpty()) hover.appendSibling(col("\n" + health, p, Palette.Slot.INFO, TextFormatting.GRAY));
        String effects = DeathBreakdown112.config.showEffects ? com.cosmiclogic.deathbreakdown.core.Effects.line(r) : "";
        if (!effects.isEmpty()) hover.appendSibling(col("\n" + effects, p, Palette.Slot.INFO, TextFormatting.GRAY));
        boolean header = true;
        for (String line : RecapText.hoverLines(r, hearts, HOVER_HITS)) {
            if (line.isEmpty()) { header = true; continue; }
            if (line.startsWith("(")) { hover.appendSibling(col("\n\n" + line, p, Palette.Slot.MUTED, TextFormatting.DARK_GRAY)); header = true; continue; }
            if (header) {
                hover.appendSibling(line.startsWith("FINAL BLOW") ? col("\n\n" + line, p, Palette.Slot.FINAL_BLOW, TextFormatting.GOLD)
                        : col("\n\n" + line, p, Palette.Slot.SOURCE, TextFormatting.WHITE));
                header = false;
            } else {
                hover.appendSibling(col("\n " + line, p, Palette.Slot.INFO, TextFormatting.GRAY));
            }
        }
        return hover;
    }

    static ITextComponent chatSummary(Recap r, boolean hearts) {
        TextComponentString hover = hover(r, hearts);
        Palette p = DeathBreakdown112.config.palette();
        TextComponentString details = col(" [details]", p, Palette.Slot.LINK, TextFormatting.AQUA);
        details.getStyle()
                .setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hover))
                .setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, r.foreign ? "/deathbreakdown shared" : "/deathbreakdown"));
        TextComponentString out = col("[" + DeathBreakdown112.NAME + "] ", p, Palette.Slot.TITLE, TextFormatting.GOLD);
        out.appendSibling(col((r.foreign ? RecapText.whose(r) + ": " : "") + RecapText.summary(r, hearts), p, Palette.Slot.SUMMARY, TextFormatting.WHITE));
        out.appendSibling(details);
        return out;
    }

    /** A palette color in 1.12 chat: the old color when it's the default, otherwise the closest of the 16 chat colors. */
    static TextComponentString col(String text, Palette p, Palette.Slot slot, TextFormatting whenDefault) {
        int rgb = p.get(slot);
        if (rgb == slot.def) return color(text, whenDefault);
        return color(text, TextFormatting.fromColorIndex("0123456789abcdef".indexOf(Palette.nearestLegacy(rgb))));
    }

    static TextComponentString color(String text, TextFormatting f) {
        TextComponentString c = new TextComponentString(text);
        c.setStyle(new Style().setColor(f));
        return c;
    }

    // ---- the gear someone had on (1.3.0) ----

    static List<Gear> gear(EntityLivingBase e) {
        List<Gear> out = new java.util.ArrayList<Gear>();
        try {
            gear(out, Gear.Slot.HEAD, e.getItemStackFromSlot(EntityEquipmentSlot.HEAD));
            gear(out, Gear.Slot.CHEST, e.getItemStackFromSlot(EntityEquipmentSlot.CHEST));
            gear(out, Gear.Slot.LEGS, e.getItemStackFromSlot(EntityEquipmentSlot.LEGS));
            gear(out, Gear.Slot.FEET, e.getItemStackFromSlot(EntityEquipmentSlot.FEET));
            gear(out, Gear.Slot.MAINHAND, e.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND));
            gear(out, Gear.Slot.OFFHAND, e.getItemStackFromSlot(EntityEquipmentSlot.OFFHAND));
        } catch (RuntimeException ex) {
            DeathBreakdown112.LOG.warn("Couldn't read all of the gear: {}", ex.toString());
        }
        return out;
    }

    // ---- what they are about to drop (1.7.0); nothing with the keepInventory rule on ----

    static List<Drop> drops(EntityPlayerMP p) {
        List<Drop> out = new java.util.ArrayList<Drop>();
        try {
            if (p.world.getGameRules().getBoolean("keepInventory")) return out;
            for (int i = 0; i < p.inventory.getSizeInventory(); i++) {
                ItemStack s = p.inventory.getStackInSlot(i);
                if (!s.isEmpty()) out.add(drop(s));
            }
        } catch (RuntimeException ex) {
            DeathBreakdown112.LOG.warn("Couldn't read all of the items: {}", ex.toString());
        }
        return Drop.merge(out);
    }

    static Drop drop(ItemStack s) {
        List<String> names = new java.util.ArrayList<String>();
        List<Integer> counts = new java.util.ArrayList<Integer>();
        net.minecraft.nbt.NBTTagCompound box = s.getSubCompound("BlockEntityTag"); // shulker boxes
        if (box != null && box.hasKey("Items", 9)) {
            net.minecraft.nbt.NBTTagList list = box.getTagList("Items", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                ItemStack in = new ItemStack(list.getCompoundTagAt(i));
                if (in.isEmpty()) continue;
                names.add(in.getDisplayName());
                counts.add(in.getCount());
            }
        }
        List<Gear> g = new java.util.ArrayList<Gear>();
        gear(g, Gear.Slot.MAINHAND, s);
        return new Drop(g.get(0), s.getCount(), EnchantmentHelper.hasVanishingCurse(s), Drop.list(names, counts));
    }

    private static void gear(List<Gear> out, Gear.Slot slot, ItemStack s) {
        if (s.isEmpty()) return;
        List<String> ench = new java.util.ArrayList<String>();
        for (java.util.Map.Entry<net.minecraft.enchantment.Enchantment, Integer> e : EnchantmentHelper.getEnchantments(s).entrySet()) {
            ench.add(e.getKey().getTranslatedName(e.getValue()));
        }
        // getItemDamage is durability used up, or the variant (wool color) of items that can't break
        out.add(new Gear(slot, String.valueOf(s.getItem().getRegistryName()), s.getDisplayName(), s.getItemDamage(), s.getMaxDamage(), ench));
    }

    /** The item for an icon, or an empty stack if this game doesn't have it. */
    static ItemStack icon(Gear g) {
        net.minecraft.item.Item item = net.minecraft.item.Item.getByNameOrId(g.id);
        return item == null ? ItemStack.EMPTY : new ItemStack(item, 1, g.maxDamage > 0 ? 0 : g.damage);
    }

    // ---- describing a damage source ----

    static String typeId(DamageSource src) {
        return src.getDamageType();
    }

    static String sourceName(DamageSource src) {
        Entity e = src.getTrueSource();
        if (e != null) return e.getDisplayName().getUnformattedText();
        Entity d = src.getImmediateSource();
        if (d != null) return d.getDisplayName().getUnformattedText();
        return DamageLabels.label(typeId(src));
    }

    static String weapon(DamageSource src) {
        Entity e = src.getTrueSource();
        Entity d = src.getImmediateSource();
        if (e instanceof EntityLivingBase) {
            ItemStack held = ((EntityLivingBase) e).getHeldItemMainhand();
            if (!held.isEmpty()) return held.getDisplayName();
        }
        if (d != null && e != null && d != e) return d.getDisplayName().getUnformattedText();
        return "";
    }

    static Hit.Kind kind(DamageSource src) {
        Entity e = src.getTrueSource();
        if (e instanceof EntityPlayer) return Hit.Kind.PLAYER;
        if (src.getImmediateSource() instanceof IProjectile) return Hit.Kind.PROJECTILE;
        if (src.isExplosion()) return Hit.Kind.EXPLOSION;
        if (e != null) return Hit.Kind.MOB;
        return DamageLabels.kind(typeId(src));
    }
}
