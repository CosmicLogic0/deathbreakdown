package com.cosmiclogic.deathbreakdown.legacy;

import com.cosmiclogic.deathbreakdown.core.HealthGraph;
import com.cosmiclogic.deathbreakdown.core.HealthLine;
import com.cosmiclogic.deathbreakdown.core.Palette;
import com.cosmiclogic.deathbreakdown.core.Recap;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;

/** How your health went up and down before you died (1.8.0), for 1.12.2: the same graph as on newer versions. */
public class HealthScreen112 extends GuiScreen {
    private final GuiScreen parent;
    private final Recap recap;
    private final Palette pal = DeathBreakdown112.config.palette();
    private List<String> sentence = new ArrayList<String>();

    HealthScreen112(GuiScreen parent, Recap recap) {
        this.parent = parent;
        this.recap = recap;
    }

    @Override
    public void initGui() {
        sentence = fontRenderer.listFormattedStringToWidth(HealthLine.sentence(recap, DeathBreakdown112.config.hearts), Math.max(120, width - 20));
        buttonList.add(new GuiButton(0, width / 2 - 50, height - 26, 100, 20, "Back"));
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        drawDefaultBackground();
        drawCenteredString(fontRenderer, com.cosmiclogic.deathbreakdown.core.RecapText.who(recap, "Your health before you died"), width / 2, 8, pal.get(Palette.Slot.TITLE));
        for (int i = 0; i < sentence.size(); i++) drawCenteredString(fontRenderer, sentence.get(i), width / 2, 22 + i * 10, pal.get(Palette.Slot.SUMMARY));
        int w = Math.min(width - 50, 420), left = (width - w) / 2 + 14;
        HealthGraph.Pen pen = new HealthGraph.Pen() {
            @Override public void fill(int x0, int y0, int x1, int y1, int argb) { drawRect(x0, y0, x1, y1, argb); }
            @Override public void text(String s, int x, int y, int rgb) { drawString(fontRenderer, s, x, y, rgb); }
            @Override public int width(String s) { return fontRenderer.getStringWidth(s); }
        };
        List<String> tip = HealthGraph.draw(pen, recap, DeathBreakdown112.config.hearts, pal, left, 32 + sentence.size() * 10,
                left + w - 10, height - 58, mx, my);
        ClientSelfTest112.healthDrawn++;
        drawCenteredString(fontRenderer, HealthGraph.LEGEND, width / 2, height - 39, pal.get(Palette.Slot.MUTED));
        super.drawScreen(mx, my, pt);
        if (!tip.isEmpty()) drawHoveringText(tip, mx, my);
    }

    @Override
    protected void actionPerformed(GuiButton b) { mc.displayGuiScreen(parent); }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) mc.displayGuiScreen(parent);
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }
}
