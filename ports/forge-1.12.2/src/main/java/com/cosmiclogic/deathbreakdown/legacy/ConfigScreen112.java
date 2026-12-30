package com.cosmiclogic.deathbreakdown.legacy;

import com.cosmiclogic.deathbreakdown.core.Hit;
import com.cosmiclogic.deathbreakdown.core.Option;
import com.cosmiclogic.deathbreakdown.core.Palette;
import com.cosmiclogic.deathbreakdown.core.Recap;
import com.cosmiclogic.deathbreakdown.core.RecapConfig;
import com.cosmiclogic.deathbreakdown.core.RecapText;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Death Breakdown's settings on 1.12.2, the same pages and settings as every other version: pages along the top,
 * settings on the left, a live preview on the right; Save, Cancel and Reset to defaults.
 */
public class ConfigScreen112 extends GuiScreen {
    private static final int ROW = 22;
    private static final int RESET = 900, CANCEL = 901, SAVE = 902, PRESET_COLOR = 903, PLAY = 904, TAB = 800, SWATCH = 700;
    private static final int[] SWATCHES = {0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5555FF, 0xFF55FF, 0xFFFFFF,
            0xE69F00, 0x56B4E9, 0x009E73, 0xF0E442, 0x0072B2, 0xD55E00, 0xCC79A7, 0xAAAAAA};

    private final GuiScreen parent;
    final RecapConfig c;
    String page = Option.GENERAL;
    private int scroll;
    private Palette.Slot selected = Palette.Slot.DAMAGE;
    private GuiTextField hexBox;
    private String status = "";
    /** Buttons for settings: id → option and what the click does (+1, -1, or 0 = select a color). */
    private final List<Option> rowOption = new ArrayList<Option>();
    private final List<int[]> rowInfo = new ArrayList<int[]>(); // {buttonId, dir, x, y, w}
    private int listX, listW, top, bottom, previewX, previewW;

    public ConfigScreen112(GuiScreen parent) {
        this.parent = parent;
        this.c = DeathBreakdown112.config.copy();
        ClientSelfTest112.sawConfigScreen = true;
    }

    void showPage(String p) {
        page = p;
        scroll = 0;
        status = "";
        initGui();
    }

    @Override
    public void initGui() {
        buttonList.clear();
        rowOption.clear();
        rowInfo.clear();
        hexBox = null;
        String[] short_ = {"General", "Recap", "Colors", "Marker", "HUD", "Sound"};
        int tw = Math.min(70, (width - 20 - 5 * 3) / 6), tx = width / 2 - (tw * 6 + 5 * 3) / 2;
        for (int i = 0; i < Option.PAGES.length; i++) {
            GuiButton b = new GuiButton(TAB + i, tx + i * (tw + 3), 18, tw, 20, Option.PAGES[i].equals(page) ? "[" + short_[i] + "]" : short_[i]);
            b.enabled = !Option.PAGES[i].equals(page);
            buttonList.add(b);
        }
        top = 56;
        bottom = height - 68;
        boolean preview = width >= 400;
        listW = preview ? Math.min(230, (int) (width * 0.5)) : Math.min(300, width - 16);
        listX = preview ? 8 : width / 2 - listW / 2;
        previewX = listX + listW + 12;
        previewW = width - previewX - 8;

        List<Option> opts = Option.page(page);
        int visible = Math.max(1, (bottom - top) / ROW);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, opts.size() - visible)));
        int id = 0;
        for (int i = scroll; i < Math.min(opts.size(), scroll + visible); i++) {
            Option o = opts.get(i);
            int y = top + (i - scroll) * ROW;
            if (o.kind == Option.Kind.INT || o.kind == Option.Kind.DECIMAL) {
                addRow(o, id++, -1, listX, y, 20, "-");
                addRow(o, id++, 1, listX + 22, y, listW - 44, o.display(c));
                addRow(o, id++, 1, listX + listW - 20, y, 20, "+");
            } else if (o.kind == Option.Kind.COLOR) {
                addRow(o, id++, 0, listX, y, listW - 14, (o.slot == selected ? "> " : "") + o.display(c));
            } else {
                addRow(o, id++, 1, listX, y, listW, o.display(c));
            }
        }
        if (page.equals(Option.COLORS) && preview) {
            int ey = top + 96;
            hexBox = new GuiTextField(1, fontRenderer, previewX, ey + 12, 70, 18);
            hexBox.setMaxStringLength(9);
            hexBox.setText(Palette.hex(c.palette().get(selected)));
            buttonList.add(new GuiButton(PRESET_COLOR, previewX + 76, ey + 11, Math.max(60, Math.min(90, previewW - 76)), 20, "Use preset"));
            int sw = 14, per = Math.max(4, Math.min(8, previewW / (sw + 3)));
            for (int i = 0; i < SWATCHES.length; i++) {
                buttonList.add(new GuiButton(SWATCH + i, previewX + (i % per) * (sw + 3), ey + 38 + (i / per) * (sw + 3), sw, sw, ""));
            }
        }
        if (page.equals(Option.SOUND)) buttonList.add(new GuiButton(PLAY, preview ? previewX : listX, preview ? top + 90 : bottom - 22, 100, 20, "Play sound"));
        int by = height - 26, bw = Math.min(120, (width - 24) / 3);
        buttonList.add(new GuiButton(RESET, width / 2 - bw * 3 / 2 - 4, by, bw, 20, "Reset to defaults"));
        buttonList.add(new GuiButton(CANCEL, width / 2 - bw / 2, by, bw, 20, "Cancel"));
        buttonList.add(new GuiButton(SAVE, width / 2 + bw / 2 + 4, by, bw, 20, "Save"));
    }

    private void addRow(Option o, int id, int dir, int x, int y, int w, String label) {
        buttonList.add(new GuiButton(id, x, y, w, 20, label));
        while (rowOption.size() <= id) { rowOption.add(null); rowInfo.add(null); }
        rowOption.set(id, o);
        rowInfo.set(id, new int[]{id, dir, x, y, w});
    }

    void change(Option o, String value) {
        String problem = o.set(c, value);
        status = problem == null ? "" : problem;
        initGui();
    }

    void resetAll() {
        c.resetAll();
        status = "Every setting is back to its default. Save to keep it.";
        initGui();
    }

    void save() {
        DeathBreakdown112.applyConfig(c.copy());
        mc.displayGuiScreen(parent);
    }

    @Override
    protected void actionPerformed(GuiButton b) {
        if (b.id >= TAB && b.id < TAB + Option.PAGES.length) { showPage(Option.PAGES[b.id - TAB]); return; }
        if (b.id >= SWATCH && b.id < SWATCH + SWATCHES.length) { change(Option.get(selected.key()), Palette.hex(SWATCHES[b.id - SWATCH])); return; }
        switch (b.id) {
            case RESET: resetAll(); return;
            case CANCEL: mc.displayGuiScreen(parent); return;
            case SAVE: save(); return;
            case PRESET_COLOR: change(Option.get(selected.key()), ""); return;
            case PLAY: {
                RecapConfig keep = DeathBreakdown112.config;
                RecapConfig t = c.copy();
                t.soundOnOpen = true;
                DeathBreakdown112.config = t;
                try { Extras112.playOpenSound(); } finally { DeathBreakdown112.config = keep; }
                return;
            }
            default:
        }
        if (b.id < rowOption.size() && rowOption.get(b.id) != null) {
            Option o = rowOption.get(b.id);
            int dir = rowInfo.get(b.id)[1];
            if (dir == 0) { selected = o.slot; initGui(); }
            else change(o, o.next(c, dir < 0));
        }
    }

    @Override
    protected void keyTyped(char ch, int key) throws IOException {
        if (hexBox != null && hexBox.textboxKeyTyped(ch, key)) {
            Integer v = Palette.parseHex(hexBox.getText());
            if (v == null) { status = "Type a color like #FF8800"; return; }
            Option.get(selected.key()).set(c, Palette.hex(v));
            status = "";
            return;
        }
        super.keyTyped(ch, key);
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        super.mouseClicked(mx, my, button);
        if (hexBox != null) hexBox.mouseClicked(mx, my, button);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int d = Mouse.getEventDWheel();
        if (d != 0) {
            int before = scroll;
            scroll = Math.max(0, scroll - Integer.signum(d) * 2);
            if (scroll != before) initGui();
        }
    }

    @Override
    public void updateScreen() {
        if (hexBox != null) hexBox.updateCursorCounter();
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        drawDefaultBackground();
        drawCenteredString(fontRenderer, DeathBreakdown112.NAME + " settings", width / 2, 6, 0xFFAA00);
        super.drawScreen(mx, my, pt);
        Palette pal = c.palette();
        for (int i = 0; i < rowOption.size(); i++) {
            Option o = rowOption.get(i);
            if (o == null || o.kind != Option.Kind.COLOR) continue;
            int[] r = rowInfo.get(i);
            drawRect(r[2] + listW - 11, r[3] + 4, r[2] + listW, r[3] + 16, 0xFF000000 | pal.get(o.slot));
        }
        if (hexBox != null) {
            int ey = top + 96;
            drawString(fontRenderer, "Selected: " + selected.label, previewX, ey, 0xFFFFFF);
            hexBox.drawTextBox();
            int sw = 14, per = Math.max(4, Math.min(8, previewW / (sw + 3)));
            for (int i = 0; i < SWATCHES.length; i++) {
                int sx = previewX + (i % per) * (sw + 3), sy = ey + 38 + (i / per) * (sw + 3);
                drawRect(sx + 2, sy + 2, sx + sw - 2, sy + sw - 2, 0xFF000000 | SWATCHES[i]);
            }
        }
        if (width >= 400) drawPreview(pal);
        int total = Option.page(page).size(), visible = Math.max(1, (bottom - top) / ROW);
        if (total > visible) drawString(fontRenderer, "Scroll for more (" + (scroll + 1) + "-" + Math.min(total, scroll + visible) + " of " + total + ")", listX, bottom + 2, 0x888888);
        String help = status;
        if (help.isEmpty()) {
            for (int i = 0; i < rowOption.size(); i++) {
                int[] r = rowInfo.get(i);
                if (r != null && mx >= r[2] && mx < r[2] + r[4] && my >= r[3] && my < r[3] + 20) { help = rowOption.get(i).help; break; }
            }
        }
        if (help.isEmpty()) help = "Point at a setting to see what it does. Saved to config/deathbreakdown.properties.";
        List<String> lines = fontRenderer.listFormattedStringToWidth(help, Math.max(160, width - 40));
        for (int i = 0; i < Math.min(2, lines.size()); i++) drawCenteredString(fontRenderer, lines.get(i), width / 2, height - 50 + i * 10, 0xDDDDDD);
    }

    private void drawPreview(Palette pal) {
        int x = previewX, y = top, w = previewW;
        drawString(fontRenderer, "Preview", x, y - 10, 0x888888);
        if (page.equals(Option.HUD)) {
            int h = Math.max(60, Math.min(120, bottom - top - 10));
            drawRect(x, y, x + w, y + h, 0xFF3A5A2A);
            drawRect(x, y, x + w, y + h / 2, 0xFF7FA8D8);
            if (!c.hudEnabled) { drawCenteredString(fontRenderer, "Death HUD is off", x + w / 2, y + h / 2 - 4, 0xFFFFFF); return; }
            Extras112.Spot s = new Extras112.Spot(120, 64, -40, 0, System.currentTimeMillis() - 95_000, "Zombie (Iron Sword)");
            List<String> lines = new ArrayList<String>();
            lines.add("☠ " + (c.hudShowKiller ? s.killer : "Last death"));
            if (c.hudCompact) {
                StringBuilder b = new StringBuilder("☠");
                if (c.hudShowKiller) b.append(' ').append(s.killer);
                if (c.hudShowDistance) b.append(" - 12 blocks ↗");
                if (c.hudShowTime) b.append(" - 1 min ago");
                if (c.hudShowItems) b.append(" - Items: about 3:25 left");
                if (c.hudShowCoords) b.append(" - 120, 64, -40");
                lines.clear();
                lines.add(b.toString());
            } else {
                if (c.hudShowDistance) lines.add("12 blocks ↗");
                if (c.hudShowTime) lines.add("1 min ago");
                if (c.hudShowItems) lines.add("Items: about 3:25 left");
                if (c.hudShowCoords) lines.add("120, 64, -40");
            }
            Extras112.draw(fontRenderer, lines, c, w, h, x, y);
            return;
        }
        if (page.equals(Option.MARKER)) {
            int h = Math.max(60, Math.min(120, bottom - top - 10));
            drawRect(x, y, x + w, y + h, 0xFF7FA8D8);
            drawRect(x, y + h * 3 / 4, x + w, y + h, 0xFF3A5A2A);
            int cx = x + w / 2, gy = y + h * 3 / 4;
            if (c.markerStyle.equals("off")) { drawCenteredString(fontRenderer, "Death marker is off", cx, y + h / 2 - 4, 0xFFFFFF); return; }
            int col = c.markerParticle.equals("dust") ? pal.get(Palette.Slot.MARKER) : 0xFFFFFF;
            int px = Math.max(2, (int) Math.round(c.markerSpacing * 8));
            if (c.markerStyle.equals("beam")) {
                for (int yy = gy; yy > y + 2; yy -= px) drawRect(cx - 1, yy - 1, cx + 2, yy + 2, 0xFF000000 | col);
            } else {
                int n = Math.max(6, (int) Math.ceil(2 * Math.PI * 0.8 / Math.max(0.25, c.markerSpacing)));
                for (int i = 0; i < n; i++) {
                    double a = 2 * Math.PI * i / n;
                    int ox = cx + (int) Math.round(Math.cos(a) * 16), oy = gy + (int) Math.round(Math.sin(a) * 5);
                    drawRect(ox - 1, oy - 1, ox + 2, oy + 2, 0xFF000000 | col);
                }
            }
            drawString(fontRenderer, c.markerParticle.replace('_', ' ') + " (1.12.2: dust has one size)", x + 2, y + 2, 0xFFFFFF);
            return;
        }
        int h = page.equals(Option.COLORS) ? 86 : Math.max(60, Math.min(140, bottom - top - 10));
        drawRect(x, y, x + w, y + h, 0xC0101010);
        int ty = y + 3;
        drawCenteredString(fontRenderer, DeathBreakdown112.NAME, x + w / 2, ty, pal.get(Palette.Slot.TITLE));
        ty += 10;
        if (c.showDeathMessage && !c.compact) { drawCenteredString(fontRenderer, fontRenderer.trimStringToWidth(SAMPLE.deathMessage, w - 4), x + w / 2, ty, pal.get(Palette.Slot.INFO)); ty += 10; }
        if (c.showSummary) { drawCenteredString(fontRenderer, fontRenderer.trimStringToWidth(RecapText.summary(SAMPLE, c.hearts), w - 4), x + w / 2, ty, pal.get(Palette.Slot.SUMMARY)); ty += 10; }
        if (c.showTip && !c.compact) { drawCenteredString(fontRenderer, fontRenderer.trimStringToWidth(RecapText.tip(SAMPLE, c.hearts), w - 4), x + w / 2, ty, pal.get(Palette.Slot.TIP)); ty += 10; }
        if (c.showDeathCount && !c.compact && h >= 124) { drawCenteredString(fontRenderer, fontRenderer.trimStringToWidth(RecapText.countLine(SAMPLE), w - 4), x + w / 2, ty, pal.get(Palette.Slot.INFO)); ty += 10; }
        if (c.showGear && !c.compact && h >= 114) {
            int gx = x + (w - SAMPLE.gear.size() * 20) / 2;
            for (com.cosmiclogic.deathbreakdown.core.Gear it : SAMPLE.gear) {
                drawRect(gx + 1, ty - 1, gx + 19, ty + 17, 0x50FFFFFF);
                net.minecraft.client.renderer.RenderHelper.enableGUIStandardItemLighting();
                itemRender.renderItemAndEffectIntoGUI(ServerEvents112.icon(it), gx + 2, ty);
                net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
                gx += 20;
            }
            ty += 20;
        }
        List<RecapText.Col> cols = new ArrayList<RecapText.Col>(RecapText.columns(c));
        int rh = c.compact ? 10 : 12;
        int[] cw = new int[cols.size()];
        int sum = 0;
        for (int i = 0; i < cols.size(); i++) {
            int m = fontRenderer.getStringWidth(cols.get(i).title);
            for (Hit hit : SAMPLE.hits) m = Math.max(m, fontRenderer.getStringWidth(RecapText.cell(cols.get(i), hit, SAMPLE, c.hearts)));
            cw[i] = m;
            sum += m + 6;
        }
        while (sum > w - 6 && cols.size() > 1) { sum -= cw[cols.size() - 1] + 6; cols.remove(cols.size() - 1); }
        if (c.panelOpacity > 0) drawRect(x + 1, ty - 2, x + w - 1, ty + rh * 4 + 2, Math.round(c.panelOpacity * 2.55F) << 24);
        int cx = x + 4;
        for (int i = 0; i < cols.size(); i++) { drawString(fontRenderer, cols.get(i).title, cx, ty, pal.get(Palette.Slot.HEADER)); cx += cw[i] + 6; }
        ty += rh;
        for (int k = 0; k < SAMPLE.hits.size(); k++) {
            Hit hit = SAMPLE.hits.get(k);
            int bg = hit.finalBlow ? 0x55000000 | pal.get(Palette.Slot.FINAL_ROW) : !c.stripes ? 0 : ((k & 1) == 0 ? 0x30000000 : 0x18FFFFFF);
            if (bg != 0) drawRect(x + 2, ty - 2, x + w - 2, ty + rh - 2, bg);
            cx = x + 4;
            for (int i = 0; i < cols.size(); i++) {
                drawString(fontRenderer, RecapText.cell(cols.get(i), hit, SAMPLE, c.hearts), cx, ty, RecapText.color(cols.get(i), hit, pal));
                cx += cw[i] + 6;
            }
            ty += rh;
        }
    }

    static final Recap SAMPLE = new Recap("You", "You were slain by Zombie", 4000, 10_000, Arrays.asList(
            new Hit(1000, "Fall", "", Hit.Kind.ENVIRONMENT, "fall", 3, 0, 0, 0, 0, 0, 3, 17, false),
            new Hit(2500, "Skeleton", "Bow", Hit.Kind.PROJECTILE, "arrow", 4, 1.5F, 0.4F, 0, 0, 0, 2.1F, 14.9F, false),
            new Hit(4000, "Zombie", "Iron Sword", Hit.Kind.MOB, "mob", 9, 3.2F, 1.1F, 0, 0, 0, 14.9F, 0, true)),
            Arrays.asList(gear(com.cosmiclogic.deathbreakdown.core.Gear.Slot.HEAD, "helmet", 40), gear(com.cosmiclogic.deathbreakdown.core.Gear.Slot.CHEST, "chestplate", 150),
                    gear(com.cosmiclogic.deathbreakdown.core.Gear.Slot.MAINHAND, "sword", 230)));

    static {
        SAMPLE.deathNumber = 12;
        SAMPLE.sessionDeaths = 3;
        SAMPLE.killerDeaths = 5;
    }

    private static com.cosmiclogic.deathbreakdown.core.Gear gear(com.cosmiclogic.deathbreakdown.core.Gear.Slot slot, String kind, int damage) {
        return new com.cosmiclogic.deathbreakdown.core.Gear(slot, "minecraft:iron_" + kind, "Iron " + kind, damage, 250, null);
    }
}
