package com.cosmiclogic.deathbreakdown.client;

import com.cosmiclogic.deathbreakdown.DeathBreakdown;
import com.cosmiclogic.deathbreakdown.Txt;
import com.cosmiclogic.deathbreakdown.core.DeathList;
import com.cosmiclogic.deathbreakdown.core.Palette;
import com.cosmiclogic.deathbreakdown.core.Recap;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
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

/**
 * All your saved deaths (1.12.0): search by killer, weapon or something you dropped, sort, pin the ones to keep. Click
 * one to open its recap; hover it for the date, the message and what was lost.
 */
public class DeathListScreen extends Screen {
    private static final int ROW = 22, TOP = 60, PIN_W = 44;
    private final Screen parent;
    private final Palette pal = DeathBreakdown.config.palette();
    private final List<Button> rowButtons = new ArrayList<>(), pinButtons = new ArrayList<>();
    private List<Recap> all = new ArrayList<>();
    private List<Integer> rows = new ArrayList<>();
    private String query = "";
    private boolean pinnedOnly;
    private DeathList.Sort sort = DeathList.Sort.NEWEST;
    private int left, w, scroll;
    private EditBox box;

    DeathListScreen(Screen parent) {
        super(Txt.lit("All your deaths"));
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

    private <T extends net.minecraft.client.gui.components.AbstractWidget> T add(T w) {
        //#if MC >= 1.17
        addRenderableWidget(w);
        //#else
        addButton(w);
        //#endif
        return w;
    }

    private static void show(Button b, boolean visible) {
        //#if MC >= 26.4
        b.setVisible(visible);
        //#else
        b.visible = visible;
        //#endif
    }

    @Override
    protected void init() {
        rowButtons.clear();
        pinButtons.clear();
        w = Math.min(420, width - 12);
        left = (width - w) / 2;
        int sortW = 100, onlyW = 70;
        box = add(new EditBox(font, left + 1, 35, w - sortW - onlyW - 10, 18, Txt.lit("Search: killer, weapon or item")));
        box.setMaxLength(DeathList.MAX_QUERY);
        box.setValue(query);
        box.setResponder(this::search);
        add(ClientRecap.button(sort.label, left + w - sortW - onlyW - 4, 34, sortW, 20, this::nextSort));
        add(ClientRecap.button(pinnedOnly ? "[Pinned]" : "Pinned", left + w - onlyW, 34, onlyW, 20, this::togglePinned));
        boolean pin = ClientRecap.canPin();
        for (int i = 0; i < Math.max(1, (height - 32 - TOP) / ROW); i++) {
            int row = i, y = TOP + i * ROW;
            rowButtons.add(add(ClientRecap.button("", left, y, w - (pin ? PIN_W + 4 : 0), 20, () -> open(row))));
            if (pin) pinButtons.add(add(ClientRecap.button("", left + w - PIN_W, y, PIN_W, 20, () -> pin(row))));
        }
        boolean charts = ClientRecap.canChart();
        if (charts) add(ClientRecap.button("Statistics", width / 2 - 102, height - 26, 100, 20, () -> ClientRecap.openStats(this)));
        add(ClientRecap.button("Back", charts ? width / 2 + 2 : width / 2 - 50, height - 26, 100, 20, this::onClose));
        refresh();
    }

    /** Builds the screen again, for the buttons whose text changed. */
    private void again() {
        //#if MC >= 1.19
        rebuildWidgets();
        //#else
        init(minecraft, width, height);
        //#endif
    }

    void search(String typed) {
        query = typed;
        scroll = 0;
        refresh();
    }

    void nextSort() {
        sort = sort.next();
        scroll = 0;
        again();
    }

    void togglePinned() {
        pinnedOnly = !pinnedOnly;
        scroll = 0;
        again();
    }

    /** Something changed: another search, a death that arrived from the server, or a pin. */
    void refresh() {
        if (!pinButtons.isEmpty() != ClientRecap.canPin()) { // the server just said that it knows pins
            again();
            return;
        }
        all = ClientRecap.history();
        rows = DeathList.rows(all, query, pinnedOnly, sort);
        scroll = Math.max(0, Math.min(scroll, rows.size() - rowButtons.size()));
        long now = System.currentTimeMillis();
        for (int i = 0; i < rowButtons.size(); i++) {
            Recap r = at(i);
            show(rowButtons.get(i), r != null);
            if (i < pinButtons.size()) show(pinButtons.get(i), r != null);
            if (r == null) continue;
            String s = (r.pinned ? "\u2605 " : "") + DeathList.title(r, now) + " · " + DeathList.info(r);
            int max = w - (pinButtons.isEmpty() ? 0 : PIN_W + 4) - 10;
            if (font.width(s) > max) s = font.plainSubstrByWidth(s, max - font.width("...")) + "...";
            rowButtons.get(i).setMessage(Txt.lit(s));
            if (i < pinButtons.size()) pinButtons.get(i).setMessage(Txt.lit(r.pinned ? "Unpin" : "Pin"));
        }
    }

    /** The death in this row of the screen, or null. */
    private Recap at(int row) {
        int i = scroll + row;
        return i < rows.size() ? all.get(all.size() - 1 - rows.get(i)) : null;
    }

    /** "2: Zombie" = two rows, the first one a zombie (for the client selftest). */
    String state() { return rows.size() + (rows.isEmpty() ? "" : ": " + at(0).finalBlow().source); }

    void open(int row) {
        Recap r = at(row);
        if (r != null) ClientRecap.setScreen(minecraft, new RecapScreen(this, all, all.indexOf(r)));
    }

    void pin(int row) {
        Recap r = at(row);
        if (r != null) ClientRecap.pin(r);
    }

    private void draw(Draw g, int mx, int my) {
        g.centered(font, title.getString(), width / 2, 8, pal.get(Palette.Slot.TITLE));
        g.centered(font, DeathList.count(rows.size(), all) + (rows.size() > rowButtons.size() ? " (scroll)" : ""), width / 2, 20, pal.get(Palette.Slot.INFO));
        if (query.isEmpty() && !box.isFocused()) g.text(font, font.plainSubstrByWidth("Killer, weapon or item", w - 190), left + 5, 40, pal.get(Palette.Slot.MUTED));
        if (rows.isEmpty()) {
            String none = all.isEmpty() ? "No deaths saved yet." : pinnedOnly && DeathList.pins(all) == 0 ? "Nothing pinned yet: Pin keeps a death when newer ones push the others out." : "No death fits.";
            int y = TOP + 10;
            for (String s : Draw.wrap(font, none, w - 10)) {
                g.centered(font, s, width / 2, y, pal.get(Palette.Slot.MUTED));
                y += 10;
            }
        }
        ClientSelfTest.listDrawn = rows.size();
        int row = my < TOP ? -1 : (my - TOP) / ROW, end = left + w - (pinButtons.isEmpty() ? 0 : PIN_W + 4);
        Recap over = row < 0 || row >= rowButtons.size() || mx < left || mx >= end ? null : at(row);
        if (over == null) return;
        List<Component> lines = new ArrayList<>();
        for (String s : DeathList.tooltip(over, query, DeathBreakdown.config.hearts)) lines.add(Txt.lit(s));
        g.tooltip(font, lines, mx, my);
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
        scroll = Math.max(0, scroll - (int) Math.signum(amount));
        refresh();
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
