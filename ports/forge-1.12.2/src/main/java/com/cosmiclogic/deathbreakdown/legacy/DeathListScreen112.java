package com.cosmiclogic.deathbreakdown.legacy;

import com.cosmiclogic.deathbreakdown.core.DeathList;
import com.cosmiclogic.deathbreakdown.core.Palette;
import com.cosmiclogic.deathbreakdown.core.Recap;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** All your saved deaths (1.12.0), for 1.12.2: search by killer, weapon or something you dropped, sort, pin. */
public class DeathListScreen112 extends GuiScreen {
    private static final int ROW = 22, TOP = 60, PIN_W = 44;
    private static final int BACK = 0, SORT = 1, ONLY = 2, STATS = 3, ROWS = 100, PINS = 200;
    private final GuiScreen parent;
    private final Palette pal = DeathBreakdown112.config.palette();
    private final List<GuiButton> rowButtons = new ArrayList<GuiButton>(), pinButtons = new ArrayList<GuiButton>();
    private List<Recap> all = new ArrayList<Recap>();
    private List<Integer> rows = new ArrayList<Integer>();
    private String query = "";
    private boolean pinnedOnly;
    private DeathList.Sort sort = DeathList.Sort.NEWEST;
    private int left, w, scroll;
    private GuiTextField box;
    private GuiButton sortButton, onlyButton;

    DeathListScreen112(GuiScreen parent) { this.parent = parent; }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        buttonList.clear();
        rowButtons.clear();
        pinButtons.clear();
        w = Math.min(420, width - 12);
        left = (width - w) / 2;
        int sortW = 100, onlyW = 70;
        box = new GuiTextField(1, fontRenderer, left + 1, 35, w - sortW - onlyW - 10, 18);
        box.setMaxStringLength(DeathList.MAX_QUERY);
        box.setText(query);
        sortButton = addButton(new GuiButton(SORT, left + w - sortW - onlyW - 4, 34, sortW, 20, sort.label));
        onlyButton = addButton(new GuiButton(ONLY, left + w - onlyW, 34, onlyW, 20, pinnedOnly ? "[Pinned]" : "Pinned"));
        boolean pin = ClientRecap112.canPin();
        for (int i = 0; i < Math.max(1, (height - 32 - TOP) / ROW); i++) {
            int y = TOP + i * ROW;
            rowButtons.add(addButton(new GuiButton(ROWS + i, left, y, w - (pin ? PIN_W + 4 : 0), 20, "")));
            if (pin) pinButtons.add(addButton(new GuiButton(PINS + i, left + w - PIN_W, y, PIN_W, 20, "")));
        }
        boolean charts = ClientRecap112.canChart();
        if (charts) addButton(new GuiButton(STATS, width / 2 - 102, height - 26, 100, 20, "Statistics"));
        addButton(new GuiButton(BACK, charts ? width / 2 + 2 : width / 2 - 50, height - 26, 100, 20, "Back"));
        refresh();
    }

    @Override
    public void onGuiClosed() { Keyboard.enableRepeatEvents(false); }

    void search(String typed) {
        query = typed;
        scroll = 0;
        refresh();
    }

    void nextSort() {
        sort = sort.next();
        sortButton.displayString = sort.label;
        search(query);
    }

    void togglePinned() {
        pinnedOnly = !pinnedOnly;
        onlyButton.displayString = pinnedOnly ? "[Pinned]" : "Pinned";
        search(query);
    }

    /** Something changed: another search, a death that arrived from the server, or a pin. */
    void refresh() {
        if (!pinButtons.isEmpty() != ClientRecap112.canPin()) { // the server just said that it knows pins
            initGui();
            return;
        }
        all = ClientRecap112.history();
        rows = DeathList.rows(all, query, pinnedOnly, sort);
        scroll = Math.max(0, Math.min(scroll, rows.size() - rowButtons.size()));
        long now = System.currentTimeMillis();
        for (int i = 0; i < rowButtons.size(); i++) {
            Recap r = at(i);
            rowButtons.get(i).visible = r != null;
            if (i < pinButtons.size()) pinButtons.get(i).visible = r != null;
            if (r == null) continue;
            String s = (r.pinned ? "\u2605 " : "") + DeathList.title(r, now) + " \u00b7 " + DeathList.info(r);
            int max = w - (pinButtons.isEmpty() ? 0 : PIN_W + 4) - 10;
            if (fontRenderer.getStringWidth(s) > max) s = fontRenderer.trimStringToWidth(s, max - fontRenderer.getStringWidth("...")) + "...";
            rowButtons.get(i).displayString = s;
            if (i < pinButtons.size()) pinButtons.get(i).displayString = r.pinned ? "Unpin" : "Pin";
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
        if (r != null) mc.displayGuiScreen(new RecapScreen112(this, all, all.indexOf(r)));
    }

    void pin(int row) {
        Recap r = at(row);
        if (r != null) ClientRecap112.pin(r);
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        drawDefaultBackground();
        drawCenteredString(fontRenderer, "All your deaths", width / 2, 8, pal.get(Palette.Slot.TITLE));
        drawCenteredString(fontRenderer, DeathList.count(rows.size(), all) + (rows.size() > rowButtons.size() ? " (scroll)" : ""), width / 2, 20, pal.get(Palette.Slot.INFO));
        box.drawTextBox();
        if (query.isEmpty() && !box.isFocused()) drawString(fontRenderer, fontRenderer.trimStringToWidth("Killer, weapon or item", w - 190), left + 5, 40, pal.get(Palette.Slot.MUTED));
        if (rows.isEmpty()) {
            String none = all.isEmpty() ? "No deaths saved yet." : pinnedOnly && DeathList.pins(all) == 0 ? "Nothing pinned yet: Pin keeps a death when newer ones push the others out." : "No death fits.";
            int y = TOP + 10;
            for (String s : fontRenderer.listFormattedStringToWidth(none, w - 10)) {
                drawCenteredString(fontRenderer, s, width / 2, y, pal.get(Palette.Slot.MUTED));
                y += 10;
            }
        }
        ClientSelfTest112.listDrawn = rows.size();
        super.drawScreen(mx, my, pt);
        int row = my < TOP ? -1 : (my - TOP) / ROW, end = left + w - (pinButtons.isEmpty() ? 0 : PIN_W + 4);
        Recap over = row < 0 || row >= rowButtons.size() || mx < left || mx >= end ? null : at(row);
        if (over != null) drawHoveringText(DeathList.tooltip(over, query, DeathBreakdown112.config.hearts), mx, my);
    }

    @Override
    public void updateScreen() { box.updateCursorCounter(); }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        scroll = Math.max(0, scroll + (wheel > 0 ? -1 : 1));
        refresh();
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        super.mouseClicked(mx, my, button);
        box.mouseClicked(mx, my, button);
    }

    @Override
    protected void actionPerformed(GuiButton b) {
        if (b.id == BACK) mc.displayGuiScreen(parent);
        else if (b.id == SORT) nextSort();
        else if (b.id == ONLY) togglePinned();
        else if (b.id == STATS) ClientRecap112.openStats(this);
        else if (b.id >= PINS) pin(b.id - PINS);
        else if (b.id >= ROWS) open(b.id - ROWS);
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) mc.displayGuiScreen(parent);
        else if (box.textboxKeyTyped(c, key)) search(box.getText());
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }
}
