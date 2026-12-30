package com.cosmiclogic.deathbreakdown.legacy;

import com.cosmiclogic.deathbreakdown.core.DeathList;
import com.cosmiclogic.deathbreakdown.core.Recap;
import com.cosmiclogic.deathbreakdown.core.RecapCodec;
import com.cosmiclogic.deathbreakdown.core.RecapText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiGameOver;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;

/** Client side for 1.12.2: your recent recaps, the reopen key (K), and the button on the death screen. */
public class ClientRecap112 {
    static final int BUTTON_ID = 9001;
    static KeyBinding OPEN_KEY, HUD_KEY, MARKER_KEY;
    /** Recaps this client received, oldest first; capped at historySize. */
    private static final List<Recap> HISTORY = new ArrayList<Recap>();
    private static long autoOpened = Long.MIN_VALUE;

    static void preInit() {
        OPEN_KEY = new KeyBinding("key.deathbreakdown.open", Keyboard.KEY_K, "key.categories.deathbreakdown");
        HUD_KEY = new KeyBinding("key.deathbreakdown.hud", Keyboard.KEY_NONE, "key.categories.deathbreakdown");
        MARKER_KEY = new KeyBinding("key.deathbreakdown.marker", Keyboard.KEY_NONE, "key.categories.deathbreakdown");
        ClientRegistry.registerKeyBinding(OPEN_KEY);
        ClientRegistry.registerKeyBinding(HUD_KEY);
        ClientRegistry.registerKeyBinding(MARKER_KEY);
        MinecraftForge.EVENT_BUS.register(new Extras112());
        MinecraftForge.EVENT_BUS.register(new ClientRecap112());
    }

    static void init() {}

    static Recap last() { return HISTORY.isEmpty() ? null : HISTORY.get(HISTORY.size() - 1); }

    static List<Recap> history() { return new ArrayList<Recap>(HISTORY); }

    static int remember(Recap r) { return remember(r, DeathBreakdown112.config.historySize); }

    private static int remember(Recap r, int max) {
        for (int i = 0; i < HISTORY.size(); i++) {
            Recap x = HISTORY.get(i);
            if (x.timeMs == r.timeMs && x.victim.equals(r.victim)) { HISTORY.set(i, r); return i; } // may be pinned now
        }
        int at = HISTORY.size();
        while (at > 0 && HISTORY.get(at - 1).timeMs > r.timeMs) at--;
        HISTORY.add(at, r);
        DeathList.trim(HISTORY, max);
        return Math.max(0, HISTORY.indexOf(r));
    }

    /** The server we're on can send all saved deaths (1.12.0 or newer): said by every recap it sends. */
    private static boolean serverHasList;

    /** The same for the statistics (1.13.0), and the last ones it sent. */
    private static boolean serverHasCharts;
    static com.cosmiclogic.deathbreakdown.core.DeathStats.Counts stats;

    static boolean canChart() { return serverHasCharts && Minecraft.getMinecraft().player != null; }

    static void openStats(GuiScreen parent) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.displayGuiScreen(new StatsScreen112(parent));
        mc.player.sendChatMessage("/deathbreakdown charts");
    }

    static boolean canPin() { return serverHasList && Minecraft.getMinecraft().player != null; }

    /** The screen with all deaths; asks the server for the saved ones this game doesn't know yet. */
    static void openList(GuiScreen parent) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.displayGuiScreen(new DeathListScreen112(parent));
        if (canPin()) mc.player.sendChatMessage("/deathbreakdown list");
    }

    static void pin(Recap r) { Minecraft.getMinecraft().player.sendChatMessage("/deathbreakdown " + (r.pinned ? "unpin" : "pin") + " @" + r.timeMs); }

    /** Packets arrive on the network thread; handle them on the game thread. */
    static void schedule(final String data) {
        Minecraft.getMinecraft().addScheduledTask(new Runnable() {
            @Override public void run() { receive(data); }
        });
    }

    /** 1.1.0+ servers flag deaths vs replays; from a 1.0.0 server a recap made in the last 3 s counts as a death. */
    static void receive(String data) {
        com.cosmiclogic.deathbreakdown.core.DeathStats.Counts numbers = com.cosmiclogic.deathbreakdown.core.DeathStats.Counts.decodePacket(data);
        if (numbers != null) { // 1.13.0: for the statistics screen
            stats = numbers;
            ClientSelfTest112.statsSeen++;
            return;
        }
        Recap r = RecapCodec.decode(data);
        if (r == null) return;
        if (r.foreign) { // 1.11.0: someone else's death never mixes with the player's own ones
            Minecraft mc = Minecraft.getMinecraft();
            ClientSelfTest112.sawShared = true;
            Extras112.playOpenSound();
            mc.displayGuiScreen(new RecapScreen112(mc.currentScreen, java.util.Collections.singletonList(r), 0));
            return;
        }
        serverHasList |= RecapCodec.knowsList(data);
        serverHasCharts |= RecapCodec.knowsCharts(data);
        if (RecapCodec.isList(data)) { // 1.12.0: for the list, nothing opens
            remember(r, DeathList.MAX_KEPT);
            ClientSelfTest112.listed++;
            GuiScreen open = Minecraft.getMinecraft().currentScreen;
            if (open instanceof DeathListScreen112) ((DeathListScreen112) open).refresh();
            return;
        }
        Boolean flag = RecapCodec.isDeath(data);
        boolean death = flag != null ? flag : Math.abs(System.currentTimeMillis() - r.timeMs) < 3000L;
        int at = remember(r);
        Minecraft mc = Minecraft.getMinecraft();
        if (death) {
            ClientSelfTest112.sawDeathPacket = true;
            Extras112.onDeath(mc, r);
            if (DeathBreakdown112.config.chatSummary && mc.player != null) {
                ClientSelfTest112.sawSummary = true;
                mc.ingameGUI.getChatGUI().printChatMessage(ServerEvents112.color("[" + DeathBreakdown112.NAME + "] ", TextFormatting.GOLD)
                        .appendSibling(ServerEvents112.color(RecapText.summary(r, DeathBreakdown112.config.hearts), TextFormatting.WHITE))
                        .appendSibling(ServerEvents112.color(" Press ", TextFormatting.GRAY))
                        .appendSibling(ServerEvents112.color(OPEN_KEY.getDisplayName(), TextFormatting.AQUA))
                        .appendSibling(ServerEvents112.color(" to see it again.", TextFormatting.GRAY)));
            }
            if (DeathBreakdown112.config.openOnDeath && mc.currentScreen instanceof GuiGameOver) autoOpen(mc.currentScreen);
        } else {
            openAt(mc.currentScreen, at);
        }
    }

    /** Adds the "Death Breakdown" button to the death screen. */
    @SubscribeEvent
    public void onScreenInit(GuiScreenEvent.InitGuiEvent.Post e) {
        ClientSelfTest112.maybeStart();
        if (!(e.getGui() instanceof GuiGameOver)) return;
        com.cosmiclogic.deathbreakdown.core.RecapConfig c = DeathBreakdown112.config;
        if (c.deathButton) {
            ClientSelfTest112.sawDeathButton = true;
            GuiScreen g = e.getGui();
            int w = 110, h = 20;
            int x = c.deathButtonCorner.endsWith("right") ? g.width - w - c.deathButtonX : c.deathButtonX;
            int y = c.deathButtonCorner.startsWith("bottom") ? g.height - h - c.deathButtonY : c.deathButtonY;
            x = Math.max(0, Math.min(g.width - w, x));
            y = Math.max(0, Math.min(g.height - h, y));
            e.getButtonList().add(new GuiButton(BUTTON_ID, x, y, w, h, "☠ " + DeathBreakdown112.NAME));
        }
        if (DeathBreakdown112.config.openOnDeath) autoOpen(e.getGui());
    }

    @SubscribeEvent
    public void onButton(GuiScreenEvent.ActionPerformedEvent.Pre e) {
        if (e.getGui() instanceof GuiGameOver && e.getButton().id == BUTTON_ID) {
            open(e.getGui());
            e.setCanceled(true);
        }
    }

    /** The reopen key, while no screen is open. */
    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent e) {
        while (OPEN_KEY.isPressed()) {
            if (Minecraft.getMinecraft().currentScreen == null) open(null);
        }
        while (HUD_KEY.isPressed()) {
            boolean on = DeathBreakdown112.config.hudEnabled;
            toggle("hudEnabled", on ? "false" : "true", on ? "Death HUD off" : "Death HUD on");
        }
        while (MARKER_KEY.isPressed()) {
            boolean on = !DeathBreakdown112.config.markerStyle.equals("off");
            toggle("markerStyle", on ? "off" : "particles", on ? "Death marker off" : "Death marker on");
        }
    }

    private static void toggle(String key, String value, String message) {
        com.cosmiclogic.deathbreakdown.core.RecapConfig c = DeathBreakdown112.config.copy();
        com.cosmiclogic.deathbreakdown.core.Option.get(key).set(c, value);
        DeathBreakdown112.applyConfig(c);
        Minecraft.getMinecraft().ingameGUI.setOverlayMessage(TextFormatting.GRAY + message, false);
    }

    /** Leaving a world or server: its recaps belong to it. */
    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent e) {
        Minecraft.getMinecraft().addScheduledTask(new Runnable() {
            @Override public void run() {
                HISTORY.clear();
                serverHasList = false;
                serverHasCharts = false;
                stats = null;
                autoOpened = Long.MIN_VALUE;
                Extras112.spot = null;
            }
        });
    }

    private static void autoOpen(final GuiScreen parent) {
        Recap last = last();
        if (last == null || autoOpened == last.timeMs) return;
        long age = Math.abs(System.currentTimeMillis() - last.timeMs);
        if (age > 60_000L) return;
        autoOpened = last.timeMs;
        Minecraft.getMinecraft().addScheduledTask(new Runnable() {
            @Override public void run() { open(parent); }
        });
    }

    /** Does the server we're on have Death Breakdown? (Then an empty history asks it for the saved recap.) */
    private static boolean serverHasMod(Minecraft mc) {
        return mc.getConnection() != null && (mc.isSingleplayer() || server.get() == mc.getConnection().getNetworkManager());
    }

    /** The connection to a server that listens for Death Breakdown. (Forge 1.12.2 never keeps the server's mod list on the client.) */
    private static volatile java.lang.ref.WeakReference<net.minecraft.network.NetworkManager> server =
            new java.lang.ref.WeakReference<net.minecraft.network.NetworkManager>(null);

    /** Did the server say so? For the self-test. */
    static boolean serverSaidSo(Minecraft mc) { return server.get() != null && server.get() == mc.getConnection().getNetworkManager(); }

    /** A server says which channels it has when a player joins. */
    @SubscribeEvent
    public void onChannels(FMLNetworkEvent.CustomPacketRegistrationEvent<?> e) {
        if (e.getSide().isClient() && e.getOperation().equals("REGISTER") && e.getRegistrations().contains(DeathBreakdown112.MOD_ID)) {
            server = new java.lang.ref.WeakReference<net.minecraft.network.NetworkManager>(e.getManager());
        }
    }

    /** Is there someone to show a death to, on a server that can pass it on? (1.11.0) */
    static boolean canShare(Recap r) {
        Minecraft mc = Minecraft.getMinecraft();
        return DeathBreakdown112.config.shareDeaths && !r.foreign && mc.player != null && mc.getConnection() != null && serverHasMod(mc)
                && r.victim.equals(mc.player.getName()) && (mc.getConnection().getPlayerInfoMap().size() > 1 || ClientSelfTest112.running());
    }

    static void open(GuiScreen parent) {
        openAt(parent, HISTORY.size() - 1);
    }

    static void openAt(GuiScreen parent, int index) {
        Minecraft mc = Minecraft.getMinecraft();
        if (HISTORY.isEmpty()) {
            if (mc.player != null && serverHasMod(mc)) { mc.player.sendChatMessage("/deathbreakdown"); return; }
            mc.ingameGUI.setOverlayMessage(TextFormatting.GRAY + "No death recap yet. It shows up here after you die.", false);
            return;
        }
        Extras112.playOpenSound();
        mc.displayGuiScreen(new RecapScreen112(parent, history(), index));
    }
}
