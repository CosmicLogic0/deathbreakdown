package com.cosmiclogic.deathbreakdown.client;

import com.cosmiclogic.deathbreakdown.DeathBreakdown;
import com.cosmiclogic.deathbreakdown.Txt;
import com.cosmiclogic.deathbreakdown.core.ChartLayout;
import com.cosmiclogic.deathbreakdown.core.DeathNumbers;
import com.cosmiclogic.deathbreakdown.core.DeathStats;
import com.cosmiclogic.deathbreakdown.core.Palette;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
//#if MC >= 26.1
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#elif MC >= 1.20
import net.minecraft.client.gui.GuiGraphics;
//#else
import com.mojang.blaze3d.vertex.PoseStack;
//#endif

/** Your deaths as charts (1.13.0): what killed you, which kinds, the last 14 days, and your times and records. */
public class StatsScreen extends Screen {
    private final Screen parent;
    private final Palette pal = DeathBreakdown.config.palette();
    private DeathNumbers.View view = DeathNumbers.View.KILLERS;

    StatsScreen(Screen parent) {
        super(Txt.lit("Your death statistics"));
        this.parent = parent;
    }

    //#if MC >= 26.4
    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        draw(new Draw(g), g.mouseX(), g.mouseY());
    }
    //#elif MC >= 26.1
    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        super.extractRenderState(g, mx, my, pt);
        draw(new Draw(g), mx, my);
    }
    //#elif MC >= 1.20
    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        //#if MC < 1.20.2
        renderBackground(g);
        //#endif
        super.render(g, mx, my, pt);
        draw(new Draw(g), mx, my);
    }
    //#else
    @Override
    public void render(PoseStack pose, int mx, int my, float pt) {
        renderBackground(pose);
        super.render(pose, mx, my, pt);
        draw(new Draw(pose, this), mx, my);
    }
    //#endif

    private Button add(Button b) {
        //#if MC >= 1.17
        addRenderableWidget(b);
        //#else
        addButton(b);
        //#endif
        return b;
    }

    @Override
    protected void init() {
        int n = DeathNumbers.View.values().length, w = Math.min(120, (width - 12 - 4 * (n - 1)) / n), x = width / 2 - (w * n + 4 * (n - 1)) / 2;
        for (DeathNumbers.View v : DeathNumbers.View.values()) {
            add(ClientRecap.button(v.title, x, 22, w, 20, () -> show(v))).active = v != view;
            x += w + 4;
        }
        add(ClientRecap.button("Back", width / 2 - 50, height - 26, 100, 20, this::onClose));
    }

    void show(DeathNumbers.View v) {
        view = v;
        //#if MC >= 1.19
        rebuildWidgets();
        //#else
        init(minecraft, width, height);
        //#endif
    }

    private void draw(Draw g, int mx, int my) {
        g.centered(font, title.getString(), width / 2, 8, pal.get(Palette.Slot.TITLE));
        DeathStats.Counts c = ClientRecap.stats;
        ChartLayout.Pen pen = new ChartLayout.Pen() {
            @Override public void fill(int x0, int y0, int x1, int y1, int argb) { g.fill(x0, y0, x1, y1, argb); }
            @Override public void text(String s, int x, int y, int rgb) { g.text(font, s, x, y, rgb); }
            @Override public int width(String s) { return font.width(s); }
            @Override public String cut(String s, int max) { return font.plainSubstrByWidth(s, max); }
        };
        ClientSelfTest.barsDrawn = ChartLayout.draw(pen, c, view, DeathBreakdown.config.hearts, pal, width, 48, height - 32, System.currentTimeMillis());
    }

    @Override
    public void onClose() {
        ClientRecap.setScreen(minecraft, parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
