package com.cosmiclogic.deathbreakdown.legacy;

import com.cosmiclogic.deathbreakdown.core.DamageLabels;
import com.cosmiclogic.deathbreakdown.core.DeathFilter;
import com.cosmiclogic.deathbreakdown.core.DeathList;
import com.cosmiclogic.deathbreakdown.core.Hit;
import com.cosmiclogic.deathbreakdown.core.HitLog;
import com.cosmiclogic.deathbreakdown.core.Recap;
import com.cosmiclogic.deathbreakdown.core.RecapCodec;
import com.cosmiclogic.deathbreakdown.core.RecapText;
import com.cosmiclogic.deathbreakdown.core.Shares;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * /deathbreakdown (alias /db): your last recap again. help, history, show <n>, copy (as text: 1.12 has no clipboard
 * links), player <name> (ops), reload (ops), selftest (console, run by CI on the real 1.12.2 server).
 */
public class RecapCommand112 extends CommandBase {
    @Override public String getName() { return "deathbreakdown"; }
    @Override public List<String> getAliases() { return Collections.singletonList("db"); }
    @Override public String getUsage(ICommandSender s) { return "/deathbreakdown [help|history [cause]|find <words>|pin [n]|unpin [n]|pins|stats [killers|kinds|days]|share [player] [n]|shared [n|off|on]|show <n>|items [n]|health [n]|effects [n]|now|close|copy|player <name>|reload]"; }
    @Override public int getRequiredPermissionLevel() { return 0; }
    @Override public boolean checkPermission(MinecraftServer server, ICommandSender sender) { return true; }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, net.minecraft.util.math.BlockPos pos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, sender.canUseCommand(2, getName())
                    ? new String[]{"help", "history", "find", "pin", "unpin", "pins", "stats", "show", "items", "health", "effects", "now", "close", "share", "shared", "copy", "player", "reload"}
                    : new String[]{"help", "history", "find", "pin", "unpin", "pins", "stats", "show", "items", "health", "effects", "now", "close", "share", "shared", "copy"});
        }
        if (args.length >= 2 && args[0].equals("history") && sender.getCommandSenderEntity() != null) {
            // names can have spaces: complete the word being typed
            java.util.Set<String> out = new java.util.LinkedHashSet<String>();
            String typed = join(args, args.length - 1).toLowerCase(java.util.Locale.ROOT);
            for (String c : DeathFilter.causes(DeathBreakdown112.HITS.history(sender.getCommandSenderEntity().getUniqueID()))) {
                if (typed.isEmpty() || c.toLowerCase(java.util.Locale.ROOT).startsWith(typed + " ")) out.add(typed.isEmpty() ? c : c.substring(typed.length() + 1));
            }
            return getListOfStringsMatchingLastWord(args, out);
        }
        if (args.length == 2 && args[0].equals("stats")) return getListOfStringsMatchingLastWord(args, "killers", "kinds", "days");
        if (args.length == 2 && (args[0].equals("player") || args[0].equals("share"))) return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
        return Collections.emptyList();
    }

    /** The words after the first one, up to (not including) {@code end}. */
    private static String join(String[] args, int end) {
        StringBuilder b = new StringBuilder();
        for (int i = 1; i < end; i++) b.append(i > 1 ? " " : "").append(args[i]);
        return b.toString();
    }

    private static void say(ICommandSender s, String text, net.minecraft.util.text.TextFormatting f) {
        s.sendMessage(ServerEvents112.color(text, f));
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) {
        String sub = args.length > 0 ? args[0] : "";
        boolean op = sender.canUseCommand(2, getName());
        if (sub.equals("help")) { help(sender, op); return; }
        if (sub.equals("reload") && op) {
            DeathBreakdown112.reloadConfig();
            if (DeathBreakdown112.config.problems.isEmpty()) sender.sendMessage(new TextComponentString("Death Breakdown config reloaded."));
            else {
                sender.sendMessage(new TextComponentString("Death Breakdown config reloaded with " + DeathBreakdown112.config.problems.size() + " fix(es):"));
                for (String p : DeathBreakdown112.config.problems) say(sender, " - " + p, net.minecraft.util.text.TextFormatting.YELLOW);
            }
            return;
        }
        if (sub.equals("selftest") && sender.canUseCommand(4, getName())) {
            selfTest(server, sender);
            return;
        }
        if (sub.equals("player") && op) {
            EntityPlayerMP target = args.length > 1 ? server.getPlayerList().getPlayerByUsername(args[1]) : null;
            if (target == null) { sender.sendMessage(new TextComponentString("That player isn't online.")); return; }
            Recap r = DeathBreakdown112.HITS.last(target.getUniqueID());
            if (r == null) { sender.sendMessage(new TextComponentString(target.getName() + " has no death recap yet.")); return; }
            if (sender.getCommandSenderEntity() instanceof EntityPlayerMP) ServerEvents112.send((EntityPlayerMP) sender.getCommandSenderEntity(), Shares.forOthers(r, true), false);
            else for (String line : RecapText.plainText(r, DeathBreakdown112.config.hearts).split("\n")) sender.sendMessage(new TextComponentString(line));
            return;
        }
        if (!(sender.getCommandSenderEntity() instanceof EntityPlayerMP)) {
            sender.sendMessage(new TextComponentString("Only players have a death recap. Try /deathbreakdown player <name>."));
            return;
        }
        EntityPlayerMP p = (EntityPlayerMP) sender.getCommandSenderEntity();
        if (sub.equals("now") && p.isEntityAlive()) { // 1.10.0: the last seconds of someone still alive
            ServerEvents112.sample(p);
            com.cosmiclogic.deathbreakdown.core.Fight f = DeathBreakdown112.HITS.fight(p.getUniqueID(), System.currentTimeMillis(), p.getHealth(), p.getAbsorptionAmount());
            for (com.cosmiclogic.deathbreakdown.core.Fight.Line l : f.lines(DeathBreakdown112.config.hearts, DeathBreakdown112.config.showTip)) p.sendMessage(ServerEvents112.fightLine(l));
            return;
        }
        if (sub.equals("close")) { // 1.10.0: the last close call again
            boolean hearts = DeathBreakdown112.config.hearts;
            com.cosmiclogic.deathbreakdown.core.Fight f = DeathBreakdown112.HITS.lastCloseCall(p.getUniqueID());
            if (f == null) {
                String all = DeathBreakdown112.STATS.of(p.getUniqueID()).closeLine(hearts);
                say(p, "No close call since you joined." + (all.isEmpty() ? "" : " " + all), net.minecraft.util.text.TextFormatting.GRAY);
                return;
            }
            say(p, f.closeCallAgo(System.currentTimeMillis(), hearts), net.minecraft.util.text.TextFormatting.GOLD);
            for (com.cosmiclogic.deathbreakdown.core.Fight.Line l : f.closeLines(hearts, DeathBreakdown112.config.showTip)) p.sendMessage(ServerEvents112.fightLine(l));
            return;
        }
        if (sub.equals("share")) { share(server, p, join(args, args.length)); return; }
        if (sub.equals("shared")) { shared(server, p, args.length > 1 ? args[1] : ""); return; }
        if (sub.equals("charts") && DeathBreakdown112.hasMod(p)) { // the numbers for the statistics screen
            DeathBreakdown112.sendRecap(p, DeathBreakdown112.STATS.of(p.getUniqueID()).encodePacket());
            return;
        }
        if (sub.equals("stats") || sub.equals("charts")) {
            com.cosmiclogic.deathbreakdown.core.DeathNumbers.View v = args.length > 1 ? com.cosmiclogic.deathbreakdown.core.DeathNumbers.View.of(args[1]) : null;
            if (v != null) { // 1.13.0: a chart, one bar a line
                List<com.cosmiclogic.deathbreakdown.core.DeathNumbers.Bar> bars = DeathBreakdown112.STATS.of(p.getUniqueID()).chart(v, System.currentTimeMillis());
                say(p, v.title + (bars.isEmpty() ? ": nothing yet." : ""), net.minecraft.util.text.TextFormatting.GRAY);
                for (com.cosmiclogic.deathbreakdown.core.DeathNumbers.Bar b : bars) p.sendMessage(chartLine(b));
                return;
            }
            say(p, "Your deaths", net.minecraft.util.text.TextFormatting.GOLD);
            for (String l : DeathBreakdown112.STATS.of(p.getUniqueID()).lines(DeathBreakdown112.config.hearts)) say(p, l, net.minecraft.util.text.TextFormatting.GRAY);
            return;
        }
        List<Recap> h = DeathBreakdown112.HITS.history(p.getUniqueID());
        if (h.isEmpty()) {
            p.sendMessage(new TextComponentString("No death recap yet. It appears here after you die (/deathbreakdown help)."));
            return;
        }
        if (sub.equals("history")) {
            String cause = join(args, args.length);
            List<Integer> shown = DeathFilter.newestFirst(h, cause);
            String title = DeathFilter.title(shown.size(), h.size(), cause);
            if (shown.isEmpty()) { say(p, title + ".", net.minecraft.util.text.TextFormatting.GRAY); return; }
            say(p, title + " (click to open):", net.minecraft.util.text.TextFormatting.GOLD);
            lines(p, h, shown, "");
            return;
        }
        if (sub.equals("find") || sub.equals("pins")) { // 1.12.0
            boolean pinned = sub.equals("pins");
            String words = pinned ? "" : join(args, args.length);
            List<Integer> shown = DeathList.rows(h, words, pinned, DeathList.Sort.NEWEST);
            if (shown.isEmpty()) { say(p, pinned ? DeathList.NO_PINS : DeathList.findTitle(0, h, words), net.minecraft.util.text.TextFormatting.GRAY); return; }
            say(p, pinned ? "Your pinned deaths (click to open):" : DeathList.findTitle(shown.size(), h, words), net.minecraft.util.text.TextFormatting.GOLD);
            lines(p, h, shown, words);
            return;
        }
        if (sub.equals("pin") || sub.equals("unpin")) {
            DeathList.Result r = DeathList.pin(DeathBreakdown112.HITS, p.getUniqueID(), join(args, args.length), sub.equals("pin"));
            say(p, r.text, r.changed == null ? net.minecraft.util.text.TextFormatting.GRAY : net.minecraft.util.text.TextFormatting.GREEN);
            if (r.changed != null) {
                ServerEvents112.saveHistory(p);
                ServerEvents112.sendForList(p, r.changed);
            }
            return;
        }
        if (sub.equals("list") && DeathBreakdown112.hasMod(p)) { // everything for the screen with all deaths
            for (Recap r : h) ServerEvents112.sendForList(p, r);
            return;
        }
        if (sub.equals("copy")) {
            say(p, "Your last recap as text (select it in the chat log, or open logs/latest.log):", net.minecraft.util.text.TextFormatting.GRAY);
            for (String line : RecapText.plainText(h.get(h.size() - 1), DeathBreakdown112.config.hearts).split("\n")) {
                p.sendMessage(new TextComponentString(line));
            }
            return;
        }
        int n = 1;
        if (sub.equals("show") || sub.equals("items") || sub.equals("health") || sub.equals("effects")) {
            try { n = Integer.parseInt(args.length > 1 ? args[1] : "1"); } catch (NumberFormatException ignored) {}
            if (n < 1 || n > h.size()) {
                p.sendMessage(new TextComponentString("You have " + h.size() + (h.size() == 1 ? " death" : " deaths") + " saved. /deathbreakdown history lists them."));
                return;
            }
        }
        if (sub.equals("items")) { // 1.7.0: everything the player dropped, in chat
            String line = RecapText.dropsLine(h.get(h.size() - n), Integer.MAX_VALUE);
            say(p, line.isEmpty() ? "You didn't drop anything that time." : line, line.isEmpty() ? net.minecraft.util.text.TextFormatting.GRAY : net.minecraft.util.text.TextFormatting.WHITE);
            return;
        }
        if (sub.equals("effects")) { // 1.9.0
            Recap r = h.get(h.size() - n);
            if (r.effects.isEmpty()) {
                say(p, "You had no potion effects that time.", net.minecraft.util.text.TextFormatting.GRAY);
                return;
            }
            say(p, "Your potion effects when you died", net.minecraft.util.text.TextFormatting.GOLD);
            for (com.cosmiclogic.deathbreakdown.core.Effect e : r.effects) p.sendMessage(effectLine(e));
            return;
        }
        if (sub.equals("health")) { // 1.8.0: the health graph in chat, one row a second
            Recap r = h.get(h.size() - n);
            boolean hearts = DeathBreakdown112.config.hearts;
            List<com.cosmiclogic.deathbreakdown.core.HealthLine.Row> rows = com.cosmiclogic.deathbreakdown.core.HealthLine.rows(r, hearts);
            if (rows.isEmpty()) {
                say(p, "That death is from before Death Breakdown 1.8.0, so its health wasn't saved.", net.minecraft.util.text.TextFormatting.GRAY);
                return;
            }
            say(p, "Your health before you died", net.minecraft.util.text.TextFormatting.GOLD);
            for (com.cosmiclogic.deathbreakdown.core.HealthLine.Row row : rows) p.sendMessage(healthRow(row, hearts));
            say(p, com.cosmiclogic.deathbreakdown.core.HealthLine.sentence(r, hearts), net.minecraft.util.text.TextFormatting.GRAY);
            return;
        }
        ServerEvents112.send(p, h.get(h.size() - n), false);
    }

    private static void lines(EntityPlayerMP p, List<Recap> h, List<Integer> shown, String query) {
        long now = System.currentTimeMillis();
        for (int i : shown.subList(0, Math.min(DeathList.MAX_LINES, shown.size()))) {
            TextComponentString line = ServerEvents112.color(DeathList.chatLine(h.get(h.size() - 1 - i), i + 1, query, now, DeathBreakdown112.config.hearts),
                    net.minecraft.util.text.TextFormatting.WHITE);
            line.getStyle().setClickEvent(new net.minecraft.util.text.event.ClickEvent(
                    net.minecraft.util.text.event.ClickEvent.Action.RUN_COMMAND, "/deathbreakdown show " + (i + 1)));
            p.sendMessage(line);
        }
        if (!DeathList.more(shown.size()).isEmpty()) say(p, DeathList.more(shown.size()), net.minecraft.util.text.TextFormatting.GRAY);
    }

    /** 1.11.0: shows a death to everyone, or to one player. */
    private static void share(MinecraftServer server, EntityPlayerMP p, String typed) {
        final List<EntityPlayerMP> online = server.getPlayerList().getPlayers();
        Shares shares = DeathBreakdown112.SHARES.on(server);
        Shares.Result r = shares.share(p.getUniqueID(), p.getName(), DeathBreakdown112.HITS.history(p.getUniqueID()), typed, new Shares.Players() {
            @Override public UUID id(String name) {
                for (EntityPlayerMP o : online) if (o.getName().equalsIgnoreCase(name)) return o.getUniqueID();
                return null;
            }
            @Override public String name(UUID id) {
                for (EntityPlayerMP o : online) if (o.getUniqueID().equals(id)) return o.getName();
                return "?";
            }
        }, DeathBreakdown112.config, System.currentTimeMillis());
        if (r.share == null) {
            say(p, r.problem, net.minecraft.util.text.TextFormatting.GRAY);
            return;
        }
        for (EntityPlayerMP o : online) if (o != p && shares.tells(r.share, o.getUniqueID())) o.sendMessage(ServerEvents112.shared(r.share, DeathBreakdown112.config.hearts));
        if (r.share.to == null) p.sendMessage(ServerEvents112.shared(r.share, DeathBreakdown112.config.hearts));
        else say(p, "You showed that death to " + r.share.toName + ".", net.minecraft.util.text.TextFormatting.GRAY);
    }

    /** 1.11.0: "" = the list, a number = open that one, off and on. */
    private static void shared(MinecraftServer server, EntityPlayerMP p, String which) {
        Shares shares = DeathBreakdown112.SHARES.on(server);
        if (which.equalsIgnoreCase("off") || which.equalsIgnoreCase("on")) {
            boolean off = which.equalsIgnoreCase("off");
            shares.hide(p.getUniqueID(), off);
            say(p, off ? Shares.HIDDEN : Shares.SHOWN, net.minecraft.util.text.TextFormatting.GRAY);
            return;
        }
        if (!which.isEmpty()) {
            Shares.Share one = which.matches("[0-9]{1,9}") ? shares.get(Integer.parseInt(which), p.getUniqueID()) : null;
            if (one == null) say(p, Shares.GONE, net.minecraft.util.text.TextFormatting.GRAY);
            else ServerEvents112.send(p, one.recap, false);
            return;
        }
        List<Shares.Share> all = shares.visible(p.getUniqueID());
        say(p, all.isEmpty() ? Shares.NONE : "Shared deaths (click to open):", all.isEmpty() ? net.minecraft.util.text.TextFormatting.GRAY : net.minecraft.util.text.TextFormatting.GOLD);
        for (Shares.Share one : all) {
            TextComponentString line = ServerEvents112.color(one.id + ". " + one.listLine(System.currentTimeMillis(), DeathBreakdown112.config.hearts), net.minecraft.util.text.TextFormatting.WHITE);
            line.getStyle().setClickEvent(new net.minecraft.util.text.event.ClickEvent(net.minecraft.util.text.event.ClickEvent.Action.RUN_COMMAND, one.command()));
            p.sendMessage(line);
        }
    }

    static TextComponentString effectLine(com.cosmiclogic.deathbreakdown.core.Effect e) {
        TextComponentString out = ServerEvents112.color(" " + e.text(), e.endedMs > 0 ? net.minecraft.util.text.TextFormatting.DARK_GRAY
                : e.kind() > 0 ? net.minecraft.util.text.TextFormatting.GREEN : e.kind() < 0 ? net.minecraft.util.text.TextFormatting.RED : net.minecraft.util.text.TextFormatting.WHITE);
        if (!e.help().isEmpty()) out.appendSibling(ServerEvents112.color("  " + e.help(), net.minecraft.util.text.TextFormatting.GRAY));
        return out;
    }

    static TextComponentString chartLine(com.cosmiclogic.deathbreakdown.core.DeathNumbers.Bar b) {
        TextComponentString out = ServerEvents112.color(b.blocks(), net.minecraft.util.text.TextFormatting.RED);
        out.appendSibling(ServerEvents112.color(b.text(), b.count == 0 ? net.minecraft.util.text.TextFormatting.DARK_GRAY : net.minecraft.util.text.TextFormatting.WHITE));
        return out;
    }

    static TextComponentString healthRow(com.cosmiclogic.deathbreakdown.core.HealthLine.Row row, boolean hearts) {
        TextComponentString out = ServerEvents112.color(row.bar(), net.minecraft.util.text.TextFormatting.RED);
        out.appendSibling(ServerEvents112.color(row.empty(), net.minecraft.util.text.TextFormatting.DARK_GRAY));
        out.appendSibling(ServerEvents112.color(" " + row.time, net.minecraft.util.text.TextFormatting.GRAY));
        out.appendSibling(ServerEvents112.color("  " + row.amount(hearts), net.minecraft.util.text.TextFormatting.WHITE));
        if (!row.events.isEmpty()) out.appendSibling(ServerEvents112.color("  " + row.events, net.minecraft.util.text.TextFormatting.YELLOW));
        return out;
    }

    private static void help(ICommandSender s, boolean op) {
        say(s, "Death Breakdown: see exactly what killed you.", net.minecraft.util.text.TextFormatting.GOLD);
        say(s, "/deathbreakdown (or /db) - your last death recap (with the mod: press K)", net.minecraft.util.text.TextFormatting.GRAY);
        say(s, "/db history - your last " + DeathBreakdown112.config.historySize + " deaths, click one to open it", net.minecraft.util.text.TextFormatting.GRAY);
        say(s, "/db history <cause> - only those deaths, like /db history creeper", net.minecraft.util.text.TextFormatting.GRAY);
        say(s, "/db find <words> - deaths by killer, weapon or something you dropped, like /db find diamond", net.minecraft.util.text.TextFormatting.GRAY);
        say(s, "/db pin - keep your last death when newer ones push the others out (add a number for an older one; /db unpin, /db pins)", net.minecraft.util.text.TextFormatting.GRAY);
        say(s, "/db show <number> - open one from the history (1 = newest)", net.minecraft.util.text.TextFormatting.GRAY);
        say(s, "/db items - everything you dropped when you died (add a number for an older death)", net.minecraft.util.text.TextFormatting.GRAY);
        say(s, "/db health - how your health went up and down before you died (add a number for an older death)", net.minecraft.util.text.TextFormatting.GRAY);
        say(s, "/db effects - the potion effects you had when you died, and the ones that had just run out", net.minecraft.util.text.TextFormatting.GRAY);
        say(s, "/db now - while you're alive: what just hit you, what your gear stopped and how long you'd last", net.minecraft.util.text.TextFormatting.GRAY);
        say(s, "/db close - your last close call again", net.minecraft.util.text.TextFormatting.GRAY);
        say(s, "/db stats - how often you died, what killed you the most, your records and your close calls", net.minecraft.util.text.TextFormatting.GRAY);
        say(s, "/db stats killers - a chart of what killed you (also: kinds, and days for the last two weeks)", net.minecraft.util.text.TextFormatting.GRAY);
        say(s, "/db copy - your last recap as plain text", net.minecraft.util.text.TextFormatting.GRAY);
        if (DeathBreakdown112.config.shareDeaths) say(s, "/db share - show your last death to everyone (add a player's name, or a number for an older death)", net.minecraft.util.text.TextFormatting.GRAY);
        say(s, "/db shared - the deaths others shared, click one to open it (off and on: hide them or not)", net.minecraft.util.text.TextFormatting.GRAY);
        if (op) {
            say(s, "/db player <name> - another player's last recap", net.minecraft.util.text.TextFormatting.GRAY);
            say(s, "/db reload - reload config/deathbreakdown.properties", net.minecraft.util.text.TextFormatting.GRAY);
        }
    }

    /** Checks the 1.12.2-specific parts against real Minecraft objects (same checks as every other version). */
    private static void selfTest(MinecraftServer server, ICommandSender out) {
        StringBuilder report = new StringBuilder();
        try {
            World world = server.getWorld(0);
            EntityZombie zombie = new EntityZombie(world);
            zombie.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            DamageSource fall = DamageSource.FALL, lava = DamageSource.LAVA, hit = DamageSource.causeMobDamage(zombie);

            check("Fall".equals(DamageLabels.label(ServerEvents112.typeId(fall))), "fall id = " + ServerEvents112.typeId(fall));
            check("Fall".equals(ServerEvents112.sourceName(fall)), "fall name = " + ServerEvents112.sourceName(fall));
            check(ServerEvents112.kind(fall) == Hit.Kind.ENVIRONMENT, "fall kind");
            check("Lava".equals(ServerEvents112.sourceName(lava)), "lava name = " + ServerEvents112.sourceName(lava));
            report.append("environment ok (").append(ServerEvents112.typeId(fall)).append("); ");

            check("Zombie".equals(ServerEvents112.sourceName(hit)), "mob name = " + ServerEvents112.sourceName(hit));
            check("Iron Sword".equals(ServerEvents112.weapon(hit)), "weapon = " + ServerEvents112.weapon(hit));
            check(ServerEvents112.kind(hit) == Hit.Kind.MOB, "mob kind = " + ServerEvents112.kind(hit));
            check("Melee".equals(DamageLabels.label(ServerEvents112.typeId(hit))), "mob id = " + ServerEvents112.typeId(hit));
            report.append("mob + weapon ok; ");

            ItemStack helmet = new ItemStack(Items.IRON_HELMET);
            helmet.setItemDamage(65);
            helmet.addEnchantment(net.minecraft.init.Enchantments.PROTECTION, 4);
            zombie.setItemStackToSlot(EntityEquipmentSlot.HEAD, helmet);
            List<com.cosmiclogic.deathbreakdown.core.Gear> gear = ServerEvents112.gear(zombie);
            check(gear.size() == 2 && "Iron Helmet (Protection IV)".equals(gear.get(0).text()) && gear.get(0).damage == 65
                    && "minecraft:iron_sword".equals(gear.get(1).id), "gear = " + (gear.isEmpty() ? "none" : gear.get(0).text()));
            check(!ServerEvents112.icon(gear.get(0)).isEmpty(), "gear icon");
            report.append("gear ok; ");

            // 1.7.0: what someone drops, with the inside of a shulker box
            ItemStack shulker = new ItemStack(net.minecraft.init.Blocks.PURPLE_SHULKER_BOX);
            net.minecraft.util.NonNullList<ItemStack> in = net.minecraft.util.NonNullList.withSize(27, ItemStack.EMPTY);
            in.set(0, new ItemStack(net.minecraft.init.Blocks.TORCH, 5));
            net.minecraft.nbt.NBTTagCompound box = new net.minecraft.nbt.NBTTagCompound(), tag = new net.minecraft.nbt.NBTTagCompound();
            net.minecraft.inventory.ItemStackHelper.saveAllItems(box, in);
            tag.setTag("BlockEntityTag", box);
            shulker.setTagCompound(tag);
            com.cosmiclogic.deathbreakdown.core.Drop dropped = ServerEvents112.drop(shulker);
            check("5x Torch".equals(dropped.inside) && !dropped.gone, "shulker box: " + dropped.lines());
            report.append("drops ok; ");

            HitLog log = new HitLog(DeathBreakdown112.config.windowMs());
            UUID id = UUID.randomUUID();
            long now = System.currentTimeMillis();
            log.add(id, new Hit(now - 4000, "Lava", "", Hit.Kind.ENVIRONMENT, ServerEvents112.typeId(lava), 8, 0, 1.5F, 0, 0, 0, 6.5F, 13.5F, false));
            log.add(id, new Hit(now, ServerEvents112.sourceName(hit), ServerEvents112.weapon(hit), ServerEvents112.kind(hit),
                    ServerEvents112.typeId(hit), 20, 9, 2, 0, 0, 0, 9, 0, false));
            log.sample(id, now - 5000, 20, 0, 20);
            log.sample(id, now - 3000, 15.5F, 0, 20);
            log.effects(id, now, java.util.Collections.singletonList(new com.cosmiclogic.deathbreakdown.core.Effect("minecraft:strength", null, 2, 80000)));
            Recap r = log.onDeath(id, "Tester", "Tester was slain by Zombie", now, null, gear);
            check(r.hits.size() == 2 && r.finalBlow().finalBlow, "recap built");
            String chat = ServerEvents112.chatSummary(r, true).getUnformattedText();
            check(chat.startsWith("[" + DeathBreakdown112.NAME + "] Killed by Zombie (Iron Sword)"), "chat = " + chat);
            report.append("chat ok; ");
            check(ServerEvents112.hover(r, true).getUnformattedText().contains("You had Strength II (1:20)."), "effects in the hover");
            check(effectLine(r.effects.get(0)).getUnformattedText().contains("melee hits do more damage"), "effects in chat");
            Recap back = RecapCodec.decode(RecapCodec.encode(r));
            check(back != null && back.hits.size() == 2 && "Iron Sword".equals(back.hits.get(1).weapon), "packet round trip");
            check(RecapCodec.decode(RecapCodec.encodeDeath(r)).gear.size() == 2, "gear in the packet");
            // 1.8.0: the health graph: healing between the hits, in the hover, the packet and chat
            check(ServerEvents112.hover(r, true).getUnformattedText().contains("You got 1❤ back"), "healing in the hover");
            List<com.cosmiclogic.deathbreakdown.core.HealthLine.Row> rows = com.cosmiclogic.deathbreakdown.core.HealthLine.rows(
                    RecapCodec.decode(RecapCodec.encodeDeath(r)), true);
            check(!rows.isEmpty() && healthRow(rows.get(rows.size() - 1), true).getUnformattedText().contains("Zombie -4.5❤"), "health rows: " + rows.size());
            report.append("health ok; ");
            report.append("packet ok; config ok (window ").append(DeathBreakdown112.config.windowSeconds).append("s)");

            // 1.1.0: death/replay flag, history, saving in the world folder, capped hover, broken config, Nether
            check(Boolean.TRUE.equals(RecapCodec.isDeath(RecapCodec.encodeDeath(r))), "death flag");
            check(Boolean.FALSE.equals(RecapCodec.isDeath(RecapCodec.encodeReplay(r))), "replay flag");
            HitLog hist = new HitLog(10_000);
            hist.setHistorySize(3);
            for (int i = 0; i < 5; i++) {
                hist.add(id, new Hit(now + i, "Lava", "", Hit.Kind.ENVIRONMENT, "lava", 4, 0, 0, 0, 0, 0, 4, 0, false));
                hist.onDeath(id, "Tester", "death " + i, now + i, null);
            }
            List<Recap> h = hist.history(id);
            check(h.size() == 3 && "death 4".equals(h.get(2).deathMessage), "history keeps the newest 3");
            java.io.File dir = new java.io.File(server.getWorld(0).getSaveHandler().getWorldDirectory(), DeathBreakdown112.MOD_ID);
            UUID tmp = UUID.randomUUID();
            check(com.cosmiclogic.deathbreakdown.core.RecapStore.save(dir, tmp, h), "history saved in " + dir);
            check(com.cosmiclogic.deathbreakdown.core.RecapStore.load(dir, tmp).size() == 3, "history loaded back");
            check(com.cosmiclogic.deathbreakdown.core.RecapStore.fileFor(dir, tmp).delete(), "test file removed");
            com.cosmiclogic.deathbreakdown.core.DeathStats st = new com.cosmiclogic.deathbreakdown.core.DeathStats();
            st.join(tmp, dir, h);
            st.onDeath(tmp, r);
            check(com.cosmiclogic.deathbreakdown.core.DeathStats.save(dir, tmp, st.snapshot(tmp)), "stats saved");
            st.join(tmp, dir, null);
            check(st.of(tmp).total == 4 && st.of(tmp).session == 0 && st.of(tmp).by("Lava") == 3, "stats loaded back: " + st.of(tmp).lines());
            check(com.cosmiclogic.deathbreakdown.core.DeathStats.fileFor(dir, tmp).delete(), "stats file removed");
            check(ServerEvents112.hover(r, true).getUnformattedText().contains("Death number 4, 1 since you joined.") == DeathBreakdown112.config.showDeathCount, "death count in the hover");
            report.append("stats ok; ");
            // 1.12.0: a pinned death survives the ones after it, in the file too, and can be found by what was dropped
            HitLog pins = new HitLog(10_000);
            pins.setHistorySize(1);
            pins.onDeath(tmp, "Tester", "lost it all", now - 60_000, new Hit(now - 60_000, "Lava", "", Hit.Kind.ENVIRONMENT, "lava", 20, 0, 0, 0, 0, 0, 20, 0, true), null,
                    Collections.singletonList(ServerEvents112.drop(new ItemStack(Items.DIAMOND, 5))));
            DeathList.Result pinned = DeathList.pin(pins, tmp, "", true);
            check(pinned.text.startsWith("Pinned: Lava, 1 min ago"), "pin = " + pinned.text);
            for (int i = 0; i < 3; i++) pins.onDeath(tmp, "Tester", "x", now + i, new Hit(now, "Creeper", "", Hit.Kind.MOB, "mob", 20, 0, 0, 0, 0, 0, 20, 0, true));
            check(com.cosmiclogic.deathbreakdown.core.RecapStore.save(dir, tmp, pins.history(tmp)), "pins saved");
            List<Recap> kept = com.cosmiclogic.deathbreakdown.core.RecapStore.load(dir, tmp);
            check(kept.size() == 2 && kept.get(0).pinned && DeathList.rows(kept, "diamond", true, DeathList.Sort.NEWEST).size() == 1, "pinned death kept: " + kept.size());
            check(com.cosmiclogic.deathbreakdown.core.RecapStore.fileFor(dir, tmp).delete(), "pin file removed");
            check(RecapCodec.isList(RecapCodec.encodeList(kept.get(0))), "list packet");
            report.append("pins ok; ");
            // 1.13.0: kinds, days, time alive and records: counted, saved, and a chart in chat
            com.cosmiclogic.deathbreakdown.core.DeathStats ns = new com.cosmiclogic.deathbreakdown.core.DeathStats();
            ns.join(tmp, null, null);
            for (int t = 100; t <= 72_100; t += 2) ns.alive(tmp, t);
            ns.onDeath(tmp, r);
            check(com.cosmiclogic.deathbreakdown.core.DeathStats.save(dir, tmp, ns.snapshot(tmp)), "numbers saved");
            ns.join(tmp, dir, null);
            String numbers = ns.of(tmp).facts(true).toString();
            check(numbers.contains("Your longest life: 1 h.") && numbers.contains("Biggest hit: 10\u2764 by Zombie."), "numbers loaded back: " + numbers);
            String bar = chartLine(ns.of(tmp).chart(com.cosmiclogic.deathbreakdown.core.DeathNumbers.View.KINDS, now).get(0)).getUnformattedText();
            check(bar.equals("\u2588\u2588\u2588\u2588\u2588\u2588\u2588\u2588\u2588\u2588 Mobs: 1 (100%)"), "chart line: " + bar);
            check(com.cosmiclogic.deathbreakdown.core.DeathStats.fileFor(dir, tmp).delete(), "numbers file removed");
            report.append("numbers ok; ");
            // 1.10.0: the same for someone still alive, a close call in chat, and the count in the stats file
            HitLog alive = new HitLog(10_000);
            alive.sample(id, now - 5000, 20, 0, 20);
            alive.add(id, new Hit(now - 4000, "Zombie", "", Hit.Kind.MOB, "x", 9, 3, 0, 0, 0, 0, 6, 14, false));
            alive.add(id, new Hit(now - 1000, "Creeper", "", Hit.Kind.EXPLOSION, "x", 14, 3, 0, 0, 0, 0, 11, 3, false));
            StringBuilder live = new StringBuilder();
            for (com.cosmiclogic.deathbreakdown.core.Fight.Line l : alive.fight(id, now, 3, 0).lines(true, false)) live.append(ServerEvents112.fightLine(l).getUnformattedText()).append('|');
            check(live.toString().equals("In the last 10 seconds: 2 hits, 8.5\u2764 lost. You have 1.5\u2764 left.| Creeper: 1 hit, -5.5\u2764| Zombie: 1 hit, -3\u2764"
                    + "| Stopped: armor 3\u2764.| At this pace you have about 1 second left.|"), "fight now: " + live);
            com.cosmiclogic.deathbreakdown.core.Fight closeCall = alive.closeCall(id, now + 5000, 4);
            check(closeCall != null, "close call seen");
            String told = ServerEvents112.closeCall(closeCall, true).getUnformattedText();
            check(told.equals("[" + DeathBreakdown112.NAME + "] Close call! 1.5\u2764 left after Creeper. [What happened]"), "close call = " + told);
            com.cosmiclogic.deathbreakdown.core.DeathStats cs = new com.cosmiclogic.deathbreakdown.core.DeathStats();
            cs.join(tmp, null, null);
            cs.onCloseCall(tmp, closeCall);
            check(com.cosmiclogic.deathbreakdown.core.DeathStats.save(dir, tmp, cs.snapshot(tmp)), "close calls saved");
            cs.join(tmp, dir, null);
            check("Close calls: 1. The closest: 1.5\u2764 left after Creeper.".equals(cs.of(tmp).closeLine(true)), "close calls loaded back: " + cs.of(tmp).closeLine(true));
            check(com.cosmiclogic.deathbreakdown.core.DeathStats.fileFor(dir, tmp).delete(), "close call file removed");
            report.append("close call ok; ");
            // 1.11.0: showing a death to others: the line in chat, the copy without the items, "they" instead of "you"
            Shares.Result shown = new Shares().share(id, "Tester", Collections.singletonList(r), "", null, new com.cosmiclogic.deathbreakdown.core.RecapConfig(), now);
            check(shown.share != null, "shared: " + shown.problem);
            String shareLine = ServerEvents112.shared(shown.share, true).getUnformattedText();
            check(shareLine.startsWith("[" + DeathBreakdown112.NAME + "] Tester shared a death: Killed by Zombie (Iron Sword)") && shareLine.endsWith(" [Open]"), "share line = " + shareLine);
            Recap theirs = RecapCodec.decode(RecapCodec.encodeReplay(shown.share.recap));
            check(theirs.foreign && theirs.drops.isEmpty() && ServerEvents112.hover(theirs, true).getUnformattedText().contains("They got 1\u2764 back"), "someone else's recap");
            check(ServerEvents112.chatSummary(theirs, true).getUnformattedText().contains("Tester's death: Killed by"), "whose death it was");
            report.append("share ok; ");
            report.append("history + world save ok; ");
            check(DeathFilter.newestFirst(h, "lava").size() == 3 && DeathFilter.newestFirst(h, "creepers").isEmpty()
                    && DeathFilter.matches(r, r.finalBlow().source), "death filter");
            check("iron sword".equals(join(new String[]{"history", "iron", "sword"}, 3)), "filter words");
            report.append("filter ok; ");

            List<Hit> many = new java.util.ArrayList<Hit>();
            for (int i = 0; i < 30; i++) many.add(new Hit(now - 3000 + i * 100, "Bee", "", Hit.Kind.MOB, "sting", 1, 0, 0, 0, 0, 0, 1, 20 - i * 0.5F, i == 29));
            Recap swarm = new Recap("Tester", "Tester was stung to death", now, 10_000, many);
            int lines = ServerEvents112.hover(swarm, true).getUnformattedText().split("\n").length;
            check(lines < 60, "hover fits on screen (" + lines + " lines)");
            report.append("hover capped (").append(lines).append(" lines); ");

            java.io.File bad = new java.io.File(dir, "selftest-broken.properties");
            check(bad.getParentFile().isDirectory() || bad.getParentFile().mkdirs(), "test dir");
            java.nio.file.Files.write(bad.toPath(), "windowSeconds=banana\nhearts=maybe\nhistorySize=999\n".getBytes("UTF-8"));
            com.cosmiclogic.deathbreakdown.core.RecapConfig bc = com.cosmiclogic.deathbreakdown.core.RecapConfig.load(bad);
            check(bc.windowSeconds == 10 && bc.hearts && bc.historySize == 50 && bc.problems.size() >= 3, "broken config falls back: " + bc.problems);
            check(bad.delete(), "test config removed");
            report.append("broken config ok; ");
            java.util.List<String> settingsFail = com.cosmiclogic.deathbreakdown.core.SettingsCheck.run(DeathBreakdown112.configDir());
            check(settingsFail.isEmpty(), "settings: " + settingsFail);
            report.append(com.cosmiclogic.deathbreakdown.core.Option.ALL.size()).append(" settings ok; ");

            check(server.getWorld(-1) != null, "nether loaded");
            EntityZombie netherZombie = new EntityZombie(server.getWorld(-1));
            check("Zombie".equals(ServerEvents112.sourceName(DamageSource.causeMobDamage(netherZombie))), "nether mob name");
            report.append("nether ok; ");

            DeathBreakdown112.LOG.info("Death Breakdown selftest PASS: {}", report);
            out.sendMessage(new TextComponentString("Death Breakdown selftest PASS"));
        } catch (Throwable t) {
            DeathBreakdown112.LOG.error("Death Breakdown selftest FAIL: " + t, t);
            out.sendMessage(new TextComponentString("Death Breakdown selftest FAIL: " + t));
        }
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new IllegalStateException("check failed: " + what);
    }
}
