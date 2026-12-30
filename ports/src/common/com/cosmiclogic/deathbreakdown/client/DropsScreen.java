package com.cosmiclogic.deathbreakdown.client;

import com.cosmiclogic.deathbreakdown.DeathBreakdown;
import com.cosmiclogic.deathbreakdown.GearReader;
import com.cosmiclogic.deathbreakdown.Txt;
import com.cosmiclogic.deathbreakdown.core.Drop;
import com.cosmiclogic.deathbreakdown.core.Palette;
import com.cosmiclogic.deathbreakdown.core.Recap;
import com.cosmiclogic.deathbreakdown.core.RecapText;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
//#if MC >= 26.1
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#elif MC >= 1.20
import net.minecraft.client.gui.GuiGraphics;
//#else
import com.mojang.blaze3d.vertex.PoseStack;
//#endif

import java.util.ArrayList;
import java.util.List;

/** Everything you dropped when you died (1.7.0): icon, how many, name. Hover for enchantments and durability. */
public class DropsScreen extends Screen {
    private static final int ROW = 20, TOP = 36;
    private final Screen parent;
    private final Recap recap;
    private final Palette pal = DeathBreakdown.config.palette();
    private final List<ItemStack> icons = new ArrayList<>();
    private int columns, colW, left, visible, scroll;

    DropsScreen(Screen parent, Recap recap) {
        super(Txt.lit(com.cosmiclogic.deathbreakdown.core.RecapText.who(recap, "Items you dropped")));
        this.parent = parent;
        this.recap = recap;
        for (Drop d : recap.drops) icons.add(GearReader.icon(d.item));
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
        columns = Math.max(1, Math.min(3, Math.min(recap.drops.size(), (width - 20) / 150)));
        colW = Math.min(200, (width - 20) / columns);
        left = (width - colW * columns) / 2;
        visible = Math.max(1, (height - 34 - TOP) / ROW);
        scrollBy(0);
        add(ClientRecap.button("Back", width / 2 - 50, height - 26, 100, 20, this::onClose));
    }

    private int rows() { return (recap.drops.size() + columns - 1) / columns; }

    private void draw(Draw g, int mx, int my) {
        g.centered(font, title.getString(), width / 2, 8, pal.get(Palette.Slot.TITLE));
        g.centered(font, RecapText.dropsTitle(recap) + (rows() > visible ? " (scroll)" : ""), width / 2, 20, pal.get(Palette.Slot.INFO));
        String time = ClientMarker.itemsLeft(recap);
        if (!time.isEmpty()) g.text(font, time, width - 6 - font.width(time), 8, pal.get(Palette.Slot.TIP));
        Drop hovered = null;
        int end = Math.min(recap.drops.size(), (scroll + visible) * columns);
        for (int i = scroll * columns; i < end; i++) {
            Drop d = recap.drops.get(i);
            int x = left + (i % columns) * colW, y = TOP + (i / columns - scroll) * ROW;
            boolean over = mx >= x && mx < x + colW - 4 && my >= y && my < y + ROW - 2;
            if (over) hovered = d;
            g.fill(x, y, x + colW - 4, y + ROW - 2, over ? 0x60FFFFFF : 0x50000000);
            ItemStack icon = icons.get(i);
            if (icon.isEmpty()) g.centered(font, "?", x + 9, y + 5, pal.get(Palette.Slot.MUTED));
            else g.item(icon, x + 1, y + 1);
            String s = d.label();
            int max = colW - 28;
            if (font.width(s) > max) s = font.plainSubstrByWidth(s, max - font.width("...")) + "...";
            g.text(font, s, x + 21, y + 5, pal.get(d.gone ? Palette.Slot.MUTED : d.item.enchants.isEmpty() ? Palette.Slot.SUMMARY : Palette.Slot.ENCHANTS));
            ClientSelfTest.dropsDrawn++;
        }
        if (hovered != null) {
            List<Component> lines = new ArrayList<>();
            for (String s : hovered.lines()) lines.add(Txt.lit(s));
            g.tooltip(font, lines, mx, my);
        }
    }

    //#if MC >= 1.20.2
    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scrollBy(sy);
        return true;
    }
    //#else
    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        scrollBy(delta);
        return true;
    }
    //#endif

    private void scrollBy(double amount) {
        scroll = Math.max(0, Math.min(Math.max(0, rows() - visible), scroll - (int) Math.signum(amount)));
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
