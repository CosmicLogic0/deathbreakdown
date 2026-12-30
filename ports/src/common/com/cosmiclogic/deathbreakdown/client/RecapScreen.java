package com.cosmiclogic.deathbreakdown.client;

import com.cosmiclogic.deathbreakdown.DeathBreakdown;
import com.cosmiclogic.deathbreakdown.GearReader;
import com.cosmiclogic.deathbreakdown.Txt;
import com.cosmiclogic.deathbreakdown.core.DeathFilter;
import com.cosmiclogic.deathbreakdown.core.Gear;
import com.cosmiclogic.deathbreakdown.core.Hit;
import com.cosmiclogic.deathbreakdown.core.Palette;
import com.cosmiclogic.deathbreakdown.core.Recap;
import com.cosmiclogic.deathbreakdown.core.RecapConfig;
import com.cosmiclogic.deathbreakdown.core.RecapText;
import com.cosmiclogic.deathbreakdown.core.RecapText.Col;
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
//#if MC >= 1.21.9
import net.minecraft.client.input.KeyEvent;
//#endif

import java.util.ArrayList;
import java.util.List;

/**
 * The recap: one row per hit, oldest at the top, final blow highlighted at the bottom, totals underneath.
 * Above the table: the armor and items you had on (hover for enchantments and durability).
 * Hover a row for every detail. Scroll if there are more rows than fit. &lt; and &gt; browse your last few deaths,
 * the button next to them shows only the deaths by one killer;
 * Copy puts the recap on the clipboard as text; Settings opens the options.
 */
public class RecapScreen extends Screen {
    private static final int PAD = 8;
    private final int ROW_H;
    private static final String SKULL = "☠ ";

    private final Screen parent;
    private final List<Recap> all;
    /** Only the deaths by this killer (1.5.0); null = all of them. */
    private final String cause;
    private final List<Recap> history;
    private final int index; // into history, newest = size - 1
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
    private final List<ItemStack> gearIcons = new ArrayList<>();
    private int gearY, effectsY;
    private List<com.cosmiclogic.deathbreakdown.core.Effects.Piece> effects = new ArrayList<>();
    private static final int GEAR_W = 20, GEAR_H = 22;
    private Button copyButton, shareButton;
    private long copiedAt;
    /** The Share button asks first: 0 = not pressed, 1 = "To all?", 2 = shared. */
    private int shareStep;

    public RecapScreen(Screen parent, List<Recap> history, int index) {
        this(parent, history, null, index);
    }

    /** {@code index} counts within the deaths by {@code cause}. */
    RecapScreen(Screen parent, List<Recap> all, String cause, int index) {
        super(Txt.lit(DeathBreakdown.NAME));
        this.parent = parent;
        this.all = all;
        List<Recap> some = DeathFilter.by(all, cause);
        this.cause = some.isEmpty() ? null : cause;
        this.history = some.isEmpty() ? all : some;
        this.index = Math.max(0, Math.min(history.size() - 1, index));
        this.recap = history.get(this.index);
        RecapConfig c = DeathBreakdown.config;
        this.cfg = c;
        this.pal = c.palette();
        this.compact = c.compact;
        this.ROW_H = compact ? 10 : 12;
        this.cols = RecapText.columns(c);
        this.hearts = c.hearts;
        this.gear = c.showGear && !compact ? recap.gear : new ArrayList<>();
        for (Gear g : gear) gearIcons.add(GearReader.icon(g));
    }

    private boolean showMessage() { return cfg.showDeathMessage && !compact; }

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
        ClientSelfTest.sawRecapScreen = true;
        summary = cfg.showSummary ? Draw.wrap(font, RecapText.summary(recap, hearts), Math.max(200, width - 40)) : new ArrayList<>();
        if (summary.size() > 2) summary = summary.subList(0, 2);
        tip = cfg.showTip && !compact ? RecapText.tip(recap, hearts) : "";
        count = cfg.showDeathCount && !compact ? RecapText.countLine(recap) : "";
        if (font.width(count) > width - 10) count = font.plainSubstrByWidth(count, width - 10);
        legend = new ArrayList<>();
        int legendMax = Math.max(120, width - 20);
        if (cfg.showLegend && !compact) for (String l : RecapText.legendLines(font::width, legendMax)) legend.addAll(Draw.wrap(font, l, legendMax));
        int y0 = headerBottom();
        gearY = y0 + summary.size() * 10 + (tip.isEmpty() ? 0 : 10) + (count.isEmpty() ? 0 : 10) + 1;
        effects = cfg.showEffects && !compact ? com.cosmiclogic.deathbreakdown.core.Effects.row(recap, font::width, width - 10) : new ArrayList<>();
        effectsY = gearY - 1; // 1.9.0: between the death count and the gear
        if (!effects.isEmpty()) gearY += 11;
        top = gearY + (gear.isEmpty() ? 0 : GEAR_H) + 7;

        widths = new int[cols.size()];
        for (int i = 0; i < cols.size(); i++) {
            Col c = cols.get(i);
            int w = font.width(c.title);
            for (Hit h : recap.hits) w = Math.max(w, font.width(RecapText.cell(c, h, recap, hearts)));
            w = Math.max(w, font.width(total(c)));
            if (c == Col.SOURCE) w += font.width(SKULL);
            widths[i] = Math.min(w, c == Col.SOURCE ? 160 : 90);
        }
        tableW = PAD;
        for (int w : widths) tableW += w + PAD;
        // Small window or big GUI scale: shrink the "Hit by" column (long names get "...") so the table fits.
        int over = tableW - (width - 8);
        int src = cols.indexOf(Col.SOURCE);
        if (over > 0 && src >= 0) {
            int cut = Math.min(over, widths[src] - 40);
            widths[src] -= cut;
            tableW -= cut;
        }
        tableX = Math.max(4, (width - tableW) / 2);
        legendY = height - 32 - legend.size() * 10;
        int bottom = legendY - 6 - ROW_H; // room for the totals row
        visibleRows = Math.max(1, (bottom - (top + ROW_H + 2)) / ROW_H - 1);
        scroll = Math.max(0, recap.hits.size() - visibleRows); // start at the bottom so the final blow is visible

        boolean items = cfg.showDrops && (!recap.drops.isEmpty() || recap.level > 0);
        boolean health = cfg.showHealth && recap.health.size() > 1;
        boolean share = ClientRecap.canShare(recap);
        int gap = 4, n = 3 + (items ? 1 : 0) + (health ? 1 : 0) + (share ? 1 : 0), bw = Math.min(74, (width - 8 - gap * (n - 1)) / n), bx = width / 2 - (bw * n + gap * (n - 1)) / 2, by = height - 26;
        if (items) {
            add(ClientRecap.button("Items (" + recap.dropCount() + ")", bx, by, bw, 20, this::openItems));
            bx += bw + gap;
        }
        if (health) {
            add(ClientRecap.button("Health", bx, by, bw, 20, this::openHealth));
            bx += bw + gap;
        }
        shareButton = share ? ClientRecap.button(SHARE[shareStep], bx, by, bw, 20, this::pressShare) : null;
        if (share) {
            add(shareButton);
            bx += bw + gap;
        }
        copyButton = ClientRecap.button("Copy", bx, by, bw, 20, this::copy);
        add(copyButton);
        add(ClientRecap.button("Settings", bx + bw + gap, by, bw, 20,
                () -> ClientRecap.setScreen(minecraft, new ConfigScreen(this))));
        add(ClientRecap.button("Done", bx + (bw + gap) * 2, by, bw, 20, this::onClose));
        if (history.size() > 1) {
            if (index > 0) add(ClientRecap.button("<", 6, 4, 20, 20, () -> go(index - 1)));
            if (index < history.size() - 1) add(ClientRecap.button(">", width - 26, 4, 20, 20, () -> go(index + 1)));
        }
        if (!recap.foreign && !(parent instanceof DeathListScreen) && (all.size() > 1 || ClientRecap.canPin())) { // 1.12.0
            add(ClientRecap.button("List", width - 30 - 40, 4, 40, 20, () -> ClientRecap.openList(this)));
        }
        if (DeathFilter.causes(all).size() > 1) {
            int fw = Math.max(50, Math.min(120, width / 2 - 80));
            String label = cause == null ? "All deaths" : "Only: " + cause;
            if (font.width(label) > fw - 8) label = font.plainSubstrByWidth(label, fw - 8 - font.width("...")) + "...";
            add(ClientRecap.button(label, 28, 4, fw, 20, this::nextFilter));
        }
    }

    private static final String[] SHARE = {"Share", "To all?", "Shared!"};

    /** 1.11.0: the first press asks, the second one shows this death to everyone. */
    void pressShare() {
        if (shareButton == null || shareStep == 2) return;
        shareStep++;
        shareButton.setMessage(Txt.lit(SHARE[shareStep]));
        if (shareStep == 2) ClientRecap.command(minecraft, "deathbreakdown share @" + recap.timeMs);
    }

    private void go(int i) {
        ClientRecap.setScreen(minecraft, new RecapScreen(parent, all, cause, i));
    }

    /** 1.7.0: everything you dropped. */
    void openItems() {
        ClientRecap.setScreen(minecraft, new DropsScreen(this, recap));
    }

    /** 1.8.0: how your health went up and down. */
    void openHealth() {
        ClientRecap.setScreen(minecraft, new HealthScreen(this, recap));
    }

    /** All deaths, then only those by each killer in turn, then all again (still showing the same death). */
    void nextFilter() {
        String next = DeathFilter.next(all, cause);
        int at = next == null ? all.indexOf(recap) : all.size() - 1; // the newest one by that killer
        ClientRecap.setScreen(minecraft, new RecapScreen(parent, all, next, at));
    }

    /** "Creeper 2" = only creepers, 2 deaths (for the client selftest). */
    String filterState() { return (cause == null ? "all" : cause) + " " + history.size(); }

    private boolean showWhich() { return history.size() > 1 || cause != null || recap.foreign; }

    private void copy() {
        ClientRecap.copyToClipboard(RecapText.plainText(recap, hearts));
        copyButton.setMessage(Txt.lit("Copied!"));
        copiedAt = System.currentTimeMillis();
    }

    @Override
    public void tick() {
        super.tick();
        if (copiedAt != 0 && System.currentTimeMillis() - copiedAt > 2000) {
            copyButton.setMessage(Txt.lit("Copy"));
            copiedAt = 0;
        }
    }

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

    /** Where the summary starts: under the title, the "Death n of m" line and the death message (when shown). */
    private int headerBottom() {
        int y = 20;
        if (showWhich()) y += 10;
        if (showMessage()) y += 10;
        return y + 2;
    }

    private void draw(Draw g, int mx, int my) {
        g.centered(font, title.getString(), width / 2, 8, pal.get(Palette.Slot.TITLE));
        int hy = 20;
        if (showWhich()) {
            if (cause != null) ClientSelfTest.filterDrawn++;
            String which = recap.foreign ? RecapText.whose(recap) + " · " + RecapText.ago(recap.timeMs, System.currentTimeMillis()) : "Death " + (history.size() - index) + " of " + history.size() + (cause == null ? "" : " by " + cause) + " · "
                    + RecapText.ago(recap.timeMs, System.currentTimeMillis()) + (recap.pinned ? " · pinned" : "");
            g.centered(font, which, width / 2, hy, pal.get(Palette.Slot.MUTED));
            hy += 10;
        }
        if (showMessage()) g.centered(font, recap.deathMessage, width / 2, hy, pal.get(Palette.Slot.INFO));
        int y0 = headerBottom();
        for (int i = 0; i < summary.size(); i++) g.centered(font, summary.get(i), width / 2, y0 + i * 10, pal.get(Palette.Slot.SUMMARY));
        if (!tip.isEmpty()) g.centered(font, tip, width / 2, y0 + summary.size() * 10, pal.get(Palette.Slot.TIP));
        if (!count.isEmpty()) {
            g.centered(font, count, width / 2, effectsY - 10, pal.get(Palette.Slot.INFO));
            ClientSelfTest.countDrawn++;
        }

        int gearHovered = drawGear(g, mx, my), effectHovered = -1;
        for (int i = 0; i < effects.size(); i++) {
            com.cosmiclogic.deathbreakdown.core.Effects.Piece e = effects.get(i);
            int x = width / 2 + e.x;
            g.text(font, e.text, x, effectsY, com.cosmiclogic.deathbreakdown.core.Effects.color(e.kind, pal));
            if (mx >= x && mx < x + e.width && my >= effectsY - 1 && my < effectsY + 10) effectHovered = i;
            ClientSelfTest.effectsDrawn++;
        }
        int y = top;
        if (cfg.panelOpacity > 0) {
            int a = Math.round(cfg.panelOpacity * 2.55F) << 24;
            g.fill(tableX - 6, y - 6, tableX + tableW + 6, legendY - 2, a);
        }
        g.fill(tableX - 2, y - 2, tableX + tableW + 2, y + ROW_H - 2, 0x60000000);
        drawRow(g, y, i -> cols.get(i).title, i -> pal.get(Palette.Slot.HEADER), false);
        y += ROW_H + 2;

        int hovered = -1;
        int end = Math.min(recap.hits.size(), scroll + visibleRows);
        for (int k = scroll; k < end; k++) {
            Hit h = recap.hits.get(k);
            int bg = h.finalBlow ? 0x55000000 | pal.get(Palette.Slot.FINAL_ROW)
                    : !cfg.stripes ? 0 : ((k & 1) == 0 ? 0x30000000 : 0x18FFFFFF);
            if (bg != 0) g.fill(tableX - 2, y - 2, tableX + tableW + 2, y + ROW_H - 2, bg);
            if (mx >= tableX && mx <= tableX + tableW && my >= y - 2 && my < y + ROW_H - 2) {
                hovered = k;
                g.fill(tableX - 2, y - 2, tableX + tableW + 2, y + ROW_H - 2, 0x22FFFFFF);
            }
            drawRow(g, y, i -> RecapText.cell(cols.get(i), h, recap, hearts), i -> RecapText.color(cols.get(i), h, pal), h.finalBlow);
            y += ROW_H;
        }
        if (recap.hits.size() > visibleRows) {
            g.text(font, (scroll + 1) + "-" + end + " of " + recap.hits.size() + " (scroll)", tableX, y + 1, pal.get(Palette.Slot.MUTED));
            y += ROW_H;
        }
        g.fill(tableX - 2, y, tableX + tableW + 2, y + 1, 0x80FFFFFF);
        y += 3;
        drawRow(g, y, i -> total(cols.get(i)), i -> pal.get(Palette.Slot.TOTAL), false);

        for (int i = 0; i < legend.size(); i++) g.centered(font, legend.get(i), width / 2, legendY + i * 10, pal.get(Palette.Slot.MUTED));

        if (hovered >= 0) {
            Hit h = recap.hits.get(hovered);
            List<Component> lines = new ArrayList<>();
            for (String s : RecapText.details(h, recap, hearts)) lines.add(Txt.lit(s));
            g.tooltip(font, lines, mx, my);
        } else if (gearHovered >= 0) {
            List<Component> lines = new ArrayList<>();
            for (String s : gear.get(gearHovered).lines()) lines.add(Txt.lit(s));
            g.tooltip(font, lines, mx, my);
        } else if (effectHovered >= 0) {
            List<Component> lines = new ArrayList<>();
            for (String s : effects.get(effectHovered).tip) lines.add(Txt.lit(s));
            g.tooltip(font, lines, mx, my);
        }
    }

    /** The row of gear icons with a durability bar under each; returns the one the mouse is on, or -1. */
    private int drawGear(Draw g, int mx, int my) {
        int hovered = -1, x = (width - gear.size() * GEAR_W) / 2;
        for (int i = 0; i < gear.size(); i++, x += GEAR_W) {
            Gear it = gear.get(i);
            boolean over = mx >= x && mx < x + GEAR_W && my >= gearY && my < gearY + GEAR_H;
            if (over) hovered = i;
            g.fill(x + 1, gearY, x + 19, gearY + 20, over ? 0x60FFFFFF : 0x50000000);
            ItemStack icon = gearIcons.get(i);
            if (icon.isEmpty()) g.centered(font, "?", x + 10, gearY + 5, pal.get(Palette.Slot.MUTED));
            else g.item(icon, x + 2, gearY + 1);
            if (it.maxDamage > 0 && it.damage > 0) {
                float left = it.usesLeft() / (float) it.maxDamage;
                g.fill(x + 2, gearY + 18, x + 18, gearY + 19, 0xFF000000);
                g.fill(x + 2, gearY + 18, x + 2 + Math.max(1, Math.round(16 * left)), gearY + 19,
                        0xFF000000 | (left > 0.5F ? 0x55FF55 : left > 0.2F ? 0xFFAA00 : 0xFF5555));
            }
            ClientSelfTest.gearDrawn++;
        }
        return hovered;
    }

    private interface IntStr { String get(int i); }
    private interface IntInt { int get(int i); }

    private void drawRow(Draw g, int y, IntStr text, IntInt color, boolean finalBlow) {
        int x = tableX + PAD / 2;
        for (int i = 0; i < cols.size(); i++) {
            Col c = cols.get(i);
            String s = text.get(i);
            if (s == null) s = "";
            if (finalBlow && c == Col.SOURCE) s = SKULL + s;
            if (font.width(s) > widths[i]) s = font.plainSubstrByWidth(s, Math.max(0, widths[i] - font.width("..."))) + "...";
            boolean right = c != Col.SOURCE && c != Col.TYPE;
            int dx = right ? x + widths[i] - font.width(s) : x;
            g.text(font, s, dx, y, color.get(i));
            x += widths[i] + PAD;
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
        int max = Math.max(0, recap.hits.size() - visibleRows);
        scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(amount)));
    }

    //#if MC >= 1.21.9
    @Override
    public boolean keyPressed(KeyEvent e) {
        if (ClientRecap.OPEN_KEY.matches(e)) { onClose(); return true; }
        return super.keyPressed(e);
    }
    //#else
    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (ClientRecap.OPEN_KEY.matches(key, scan)) { onClose(); return true; }
        return super.keyPressed(key, scan, mods);
    }
    //#endif

    @Override
    public void onClose() {
        ClientRecap.setScreen(minecraft, parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
