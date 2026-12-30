package com.cosmiclogic.deathbreakdown;

import com.cosmiclogic.deathbreakdown.core.DeathFilter;
import com.cosmiclogic.deathbreakdown.core.DeathList;
import com.cosmiclogic.deathbreakdown.core.DeathNumbers;
import com.cosmiclogic.deathbreakdown.core.HealthLine;
import com.cosmiclogic.deathbreakdown.core.Recap;
import com.cosmiclogic.deathbreakdown.core.RecapText;
import com.cosmiclogic.deathbreakdown.core.Shares;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
//#if MC >= 26.4
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
//#else
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
//#endif

import java.util.List;
import java.util.function.Predicate;

/**
 * /deathbreakdown (alias /db), for everyone:
 *   (nothing)       your last recap again        history          your last few deaths, click one to open it
 *   history <cause> only the deaths by that cause, like creeper
 *   find <words>    deaths by killer, weapon or something you dropped, like /db find diamond
 *   pin [n]         keep a death when newer ones push the others out; unpin [n], pins = the list
 *   list            everything for the "All your deaths" screen (the mod asks for it)
 *   show <n>        open one from the history    copy             copy your last recap as text
 *   items [n]       everything you dropped when you died
 *   health [n]      how your health went up and down before you died
 *   effects [n]     the potion effects you had, and the ones that had just run out
 *   now             the last seconds while you're still alive: what hit you and how long you'd last
 *   close           your last close call again
 *   stats           how often you died, the top killers, your records and your close calls
 *   stats killers   a chart in chat; also kinds and days
 *   charts          the numbers for the statistics screen (the mod asks for it)
 *   share [who] [n] show a death to everyone, or to one player
 *   shared [n]      open a death someone shared; off and on: hide them or not
 *   help            what all this does
 * For ops: player <name> (someone else's last recap, level 2), reload (level 2), selftest (CI, level 4).
 */
public final class RecapCommand {
    private RecapCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(build("deathbreakdown"));
        d.register(build("db")); // a full copy: brigadier redirects don't keep the bare "/db" working
    }

    private static LiteralArgumentBuilder<CommandSourceStack> build(String name) {
        return Commands.literal(name)
                .executes(c -> show(c.getSource(), 1))
                .then(Commands.literal("help").executes(c -> help(c.getSource())))
                //#if MC >= 26.4
                .then(Commands.literal("history").executes(c -> history(c.getSource(), ""))
                        .then(Commands.argument("cause", StringArgument.greedyString())
                                .suggests(net.minecraft.commands.suggestions.SuggestionProviders.serverOnly((server, c, b) ->
                                        net.minecraft.commands.suggestions.SuggestionContext.suggest(causes(c.getSource().entity()), b)))
                                .executes(c -> history(c.getSource(), StringArgument.getString(c, "cause")))))
                .then(Commands.literal("show").then(Commands.argument("number", IntegerArgument.integer(1, DeathList.MAX_ALL))
                        .executes(c -> show(c.getSource(), IntegerArgument.getInteger(c, "number")))))
                .then(Commands.literal("items").executes(c -> items(c.getSource(), 1))
                        .then(Commands.argument("number", IntegerArgument.integer(1, DeathList.MAX_ALL))
                                .executes(c -> items(c.getSource(), IntegerArgument.getInteger(c, "number")))))
                .then(Commands.literal("health").executes(c -> health(c.getSource(), 1))
                        .then(Commands.argument("number", IntegerArgument.integer(1, DeathList.MAX_ALL))
                                .executes(c -> health(c.getSource(), IntegerArgument.getInteger(c, "number")))))
                .then(Commands.literal("effects").executes(c -> effects(c.getSource(), 1))
                        .then(Commands.argument("number", IntegerArgument.integer(1, DeathList.MAX_ALL))
                                .executes(c -> effects(c.getSource(), IntegerArgument.getInteger(c, "number")))))
                .then(Commands.literal("share").executes(c -> share(c.getSource(), ""))
                        .then(Commands.argument("who", StringArgument.greedyString())
                                .suggests(net.minecraft.commands.suggestions.SuggestionProviders.serverOnly((server, c, b) ->
                                        net.minecraft.commands.suggestions.SuggestionContext.suggest(others(c.getSource().entity()), b)))
                                .executes(c -> share(c.getSource(), StringArgument.getString(c, "who")))))
                .then(Commands.literal("find").then(Commands.argument("words", StringArgument.greedyString())
                        .executes(c -> find(c.getSource(), StringArgument.getString(c, "words")))))
                .then(Commands.literal("pin").executes(c -> pin(c.getSource(), "", true))
                        .then(Commands.argument("which", StringArgument.greedyString())
                                .executes(c -> pin(c.getSource(), StringArgument.getString(c, "which"), true))))
                .then(Commands.literal("unpin").executes(c -> pin(c.getSource(), "", false))
                        .then(Commands.argument("which", StringArgument.greedyString())
                                .executes(c -> pin(c.getSource(), StringArgument.getString(c, "which"), false))))
                .then(Commands.literal("shared").executes(c -> shared(c.getSource(), ""))
                        .then(Commands.argument("which", StringArgument.word())
                                .executes(c -> shared(c.getSource(), StringArgument.getString(c, "which")))))
                //#else
                .then(Commands.literal("history").executes(c -> history(c.getSource(), ""))
                        .then(Commands.argument("cause", StringArgumentType.greedyString())
                                .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(causes(c.getSource().getEntity()), b))
                                .executes(c -> history(c.getSource(), StringArgumentType.getString(c, "cause")))))
                .then(Commands.literal("show").then(Commands.argument("number", IntegerArgumentType.integer(1, DeathList.MAX_ALL))
                        .executes(c -> show(c.getSource(), IntegerArgumentType.getInteger(c, "number")))))
                .then(Commands.literal("items").executes(c -> items(c.getSource(), 1))
                        .then(Commands.argument("number", IntegerArgumentType.integer(1, DeathList.MAX_ALL))
                                .executes(c -> items(c.getSource(), IntegerArgumentType.getInteger(c, "number")))))
                .then(Commands.literal("health").executes(c -> health(c.getSource(), 1))
                        .then(Commands.argument("number", IntegerArgumentType.integer(1, DeathList.MAX_ALL))
                                .executes(c -> health(c.getSource(), IntegerArgumentType.getInteger(c, "number")))))
                .then(Commands.literal("effects").executes(c -> effects(c.getSource(), 1))
                        .then(Commands.argument("number", IntegerArgumentType.integer(1, DeathList.MAX_ALL))
                                .executes(c -> effects(c.getSource(), IntegerArgumentType.getInteger(c, "number")))))
                .then(Commands.literal("share").executes(c -> share(c.getSource(), ""))
                        .then(Commands.argument("who", StringArgumentType.greedyString())
                                .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(others(c.getSource()), b))
                                .executes(c -> share(c.getSource(), StringArgumentType.getString(c, "who")))))
                .then(Commands.literal("find").then(Commands.argument("words", StringArgumentType.greedyString())
                        .executes(c -> find(c.getSource(), StringArgumentType.getString(c, "words")))))
                .then(Commands.literal("pin").executes(c -> pin(c.getSource(), "", true))
                        .then(Commands.argument("which", StringArgumentType.greedyString())
                                .executes(c -> pin(c.getSource(), StringArgumentType.getString(c, "which"), true))))
                .then(Commands.literal("unpin").executes(c -> pin(c.getSource(), "", false))
                        .then(Commands.argument("which", StringArgumentType.greedyString())
                                .executes(c -> pin(c.getSource(), StringArgumentType.getString(c, "which"), false))))
                .then(Commands.literal("shared").executes(c -> shared(c.getSource(), ""))
                        .then(Commands.argument("which", StringArgumentType.word())
                                .executes(c -> shared(c.getSource(), StringArgumentType.getString(c, "which")))))
                //#endif
                .then(Commands.literal("pins").executes(c -> list(c.getSource(), "", true)))
                .then(Commands.literal("list").executes(c -> sendAll(c.getSource())))
                .then(Commands.literal("now").executes(c -> now(c.getSource())))
                .then(Commands.literal("close").executes(c -> close(c.getSource())))
                .then(Commands.literal("stats").executes(c -> stats(c.getSource()))
                        .then(Commands.literal("killers").executes(c -> chart(c.getSource(), DeathNumbers.View.KILLERS)))
                        .then(Commands.literal("kinds").executes(c -> chart(c.getSource(), DeathNumbers.View.KINDS)))
                        .then(Commands.literal("days").executes(c -> chart(c.getSource(), DeathNumbers.View.DAYS))))
                .then(Commands.literal("charts").executes(c -> charts(c.getSource())))
                .then(Commands.literal("copy").executes(c -> copy(c.getSource())))
                .then(Commands.literal("player").requires(needs(2)).then(Commands.argument("target", EntityArgument.player())
                        .executes(c -> other(c.getSource(), EntityArgument.getPlayer(c, "target")))))
                .then(Commands.literal("reload").requires(needs(2)).executes(c -> reload(c.getSource())))
                .then(Commands.literal("selftest").requires(needs(4)).executes(c -> SelfTest.run(c.getSource())));
    }

    /** Who may use a command. 26.4 saves the command tree as data, so it only takes Minecraft's own permission checks. */
    private static Predicate<CommandSourceStack> needs(int level) {
        //#if MC >= 26.4
        return Commands.hasPermission(new net.minecraft.server.permissions.PermissionCheck.Require(
                new net.minecraft.server.permissions.Permission.HasCommandLevel(net.minecraft.server.permissions.PermissionLevel.byId(level))));
        //#else
        return s -> op(s, level);
        //#endif
    }

    static boolean op(CommandSourceStack s, int level) {
        //#if MC >= 1.21.11
        return s.permissions().hasPermission(new net.minecraft.server.permissions.Permission.HasCommandLevel(
                net.minecraft.server.permissions.PermissionLevel.byId(level)));
        //#else
        return s.hasPermission(level);
        //#endif
    }

    static void ok(CommandSourceStack s, String text) {
        send(s, Txt.lit(text));
    }

    /** Replies sent straight to a player (counted for the client selftest). */
    public static volatile int directReplies;

    /**
     * Players get the reply as a system message, so servers with the sendCommandFeedback game rule off still show
     * /deathbreakdown help, history and the rest (sendSuccess is hidden by that rule). Others (console) as usual.
     */
    static void send(CommandSourceStack s, Component c) {
        Entity e = s.getEntity();
        if (e instanceof ServerPlayer) {
            Txt.send((ServerPlayer) e, c);
            directReplies++;
            return;
        }
        //#if MC >= 1.20
        s.sendSuccess(() -> c, false);
        //#else
        s.sendSuccess(c, false);
        //#endif
    }

    private static ServerPlayer player(CommandSourceStack s) {
        Entity e = s.getEntity();
        if (e instanceof ServerPlayer) return (ServerPlayer) e;
        s.sendFailure(Txt.lit("Only players have a death recap. Try /deathbreakdown player <name>."));
        return null;
    }

    /** n = 1 is the newest. */
    private static int show(CommandSourceStack s, int n) {
        ServerPlayer p = player(s);
        Recap r = p == null ? null : saved(s, p, n);
        if (r == null) return 0;
        ServerTracker.send(p, r, false);
        return 1;
    }

    /** 1.7.0: everything the player dropped, in chat. */
    private static int items(CommandSourceStack s, int n) {
        ServerPlayer p = player(s);
        Recap r = p == null ? null : saved(s, p, n);
        if (r == null) return 0;
        if (r.drops.isEmpty() && r.level == 0) {
            send(s, Txt.lit("You didn't drop anything that time.").withStyle(ChatFormatting.GRAY));
            return 0;
        }
        send(s, Txt.lit(RecapText.dropsLine(r, Integer.MAX_VALUE)));
        return Math.max(1, r.drops.size());
    }

    /** 1.10.0: what happened in the last seconds, for someone still alive. */
    private static int now(CommandSourceStack s) {
        ServerPlayer p = player(s);
        if (p == null) return 0;
        if (!p.isAlive()) return show(s, 1);
        long now = System.currentTimeMillis();
        ServerTracker.sample(p, now);
        com.cosmiclogic.deathbreakdown.core.Fight f = DeathBreakdown.HITS.fight(p.getUUID(), now, p.getHealth(), p.getAbsorptionAmount());
        for (com.cosmiclogic.deathbreakdown.core.Fight.Line l : f.lines(DeathBreakdown.config.hearts, DeathBreakdown.config.showTip)) send(s, ServerTracker.fightLine(l));
        return 1;
    }

    /** 1.11.0: shows a death to everyone, or to one player. */
    private static int share(CommandSourceStack s, String typed) {
        ServerPlayer p = player(s);
        if (p == null) return 0;
        List<ServerPlayer> online = s.getServer().getPlayerList().getPlayers();
        Shares shares = DeathBreakdown.SHARES.on(s.getServer());
        Shares.Result r = shares.share(p.getUUID(), p.getName().getString(), DeathBreakdown.HITS.history(p.getUUID()), typed, new Shares.Players() {
            @Override
            public java.util.UUID id(String name) {
                for (ServerPlayer o : online) if (o.getName().getString().equalsIgnoreCase(name)) return o.getUUID();
                return null;
            }

            @Override
            public String name(java.util.UUID id) {
                for (ServerPlayer o : online) if (o.getUUID().equals(id)) return o.getName().getString();
                return "?";
            }
        }, DeathBreakdown.config, System.currentTimeMillis());
        if (r.share == null) {
            send(s, Txt.lit(r.problem).withStyle(ChatFormatting.GRAY));
            return 0;
        }
        for (ServerPlayer o : online) if (!o.getUUID().equals(p.getUUID()) && shares.tells(r.share, o.getUUID())) Txt.send(o, ServerTracker.shared(r.share, DeathBreakdown.config.hearts));
        send(s, r.share.to == null ? ServerTracker.shared(r.share, DeathBreakdown.config.hearts) : Txt.lit("You showed that death to " + r.share.toName + ".").withStyle(ChatFormatting.GRAY));
        return 1;
    }

    /** 1.11.0: "" = the list, a number = open that one, off and on. */
    private static int shared(CommandSourceStack s, String which) {
        ServerPlayer p = player(s);
        if (p == null) return 0;
        Shares shares = DeathBreakdown.SHARES.on(s.getServer());
        if (which.equalsIgnoreCase("off") || which.equalsIgnoreCase("on")) {
            boolean off = which.equalsIgnoreCase("off");
            shares.hide(p.getUUID(), off);
            send(s, Txt.lit(off ? Shares.HIDDEN : Shares.SHOWN).withStyle(ChatFormatting.GRAY));
            return 1;
        }
        if (!which.isEmpty()) {
            Shares.Share one = which.matches("[0-9]{1,9}") ? shares.get(Integer.parseInt(which), p.getUUID()) : null;
            if (one == null) {
                send(s, Txt.lit(Shares.GONE).withStyle(ChatFormatting.GRAY));
                return 0;
            }
            ServerTracker.send(p, one.recap, false);
            return 1;
        }
        List<Shares.Share> all = shares.visible(p.getUUID());
        if (all.isEmpty()) {
            send(s, Txt.lit(Shares.NONE).withStyle(ChatFormatting.GRAY));
            return 0;
        }
        long now = System.currentTimeMillis();
        send(s, Txt.lit("Shared deaths (click to open):").withStyle(ChatFormatting.GOLD));
        for (Shares.Share one : all) send(s, Txt.hoverClick(one.id + ". " + one.listLine(now, DeathBreakdown.config.hearts), RecapText.WHITE, Txt.lit("Open this recap"), one.command()));
        return all.size();
    }

    /** The other players' names, for tab complete. */
    //#if MC >= 26.4
    private static List<String> others(Entity self) {
        List<String> out = new java.util.ArrayList<>();
        net.minecraft.server.MinecraftServer server = self == null ? null : self.level().getServer();
        if (server == null) return out;
        for (ServerPlayer o : server.getPlayerList().getPlayers()) if (o != self) out.add(o.getName().getString());
        return out;
    }
    //#else
    private static List<String> others(CommandSourceStack s) {
        List<String> out = new java.util.ArrayList<>();
        for (ServerPlayer o : s.getServer().getPlayerList().getPlayers()) if (o != s.getEntity()) out.add(o.getName().getString());
        return out;
    }
    //#endif

    /** 1.10.0: the last close call again, with everything that led to it. */
    private static int close(CommandSourceStack s) {
        ServerPlayer p = player(s);
        if (p == null) return 0;
        boolean hearts = DeathBreakdown.config.hearts;
        com.cosmiclogic.deathbreakdown.core.Fight f = DeathBreakdown.HITS.lastCloseCall(p.getUUID());
        if (f == null) {
            String all = DeathBreakdown.STATS.of(p.getUUID()).closeLine(hearts);
            send(s, Txt.lit("No close call since you joined." + (all.isEmpty() ? "" : " " + all)).withStyle(ChatFormatting.GRAY));
            return 0;
        }
        send(s, Txt.lit(f.closeCallAgo(System.currentTimeMillis(), hearts)).withStyle(ChatFormatting.GOLD));
        for (com.cosmiclogic.deathbreakdown.core.Fight.Line l : f.closeLines(hearts, DeathBreakdown.config.showTip)) send(s, ServerTracker.fightLine(l));
        return 1;
    }

    /** 1.9.0: the potion effects, one line each. */
    private static int effects(CommandSourceStack s, int n) {
        ServerPlayer p = player(s);
        Recap r = p == null ? null : saved(s, p, n);
        if (r == null) return 0;
        if (r.effects.isEmpty()) {
            send(s, Txt.lit("You had no potion effects that time.").withStyle(ChatFormatting.GRAY));
            return 0;
        }
        send(s, Txt.lit("Your potion effects when you died").withStyle(ChatFormatting.GOLD));
        for (com.cosmiclogic.deathbreakdown.core.Effect e : r.effects) send(s, effectLine(e));
        return r.effects.size();
    }

    static MutableComponent effectLine(com.cosmiclogic.deathbreakdown.core.Effect e) {
        MutableComponent out = Txt.lit(" " + e.text()).withStyle(e.endedMs > 0 ? ChatFormatting.DARK_GRAY : e.kind() > 0 ? ChatFormatting.GREEN
                : e.kind() < 0 ? ChatFormatting.RED : ChatFormatting.WHITE);
        if (!e.help().isEmpty()) out.append(Txt.lit("  " + e.help()).withStyle(ChatFormatting.GRAY));
        return out;
    }

    /** 1.8.0: the health graph in chat, one row a second. */
    private static int health(CommandSourceStack s, int n) {
        ServerPlayer p = player(s);
        Recap r = p == null ? null : saved(s, p, n);
        if (r == null) return 0;
        boolean hearts = DeathBreakdown.config.hearts;
        List<HealthLine.Row> rows = HealthLine.rows(r, hearts);
        if (rows.isEmpty()) {
            send(s, Txt.lit("That death is from before Death Breakdown 1.8.0, so its health wasn't saved.").withStyle(ChatFormatting.GRAY));
            return 0;
        }
        send(s, Txt.lit("Your health before you died").withStyle(ChatFormatting.GOLD));
        for (HealthLine.Row row : rows) send(s, healthRow(row, hearts));
        send(s, Txt.lit(HealthLine.sentence(r, hearts)).withStyle(ChatFormatting.GRAY));
        return rows.size();
    }

    static MutableComponent healthRow(HealthLine.Row row, boolean hearts) {
        return Txt.lit(row.bar()).withStyle(ChatFormatting.RED)
                .append(Txt.lit(row.empty()).withStyle(ChatFormatting.DARK_GRAY))
                .append(Txt.lit(" " + row.time).withStyle(ChatFormatting.GRAY))
                .append(Txt.lit("  " + row.amount(hearts)).withStyle(ChatFormatting.WHITE))
                .append(Txt.lit(row.events.isEmpty() ? "" : "  " + row.events).withStyle(ChatFormatting.YELLOW));
    }

    /** The {@code n}th newest saved death, or null after saying why there isn't one. */
    private static Recap saved(CommandSourceStack s, ServerPlayer p, int n) {
        List<Recap> h = DeathBreakdown.HITS.history(p.getUUID());
        if (h.isEmpty()) {
            s.sendFailure(Txt.lit("No death recap yet. It appears here after you die (see /deathbreakdown help)."));
            return null;
        }
        if (n > h.size()) {
            s.sendFailure(Txt.lit("You only have " + h.size() + (h.size() == 1 ? " death" : " deaths") + " saved. See /deathbreakdown history."));
            return null;
        }
        return h.get(h.size() - n);
    }

    /** What killed this player in the saved history, for tab complete. */
    private static List<String> causes(Entity e) {
        return e == null ? new java.util.ArrayList<>() : DeathFilter.causes(DeathBreakdown.HITS.history(e.getUUID()));
    }

    /** {@code cause} "" = all of them. The numbers stay those of the whole history, so /db show opens the right one. */
    private static int history(CommandSourceStack s, String cause) {
        ServerPlayer p = player(s);
        if (p == null) return 0;
        List<Recap> h = DeathBreakdown.HITS.history(p.getUUID());
        if (h.isEmpty()) {
            s.sendFailure(Txt.lit("No deaths saved yet."));
            return 0;
        }
        List<Integer> shown = DeathFilter.newestFirst(h, cause);
        String title = DeathFilter.title(shown.size(), h.size(), cause);
        if (shown.isEmpty()) {
            send(s, Txt.lit(title + ".").withStyle(ChatFormatting.GRAY));
            return 0;
        }
        send(s, Txt.lit(title + " (click to open):").withStyle(ChatFormatting.GOLD));
        return lines(s, h, shown, "");
    }

    private static int lines(CommandSourceStack s, List<Recap> h, List<Integer> shown, String query) {
        long now = System.currentTimeMillis();
        for (int i : shown.subList(0, Math.min(DeathList.MAX_LINES, shown.size()))) {
            String line = DeathList.chatLine(h.get(h.size() - 1 - i), i + 1, query, now, DeathBreakdown.config.hearts);
            send(s, Txt.hoverClick(line, RecapText.WHITE, Txt.lit("Open this recap"), "/deathbreakdown show " + (i + 1)));
        }
        if (!DeathList.more(shown.size()).isEmpty()) send(s, Txt.lit(DeathList.more(shown.size())).withStyle(ChatFormatting.GRAY));
        return shown.size();
    }

    private static int find(CommandSourceStack s, String words) { return list(s, words, false); }

    /** 1.12.0: "/db find diamond" and "/db pins". */
    private static int list(CommandSourceStack s, String words, boolean pinned) {
        ServerPlayer p = player(s);
        if (p == null) return 0;
        List<Recap> h = DeathBreakdown.HITS.history(p.getUUID());
        List<Integer> shown = DeathList.rows(h, words, pinned, DeathList.Sort.NEWEST);
        if (shown.isEmpty()) {
            send(s, Txt.lit(h.isEmpty() ? "No deaths saved yet." : pinned ? DeathList.NO_PINS : DeathList.findTitle(0, h, words)).withStyle(ChatFormatting.GRAY));
            return 0;
        }
        send(s, Txt.lit(pinned ? "Your pinned deaths (click to open):" : DeathList.findTitle(shown.size(), h, words)).withStyle(ChatFormatting.GOLD));
        return lines(s, h, shown, words);
    }

    /** 1.12.0: keeps a death (or not any more) when newer ones push the others out. */
    private static int pin(CommandSourceStack s, String which, boolean on) {
        ServerPlayer p = player(s);
        if (p == null) return 0;
        DeathList.Result r = DeathList.pin(DeathBreakdown.HITS, p.getUUID(), which, on);
        send(s, Txt.lit(r.text).withStyle(r.changed == null ? ChatFormatting.GRAY : ChatFormatting.GREEN));
        if (r.changed == null) return 0;
        ServerTracker.saveHistory(p);
        ServerTracker.sendForList(p, r.changed);
        return 1;
    }

    /** 1.12.0: every saved death for the screen with all of them; players without the mod get the list in chat. */
    private static int sendAll(CommandSourceStack s) {
        ServerPlayer p = player(s);
        if (p == null) return 0;
        if (!DeathBreakdown.platform.canReceiveRecap(p)) return history(s, "");
        List<Recap> h = DeathBreakdown.HITS.history(p.getUUID());
        for (Recap r : h) ServerTracker.sendForList(p, r);
        return h.size();
    }

    private static int stats(CommandSourceStack s) {
        ServerPlayer p = player(s);
        if (p == null) return 0;
        com.cosmiclogic.deathbreakdown.core.DeathStats.Counts c = DeathBreakdown.STATS.of(p.getUUID());
        send(s, Txt.lit("Your deaths").withStyle(ChatFormatting.GOLD));
        for (String l : c.lines(DeathBreakdown.config.hearts)) send(s, Txt.lit(l).withStyle(ChatFormatting.GRAY));
        return 1;
    }

    /** 1.13.0: "/db stats kinds": one bar a line. */
    private static int chart(CommandSourceStack s, DeathNumbers.View v) {
        ServerPlayer p = player(s);
        if (p == null) return 0;
        List<DeathNumbers.Bar> bars = DeathBreakdown.STATS.of(p.getUUID()).chart(v, System.currentTimeMillis());
        send(s, Txt.lit(v.title + (bars.isEmpty() ? ": nothing yet." : "")).withStyle(bars.isEmpty() ? ChatFormatting.GRAY : ChatFormatting.GOLD));
        for (DeathNumbers.Bar b : bars) send(s, chartLine(b));
        return bars.size();
    }

    static MutableComponent chartLine(DeathNumbers.Bar b) {
        return Txt.lit(b.blocks()).withStyle(ChatFormatting.RED).append(Txt.lit(b.text()).withStyle(b.count == 0 ? ChatFormatting.DARK_GRAY : ChatFormatting.WHITE));
    }

    /** 1.13.0: the numbers for the statistics screen; players without the mod get them in chat. */
    private static int charts(CommandSourceStack s) {
        ServerPlayer p = player(s);
        if (p == null) return 0;
        if (!DeathBreakdown.platform.canReceiveRecap(p)) return stats(s);
        DeathBreakdown.platform.sendRecap(p, DeathBreakdown.STATS.of(p.getUUID()).encodePacket());
        return 1;
    }

    private static int copy(CommandSourceStack s) {
        ServerPlayer p = player(s);
        if (p == null) return 0;
        Recap r = DeathBreakdown.HITS.last(p.getUUID());
        if (r == null) {
            s.sendFailure(Txt.lit("No death recap yet."));
            return 0;
        }
        send(s, Txt.copyClick("[Click here to copy your last recap]", RecapText.BLUE,
                Txt.lit("Copies it as text, ready to paste into Discord or a bug report"), RecapText.plainText(r, DeathBreakdown.config.hearts)));
        return 1;
    }

    private static int other(CommandSourceStack s, ServerPlayer target) {
        Recap r = DeathBreakdown.HITS.last(target.getUUID());
        if (r == null) {
            s.sendFailure(Txt.lit(target.getName().getString() + " has no death recap yet."));
            return 0;
        }
        Entity e = s.getEntity();
        if (e instanceof ServerPlayer) {
            ServerTracker.send((ServerPlayer) e, Shares.forOthers(r, true), false);
        } else {
            ok(s, target.getName().getString() + ": " + RecapText.summary(r, DeathBreakdown.config.hearts));
            for (String line : RecapText.plainText(r, DeathBreakdown.config.hearts).split("\n")) ok(s, line);
        }
        return 1;
    }

    private static int reload(CommandSourceStack s) {
        DeathBreakdown.reloadConfig();
        if (DeathBreakdown.config.problems.isEmpty()) {
            ok(s, "Death Breakdown config reloaded.");
        } else {
            ok(s, "Death Breakdown config reloaded with " + DeathBreakdown.config.problems.size() + " fix(es):");
            for (String p : DeathBreakdown.config.problems) send(s, Txt.lit(" - " + p).withStyle(ChatFormatting.YELLOW));
        }
        return 1;
    }

    private static int help(CommandSourceStack s) {
        boolean op = op(s, 2);
        send(s, Txt.lit(DeathBreakdown.NAME + ": see exactly what killed you.").withStyle(ChatFormatting.GOLD));
        line(s, "/deathbreakdown", "or /db: your last death recap again (with the mod: press K)");
        line(s, "/db history", "your last " + DeathBreakdown.config.historySize + " deaths, click one to open it");
        line(s, "/db history <cause>", "only those deaths, like /db history creeper");
        line(s, "/db find <words>", "deaths by killer, weapon or something you dropped, like /db find diamond");
        line(s, "/db pin", "keep your last death when newer ones push the others out (add a number for an older one; /db unpin, /db pins)");
        line(s, "/db show <number>", "open one from the history (1 = newest)");
        line(s, "/db items", "everything you dropped when you died (add a number for an older death)");
        line(s, "/db health", "how your health went up and down before you died (add a number for an older death)");
        line(s, "/db effects", "the potion effects you had when you died, and the ones that had just run out");
        line(s, "/db now", "while you're alive: what just hit you, what your gear stopped and how long you'd last");
        line(s, "/db close", "your last close call again");
        line(s, "/db stats", "how often you died, what killed you the most, your records and your close calls");
        line(s, "/db stats killers", "a chart of what killed you (also: kinds, and days for the last two weeks)");
        line(s, "/db copy", "copy your last recap as text");
        if (DeathBreakdown.config.shareDeaths) line(s, "/db share", "show your last death to everyone (add a player's name, or a number for an older death)");
        line(s, "/db shared", "the deaths others shared, click one to open it (off and on: hide them or not)");
        if (op) {
            line(s, "/db player <name>", "see another player's last recap");
            line(s, "/db reload", "reload config/deathbreakdown.properties");
        }
        return 1;
    }

    private static void line(CommandSourceStack s, String cmd, String what) {
        MutableComponent c = Txt.lit(cmd).withStyle(ChatFormatting.AQUA).append(Txt.lit(" - " + what).withStyle(ChatFormatting.GRAY));
        send(s, c);
    }
}
