package com.cosmiclogic.deathbreakdown.legacy;

import com.cosmiclogic.deathbreakdown.core.DeathFilter;
import com.cosmiclogic.deathbreakdown.core.Gear;
import com.cosmiclogic.deathbreakdown.core.Hit;
import com.cosmiclogic.deathbreakdown.core.Palette;
import com.cosmiclogic.deathbreakdown.core.Recap;
import com.cosmiclogic.deathbreakdown.core.RecapConfig;
import com.cosmiclogic.deathbreakdown.core.RecapText;
import com.cosmiclogic.deathbreakdown.core.RecapText.Col;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The recap for 1.12.2 (same layout as every other version): one row per hit, oldest at the top, final blow
 * highlighted at the bottom, totals underneath. Hover a row for every detail; scroll for more rows; &lt; &gt; browse
 * your last few deaths; Copy puts it on the clipboard; Settings opens the options.
 */
public class RecapScreen112 extends GuiScreen {
    private static final int PAD = 8;
    private final int ROW_H;
    private static final int COPY = 1, SETTINGS = 2, DONE = 0, PREV = 3, NEXT = 4, FILTER = 5, ITEMS = 6, HEALTH = 7, SHARE_BUTTON = 8, LIST = 9;
    private static final String SKULL = "☠ ";

    private final GuiScreen parent;
    private final List<Recap> all;
    /** Only the deaths by this killer (1.5.0); null = all of them. */
    private final String cause;
    private final List<Recap> history;
    private final int index;
    private final Recap recap;
    private final List<Col> cols;
    private final boolean hearts;
    private final RecapConfig cfg;
    private final Palette pal;
    private final boolean compact;
    private int[] widths;
    private int tableX, tableW, visibleRows, scroll, top, legendY;
    private List<String> summary, legend;
    private String tip, count;
    private final List<Gear> gear;
    private final List<ItemStack> gearIcons = new ArrayList<ItemStack>();
    private int gearY, effectsY;
    private List<com.cosmiclogic.deathbreakdown.core.Effects.Piece> effects = new ArrayList<com.cosmiclogic.deathbreakdown.core.Effects.Piece>();
    private static final int GEAR_W = 20, GEAR_H = 22;
    private GuiButton copyButton, shareButton;
    /** The Share button asks first: 0 = not pressed, 1 = "To all?", 2 = shared. */
    private int shareStep;
    private static final String[] SHARE = {"Share", "To all?", "Shared!"};
    private long copiedAt;

    public RecapScreen112(GuiScreen parent, List<Recap> history, int index) {
        this(parent, history, null, index);
    }

    /** {@code index} counts within the deaths by {@code cause}. */
    RecapScreen112(GuiScreen parent, List<Recap> all, String cause, int index) {
        this.parent = parent;
        this.all = all;
        List<Recap> some = DeathFilter.by(all, cause);
        this.cause = some.isEmpty() ? null : cause;
        this.history = some.isEmpty() ? all : some;
        this.index = Math.max(0, Math.min(history.size() - 1, index));
        this.recap = history.get(this.index);
        RecapConfig c = DeathBreakdown112.config;
        this.cfg = c;
        this.pal = c.palette();
        this.compact = c.compact;
        this.ROW_H = compact ? 10 : 12;
        this.cols = RecapText.columns(c);
        this.hearts = c.hearts;
        this.gear = c.showGear && !compact ? recap.gear : new ArrayList<Gear>();
        for (Gear g : gear) gearIcons.add(ServerEvents112.icon(g));
    }

    private boolean showMessage() { return cfg.showDeathMessage && !compact; }

    private boolean showWhich() { return history.size() > 1 || cause != null || recap.foreign; }

    /** All deaths, then only those by each killer in turn, then all again (still showing the same death). */
    void nextFilter() {
        String next = DeathFilter.next(all, cause);
        int at = next == null ? all.indexOf(recap) : all.size() - 1; // the newest one by that killer
        mc.displayGuiScreen(new RecapScreen112(parent, all, next, at));
    }

    /** "Creeper 2" = only creepers, 2 deaths (for the client selftest). */
    String filterState() { return (cause == null ? "all" : cause) + " " + history.size(); }

    private int headerBottom() {
        int y = 20;
        if (showWhich()) y += 10;
        if (showMessage()) y += 10;
        return y + 2;
    }

    private List<String> wrap(String s, int max) {
        return fontRenderer.listFormattedStringToWidth(s == null ? "" : s, max);
    }

    @Override
    public void initGui() {
        ClientSelfTest112.sawRecapScreen = true;
        summary = cfg.showSummary ? wrap(RecapText.summary(recap, hearts), Math.max(200, width - 40)) : new ArrayList<String>();
        if (summary.size() > 2) summary = summary.subList(0, 2);
        tip = cfg.showTip && !compact ? RecapText.tip(recap, hearts) : "";
        count = cfg.showDeathCount && !compact ? fontRenderer.trimStringToWidth(RecapText.countLine(recap), width - 10) : "";
        legend = new ArrayList<String>();
        final int legendMax = Math.max(120, width - 20);
        if (cfg.showLegend && !compact) for (String l : RecapText.legendLines(new RecapText.Width() {
            @Override public int of(String s) { return fontRenderer.getStringWidth(s); }
        }, legendMax)) legend.addAll(wrap(l, legendMax));
        int y0 = headerBottom();
        gearY = y0 + summary.size() * 10 + (tip.isEmpty() ? 0 : 10) + (count.isEmpty() ? 0 : 10) + 1;
        effects = cfg.showEffects && !compact ? com.cosmiclogic.deathbreakdown.core.Effects.row(recap, new RecapText.Width() {
            @Override public int of(String s) { return fontRenderer.getStringWidth(s); }
        }, width - 10) : new ArrayList<com.cosmiclogic.deathbreakdown.core.Effects.Piece>();
        effectsY = gearY - 1; // 1.9.0: between the death count and the gear
        if (!effects.isEmpty()) gearY += 11;
        top = gearY + (gear.isEmpty() ? 0 : GEAR_H) + 7;

        widths = new int[cols.size()];
        for (int i = 0; i < cols.size(); i++) {
            Col c = cols.get(i);
            int w = fontRenderer.getStringWidth(c.title);
            for (Hit h : recap.hits) w = Math.max(w, fontRenderer.getStringWidth(RecapText.cell(c, h, recap, hearts)));
            w = Math.max(w, fontRenderer.getStringWidth(total(c)));
            if (c == Col.SOURCE) w += fontRenderer.getStringWidth(SKULL);
            widths[i] = Math.min(w, c == Col.SOURCE ? 160 : 90);
        }
        tableW = PAD;
        for (int w : widths) tableW += w + PAD;
        int over = tableW - (width - 8);
        int src = cols.indexOf(Col.SOURCE);
        if (over > 0 && src >= 0) {
            int cut = Math.min(over, widths[src] - 40);
            widths[src] -= cut;
            tableW -= cut;
        }
        tableX = Math.max(4, (width - tableW) / 2);
        legendY = height - 32 - legend.size() * 10;
        int bottom = legendY - 6 - ROW_H;
        visibleRows = Math.max(1, (bottom - (top + ROW_H + 2)) / ROW_H - 1);
        scroll = Math.max(0, recap.hits.size() - visibleRows);

        boolean items = cfg.showDrops && (!recap.drops.isEmpty() || recap.level > 0);
        boolean health = cfg.showHealth && recap.health.size() > 1;
        boolean share = ClientRecap112.canShare(recap);
        int gap = 4, n = 3 + (items ? 1 : 0) + (health ? 1 : 0) + (share ? 1 : 0), bw = Math.min(74, (width - 8 - gap * (n - 1)) / n), bx = width / 2 - (bw * n + gap * (n - 1)) / 2, by = height - 26;
        if (items) {
            buttonList.add(new GuiButton(ITEMS, bx, by, bw, 20, "Items (" + recap.dropCount() + ")"));
            bx += bw + gap;
        }
        if (health) {
            buttonList.add(new GuiButton(HEALTH, bx, by, bw, 20, "Health"));
            bx += bw + gap;
        }
        shareButton = share ? new GuiButton(SHARE_BUTTON, bx, by, bw, 20, SHARE[shareStep]) : null;
        if (share) {
            buttonList.add(shareButton);
            bx += bw + gap;
        }
        copyButton = new GuiButton(COPY, bx, by, bw, 20, "Copy");
        buttonList.add(copyButton);
        buttonList.add(new GuiButton(SETTINGS, bx + bw + gap, by, bw, 20, "Settings"));
        buttonList.add(new GuiButton(DONE, bx + (bw + gap) * 2, by, bw, 20, "Done"));
        if (history.size() > 1) {
            if (index > 0) buttonList.add(new GuiButton(PREV, 6, 4, 20, 20, "<"));
            if (index < history.size() - 1) buttonList.add(new GuiButton(NEXT, width - 26, 4, 20, 20, ">"));
        }
        if (!recap.foreign && !(parent instanceof DeathListScreen112) && (all.size() > 1 || ClientRecap112.canPin())) { // 1.12.0
            buttonList.add(new GuiButton(LIST, width - 30 - 40, 4, 40, 20, "List"));
        }
        if (DeathFilter.causes(all).size() > 1) {
            int fw = Math.max(50, Math.min(120, width / 2 - 80));
            String label = cause == null ? "All deaths" : "Only: " + cause;
            if (fontRenderer.getStringWidth(label) > fw - 8) label = fontRenderer.trimStringToWidth(label, fw - 8 - fontRenderer.getStringWidth("...")) + "...";
            buttonList.add(new GuiButton(FILTER, 28, 4, fw, 20, label));
        }
    }

    /** 1.11.0: the first press asks, the second one shows this death to everyone. */
    void pressShare() {
        if (shareButton == null || shareStep == 2) return;
        shareStep++;
        shareButton.displayString = SHARE[shareStep];
        if (shareStep == 2) mc.player.sendChatMessage("/deathbreakdown share @" + recap.timeMs);
    }

    /** 1.7.0: everything you dropped. */
    void openItems() { mc.displayGuiScreen(new DropsScreen112(this, recap)); }

    /** 1.8.0: how your health went up and down. */
    void openHealth() { mc.displayGuiScreen(new HealthScreen112(this, recap)); }

    private String total(Col c) {
        switch (c) {
            case SOURCE: return "Total";
            case DAMAGE: return RecapText.amount(recap.totalRaw(), hearts);
            case ARMOR: return recap.totalArmor() > 0.005F ? "-" + RecapText.amount(recap.totalArmor(), hearts) : "";
            case ENCHANTS: return recap.totalEnchants() > 0.005F ? "-" + RecapText.amount(recap.totalEnchants(), hearts) : "";
            case OTHER: return recap.totalOther() > 0.005F ? "-" + RecapText.amount(recap.totalOther(), hearts) : "";
            default: return "";
        }
    }

    @Override
    public void updateScreen() {
        if (copiedAt != 0 && System.currentTimeMillis() - copiedAt > 2000) {
            copyButton.displayString = "Copy";
            copiedAt = 0;
        }
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        drawDefaultBackground();
        drawCenteredString(fontRenderer, DeathBreakdown112.NAME, width / 2, 8, pal.get(Palette.Slot.TITLE));
        int hy = 20;
        if (showWhich()) {
            if (cause != null) ClientSelfTest112.filterDrawn++;
            drawCenteredString(fontRenderer, recap.foreign ? RecapText.whose(recap) + " - " + RecapText.ago(recap.timeMs, System.currentTimeMillis()) : "Death " + (history.size() - index) + " of " + history.size() + (cause == null ? "" : " by " + cause) + " - "
                    + RecapText.ago(recap.timeMs, System.currentTimeMillis()) + (recap.pinned ? " - pinned" : ""), width / 2, hy, pal.get(Palette.Slot.MUTED));
            hy += 10;
        }
        if (showMessage()) drawCenteredString(fontRenderer, recap.deathMessage, width / 2, hy, pal.get(Palette.Slot.INFO));
        int y0 = headerBottom();
        for (int i = 0; i < summary.size(); i++) drawCenteredString(fontRenderer, summary.get(i), width / 2, y0 + i * 10, pal.get(Palette.Slot.SUMMARY));
        if (!tip.isEmpty()) drawCenteredString(fontRenderer, tip, width / 2, y0 + summary.size() * 10, pal.get(Palette.Slot.TIP));
        if (!count.isEmpty()) {
            drawCenteredString(fontRenderer, count, width / 2, effectsY - 10, pal.get(Palette.Slot.INFO));
            ClientSelfTest112.countDrawn++;
        }

        int gearHovered = drawGear(mx, my), effectHovered = -1;
        for (int i = 0; i < effects.size(); i++) {
            com.cosmiclogic.deathbreakdown.core.Effects.Piece e = effects.get(i);
            int x = width / 2 + e.x;
            drawString(fontRenderer, e.text, x, effectsY, com.cosmiclogic.deathbreakdown.core.Effects.color(e.kind, pal));
            if (mx >= x && mx < x + e.width && my >= effectsY - 1 && my < effectsY + 10) effectHovered = i;
            ClientSelfTest112.effectsDrawn++;
        }
        int y = top;
        if (cfg.panelOpacity > 0) drawRect(tableX - 6, y - 6, tableX + tableW + 6, legendY - 2, Math.round(cfg.panelOpacity * 2.55F) << 24);
        drawRect(tableX - 2, y - 2, tableX + tableW + 2, y + ROW_H - 2, 0x60000000);
        String[] head = new String[cols.size()];
        int[] grey = new int[cols.size()];
        for (int i = 0; i < cols.size(); i++) { head[i] = cols.get(i).title; grey[i] = pal.get(Palette.Slot.HEADER); }
        drawRow(y, head, grey, false);
        y += ROW_H + 2;

        int hovered = -1;
        int end = Math.min(recap.hits.size(), scroll + visibleRows);
        for (int k = scroll; k < end; k++) {
            Hit h = recap.hits.get(k);
            int bg = h.finalBlow ? 0x55000000 | pal.get(Palette.Slot.FINAL_ROW) : !cfg.stripes ? 0 : ((k & 1) == 0 ? 0x30000000 : 0x18FFFFFF);
            if (bg != 0) drawRect(tableX - 2, y - 2, tableX + tableW + 2, y + ROW_H - 2, bg);
            if (mx >= tableX && mx <= tableX + tableW && my >= y - 2 && my < y + ROW_H - 2) {
                hovered = k;
                drawRect(tableX - 2, y - 2, tableX + tableW + 2, y + ROW_H - 2, 0x22FFFFFF);
            }
            String[] cells = new String[cols.size()];
            int[] colors = new int[cols.size()];
            for (int i = 0; i < cols.size(); i++) {
                cells[i] = RecapText.cell(cols.get(i), h, recap, hearts);
                colors[i] = RecapText.color(cols.get(i), h, pal);
            }
            drawRow(y, cells, colors, h.finalBlow);
            y += ROW_H;
        }
        if (recap.hits.size() > visibleRows) {
            drawString(fontRenderer, (scroll + 1) + "-" + end + " of " + recap.hits.size() + " (scroll)", tableX, y + 1, pal.get(Palette.Slot.MUTED));
            y += ROW_H;
        }
        drawRect(tableX - 2, y, tableX + tableW + 2, y + 1, 0x80FFFFFF);
        y += 3;
        String[] totals = new String[cols.size()];
        int[] white = new int[cols.size()];
        for (int i = 0; i < cols.size(); i++) { totals[i] = total(cols.get(i)); white[i] = pal.get(Palette.Slot.TOTAL); }
        drawRow(y, totals, white, false);

        for (int i = 0; i < legend.size(); i++) drawCenteredString(fontRenderer, legend.get(i), width / 2, legendY + i * 10, pal.get(Palette.Slot.MUTED));

        super.drawScreen(mx, my, pt);

        if (hovered >= 0) drawHoveringText(RecapText.details(recap.hits.get(hovered), recap, hearts), mx, my);
        else if (gearHovered >= 0) drawHoveringText(gear.get(gearHovered).lines(), mx, my);
        else if (effectHovered >= 0) drawHoveringText(effects.get(effectHovered).tip, mx, my);
    }

    /** The row of gear icons with a durability bar under each; returns the one the mouse is on, or -1. */
    private int drawGear(int mx, int my) {
        int hovered = -1, x = (width - gear.size() * GEAR_W) / 2;
        for (int i = 0; i < gear.size(); i++, x += GEAR_W) {
            Gear it = gear.get(i);
            boolean over = mx >= x && mx < x + GEAR_W && my >= gearY && my < gearY + GEAR_H;
            if (over) hovered = i;
            drawRect(x + 1, gearY, x + 19, gearY + 20, over ? 0x60FFFFFF : 0x50000000);
            ItemStack icon = gearIcons.get(i);
            if (icon.isEmpty()) drawCenteredString(fontRenderer, "?", x + 10, gearY + 5, pal.get(Palette.Slot.MUTED));
            else {
                RenderHelper.enableGUIStandardItemLighting();
                itemRender.renderItemAndEffectIntoGUI(icon, x + 2, gearY + 1);
                RenderHelper.disableStandardItemLighting();
            }
            if (it.maxDamage > 0 && it.damage > 0) {
                float left = it.usesLeft() / (float) it.maxDamage;
                drawRect(x + 2, gearY + 18, x + 18, gearY + 19, 0xFF000000);
                drawRect(x + 2, gearY + 18, x + 2 + Math.max(1, Math.round(16 * left)), gearY + 19,
                        0xFF000000 | (left > 0.5F ? 0x55FF55 : left > 0.2F ? 0xFFAA00 : 0xFF5555));
            }
            ClientSelfTest112.gearDrawn++;
        }
        return hovered;
    }

    private void drawRow(int y, String[] text, int[] color, boolean finalBlow) {
        int x = tableX + PAD / 2;
        for (int i = 0; i < cols.size(); i++) {
            Col c = cols.get(i);
            String s = text[i] == null ? "" : text[i];
            if (finalBlow && c == Col.SOURCE) s = SKULL + s;
            if (fontRenderer.getStringWidth(s) > widths[i]) s = fontRenderer.trimStringToWidth(s, Math.max(0, widths[i] - fontRenderer.getStringWidth("..."))) + "...";
            boolean right = c != Col.SOURCE && c != Col.TYPE;
            int dx = right ? x + widths[i] - fontRenderer.getStringWidth(s) : x;
            drawString(fontRenderer, s, dx, y, color[i]);
            x += widths[i] + PAD;
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int d = Mouse.getEventDWheel();
        if (d != 0) {
            int max = Math.max(0, recap.hits.size() - visibleRows);
            scroll = Math.max(0, Math.min(max, scroll - Integer.signum(d)));
        }
    }

    @Override
    protected void actionPerformed(GuiButton b) {
        switch (b.id) {
            case DONE: close(); break;
            case COPY:
                setClipboardString(RecapText.plainText(recap, hearts));
                copyButton.displayString = "Copied!";
                copiedAt = System.currentTimeMillis();
                break;
            case SETTINGS: mc.displayGuiScreen(new ConfigScreen112(this)); break;
            case PREV: mc.displayGuiScreen(new RecapScreen112(parent, all, cause, index - 1)); break;
            case NEXT: mc.displayGuiScreen(new RecapScreen112(parent, all, cause, index + 1)); break;
            case FILTER: nextFilter(); break;
            case ITEMS: openItems(); break;
            case HEALTH: openHealth(); break;
            case SHARE_BUTTON: pressShare(); break;
            case LIST: ClientRecap112.openList(this); break;
            default: break;
        }
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (key == Keyboard.KEY_ESCAPE || (ClientRecap112.OPEN_KEY != null && key == ClientRecap112.OPEN_KEY.getKeyCode())) {
            close();
            return;
        }
        super.keyTyped(c, key);
    }

    private void close() {
        mc.displayGuiScreen(parent);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
