package com.cosmiclogic.deathbreakdown.client;

import com.cosmiclogic.deathbreakdown.DeathBreakdown;
import com.cosmiclogic.deathbreakdown.core.DeathSpot;
import com.cosmiclogic.deathbreakdown.core.Hit;
import com.cosmiclogic.deathbreakdown.core.ItemTimer;
import com.cosmiclogic.deathbreakdown.core.Palette;
import com.cosmiclogic.deathbreakdown.core.Recap;
import com.cosmiclogic.deathbreakdown.core.RecapConfig;
import com.cosmiclogic.deathbreakdown.core.RecapText;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.DustParticleOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Where you last died, for the death marker (particles or a beam at the spot) and the death HUD. Both are off by
 * default. The spot is remembered when the death recap arrives (that is where you were when you died).
 */
public final class ClientMarker {
    private ClientMarker() {}

    static volatile Spot spot;
    /** The HUD lines, rebuilt every {@code updateTicks} ticks. */
    static volatile List<String> hudLines = new ArrayList<>();
    private static Thread ticker;
    private static long ticks;
    /** For the client selftest. */
    static volatile int particlesSpawned, hudFrames;

    static final class Spot {
        final double x, y, z;
        final String dim;
        final long timeMs;
        final String killer;
        boolean reached;
        Spot(double x, double y, double z, String dim, long timeMs, String killer) {
            this.x = x; this.y = y; this.z = z; this.dim = dim; this.timeMs = timeMs; this.killer = killer;
        }
        /** The same spot for the shared marker shape and HUD text (core DeathSpot, also used by the Paper plugin). */
        DeathSpot shared() {
            DeathSpot s = new DeathSpot(x, y, z, dim, timeMs, killer);
            s.items = items;
            return s;
        }
        /** Counts how long the dropped items stay; null = nothing was dropped. */
        ItemTimer items;
    }

    static void onDeath(Minecraft mc, Recap r) {
        if (mc.player == null || mc.level == null) return;
        Hit fb = r.finalBlow();
        spot = new Spot(mc.player.getX(), mc.player.getY(), mc.player.getZ(), dimension(mc), System.currentTimeMillis(),
                fb == null ? "" : RecapText.source(fb));
        if (r.dropCount() > 0) spot.items = new ItemTimer(r.timeMs);
        ensureTicker();
    }

    static String dimension(Minecraft mc) {
        return mc.level == null ? "" : mc.level.dimension().toString();
    }

    static String dimensionName(String dim) { return DeathSpot.dimensionName(dim); }

    /** A light timer thread: every tick it may ask the game thread to update the marker and HUD. Nothing runs without a death spot. */
    static synchronized void ensureTicker() {
        if (ticker != null) return;
        ticker = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    return;
                }
                ticks++;
                RecapConfig c = DeathBreakdown.config;
                if (spot == null || ticks % Math.max(1, c.updateTicks) != 0) continue;
                // The items' clock needs a look about once a second, even with the marker and the HUD off.
                if (c.markerStyle.equals("off") && !c.hudEnabled && (spot.items == null || ticks % 20 != 0)) continue;
                Minecraft.getInstance().execute(ClientMarker::tick);
            }
        }, "Death Breakdown marker");
        ticker.setDaemon(true);
        ticker.start();
    }

    /** On the game thread. */
    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        Spot s = spot;
        if (s == null || mc.player == null || mc.level == null) return;
        RecapConfig c = DeathBreakdown.config;
        if (s.items != null) countItems(mc, s, c);
        hudLines = hudText(mc, s, c);
        if (mc.isPaused() || c.markerStyle.equals("off")) return;
        if (System.currentTimeMillis() - s.timeMs > c.markerMinutes * 60_000L) return;
        if (!s.dim.equals(dimension(mc))) return;
        double dx = s.x - mc.player.getX(), dy = s.y - mc.player.getY(), dz = s.z - mc.player.getZ();
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 3 && mc.player.isAlive() && System.currentTimeMillis() - s.timeMs > 5000) s.reached = true;
        if (s.reached && c.markerUntilReached) return;
        if (dist > c.markerRange) return;
        spawnMarker(mc, s, c);
    }

    private static void countItems(Minecraft mc, Spot s, RecapConfig c) {
        boolean here = s.dim.equals(dimension(mc));
        double dx = s.x - mc.player.getX(), dy = s.y - mc.player.getY(), dz = s.z - mc.player.getZ();
        boolean loaded = here && !mc.isPaused() && mc.level.getChunkSource().hasChunk((int) Math.floor(s.x) >> 4, (int) Math.floor(s.z) >> 4);
        s.items.tick(System.currentTimeMillis(), loaded, here && mc.player.isAlive() ? Math.sqrt(dx * dx + dy * dy + dz * dz) : -1);
        if (c.itemsWarning && s.items.warnNow()) warn(mc);
    }

    static int warnings;

    static void warn(Minecraft mc) {
        ClientRecap.say(mc, com.cosmiclogic.deathbreakdown.Txt.lit(ItemTimer.WARNING).withStyle(net.minecraft.ChatFormatting.GOLD), true);
        warnings++;
    }

    /** "about 4:32 left" for the newest death, "" for older ones or when it isn't known. */
    static String itemsLeft(Recap r) {
        Spot s = spot;
        return s == null || s.items == null || s.items.deathMs != r.timeMs ? "" : s.items.text();
    }

    private static void spawnMarker(Minecraft mc, Spot s, RecapConfig c) {
        ParticleOptions p = particle(c.markerParticle, c.palette().get(Palette.Slot.MARKER), (float) c.markerSize);
        for (double[] pt : s.shared().markerPoints(c)) add(mc, p, pt[0], pt[1], pt[2]);
    }

    private static void add(Minecraft mc, ParticleOptions p, double x, double y, double z) {
        mc.level.addParticle(p, x, y, z, 0, 0, 0);
        particlesSpawned++;
    }

    /** The particle for a setting value. Only dust takes the marker color and size. */
    static ParticleOptions particle(String name, int rgb, float size) {
        switch (name) {
            case "flame": return ParticleTypes.FLAME;
            case "end_rod": return ParticleTypes.END_ROD;
            case "happy_villager": return ParticleTypes.HAPPY_VILLAGER;
            case "heart": return ParticleTypes.HEART;
            case "portal": return ParticleTypes.PORTAL;
            case "crit": return ParticleTypes.CRIT;
            default: return dust(rgb, size);
        }
    }

    static ParticleOptions dust(int rgb, float size) {
        float r = ((rgb >> 16) & 255) / 255F, g = ((rgb >> 8) & 255) / 255F, b = (rgb & 255) / 255F;
        float sz = Math.max(0.5F, Math.min(4F, size));
        //#if MC >= 1.21.2
        return new DustParticleOptions(rgb & 0xFFFFFF, sz);
        //#elif MC >= 1.19.3
        return new DustParticleOptions(new org.joml.Vector3f(r, g, b), sz);
        //#elif MC >= 1.17
        return new DustParticleOptions(new com.mojang.math.Vector3f(r, g, b), sz);
        //#else
        return new DustParticleOptions(r, g, b, sz);
        //#endif
    }

    private static float yaw(Minecraft mc) {
        //#if MC >= 1.17
        return mc.player.getYRot();
        //#else
        return mc.player.yRot;
        //#endif
    }

    /** The HUD lines for this spot ("" lines are left out), or nothing once it's too old. */
    static List<String> hudText(Minecraft mc, Spot s, RecapConfig c) {
        if (!s.dim.equals(dimension(mc))) return hudText(s, c, -1, "");
        double dx = s.x - mc.player.getX(), dz = s.z - mc.player.getZ();
        int dist = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
        return hudText(s, c, dist, arrow(Math.toDegrees(Math.atan2(-dx, dz)) - yaw(mc)));
    }

    /** {@code dist} -1 = the spot is in another dimension. */
    static List<String> hudText(Spot s, RecapConfig c, int dist, String arrow) {
        return s.shared().hudLines(c, dist, arrow, System.currentTimeMillis());
    }

    static String arrow(double deg) { return DeathSpot.arrow(deg); }

    /** Leaving a world: its death spot belongs to it. */
    static void clear() {
        spot = null;
        hudLines = new ArrayList<>();
    }
}
