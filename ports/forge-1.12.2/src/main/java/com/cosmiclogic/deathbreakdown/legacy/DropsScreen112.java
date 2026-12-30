package com.cosmiclogic.deathbreakdown.legacy;

import com.cosmiclogic.deathbreakdown.core.Drop;
import com.cosmiclogic.deathbreakdown.core.Palette;
import com.cosmiclogic.deathbreakdown.core.Recap;
import com.cosmiclogic.deathbreakdown.core.RecapText;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Everything you dropped when you died (1.7.0), for 1.12.2: icon, how many, name. Hover for enchantments and durability. */
public class DropsScreen112 extends GuiScreen {
    private static final int ROW = 20, TOP = 36;
    private final GuiScreen parent;
    private final Recap recap;
    private final Palette pal = DeathBreakdown112.config.palette();
    private final List<ItemStack> icons = new ArrayList<ItemStack>();
    private int columns, colW, left, visible, scroll;

    DropsScreen112(GuiScreen parent, Recap recap) {
        this.parent = parent;
        this.recap = recap;
        for (Drop d : recap.drops) icons.add(ServerEvents112.icon(d.item));
    }

    @Override
    public void initGui() {
        columns = Math.max(1, Math.min(3, Math.min(recap.drops.size(), (width - 20) / 150)));
        colW = Math.min(200, (width - 20) / columns);
        left = (width - colW * columns) / 2;
        visible = Math.max(1, (height - 34 - TOP) / ROW);
        scrollBy(0);
        buttonList.add(new GuiButton(0, width / 2 - 50, height - 26, 100, 20, "Back"));
    }

    private int rows() { return (recap.drops.size() + columns - 1) / columns; }

    private void scrollBy(int down) {
        scroll = Math.max(0, Math.min(Math.max(0, rows() - visible), scroll + down));
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        drawDefaultBackground();
        drawCenteredString(fontRenderer, com.cosmiclogic.deathbreakdown.core.RecapText.who(recap, "Items you dropped"), width / 2, 8, pal.get(Palette.Slot.TITLE));
        drawCenteredString(fontRenderer, RecapText.dropsTitle(recap) + (rows() > visible ? " (scroll)" : ""), width / 2, 20, pal.get(Palette.Slot.INFO));
        String time = Extras112.itemsLeft(recap);
        if (!time.isEmpty()) drawString(fontRenderer, time, width - 6 - fontRenderer.getStringWidth(time), 8, pal.get(Palette.Slot.TIP));
        Drop hovered = null;
        int end = Math.min(recap.drops.size(), (scroll + visible) * columns);
        for (int i = scroll * columns; i < end; i++) {
            Drop d = recap.drops.get(i);
            int x = left + (i % columns) * colW, y = TOP + (i / columns - scroll) * ROW;
            boolean over = mx >= x && mx < x + colW - 4 && my >= y && my < y + ROW - 2;
            if (over) hovered = d;
            drawRect(x, y, x + colW - 4, y + ROW - 2, over ? 0x60FFFFFF : 0x50000000);
            ItemStack icon = icons.get(i);
            if (icon.isEmpty()) drawCenteredString(fontRenderer, "?", x + 9, y + 5, pal.get(Palette.Slot.MUTED));
            else {
                RenderHelper.enableGUIStandardItemLighting();
                itemRender.renderItemAndEffectIntoGUI(icon, x + 1, y + 1);
                RenderHelper.disableStandardItemLighting();
            }
            String s = d.label();
            int max = colW - 28;
            if (fontRenderer.getStringWidth(s) > max) s = fontRenderer.trimStringToWidth(s, max - fontRenderer.getStringWidth("...")) + "...";
            drawString(fontRenderer, s, x + 21, y + 5, pal.get(d.gone ? Palette.Slot.MUTED : d.item.enchants.isEmpty() ? Palette.Slot.SUMMARY : Palette.Slot.ENCHANTS));
            ClientSelfTest112.dropsDrawn++;
        }
        super.drawScreen(mx, my, pt);
        if (hovered != null) drawHoveringText(hovered.lines(), mx, my);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) scrollBy(wheel > 0 ? -1 : 1);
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
