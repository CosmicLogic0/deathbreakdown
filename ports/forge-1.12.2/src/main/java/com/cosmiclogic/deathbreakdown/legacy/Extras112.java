package com.cosmiclogic.deathbreakdown.legacy;

import com.cosmiclogic.deathbreakdown.core.Hit;
import com.cosmiclogic.deathbreakdown.core.ItemTimer;
import com.cosmiclogic.deathbreakdown.core.Palette;
import com.cosmiclogic.deathbreakdown.core.Recap;
import com.cosmiclogic.deathbreakdown.core.RecapConfig;
import com.cosmiclogic.deathbreakdown.core.RecapText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 1.12.2: the death marker, the death HUD and the sound (all off by default), same settings as every other version. */
public class Extras112 {
    static final class Spot {
        final double x, y, z;
        final int dim;
        final long timeMs;
        final String killer;
        boolean reached;
        /** Counts how long the dropped items stay (1.7.0); null = nothing was dropped. */
        ItemTimer items;
        Spot(double x, double y, double z, int dim, long timeMs, String killer) {
            this.x = x; this.y = y; this.z = z; this.dim = dim; this.timeMs = timeMs; this.killer = killer;
        }
    }

    static volatile Spot spot;
    static List<String> hudLines = new ArrayList<String>();
    static int particlesSpawned, hudFrames, soundsPlayed;
    private static long ticks;

    static void onDeath(Minecraft mc, Recap r) {
        if (mc.player == null || mc.world == null) return;
        Hit fb = r.finalBlow();
        spot = new Spot(mc.player.posX, mc.player.posY, mc.player.posZ, mc.world.provider.getDimension(),
                System.currentTimeMillis(), fb == null ? "" : RecapText.source(fb));
        if (r.dropCount() > 0) spot.items = new ItemTimer(r.timeMs);
    }

    static int warnings;

    static void warn(Minecraft mc) {
        mc.ingameGUI.setOverlayMessage("\u00a76" + ItemTimer.WARNING, false);
        warnings++;
    }

    /** "about 4:32 left" for the newest death, "" for older ones or when it isn't known. */
    static String itemsLeft(Recap r) {
        Spot s = spot;
        return s == null || s.items == null || s.items.deathMs != r.timeMs ? "" : s.items.text();
    }

    private static void countItems(Minecraft mc, Spot s, RecapConfig c) {
        boolean here = mc.world.provider.getDimension() == s.dim;
        double dx = s.x - mc.player.posX, dy = s.y - mc.player.posY, dz = s.z - mc.player.posZ;
        boolean loaded = here && !mc.isGamePaused()
                && mc.world.getChunkProvider().getLoadedChunk((int) Math.floor(s.x) >> 4, (int) Math.floor(s.z) >> 4) != null;
        s.items.tick(System.currentTimeMillis(), loaded, here && mc.player.isEntityAlive() ? Math.sqrt(dx * dx + dy * dy + dz * dz) : -1);
        if (c.itemsWarning && s.items.warnNow()) warn(mc);
    }

    static void playOpenSound() {
        RecapConfig c = DeathBreakdown112.config;
        if (!c.soundOnOpen || c.soundVolume <= 0) return;
        SoundEvent ev = c.soundKind.equals("bell") ? SoundEvents.BLOCK_NOTE_BELL
                : c.soundKind.equals("xp") ? SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP : SoundEvents.UI_BUTTON_CLICK; // no page sound in 1.12
        Minecraft.getMinecraft().getSoundHandler().playSound(new PositionedSoundRecord(ev.getSoundName(), SoundCategory.MASTER,
                Math.min(1F, c.soundVolume / 100F), 1F, false, 0, ISound.AttenuationType.NONE, 0, 0, 0));
        soundsPlayed++;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        RecapConfig c = DeathBreakdown112.config;
        Spot s = spot;
        Minecraft mc = Minecraft.getMinecraft();
        if (s == null || mc.player == null || mc.world == null) return;
        if (++ticks % Math.max(1, c.updateTicks) != 0) return;
        if (s.items != null) countItems(mc, s, c);
        hudLines = hudText(mc, s, c);
        if (mc.isGamePaused() || c.markerStyle.equals("off")) return;
        if (System.currentTimeMillis() - s.timeMs > c.markerMinutes * 60_000L) return;
        if (mc.world.provider.getDimension() != s.dim) return;
        double dx = s.x - mc.player.posX, dy = s.y - mc.player.posY, dz = s.z - mc.player.posZ;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 3 && mc.player.isEntityAlive() && System.currentTimeMillis() - s.timeMs > 5000) s.reached = true;
        if (s.reached && c.markerUntilReached) return;
        if (dist > c.markerRange) return;
        double step = Math.max(0.25, c.markerSpacing);
        int rgb = c.palette().get(Palette.Slot.MARKER);
        if (c.markerStyle.equals("beam")) {
            for (double h = 0; h <= 32; h += step) add(mc, c, rgb, s.x, s.y + h, s.z);
        } else {
            double r = 0.8;
            int n = Math.max(6, (int) Math.ceil(2 * Math.PI * r / step));
            for (int i = 0; i < n; i++) {
                double a = 2 * Math.PI * i / n;
                add(mc, c, rgb, s.x + Math.cos(a) * r, s.y + 0.15, s.z + Math.sin(a) * r);
            }
            for (double h = 0.5; h <= 2.5; h += step) add(mc, c, rgb, s.x, s.y + h, s.z);
        }
    }

    /** 1.12 dust takes its color from the speed values and has one size. */
    private static void add(Minecraft mc, RecapConfig c, int rgb, double x, double y, double z) {
        String p = c.markerParticle;
        EnumParticleTypes t = p.equals("flame") ? EnumParticleTypes.FLAME : p.equals("end_rod") ? EnumParticleTypes.END_ROD
                : p.equals("happy_villager") ? EnumParticleTypes.VILLAGER_HAPPY : p.equals("heart") ? EnumParticleTypes.HEART
                : p.equals("portal") ? EnumParticleTypes.PORTAL : p.equals("crit") ? EnumParticleTypes.CRIT : EnumParticleTypes.REDSTONE;
        if (t == EnumParticleTypes.REDSTONE) {
            double r = Math.max(0.001, ((rgb >> 16) & 255) / 255.0), g = ((rgb >> 8) & 255) / 255.0, b = (rgb & 255) / 255.0;
            mc.world.spawnParticle(t, x, y, z, r, g, b);
        } else {
            mc.world.spawnParticle(t, x, y, z, 0, 0, 0);
        }
        particlesSpawned++;
    }

    static List<String> hudText(Minecraft mc, Spot s, RecapConfig c) {
        List<String> out = new ArrayList<String>();
        if (System.currentTimeMillis() - s.timeMs > c.hudMinutes * 60_000L) return out;
        String killer = s.killer.isEmpty() ? "Last death" : s.killer;
        String where;
        if (mc.world.provider.getDimension() != s.dim) {
            where = "in " + (s.dim == -1 ? "the Nether" : s.dim == 1 ? "the End" : s.dim == 0 ? "the Overworld" : "another dimension");
        } else {
            double dx = s.x - mc.player.posX, dz = s.z - mc.player.posZ;
            double deg = Math.toDegrees(Math.atan2(-dx, dz)) - mc.player.rotationYaw;
            double a = ((deg % 360) + 360) % 360;
            String[] arrows = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
            where = Math.round(Math.sqrt(dx * dx + dz * dz)) + " blocks " + arrows[(int) Math.round(a / 45) % 8];
        }
        String when = RecapText.ago(s.timeMs, System.currentTimeMillis());
        String left = c.hudShowItems && s.items != null ? s.items.text() : "";
        if (!left.isEmpty()) left = "Items: " + left;
        String coords = String.format(Locale.ROOT, "%d, %d, %d", (int) Math.floor(s.x), (int) Math.floor(s.y), (int) Math.floor(s.z));
        if (c.hudCompact) {
            StringBuilder b = new StringBuilder("☠");
            if (c.hudShowKiller) b.append(' ').append(killer);
            if (c.hudShowDistance) b.append(" - ").append(where);
            if (c.hudShowTime) b.append(" - ").append(when);
            if (!left.isEmpty()) b.append(" - ").append(left);
            if (c.hudShowCoords) b.append(" - ").append(coords);
            out.add(b.toString());
            return out;
        }
        out.add("☠ " + (c.hudShowKiller ? killer : "Last death"));
        if (c.hudShowDistance) out.add(where);
        if (c.hudShowTime) out.add(when);
        if (!left.isEmpty()) out.add(left);
        if (c.hudShowCoords) out.add(coords);
        return out;
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post e) {
        if (e.getType() != RenderGameOverlayEvent.ElementType.ALL) return;
        Minecraft mc = Minecraft.getMinecraft();
        RecapConfig c = DeathBreakdown112.config;
        if (!c.hudEnabled || mc.player == null || mc.currentScreen != null || mc.gameSettings.hideGUI || hudLines.isEmpty()) return;
        draw(mc.fontRenderer, hudLines, c, e.getResolution().getScaledWidth(), e.getResolution().getScaledHeight(), 0, 0);
        hudFrames++;
    }

    /** Also the settings screen's preview (ox, oy = where its little screen starts). */
    static void draw(FontRenderer font, List<String> lines, RecapConfig c, int screenW, int screenH, int ox, int oy) {
        Palette p = c.palette();
        int w = 0;
        for (String s : lines) w = Math.max(w, font.getStringWidth(s));
        int pad = 3, lh = 10, boxW = w + pad * 2, boxH = lines.size() * lh + pad * 2 - 2;
        float scale = Math.max(0.5F, Math.min(3F, c.hudScale / 100F));
        int sw = Math.round(boxW * scale), sh = Math.round(boxH * scale);
        int x = c.hudCorner.endsWith("right") ? screenW - sw - c.hudX : c.hudX;
        int y = c.hudCorner.startsWith("bottom") ? screenH - sh - c.hudY : c.hudY;
        x = Math.max(0, Math.min(screenW - sw, x));
        y = Math.max(0, Math.min(screenH - sh, y));
        GlStateManager.pushMatrix();
        GlStateManager.translate(ox + x, oy + y, 0);
        GlStateManager.scale(scale, scale, 1);
        if (c.hudBackground && c.hudOpacity > 0) Gui.drawRect(0, 0, boxW, boxH, Math.round(c.hudOpacity * 2.55F) << 24);
        for (int i = 0; i < lines.size(); i++) {
            font.drawStringWithShadow(lines.get(i), pad, pad + i * lh, i == 0 ? p.get(Palette.Slot.HUD_ACCENT) : p.get(Palette.Slot.HUD_TEXT));
        }
        GlStateManager.popMatrix();
    }
}
