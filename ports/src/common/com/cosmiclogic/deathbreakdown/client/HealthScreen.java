package com.cosmiclogic.deathbreakdown.client;

import com.cosmiclogic.deathbreakdown.DeathBreakdown;
import com.cosmiclogic.deathbreakdown.Txt;
import com.cosmiclogic.deathbreakdown.core.HealthGraph;
import com.cosmiclogic.deathbreakdown.core.HealthLine;
import com.cosmiclogic.deathbreakdown.core.Palette;
import com.cosmiclogic.deathbreakdown.core.Recap;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
//#if MC >= 26.1
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#elif MC >= 1.20
import net.minecraft.client.gui.GuiGraphics;
//#else
import com.mojang.blaze3d.vertex.PoseStack;
//#endif

import java.util.ArrayList;
import java.util.List;

/** How your health went up and down before you died (1.8.0): a graph with every hit and all healing. Hover for details. */
public class HealthScreen extends Screen {
    private final Screen parent;
    private final Recap recap;
    private final Palette pal = DeathBreakdown.config.palette();
    private List<String> sentence = new ArrayList<>();

    HealthScreen(Screen parent, Recap recap) {
        super(Txt.lit(com.cosmiclogic.deathbreakdown.core.RecapText.who(recap, "Your health before you died")));
        this.parent = parent;
        this.recap = recap;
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

    private void add(Button b) {
        //#if MC >= 1.17
        addRenderableWidget(b);
        //#else
        addButton(b);
        //#endif
    }

    @Override
    protected void init() {
        sentence = Draw.wrap(font, HealthLine.sentence(recap, DeathBreakdown.config.hearts), Math.max(120, width - 20));
        add(ClientRecap.button("Back", width / 2 - 50, height - 26, 100, 20, this::onClose));
    }

    private void draw(Draw g, int mx, int my) {
        g.centered(font, title.getString(), width / 2, 8, pal.get(Palette.Slot.TITLE));
        for (int i = 0; i < sentence.size(); i++) g.centered(font, sentence.get(i), width / 2, 22 + i * 10, pal.get(Palette.Slot.SUMMARY));
        int w = Math.min(width - 50, 420), left = (width - w) / 2 + 14;
        HealthGraph.Pen pen = new HealthGraph.Pen() {
            @Override public void fill(int x0, int y0, int x1, int y1, int argb) { g.fill(x0, y0, x1, y1, argb); }
            @Override public void text(String s, int x, int y, int rgb) { g.text(font, s, x, y, rgb); }
            @Override public int width(String s) { return font.width(s); }
        };
        List<String> tip = HealthGraph.draw(pen, recap, DeathBreakdown.config.hearts, pal, left, 32 + sentence.size() * 10,
                left + w - 10, height - 58, mx, my);
        ClientSelfTest.healthDrawn++;
        g.centered(font, HealthGraph.LEGEND, width / 2, height - 39, pal.get(Palette.Slot.MUTED));
        if (!tip.isEmpty()) {
            List<Component> lines = new ArrayList<>();
            for (String s : tip) lines.add(Txt.lit(s));
            g.tooltip(font, lines, mx, my);
        }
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
