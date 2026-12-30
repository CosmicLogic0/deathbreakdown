package com.cosmiclogic.deathbreakdown.legacy;

import com.cosmiclogic.deathbreakdown.core.ChartLayout;
import com.cosmiclogic.deathbreakdown.core.DeathNumbers;
import com.cosmiclogic.deathbreakdown.core.Palette;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

/** Your deaths as charts (1.13.0), for 1.12.2: what killed you, which kinds, the last 14 days, your times and records. */
public class StatsScreen112 extends GuiScreen {
    private static final int BACK = 100;
    private final GuiScreen parent;
    private final Palette pal = DeathBreakdown112.config.palette();
    private DeathNumbers.View view = DeathNumbers.View.KILLERS;

    StatsScreen112(GuiScreen parent) { this.parent = parent; }

    @Override
    public void initGui() {
        buttonList.clear();
        int n = DeathNumbers.View.values().length, w = Math.min(120, (width - 12 - 4 * (n - 1)) / n), x = width / 2 - (w * n + 4 * (n - 1)) / 2;
        for (DeathNumbers.View v : DeathNumbers.View.values()) {
            addButton(new GuiButton(v.ordinal(), x, 22, w, 20, v.title)).enabled = v != view;
            x += w + 4;
        }
        addButton(new GuiButton(BACK, width / 2 - 50, height - 26, 100, 20, "Back"));
    }

    void show(DeathNumbers.View v) {
        view = v;
        initGui();
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        drawDefaultBackground();
        drawCenteredString(fontRenderer, "Your death statistics", width / 2, 8, pal.get(Palette.Slot.TITLE));
        ChartLayout.Pen pen = new ChartLayout.Pen() {
            @Override public void fill(int x0, int y0, int x1, int y1, int argb) { drawRect(x0, y0, x1, y1, argb); }
            @Override public void text(String s, int x, int y, int rgb) { drawString(fontRenderer, s, x, y, rgb); }
            @Override public int width(String s) { return fontRenderer.getStringWidth(s); }
            @Override public String cut(String s, int max) { return fontRenderer.trimStringToWidth(s, max); }
        };
        ClientSelfTest112.barsDrawn = ChartLayout.draw(pen, ClientRecap112.stats, view, DeathBreakdown112.config.hearts, pal, width, 48, height - 32, System.currentTimeMillis());
        super.drawScreen(mx, my, pt);
    }

    @Override
    protected void actionPerformed(GuiButton b) {
        if (b.id == BACK) mc.displayGuiScreen(parent);
        else if (b.id < DeathNumbers.View.values().length) show(DeathNumbers.View.values()[b.id]);
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) mc.displayGuiScreen(parent);
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }
}
