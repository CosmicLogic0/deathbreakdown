package com.cosmiclogic.deathbreakdown;

import com.cosmiclogic.deathbreakdown.core.DamageLabels;
import com.cosmiclogic.deathbreakdown.core.DamageMath;
import com.cosmiclogic.deathbreakdown.core.DeathStats;
import com.cosmiclogic.deathbreakdown.core.Effects;
import com.cosmiclogic.deathbreakdown.core.Fight;
import com.cosmiclogic.deathbreakdown.core.HealthLine;
import com.cosmiclogic.deathbreakdown.core.Hit;
import com.cosmiclogic.deathbreakdown.core.Recap;
import com.cosmiclogic.deathbreakdown.core.RecapCodec;
import com.cosmiclogic.deathbreakdown.core.RecapStore;
import com.cosmiclogic.deathbreakdown.core.RecapText;
import com.cosmiclogic.deathbreakdown.core.Palette;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
//#if MC >= 1.19.4
import net.minecraft.tags.DamageTypeTags;
//#endif
//#if MC >= 1.21
import net.minecraft.server.level.ServerLevel;
//#endif

import java.io.File;
import java.util.List;

/** Server side: records hits, builds the recap on death and sends it. Loader code only forwards events here. */
public final class ServerTracker {
    private ServerTracker() {}

    /** Loader reports the exact parts (NeoForge's DamageContainer). healthAfter = health once the hit landed. */
    public static void recordExact(ServerPlayer p, DamageSource src, float raw, float armor, float enchants,
                                   float effects, float absorbed, float blocked, float dealt, float healthAfter) {
        if (raw <= 0 && dealt <= 0) return;
        DeathBreakdown.HITS.add(p.getUUID(), new Hit(System.currentTimeMillis(), sourceName(src), weapon(src),
                kind(src), typeId(src), raw, armor, enchants, effects, absorbed, blocked, dealt, healthAfter, false));
    }

    /**
     * Loader only gives the damage before armor (Forge's LivingHurtEvent): work out the parts with vanilla's formulas
     * using the player's current armor, toughness, enchantments, Resistance and absorption hearts.
     */
    public static void recordComputed(ServerPlayer p, DamageSource src, float raw) {
        if (raw <= 0) return;
        float protection = 0;
        //#if MC >= 1.21
        if (p.level() instanceof ServerLevel) protection = EnchantmentHelper.getDamageProtection((ServerLevel) p.level(), p, src);
        //#else
        protection = EnchantmentHelper.getDamageProtection(p.getArmorSlots(), src);
        //#endif
        //#if MC >= 1.21.5
        MobEffectInstance res = p.getEffect(MobEffects.RESISTANCE);
        //#else
        MobEffectInstance res = p.getEffect(MobEffects.DAMAGE_RESISTANCE);
        //#endif
        //#if MC >= 1.19.4
        boolean bypassArmor = src.is(DamageTypeTags.BYPASSES_ARMOR);
        boolean bypassEffects = src.is(DamageTypeTags.BYPASSES_EFFECTS);
        boolean bypassEnchants = bypassEffects || src.is(DamageTypeTags.BYPASSES_ENCHANTMENTS);
        boolean bypassResistance = bypassEffects || src.is(DamageTypeTags.BYPASSES_RESISTANCE);
        //#else
        boolean bypassArmor = src.isBypassArmor();
        boolean bypassEnchants = src.isBypassMagic();
        boolean bypassResistance = src.isBypassMagic();
        //#endif
        DamageMath.Split s = DamageMath.split(raw, p.getArmorValue(), (float) p.getAttributeValue(Attributes.ARMOR_TOUGHNESS),
                protection, res == null ? -1 : res.getAmplifier(), p.getAbsorptionAmount(),
                bypassArmor, bypassEnchants, bypassResistance);
        float healthAfter = Math.max(0, p.getHealth() - s.dealt);
        recordExact(p, src, raw, s.armor, s.enchants, s.effects, s.absorbed, 0, s.dealt, healthAfter);
    }

    public static void onDeath(ServerPlayer p, DamageSource src) {
        long now = System.currentTimeMillis();
        Hit fallback = new Hit(now, sourceName(src), weapon(src), kind(src), typeId(src), 0, 0, 0, 0, 0, 0, 0, 0, false);
        String msg = p.getCombatTracker().getDeathMessage().getString();
        DeathBreakdown.HITS.effects(p.getUUID(), now, EffectReader.read(p));
        Recap r = DeathBreakdown.HITS.onDeath(p.getUUID(), p.getName().getString(), msg, now, fallback, GearReader.read(p), GearReader.drops(p));
        if (!GearReader.keepsInventory(p)) r.level = p.experienceLevel;
        DeathBreakdown.STATS.onDeath(p.getUUID(), r); // before sending: the recap says which death this was
        send(p, r, true);
        saveHistory(p);
    }

    /** A death that just happened. */
    public static void send(ServerPlayer p, Recap r) { send(p, r, true); }

    /**
     * Sends a recap: the full screen for players with the mod, a chat summary with hover details for everyone else.
     * {@code death} = it just happened (the client shows the death summary); false = asked for again.
     */
    public static void send(ServerPlayer p, Recap r, boolean death) {
        if (DeathBreakdown.platform.canReceiveRecap(p)) {
            DeathBreakdown.platform.sendRecap(p, death ? RecapCodec.encodeDeath(r) : RecapCodec.encodeReplay(r));
        } else if (!death || DeathBreakdown.config.chatSummary) {
            Txt.send(p, chatSummary(r, DeathBreakdown.config.hearts));
        }
    }

    /** One of the saved deaths for the list screen (1.12.0); nothing for players without the mod. */
    static void sendForList(ServerPlayer p, Recap r) {
        if (DeathBreakdown.platform.canReceiveRecap(p)) DeathBreakdown.platform.sendRecap(p, RecapCodec.encodeList(r));
    }

    public static void onLogin(ServerPlayer p) {
        File dir = DeathBreakdown.config.saveHistory ? storeDir(p) : null;
        List<Recap> saved = dir == null ? new java.util.ArrayList<>() : RecapStore.load(dir, p.getUUID());
        DeathBreakdown.HITS.restore(p.getUUID(), saved);
        DeathBreakdown.STATS.join(p.getUUID(), dir, saved);
        watchHealth(server(p));
    }

    /** The server whose players' health is being watched. */
    private static volatile net.minecraft.server.MinecraftServer watched;

    /**
     * Looks at every player's health ten times a second (1.8.0), so the recap can show healing too. A light timer
     * thread only asks the server thread to look, never twice at once; it ends with the server. Needs no per-version
     * tick event.
     */
    static synchronized void watchHealth(net.minecraft.server.MinecraftServer server) {
        if (watched == server) return;
        watched = server;
        java.util.concurrent.atomic.AtomicBoolean asked = new java.util.concurrent.atomic.AtomicBoolean();
        Thread t = new Thread(() -> {
            while (watched == server && server.isRunning()) {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    return;
                }
                if (!server.isRunning() || !asked.compareAndSet(false, true)) continue;
                server.execute(() -> {
                    asked.set(false);
                    long now = System.currentTimeMillis();
                    for (ServerPlayer p : server.getPlayerList().getPlayers()) sample(p, now);
                });
            }
            synchronized (ServerTracker.class) {
                if (watched == server) watched = null; // don't keep a closed world in memory
            }
        }, "Death Breakdown health");
        t.setDaemon(true);
        t.start();
    }

    public static void sample(ServerPlayer p, long now) {
        if (p.isAlive()) DeathBreakdown.STATS.alive(p.getUUID(), p.tickCount);
        if (!p.isAlive()) return;
        DeathBreakdown.HITS.sample(p.getUUID(), now, p.getHealth(), p.getAbsorptionAmount(), p.getFoodData().getFoodLevel());
        DeathBreakdown.HITS.effects(p.getUUID(), now, EffectReader.read(p));
        Fight f = DeathBreakdown.HITS.closeCall(p.getUUID(), now, DeathBreakdown.config.closePoints());
        if (f != null) onCloseCall(p, f);
    }

    /** 1.10.0: the player got out of a fight with almost no health left. */
    static void onCloseCall(ServerPlayer p, Fight f) {
        DeathBreakdown.STATS.onCloseCall(p.getUUID(), f);
        Txt.send(p, closeCall(f, DeathBreakdown.config.hearts));
        saveHistory(p);
    }

    /** For the client selftest: a player gets out with one heart; the message, the count and /db close follow. */
    public static boolean closeCallTest(ServerPlayer p) {
        long now = System.currentTimeMillis();
        int before = DeathBreakdown.STATS.of(p.getUUID()).close;
        DeathBreakdown.HITS.add(p.getUUID(), new Hit(now, "Zombie", "", Hit.Kind.MOB, "minecraft:mob_attack", 5, 0, 0, 0, 0, 0, 5, 2, false));
        Fight f = DeathBreakdown.HITS.closeCall(p.getUUID(), now + 6000, DeathBreakdown.config.closePoints());
        if (f == null) return false;
        onCloseCall(p, f);
        return DeathBreakdown.STATS.of(p.getUUID()).close == before + 1;
    }

    static MutableComponent closeCall(Fight f, boolean hearts) {
        Palette p = DeathBreakdown.config.palette();
        return Txt.col("[" + DeathBreakdown.NAME + "] ", p, Palette.Slot.TITLE, ChatFormatting.GOLD)
                .append(Txt.col(f.closeCall(hearts), p, Palette.Slot.SUMMARY, ChatFormatting.WHITE))
                .append(Txt.hoverClick(" [What happened]", p.get(Palette.Slot.LINK), Txt.lit(f.details(hearts, DeathBreakdown.config.showTip)), "/deathbreakdown close"));
    }

    /** 1.11.0: "Steve shared a death: Killed by Zombie: 9❤ in 4 hits. [Open]", with the details on hover. */
    static MutableComponent shared(com.cosmiclogic.deathbreakdown.core.Shares.Share s, boolean hearts) {
        Palette p = DeathBreakdown.config.palette();
        return Txt.col("[" + DeathBreakdown.NAME + "] ", p, Palette.Slot.TITLE, ChatFormatting.GOLD)
                .append(Txt.col(s.line(hearts), p, Palette.Slot.SUMMARY, ChatFormatting.WHITE))
                .append(Txt.hoverClick(" [Open]", p.get(Palette.Slot.LINK), hover(s.recap, hearts), s.command()));
    }

    static MutableComponent fightLine(Fight.Line l) {
        return Txt.col(l.kind == Fight.Kind.TITLE || l.kind == Fight.Kind.GOOD ? l.text : " " + l.text, DeathBreakdown.config.palette(), l.kind.slot, ChatFormatting.valueOf(l.kind.color));
    }

    public static void onLogout(ServerPlayer p) {
        saveHistory(p); // 1.13.0: how long they stayed alive so far
        DeathBreakdown.HITS.forget(p.getUUID());
        DeathBreakdown.SHARES.forget(p.getUUID());
        DeathBreakdown.STATS.forget(p.getUUID()); // read again from the world folder next time
    }

    /** Keeps the player's recent recaps in the world folder (deathbreakdown/<uuid>.txt) so they survive restarts. */
    static void saveHistory(ServerPlayer p) {
        if (!DeathBreakdown.config.saveHistory) return;
        File dir = storeDir(p);
        if (dir == null) return;
        boolean stats = DeathStats.save(dir, p.getUUID(), DeathBreakdown.STATS.snapshot(p.getUUID()));
        if (!RecapStore.save(dir, p.getUUID(), DeathBreakdown.HITS.history(p.getUUID())) || !stats) {
            DeathBreakdown.LOG.warn("Couldn't save death history to {}", dir);
        }
    }

    static net.minecraft.server.MinecraftServer server(ServerPlayer p) {
        //#if MC >= 1.20
        return ((net.minecraft.server.level.ServerLevel) p.level()).getServer();
        //#else
        return p.getLevel().getServer();
        //#endif
    }

    static File storeDir(ServerPlayer p) {
        try {
            return server(p).getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve(DeathBreakdown.MOD_ID).toFile();
        } catch (RuntimeException e) {
            DeathBreakdown.LOG.warn("No world folder for death history: {}", e.toString());
            return null;
        }
    }

    // ---- chat (vanilla clients) ----

    /** How many hits the chat hover shows (the rest are in /deathbreakdown history and the copy). */
    public static final int HOVER_HITS = 6;

    public static MutableComponent hover(Recap r, boolean hearts) {
        Palette p = DeathBreakdown.config.palette();
        MutableComponent hover = Txt.col(DeathBreakdown.NAME, p, Palette.Slot.TITLE, ChatFormatting.GOLD).withStyle(ChatFormatting.BOLD);
        hover.append(Txt.col("\n" + r.deathMessage, p, Palette.Slot.INFO, ChatFormatting.GRAY));
        String tip = DeathBreakdown.config.showTip ? RecapText.tip(r, DeathBreakdown.config.hearts) : "";
        if (!tip.isEmpty()) hover.append(Txt.col("\n" + tip, p, Palette.Slot.TIP, ChatFormatting.YELLOW));
        String count = DeathBreakdown.config.showDeathCount ? RecapText.countLine(r) : "";
        if (!count.isEmpty()) hover.append(Txt.col("\n" + count, p, Palette.Slot.INFO, ChatFormatting.GRAY));
        String gear = DeathBreakdown.config.showGear ? RecapText.gearLine(r) : "";
        if (!gear.isEmpty()) hover.append(Txt.col("\n" + gear, p, Palette.Slot.INFO, ChatFormatting.GRAY));
        String drops = DeathBreakdown.config.showDrops ? RecapText.dropsLine(r, RecapText.HOVER_DROPS) : "";
        if (!drops.isEmpty()) hover.append(Txt.col("\n" + drops, p, Palette.Slot.INFO, ChatFormatting.GRAY));
        String health = DeathBreakdown.config.showHealth ? HealthLine.sentence(r, hearts) : "";
        if (!health.isEmpty()) hover.append(Txt.col("\n" + health, p, Palette.Slot.INFO, ChatFormatting.GRAY));
        String effects = DeathBreakdown.config.showEffects ? Effects.line(r) : "";
        if (!effects.isEmpty()) hover.append(Txt.col("\n" + effects, p, Palette.Slot.INFO, ChatFormatting.GRAY));
        boolean header = true;
        for (String line : RecapText.hoverLines(r, hearts, HOVER_HITS)) {
            if (line.isEmpty()) { header = true; continue; }
            if (line.startsWith("(")) { hover.append(Txt.col("\n\n" + line, p, Palette.Slot.MUTED, ChatFormatting.DARK_GRAY)); header = true; continue; }
            if (header) {
                hover.append(line.startsWith("FINAL BLOW") ? Txt.col("\n\n" + line, p, Palette.Slot.FINAL_BLOW, ChatFormatting.GOLD)
                        : Txt.col("\n\n" + line, p, Palette.Slot.SOURCE, ChatFormatting.WHITE));
                header = false;
            } else {
                hover.append(Txt.col("\n " + line, p, Palette.Slot.INFO, ChatFormatting.GRAY));
            }
        }
        return hover;
    }

    public static MutableComponent chatSummary(Recap r, boolean hearts) {
        Palette p = DeathBreakdown.config.palette();
        return Txt.col("[" + DeathBreakdown.NAME + "] ", p, Palette.Slot.TITLE, ChatFormatting.GOLD)
                .append(Txt.col((r.foreign ? RecapText.whose(r) + ": " : "") + RecapText.summary(r, hearts), p, Palette.Slot.SUMMARY, ChatFormatting.WHITE))
                .append(Txt.hoverClick(" [details]", p.get(Palette.Slot.LINK), hover(r, hearts), r.foreign ? "/deathbreakdown shared" : "/deathbreakdown"))
                .append(Txt.copyClick(" [copy]", p.get(Palette.Slot.MUTED) == Palette.Slot.MUTED.def ? RecapText.GRAY : p.get(Palette.Slot.MUTED), Txt.lit("Copy this recap as text (for Discord or a bug report)"),
                        RecapText.plainText(r, hearts)));
    }

    // ---- describing a damage source ----

    public static String typeId(DamageSource src) {
        //#if MC >= 1.20.5
        return src.typeHolder().getRegisteredName();
        //#elif MC >= 1.19.4
        return src.typeHolder().unwrapKey().map(k -> k.location().toString()).orElse(src.getMsgId());
        //#else
        return src.getMsgId();
        //#endif
    }

    public static String sourceName(DamageSource src) {
        Entity e = src.getEntity();
        if (e != null) return e.getDisplayName().getString();
        Entity d = src.getDirectEntity();
        if (d != null) return d.getDisplayName().getString();
        return DamageLabels.label(typeId(src));
    }

    public static String weapon(DamageSource src) {
        Entity e = src.getEntity();
        Entity d = src.getDirectEntity();
        if (e instanceof LivingEntity) {
            ItemStack held = ((LivingEntity) e).getMainHandItem();
            if (!held.isEmpty()) return held.getHoverName().getString();
        }
        if (d != null && e != null && d != e) return d.getDisplayName().getString();
        return "";
    }

    public static Hit.Kind kind(DamageSource src) {
        Entity e = src.getEntity();
        if (e instanceof Player) return Hit.Kind.PLAYER;
        if (src.getDirectEntity() instanceof Projectile) return Hit.Kind.PROJECTILE;
        //#if MC >= 1.19.4
        if (src.is(DamageTypeTags.IS_EXPLOSION)) return Hit.Kind.EXPLOSION;
        //#else
        if (src.isExplosion()) return Hit.Kind.EXPLOSION;
        //#endif
        if (e != null) return Hit.Kind.MOB;
        return DamageLabels.kind(typeId(src));
    }
}
