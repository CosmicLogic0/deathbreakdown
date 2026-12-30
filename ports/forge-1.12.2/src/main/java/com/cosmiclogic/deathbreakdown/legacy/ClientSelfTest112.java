package com.cosmiclogic.deathbreakdown.legacy;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.DamageSource;
import net.minecraft.world.GameType;

import java.io.File;

/**
 * End-to-end test of a real death on the real 1.12.2 client, run by CI. Inert unless
 * config/deathbreakdown-ci-selftest.txt exists (only the CI writes it). Same checks as every other version.
 */
public final class ClientSelfTest112 {
    private ClientSelfTest112() {}

    static volatile boolean sawDeathPacket, sawSummary, sawDeathButton, sawRecapScreen, sawReopen, sawConfigScreen;
    private static int phase, pageAt, waitTicks, hudBefore, partBefore;
    private static ConfigScreen112 cs;
    private static final java.util.List<String> settingsFail = new java.util.ArrayList<String>();
    private static String savedText;
    private static boolean started, done, reopened, hurt, holding;
    private static int tries;
    static volatile int gearDrawn, countDrawn, dropsDrawn, healthDrawn, effectsDrawn, listed, listDrawn, statsSeen, barsDrawn;
    private static long startAt, hurtAt, lastLog;

    /** Invisible, doesn't pause: keeps the client test from ending before this test is done. */
    private static final class Hold extends net.minecraft.client.gui.GuiScreen {
        @Override public boolean doesGuiPauseGame() { return false; }
    }

    static void maybeStart() {
        if (started) return;
        started = true;
        if (!new File(DeathBreakdown112.configDir(), "deathbreakdown-ci-selftest.txt").isFile()) return;
        DeathBreakdown112.LOG.info("Death Breakdown client selftest: waiting for the world");
        startAt = System.currentTimeMillis();
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                while (!done) {
                    try { Thread.sleep(50); } catch (InterruptedException e) { return; }
                    Minecraft.getMinecraft().addScheduledTask(new Runnable() {
                        @Override public void run() {
                            try { if (!done) step(); } catch (Throwable e) { finish("FAIL: " + e); }
                        }
                    });
                }
            }
        }, "Death Breakdown client selftest");
        t.setDaemon(true);
        t.start();
    }

    /** The test counts as company, so the Share button is there in a world with one player. */
    static boolean running() { return startAt > 0 && !done; }

    static volatile boolean sawShared;
    private static boolean sharePressed, sharedAsked;
    private static long shareAt;

    private static void step() {
        Minecraft mc = Minecraft.getMinecraft();
        long now = System.currentTimeMillis();
        if (now - startAt > 240_000L) { finish("FAIL: timed out"); return; }
        final IntegratedServer server = mc.getIntegratedServer();
        if (now - lastLog > 2000) {
            lastLog = now;
            DeathBreakdown112.LOG.info("Death Breakdown client selftest state: player={} server={} screen={} holding={} hurt={} packet={} summary={} button={} recap={}",
                    mc.player != null, server != null, mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getSimpleName(),
                    holding, hurt, sawDeathPacket, sawSummary, sawDeathButton, sawRecapScreen);
        }
        if (mc.player == null || server == null) return;
        if (!holding) {
            if (mc.currentScreen != null) return; // wait until the world is really shown (no loading screen)
            holding = true;
            mc.displayGuiScreen(new Hold());
            hurtAt = now + 1500;
            return;
        }
        if (!hurt) {
            if (now < hurtAt) return;
            hurt = true;
            DeathBreakdown112.LOG.info("Death Breakdown client selftest: hurting the player");
            server.addScheduledTask(new Runnable() {
                @Override public void run() {
                    EntityPlayerMP sp = server.getPlayerList().getPlayers().get(0);
                    sp.setGameType(GameType.SURVIVAL);
                    sp.setHealth(20);
                    sp.setItemStackToSlot(net.minecraft.inventory.EntityEquipmentSlot.HEAD, new net.minecraft.item.ItemStack(net.minecraft.init.Items.IRON_HELMET));
                    sp.inventory.setInventorySlotContents(9, new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.DIRT, 64));
                    sp.inventory.setInventorySlotContents(10, new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.DIRT, 20));
                    ServerEvents112.sample(sp);
                    sp.hurtResistantTime = 0;
                    // 1.9.0: an effect that is still there at the end, and one that was taken away before
                    sp.addPotionEffect(new net.minecraft.potion.PotionEffect(net.minecraft.init.MobEffects.NIGHT_VISION, 2400, 1));
                    sp.addPotionEffect(new net.minecraft.potion.PotionEffect(net.minecraft.init.MobEffects.WATER_BREATHING, 400));
                    ServerEvents112.sample(sp);
                    sp.removePotionEffect(net.minecraft.init.MobEffects.WATER_BREATHING);
                    if (sp.attackEntityFrom(DamageSource.LAVA, 8)) {
                        ServerEvents112.sample(sp);
                        sp.heal(4); // the health graph has to show it
                        ServerEvents112.sample(sp);
                        // 1.10.0: /db now while alive, and a close call with one heart left (its own hit log, so the recap stays real)
                        nowOk |= DeathBreakdown112.HITS.fight(sp.getUniqueID(), System.currentTimeMillis(), sp.getHealth(), 0).lines(true, true).size() >= 2
                                && server.getCommandManager().executeCommand(sp, "db now") > 0;
                        com.cosmiclogic.deathbreakdown.core.HitLog own = new com.cosmiclogic.deathbreakdown.core.HitLog(10_000);
                        own.add(sp.getUniqueID(), new com.cosmiclogic.deathbreakdown.core.Hit(0, "Zombie", "", com.cosmiclogic.deathbreakdown.core.Hit.Kind.MOB, "mob", 5, 0, 0, 0, 0, 0, 5, 2, false));
                        int before = DeathBreakdown112.STATS.of(sp.getUniqueID()).close;
                        ServerEvents112.onCloseCall(sp, own.closeCall(sp.getUniqueID(), 6000, DeathBreakdown112.config.closePoints()));
                        closeOk = DeathBreakdown112.STATS.of(sp.getUniqueID()).close == before + 1 && server.getCommandManager().executeCommand(sp, "db close") > 0;
                    }
                    for (int i = 0; i < 6 && sp.isEntityAlive(); i++) {
                        sp.hurtResistantTime = 0;
                        sp.attackEntityFrom(i % 2 == 0 ? DamageSource.LAVA : DamageSource.FALL, 8);
                    }
                    DeathBreakdown112.LOG.info("Death Breakdown client selftest: health after the hits {}", sp.getHealth());
                }
            });
            hurtAt = now;
            return;
        }
        // Fresh players can't be hurt for their first seconds (spawn protection): try again a few times.
        if (!sawDeathPacket && mc.player.getHealth() > 0 && now - hurtAt > 3000 && ++tries <= 6) {
            hurt = false;
            hurtAt = now;
            return;
        }
        if (sawRecapScreen && !reopened) {
            reopened = true;
            mc.displayGuiScreen(null);
            ClientRecap112.open(null);
            sawReopen = mc.currentScreen instanceof RecapScreen112;
            return;
        }
        if (reopened && !sharePressed) { // 1.11.0: the Share button (it asks first), then opening it like another player would
            sharePressed = true;
            shareAt = now;
            if (mc.currentScreen instanceof RecapScreen112) {
                ((RecapScreen112) mc.currentScreen).pressShare();
                ((RecapScreen112) mc.currentScreen).pressShare();
            }
            return;
        }
        if (reopened && !sharedAsked) {
            java.util.List<com.cosmiclogic.deathbreakdown.core.Shares.Share> all = DeathBreakdown112.SHARES.visible(mc.player.getUniqueID());
            if (all.isEmpty() && now - shareAt < 10_000L) return;
            sharedAsked = true;
            shareAt = now;
            mc.displayGuiScreen(new Hold());
            if (!all.isEmpty()) mc.player.sendChatMessage("/db shared " + all.get(0).id);
            return;
        }
        if (reopened && !sawShared && now - shareAt < 10_000L) return;
        if (reopened && phase < 99) {
            settingsStep(mc);
            return;
        }
        if (reopened) {
            String missing = (sawDeathPacket ? "" : " death-packet") + (sawSummary ? "" : " chat-summary")
                    + (sawDeathButton ? "" : " death-screen-button") + (sawRecapScreen ? "" : " auto-open") + (sawReopen ? "" : " reopen") + (nowOk ? "" : " db-now") + (closeOk ? "" : " close-call")
                    + (sawShared && ClientRecap112.last() != null && !ClientRecap112.last().foreign ? "" : " share")
                    + (gearOk() ? "" : " gear(" + gearDrawn + " drawn)") + (countDrawn > 0 && ClientRecap112.last() != null && ClientRecap112.last().deathNumber >= 1 ? "" : " death-count(" + countDrawn + " drawn)") + (settingsFail.isEmpty() ? "" : " settings" + settingsFail);
            finish(missing.isEmpty() ? "PASS: death packet flagged, chat summary, death screen button, recap opened by itself, reopened, "
                    + "settings screen (every page and setting, reset, cancel, save), sound, death marker, HUD, death filter, dropped items and their clock, health graph with healing, /db now, close call, sharing a death, all deaths with search and pins, statistics ("
                    + ClientRecap112.history().size() + " in history, " + Extras112.particlesSpawned + " particles, "
                    + Extras112.hudFrames + " HUD frames, server found by its channel: " + ClientRecap112.serverSaidSo(mc) + ")" : "FAIL: missing" + missing);
        }
    }

    private static volatile boolean nowOk, closeOk;

    private static void settingsStep(Minecraft mc) {
        com.cosmiclogic.deathbreakdown.core.RecapConfig live = DeathBreakdown112.config;
        switch (phase) {
            case 0:
                savedText = live.text();
                cs = new ConfigScreen112(new Hold());
                mc.displayGuiScreen(cs);
                pageAt = 0;
                phase = 1;
                return;
            case 1: {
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
            case 2:
                cs.resetAll();
                for (com.cosmiclogic.deathbreakdown.core.Option o : com.cosmiclogic.deathbreakdown.core.Option.ALL) {
                    if (!o.get(cs.c).equalsIgnoreCase(o.getDefault())) settingsFail.add(o.key + "-reset");
                }
                cs.change(com.cosmiclogic.deathbreakdown.core.Option.get("hudEnabled"), "true");
                mc.displayGuiScreen(new Hold()); // Cancel
                if (!DeathBreakdown112.config.text().equals(savedText)) settingsFail.add("cancel-kept-changes");
                phase = 3;
                return;
            case 3: {
                cs = new ConfigScreen112(new Hold());
                mc.displayGuiScreen(cs);
                cs.change(com.cosmiclogic.deathbreakdown.core.Option.get("markerStyle"), "particles");
                cs.change(com.cosmiclogic.deathbreakdown.core.Option.get("markerUntilReached"), "false");
                cs.change(com.cosmiclogic.deathbreakdown.core.Option.get("updateTicks"), "2");
                cs.change(com.cosmiclogic.deathbreakdown.core.Option.get("hudEnabled"), "true");
                cs.change(com.cosmiclogic.deathbreakdown.core.Option.get("soundOnOpen"), "true");
                cs.change(com.cosmiclogic.deathbreakdown.core.Option.get("colorDamage"), "#12AB34");
                cs.save();
                if (!DeathBreakdown112.config.markerStyle.equals("particles") || !DeathBreakdown112.config.hudEnabled) settingsFail.add("save-not-applied");
                try {
                    String file = new String(java.nio.file.Files.readAllBytes(DeathBreakdown112.configFile().toPath()), "UTF-8");
                    if (!file.contains("markerStyle=particles") || !file.contains("colorDamage=#12AB34")) settingsFail.add("save-not-written");
                } catch (java.io.IOException e) {
                    settingsFail.add("save-read:" + e);
                }
                int sounds = Extras112.soundsPlayed;
                ClientRecap112.open(new Hold());
                if (Extras112.soundsPlayed <= sounds) settingsFail.add("sound");
                if (Extras112.spot == null) settingsFail.add("no-death-spot");
                partBefore = Extras112.particlesSpawned;
                waitTicks = 0;
                phase = 4;
                return;
            }
            case 4:
                if (Extras112.particlesSpawned > partBefore) {
                    com.cosmiclogic.deathbreakdown.core.RecapConfig b = DeathBreakdown112.config.copy();
                    b.markerStyle = "beam";
                    DeathBreakdown112.config = b;
                    partBefore = Extras112.particlesSpawned;
                    waitTicks = 0;
                    phase = 5;
                } else if (++waitTicks > 60) {
                    settingsFail.add("marker-particles");
                    phase = 5;
                }
                return;
            case 5:
                if (Extras112.particlesSpawned > partBefore + 20 || ++waitTicks > 60) {
                    if (Extras112.particlesSpawned <= partBefore) settingsFail.add("marker-beam");
                    hudBefore = Extras112.hudFrames;
                    mc.displayGuiScreen(null);
                    waitTicks = 0;
                    phase = 6;
                }
                return;
            case 6:
                if (Extras112.hudFrames > hudBefore || ++waitTicks > 8) {
                    if (Extras112.hudFrames <= hudBefore) settingsFail.add("hud");
                    java.util.List<com.cosmiclogic.deathbreakdown.core.Recap> three = new java.util.ArrayList<com.cosmiclogic.deathbreakdown.core.Recap>();
                    three.add(fake("Creeper", 1));
                    three.add(fake("Lava", 2));
                    three.add(fake("Creeper", 3));
                    mc.displayGuiScreen(new RecapScreen112(new Hold(), three, 2));
                    pressFilter(mc, "all 3", "Creeper 2");
                    waitTicks = 0;
                    phase = 7;
                }
                return;
            case 7: // 1.5.0: the filter button, once the filtered recap has been drawn
                if (filterDrawn > 0 || ++waitTicks > 60) {
                    if (filterDrawn == 0) settingsFail.add("filter-draw");
                    pressFilter(mc, "Creeper 2", "Lava 1");
                    pressFilter(mc, "Lava 1", "all 3");
                    com.cosmiclogic.deathbreakdown.core.Recap died = ClientRecap112.last();
                    String items = died == null ? "no recap" : com.cosmiclogic.deathbreakdown.core.RecapText.dropsLine(died, 99);
                    if (!items.contains("84x Dirt") || !items.contains("Iron Helmet")) settingsFail.add("items:" + items);
                    ClientRecap112.open(new Hold());
                    if (mc.currentScreen instanceof RecapScreen112) ((RecapScreen112) mc.currentScreen).openItems();
                    if (!(mc.currentScreen instanceof DropsScreen112)) settingsFail.add("items-screen");
                    waitTicks = 0;
                    phase = 8;
                }
                return;
            case 8:
                if (dropsDrawn >= 2 || ++waitTicks > 60) {
                    if (dropsDrawn < 2) settingsFail.add("items-draw");
                    long ms = Extras112.spot == null || Extras112.spot.items == null ? 0 : Extras112.spot.items.leftMs();
                    if (ms <= 0 || ms >= com.cosmiclogic.deathbreakdown.core.ItemTimer.LIFE_MS) settingsFail.add("items-clock:" + ms);
                    Extras112.warn(mc);
                    // 1.8.0: the health graph of the real death above: 20 health, lava, +4, more hits
                    com.cosmiclogic.deathbreakdown.core.Recap died = ClientRecap112.last();
                    if (died == null || died.health.size() < 2 || died.health.get(0).food < 0) settingsFail.add("health-line:" + (died == null ? "none" : died.health.size()));
                    String fx = died == null ? "none" : com.cosmiclogic.deathbreakdown.core.Effects.line(died);
                    if (!fx.contains("Night Vision II (") || !fx.contains("Water Breathing was taken away ")) settingsFail.add("effects:" + fx);
                    if (effectsDrawn < 2) settingsFail.add("effects-draw");
                    ClientRecap112.open(new Hold());
                    if (mc.currentScreen instanceof RecapScreen112) ((RecapScreen112) mc.currentScreen).openHealth();
                    if (!(mc.currentScreen instanceof HealthScreen112)) settingsFail.add("health-screen");
                    waitTicks = 0;
                    phase = 9;
                }
                return;
            case 9:
                if (healthDrawn >= 2 || ++waitTicks > 60) {
                    if (healthDrawn < 2) settingsFail.add("health-draw");
                    listed = 0;
                    ClientRecap112.openList(new Hold()); // 1.12.0: every saved death, sent by the server
                    waitTicks = 0;
                    phase = 10;
                }
                return;
            case 10:
                if (listed > 0 && listDrawn > 0 || ++waitTicks > 200) {
                    if (!(mc.currentScreen instanceof DeathListScreen112)) { settingsFail.add("list-screen"); phase = 99; return; }
                    DeathListScreen112 list = (DeathListScreen112) mc.currentScreen;
                    int all = ClientRecap112.history().size();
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
            case 11:
                if (ClientRecap112.last().pinned || ++waitTicks > 200) {
                    if (!ClientRecap112.last().pinned) settingsFail.add("list-pin");
                    if (mc.currentScreen instanceof DeathListScreen112) {
                        DeathListScreen112 list = (DeathListScreen112) mc.currentScreen;
                        list.togglePinned();
                        if (!list.state().startsWith("1: ")) settingsFail.add("list-pinned:" + list.state());
                        list.open(0);
                    }
                    if (!(mc.currentScreen instanceof RecapScreen112)) settingsFail.add("list-open");
                    ClientRecap112.openStats(new Hold()); // 1.13.0: the charts, with the numbers from the server
                    waitTicks = 0;
                    phase = 12;
                }
                return;
            case 12:
                if (statsSeen > 0 && barsDrawn > 0 || ++waitTicks > 200) {
                    com.cosmiclogic.deathbreakdown.core.DeathStats.Counts c = ClientRecap112.stats;
                    if (c == null || barsDrawn == 0) settingsFail.add("stats-draw:" + statsSeen + "," + barsDrawn);
                    else if (c.total < 1 || !c.facts(true).toString().contains("Most items lost at once: ") || !c.facts(true).toString().contains("Biggest hit: ")) settingsFail.add("stats:" + c.facts(true));
                    else if (c.chart(com.cosmiclogic.deathbreakdown.core.DeathNumbers.View.DAYS, System.currentTimeMillis()).size() != 14) settingsFail.add("stats-days");
                    if (mc.currentScreen instanceof StatsScreen112) ((StatsScreen112) mc.currentScreen).show(com.cosmiclogic.deathbreakdown.core.DeathNumbers.View.DAYS);
                    else settingsFail.add("stats-screen");
                    barsDrawn = 0;
                    waitTicks = 0;
                    phase = 13;
                }
                return;
            case 13:
                if (barsDrawn > 0 || ++waitTicks > 200) {
                    if (barsDrawn == 0) settingsFail.add("stats-days-draw");
                    mc.displayGuiScreen(new Hold());
                    phase = 99;
                }
                return;
            default:
        }
    }

    /** Times the "Death 1 of 2 by Creeper" line was drawn. */
    static int filterDrawn;

    private static com.cosmiclogic.deathbreakdown.core.Recap fake(String killer, long t) {
        java.util.List<com.cosmiclogic.deathbreakdown.core.Hit> h = new java.util.ArrayList<com.cosmiclogic.deathbreakdown.core.Hit>();
        h.add(new com.cosmiclogic.deathbreakdown.core.Hit(t, killer, "", com.cosmiclogic.deathbreakdown.core.Hit.Kind.MOB, "mob", 5, 0, 0, 0, 0, 0, 5, 0, true));
        return new com.cosmiclogic.deathbreakdown.core.Recap("Steve", "x", t, 10_000, h);
    }

    private static void pressFilter(Minecraft mc, String before, String after) {
        String was = filterState(mc);
        if (mc.currentScreen instanceof RecapScreen112) ((RecapScreen112) mc.currentScreen).nextFilter();
        if (!was.equals(before) || !filterState(mc).equals(after)) settingsFail.add("filter:" + was + ">" + filterState(mc) + " wanted " + before + ">" + after);
    }

    private static String filterState(Minecraft mc) {
        return mc.currentScreen instanceof RecapScreen112 ? ((RecapScreen112) mc.currentScreen).filterState() : "no recap";
    }

    private static boolean gearOk() {
        java.util.List<com.cosmiclogic.deathbreakdown.core.Recap> h = ClientRecap112.history();
        if (h.isEmpty() || gearDrawn == 0) return false;
        for (com.cosmiclogic.deathbreakdown.core.Gear g : h.get(h.size() - 1).gear) if (g.id.equals("minecraft:iron_helmet")) return true;
        return false;
    }

    private static void finish(String result) {
        if (done) return;
        done = true;
        if (result.startsWith("PASS")) DeathBreakdown112.LOG.info("Death Breakdown client selftest {}", result);
        else DeathBreakdown112.LOG.error("Death Breakdown client selftest {}", result);
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen instanceof RecapScreen112 || mc.currentScreen instanceof Hold) mc.displayGuiScreen(null);
    }
}
