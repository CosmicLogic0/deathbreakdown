package com.cosmiclogic.deathbreakdown.client;

import com.cosmiclogic.deathbreakdown.DeathBreakdown;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.GameType;

import java.io.File;

/**
 * End-to-end test of a real death on the real client, run by CI in every Forge/NeoForge client test.
 * Inert unless config/deathbreakdown-ci-selftest.txt exists (only the CI writes it).
 * In the single-player world it hurts the player with real game damage until they die, then checks what a player
 * would see: the death packet (flagged as a death), the chat summary, the button on the death screen, the recap
 * opening by itself, and opening it again (the K key's path). Logs "Death Breakdown client selftest PASS/FAIL".
 */
public final class ClientSelfTest {
    private ClientSelfTest() {}

    /**
     * An extra check from the loader (Fabric: Mod Menu's "Config" button opens the settings screen). null = nothing
     * to check here; a text starting with "ok" = passed (added to the PASS line); anything else = what failed.
     */
    public static java.util.function.Supplier<String> loaderCheck = () -> null;

    /** The test counts as company, so the Share button is there in a world with one player. */
    static boolean running() { return enabled && !done; }

    static volatile boolean sawShared;
    private static boolean sharePressed, sharedAsked;
    private static long shareAt;
    static volatile boolean sawDeathPacket, sawSummary, sawDeathButton, sawRecapScreen, sawReopen, sawConfigScreen;
    static volatile int soundsPlayed, gearDrawn, countDrawn, dropsDrawn, healthDrawn, effectsDrawn, listed, listDrawn, statsSeen, barsDrawn;
    private static int phase, pageAt, waitTicks, hudBefore, partBefore;
    private static ConfigScreen cs;
    private static final java.util.List<String> settingsFail = new java.util.ArrayList<>();
    private static String savedText;
    private static boolean started, enabled, done, reopened, hurt, finalHit, mended, holding, helpAsked;
    private static volatile boolean helpDone, helpOk;
    /** The first hit did nothing: the game protects players for their first seconds in a world. */
    private static volatile boolean refused;
    private static long startAt, hurtAt, finalAt, lastLog;
    private static int tries;

    /** Invisible, doesn't pause: keeps the client test from ending before this test is done. */
    private static final class Hold extends net.minecraft.client.gui.screens.Screen {
        Hold() { super(com.cosmiclogic.deathbreakdown.Txt.lit("")); }
        @Override public boolean isPauseScreen() { return false; }
    }

    static void maybeStart() {
        if (started) return;
        started = true;
        enabled = new File(DeathBreakdown.platform.configDir().toFile(), "deathbreakdown-ci-selftest.txt").isFile();
        if (!enabled) return;
        DeathBreakdown.LOG.info("Death Breakdown client selftest: waiting for the world");
        startAt = System.currentTimeMillis();
        loop();
    }

    /** A daemon thread queues one step on the client thread every 50 ms (no per-version tick event needed). */
    private static void loop() {
        Thread t = new Thread(() -> {
            while (!done) {
                try { Thread.sleep(50); } catch (InterruptedException e) { return; }
                Minecraft.getInstance().execute(() -> {
                    try {
                        if (!done) step();
                    } catch (Throwable e) {
                        finish("FAIL: " + e);
                    }
                });
            }
        }, "Death Breakdown client selftest");
        t.setDaemon(true);
        t.start();
    }

    private static void step() {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (now - startAt > 240_000L) { finish("FAIL: timed out"); return; }
        IntegratedServer server = mc.getSingleplayerServer();
        if (now - lastLog > 2000) {
            lastLog = now;
            DeathBreakdown.LOG.info("Death Breakdown client selftest state: player={} server={} screen={} holding={} hurt={} final={} packet={} summary={} button={} recap={}",
                    mc.player != null, server != null, ClientRecap.screen(mc) == null ? "none" : ClientRecap.screen(mc).getClass().getSimpleName(),
                    holding, hurt, finalHit, sawDeathPacket, sawSummary, sawDeathButton, sawRecapScreen);
        }
        if (mc.player == null || server == null) return;
        if (!holding) {
            if (ClientRecap.screen(mc) != null) return; // wait until the world is really shown (no loading screen)
            holding = true;
            ClientRecap.setScreen(mc, new Hold());
            hurtAt = now + 1500; // let the world settle
            return;
        }
        if (!hurt) {
            if (now < hurtAt) return;
            hurt = true;
            DeathBreakdown.LOG.info("Death Breakdown client selftest: hurting the player");
            server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayers().get(0);
                sp.setGameMode(GameType.SURVIVAL);
                sp.setHealth(20);
                sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
                sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH));
                com.cosmiclogic.deathbreakdown.GearReader.inventory(sp).setItem(9, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIRT, 64));
                com.cosmiclogic.deathbreakdown.GearReader.inventory(sp).setItem(10, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIRT, 20));
                // 1.9.0: one effect that is still there at the end, and one that runs out before the deadly fall
                sp.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.NIGHT_VISION, 2400, 1));
                sp.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WATER_BREATHING, 10));
                hit(sp, 0, 8); // lava
                refused = sp.getHealth() > 19;
            });
            finalAt = now + 1200; // after the hurt cooldown (10 ticks)
            return;
        }
        if (refused && !mended && ++tries <= 20) {
            refused = false;
            hurt = false;
            hurtAt = now + 500;
            return;
        }
        if (!mended && now >= finalAt - 600) {
            mended = true;
            server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayers().get(0);
                sp.heal(4); // the health graph has to show it, also when a slow test computer does the next hit in the same moment
                com.cosmiclogic.deathbreakdown.ServerTracker.sample(sp, System.currentTimeMillis());
                // 1.10.0: /db now, typed by a living player who was just hurt: the title and at least the lava
                nowOk |= typed(server, sp, "db now") >= 2;
            });
        }
        if (!finalHit) {
            // a slow test computer can be behind: the short effect has to be over before the last hit
            if (now < finalAt || now < finalAt + 6000 && server.getPlayerList().getPlayers().get(0).hasEffect(net.minecraft.world.effect.MobEffects.WATER_BREATHING)) return;
            finalHit = true;
            server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayers().get(0);
                hit(sp, 1, 40); // a deadly fall
                DeathBreakdown.LOG.info("Death Breakdown client selftest: health after the hits {}", sp.getHealth());
            });
            return;
        }
        // Fresh players can't be hurt for their first seconds (spawn protection): try again a few times.
        if (!sawDeathPacket && mc.player.getHealth() > 0 && now - finalAt > 3000 && ++tries <= 26) {
            hurt = false;
            finalHit = false;
            mended = false;
            hurtAt = now;
            return;
        }
        // The test tool clicks "Respawn" at once, sometimes before the recap could open by itself: die once more.
        if (sawDeathPacket && !sawRecapScreen && ClientRecap.screen(mc) == null && ++tries <= 26) {
            DeathBreakdown.LOG.info("Death Breakdown client selftest: respawned too soon, dying again");
            ClientRecap.setScreen(mc, new Hold());
            hurt = false;
            finalHit = false;
            mended = false;
            sawDeathPacket = false;
            hurtAt = now + 1500;
            return;
        }
        if (sawRecapScreen && !reopened) {
            reopened = true;
            ClientRecap.setScreen(mc, null);
            ClientRecap.open(null); // what the K key does
            sawReopen = ClientRecap.screen(mc) instanceof RecapScreen;
            return;
        }
        // The test tool's respawn can close any screen, and it quits the game when there is none for some seconds.
        if (reopened && phase != 6 && ClientRecap.screen(mc) == null) ClientRecap.setScreen(mc, new Hold());
        if (reopened && !sharePressed && !(ClientRecap.screen(mc) instanceof RecapScreen)) {
            if (ClientRecap.screen(mc) instanceof Hold) ClientRecap.open(new Hold());
            return; // or the respawn is still loading
        }
        if (reopened && !sharePressed) { // 1.11.0: the Share button (it asks first), then opening it like another player would
            sharePressed = true;
            shareAt = now;
            if (ClientRecap.screen(mc) instanceof RecapScreen) {
                ((RecapScreen) ClientRecap.screen(mc)).pressShare();
                ((RecapScreen) ClientRecap.screen(mc)).pressShare();
            }
            return;
        }
        if (reopened && !sharedAsked) {
            java.util.List<com.cosmiclogic.deathbreakdown.core.Shares.Share> all = DeathBreakdown.SHARES.visible(mc.player.getUUID());
            if (all.isEmpty() && now - shareAt < 10_000L) return;
            sharedAsked = true;
            shareAt = now;
            ClientRecap.setScreen(mc, new Hold());
            if (!all.isEmpty()) server.execute(() -> typed(server, server.getPlayerList().getPlayers().get(0), "db shared " + all.get(0).id));
            return;
        }
        if (reopened && !sawShared && now - shareAt < 10_000L) return;
        if (reopened && !helpAsked) {
            helpAsked = true;
            // /deathbreakdown help typed by the player reaches them even when sendCommandFeedback is off
            server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayers().get(0);
                helpOk = typed(server, sp, "deathbreakdown help") > 0;
                closeOk = com.cosmiclogic.deathbreakdown.ServerTracker.closeCallTest(sp) && typed(server, sp, "db close") >= 2;
                helpDone = true;
            });
            return;
        }
        if (reopened && helpDone && phase < 99) {
            settingsStep(mc);
            return;
        }
        if (reopened && helpDone) {
            String extra = loaderCheck.get();
            boolean extraOk = extra == null || extra.startsWith("ok");
            String missing = (extraOk ? "" : " loader-check(" + extra + ")") + (sawDeathPacket ? "" : " death-packet") + (sawSummary ? "" : " chat-summary")
                    + (sawDeathButton ? "" : " death-screen-button") + (sawRecapScreen ? "" : " auto-open")
                    + (gearOk() ? "" : " gear(" + gearDrawn + " drawn)") + (countOk() ? "" : " death-count(" + countDrawn + " drawn)") + (sawReopen ? "" : " reopen") + (helpOk ? "" : " help-reply")
                    + (nowOk ? "" : " db-now") + (closeOk ? "" : " close-call")
                    + (sawShared && ClientRecap.last() != null && !ClientRecap.last().foreign ? "" : " share")
                    + (settingsFail.isEmpty() ? "" : " settings" + settingsFail);
            finish(missing.isEmpty() ? "PASS: death packet flagged, chat summary, death screen button, recap opened by itself with the gear and the death count, reopened, help reply, "
                    + "settings screen (every page and setting, reset, cancel, save), sound, death marker, HUD, death filter, dropped items and their clock, health graph with healing, potion effects, /db now, close call, sharing a death, all deaths with search and pins, statistics ("
                    + ClientRecap.history().size() + " in history, " + ClientMarker.particlesSpawned + " particles, "
                    + ClientMarker.hudFrames + " HUD frames)" + (extra == null ? "" : ", " + extra) : "FAIL: missing" + missing);
        }
    }

    private static volatile boolean nowOk, closeOk;

    /** The player types a command; returns how many lines they got back. */
    private static int typed(IntegratedServer server, ServerPlayer sp, String command) {
        int before = com.cosmiclogic.deathbreakdown.RecapCommand.directReplies;
        try {
            //#if MC >= 26.4
            server.getCommands().performPrefixedCommand(sp.createCommandSourceStack(), command);
            //#else
            server.getCommands().getDispatcher().execute(command, sp.createCommandSourceStack());
            //#endif
        } catch (Exception e) {
            DeathBreakdown.LOG.error("Death Breakdown client selftest: /" + command + " failed", e);
        }
        return com.cosmiclogic.deathbreakdown.RecapCommand.directReplies - before;
    }

    private static long waitStart;

    /** More than 60 ticks and 8 seconds: a slow machine catches up many ticks at once, but the marker runs on real time. */
    private static boolean waitedLong() {
        if (++waitTicks == 1) waitStart = System.currentTimeMillis();
        return waitTicks > 60 && System.currentTimeMillis() - waitStart > 8000;
    }

    /**
     * The 1.2.0 settings, one step per tick so every page gets drawn: each setting changes when clicked, Reset to
     * defaults puts everything back, Cancel keeps the old settings, Save applies and writes them; then the sound,
     * the death marker (particles and beam) and the HUD.
     */
    private static void settingsStep(Minecraft mc) {
        com.cosmiclogic.deathbreakdown.core.RecapConfig live = DeathBreakdown.config;
        switch (phase) {
            case 0: {
                savedText = live.text();
                cs = new ConfigScreen(new Hold());
                ClientRecap.setScreen(mc, cs);
                pageAt = 0;
                phase = 1;
                return;
            }
            case 1: { // one page per tick: click every setting on it (the preview draws in between)
                if (pageAt >= com.cosmiclogic.deathbreakdown.core.Option.PAGES.length) { phase = 2; return; }
                String page = com.cosmiclogic.deathbreakdown.core.Option.PAGES[pageAt++];
                cs.showPage(page);
                for (com.cosmiclogic.deathbreakdown.core.Option o : com.cosmiclogic.deathbreakdown.core.Option.page(page)) {
                    String before = o.get(cs.c);
                    if (o.kind == com.cosmiclogic.deathbreakdown.core.Option.Kind.COLOR) {
                        cs.change(o, "#12AB34");
                        if (cs.c.palette().get(o.slot) != 0x12AB34) settingsFail.add(o.key + "-color");
                    } else {
                        cs.change(o, o.next(cs.c, false));
                        if (o.get(cs.c).equals(before)) settingsFail.add(o.key + "-click");
                    }
                    String bad = o.set(cs.c, o.badValue());
                    if (bad == null || !o.get(cs.c).equalsIgnoreCase(o.getDefault())) settingsFail.add(o.key + "-bad");
                }
                return;
            }
            case 2: {
                cs.resetAll();
                for (com.cosmiclogic.deathbreakdown.core.Option o : com.cosmiclogic.deathbreakdown.core.Option.ALL) {
                    if (!o.get(cs.c).equalsIgnoreCase(o.getDefault())) settingsFail.add(o.key + "-reset");
                }
                cs.change(com.cosmiclogic.deathbreakdown.core.Option.get("hudEnabled"), "true");
                cs.onClose(); // Cancel
                if (!DeathBreakdown.config.text().equals(savedText)) settingsFail.add("cancel-kept-changes");
                phase = 3;
                return;
            }
            case 3: {
                cs = new ConfigScreen(new Hold());
                ClientRecap.setScreen(mc, cs);
                cs.change(com.cosmiclogic.deathbreakdown.core.Option.get("markerStyle"), "particles");
                cs.change(com.cosmiclogic.deathbreakdown.core.Option.get("markerUntilReached"), "false");
                cs.change(com.cosmiclogic.deathbreakdown.core.Option.get("updateTicks"), "2");
                cs.change(com.cosmiclogic.deathbreakdown.core.Option.get("hudEnabled"), "true");
                cs.change(com.cosmiclogic.deathbreakdown.core.Option.get("soundOnOpen"), "true");
                cs.change(com.cosmiclogic.deathbreakdown.core.Option.get("colorDamage"), "#12AB34");
                cs.save();
                if (!DeathBreakdown.config.markerStyle.equals("particles") || !DeathBreakdown.config.hudEnabled
                        || DeathBreakdown.config.palette().get(com.cosmiclogic.deathbreakdown.core.Palette.Slot.DAMAGE) != 0x12AB34) {
                    settingsFail.add("save-not-applied");
                }
                try {
                    String file = new String(java.nio.file.Files.readAllBytes(DeathBreakdown.configFile().toPath()), "UTF-8");
                    if (!file.contains("markerStyle=particles") || !file.contains("colorDamage=#12AB34")) settingsFail.add("save-not-written");
                } catch (java.io.IOException e) {
                    settingsFail.add("save-read:" + e);
                }
                int sounds = soundsPlayed;
                ClientRecap.open(new Hold()); // opening the recap plays the sound now
                if (soundsPlayed <= sounds) settingsFail.add("sound");
                if (ClientMarker.spot == null) settingsFail.add("no-death-spot");
                partBefore = ClientMarker.particlesSpawned;
                waitTicks = 0;
                phase = 4;
                return;
            }
            case 4: { // the marker spawns particles around the spot
                if (ClientMarker.particlesSpawned > partBefore) {
                    com.cosmiclogic.deathbreakdown.core.RecapConfig b = DeathBreakdown.config.copy();
                    b.markerStyle = "beam";
                    DeathBreakdown.config = b;
                    partBefore = ClientMarker.particlesSpawned;
                    waitTicks = 0;
                    phase = 5;
                } else if (waitedLong()) {
                    settingsFail.add("marker-particles");
                    phase = 5;
                }
                return;
            }
            case 5: {
                if (ClientMarker.particlesSpawned > partBefore + 20 || waitedLong()) {
                    if (ClientMarker.particlesSpawned <= partBefore) settingsFail.add("marker-beam");
                    hudBefore = ClientMarker.hudFrames;
                    ClientRecap.setScreen(mc, null); // the HUD only shows in game, with no screen open
                    waitTicks = 0;
                    phase = 6;
                }
                return;
            }
            case 6: {
                if (ClientMarker.hudFrames > hudBefore || waitedLong()) { // a slow machine runs up to 10 ticks before it draws one frame
                    if (ClientMarker.hudFrames <= hudBefore) settingsFail.add("hud");
                    java.util.List<com.cosmiclogic.deathbreakdown.core.Recap> three = new java.util.ArrayList<>();
                    three.add(fake("Creeper", 1));
                    three.add(fake("Lava", 2));
                    three.add(fake("Creeper", 3));
                    ClientRecap.setScreen(mc, new RecapScreen(new Hold(), three, 2));
                    pressFilter(mc, "all 3", "Creeper 2");
                    waitTicks = 0;
                    phase = 7;
                }
                return;
            }
            case 7: { // 1.5.0: the filter button, once the filtered recap has been drawn
                if (filterDrawn > 0 || waitedLong()) {
                    if (filterDrawn == 0) settingsFail.add("filter-draw");
                    pressFilter(mc, "Creeper 2", "Lava 1");
                    pressFilter(mc, "Lava 1", "all 3");
                    // 1.7.0: the list of what the player dropped when they really died above
                    com.cosmiclogic.deathbreakdown.core.Recap died = ClientRecap.last();
                    String items = died == null ? "no recap" : com.cosmiclogic.deathbreakdown.core.RecapText.dropsLine(died, 99);
                    if (!items.contains("84x Dirt") || !items.contains("Iron Helmet") || !items.contains("Torch")) settingsFail.add("items:" + items);
                    ClientRecap.open(new Hold());
                    if (ClientRecap.screen(mc) instanceof RecapScreen) ((RecapScreen) ClientRecap.screen(mc)).openItems();
                    if (!(ClientRecap.screen(mc) instanceof DropsScreen)) settingsFail.add("items-screen");
                    waitTicks = 0;
                    phase = 8;
                }
                return;
            }
            case 8: {
                if (dropsDrawn >= 3 || waitedLong()) {
                    if (dropsDrawn < 3) settingsFail.add("items-draw");
                    // the clock of the dropped items has been running since the death above (the place is loaded)
                    String left = ClientMarker.itemsLeft(ClientRecap.last());
                    long ms = ClientMarker.spot == null || ClientMarker.spot.items == null ? 0 : ClientMarker.spot.items.leftMs();
                    if (ms <= 0 || ms >= com.cosmiclogic.deathbreakdown.core.ItemTimer.LIFE_MS) settingsFail.add("items-clock:" + left + ms);
                    ClientMarker.warn(mc);
                    // 1.8.0: the health graph of the real death above: 20 health, lava, +4, the fall
                    com.cosmiclogic.deathbreakdown.core.Recap died = ClientRecap.last();
                    float back = died == null ? -1 : com.cosmiclogic.deathbreakdown.core.HealthLine.healed(died.health);
                    if (back < 3) settingsFail.add("health-healed:" + back);
                    String fx = died == null ? "none" : com.cosmiclogic.deathbreakdown.core.Effects.line(died);
                    if (!fx.contains("Night Vision II (") || !fx.contains("Water Breathing ran out ")) settingsFail.add("effects:" + fx);
                    if (effectsDrawn < 2) settingsFail.add("effects-draw");
                    if (died != null && (died.health.isEmpty() || died.health.get(0).health < 19.9F || died.health.get(0).food < 0)) settingsFail.add("health-start");
                    ClientRecap.open(new Hold());
                    if (ClientRecap.screen(mc) instanceof RecapScreen) ((RecapScreen) ClientRecap.screen(mc)).openHealth();
                    if (!(ClientRecap.screen(mc) instanceof HealthScreen)) settingsFail.add("health-screen");
                    waitTicks = 0;
                    phase = 9;
                }
                return;
            }
            case 9: {
                if (healthDrawn >= 2 || waitedLong()) {
                    if (healthDrawn < 2) settingsFail.add("health-draw");
                    listed = 0;
                    ClientRecap.openList(new Hold()); // 1.12.0: every saved death, sent by the server
                    waitTicks = 0;
                    phase = 10;
                }
                return;
            }
            case 10: {
                if (listed > 0 && listDrawn > 0 || waitedLong()) {
                    if (!(ClientRecap.screen(mc) instanceof DeathListScreen)) { settingsFail.add("list-screen"); phase = 99; return; }
                    DeathListScreen list = (DeathListScreen) ClientRecap.screen(mc);
                    int all = ClientRecap.history().size();
                    if (listed == 0 || listDrawn != all) settingsFail.add("list:" + listed + " sent, " + listDrawn + " of " + all + " drawn");
                    list.search("dirt");
                    if (!list.state().startsWith("1: ")) settingsFail.add("list-search:" + list.state());
                    list.search("no such thing");
                    if (!list.state().equals("0")) settingsFail.add("list-nothing:" + list.state());
                    list.search("");
                    for (int i = 0; i < com.cosmiclogic.deathbreakdown.core.DeathList.Sort.values().length; i++) list.nextSort();
                    list.pin(0); // the newest one
                    waitTicks = 0;
                    phase = 11;
                }
                return;
            }
            case 11: {
                if (ClientRecap.last().pinned || waitedLong()) {
                    if (!ClientRecap.last().pinned) settingsFail.add("list-pin");
                    if (ClientRecap.screen(mc) instanceof DeathListScreen) {
                        DeathListScreen list = (DeathListScreen) ClientRecap.screen(mc);
                        list.togglePinned();
                        if (!list.state().startsWith("1: ")) settingsFail.add("list-pinned:" + list.state());
                        list.open(0);
                    }
                    if (!(ClientRecap.screen(mc) instanceof RecapScreen)) settingsFail.add("list-open");
                    ClientRecap.openStats(new Hold()); // 1.13.0: the charts, with the numbers from the server
                    waitTicks = 0;
                    phase = 12;
                }
                return;
            }
            case 12: {
                if (statsSeen > 0 && barsDrawn > 0 || waitedLong()) {
                    com.cosmiclogic.deathbreakdown.core.DeathStats.Counts c = ClientRecap.stats;
                    if (c == null || barsDrawn == 0) settingsFail.add("stats-draw:" + statsSeen + "," + barsDrawn);
                    else if (c.total < 1 || !c.facts(true).toString().contains("Most items lost at once: ") || !c.facts(true).toString().contains("Biggest hit: ")) settingsFail.add("stats:" + c.facts(true));
                    else if (c.chart(com.cosmiclogic.deathbreakdown.core.DeathNumbers.View.DAYS, System.currentTimeMillis()).size() != 14) settingsFail.add("stats-days");
                    if (ClientRecap.screen(mc) instanceof StatsScreen) ((StatsScreen) ClientRecap.screen(mc)).show(com.cosmiclogic.deathbreakdown.core.DeathNumbers.View.DAYS);
                    else settingsFail.add("stats-screen");
                    barsDrawn = 0;
                    waitTicks = 0;
                    phase = 13;
                }
                return;
            }
            case 13: {
                if (barsDrawn > 0 || waitedLong()) {
                    if (barsDrawn == 0) settingsFail.add("stats-days-draw");
                    ClientRecap.setScreen(mc, new Hold());
                    phase = 99;
                }
                return;
            }
            default:
        }
    }

    /** Times the "Death 1 of 2 by Creeper" line was drawn. */
    static int filterDrawn;

    private static com.cosmiclogic.deathbreakdown.core.Recap fake(String killer, long t) {
        java.util.List<com.cosmiclogic.deathbreakdown.core.Hit> h = new java.util.ArrayList<>();
        h.add(new com.cosmiclogic.deathbreakdown.core.Hit(t, killer, "", com.cosmiclogic.deathbreakdown.core.Hit.Kind.MOB, "mob_attack", 5, 0, 0, 0, 0, 0, 5, 0, true));
        return new com.cosmiclogic.deathbreakdown.core.Recap("Steve", "x", t, 10_000, h);
    }

    private static void pressFilter(Minecraft mc, String before, String after) {
        String was = filterState(mc);
        if (ClientRecap.screen(mc) instanceof RecapScreen) ((RecapScreen) ClientRecap.screen(mc)).nextFilter();
        if (!was.equals(before) || !filterState(mc).equals(after)) settingsFail.add("filter:" + was + ">" + filterState(mc) + " wanted " + before + ">" + after);
    }

    private static String filterState(Minecraft mc) {
        return ClientRecap.screen(mc) instanceof RecapScreen ? ((RecapScreen) ClientRecap.screen(mc)).filterState() : "no recap";
    }

    /** The recap knows the helmet and torch the player died with, and their icons were drawn. */
    private static boolean gearOk() {
        java.util.List<com.cosmiclogic.deathbreakdown.core.Recap> h = ClientRecap.history();
        if (h.isEmpty() || gearDrawn == 0) return false;
        boolean helmet = false, torch = false;
        for (com.cosmiclogic.deathbreakdown.core.Gear g : h.get(h.size() - 1).gear) {
            boolean icon = !com.cosmiclogic.deathbreakdown.GearReader.icon(g).isEmpty();
            helmet |= icon && g.id.equals("minecraft:iron_helmet") && g.maxDamage > 0;
            torch |= icon && g.id.equals("minecraft:torch") && g.slot == com.cosmiclogic.deathbreakdown.core.Gear.Slot.OFFHAND;
        }
        return helmet && torch;
    }

    /** The recap from the server says which death this was, and the line was drawn. */
    private static boolean countOk() {
        com.cosmiclogic.deathbreakdown.core.Recap r = ClientRecap.last();
        return r != null && r.deathNumber >= 1 && r.sessionDeaths == 1 && countDrawn > 0;
    }

    private static void hit(ServerPlayer sp, int i, float amount) {
        //#if MC >= 1.19.4
        DamageSource src = i % 2 == 0 ? sp.damageSources().lava() : sp.damageSources().fall();
        //#else
        DamageSource src = i % 2 == 0 ? DamageSource.LAVA : DamageSource.FALL;
        //#endif
        //#if MC >= 1.21.2
        sp.hurtServer((net.minecraft.server.level.ServerLevel) sp.level(), src, amount);
        //#else
        sp.hurt(src, amount);
        //#endif
    }

    private static void finish(String result) {
        if (done) return;
        done = true;
        if (result.startsWith("PASS")) DeathBreakdown.LOG.info("Death Breakdown client selftest {}", result);
        else DeathBreakdown.LOG.error("Death Breakdown client selftest {}", result);
        Minecraft mc = Minecraft.getInstance();
        net.minecraft.client.gui.screens.Screen open = ClientRecap.screen(mc);
        if (open instanceof RecapScreen || open instanceof Hold) ClientRecap.setScreen(mc, null);
    }
}
