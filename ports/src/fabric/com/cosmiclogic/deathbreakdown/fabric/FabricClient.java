package com.cosmiclogic.deathbreakdown.fabric;

import com.cosmiclogic.deathbreakdown.DeathBreakdown;
import com.cosmiclogic.deathbreakdown.client.ClientHud;
import com.cosmiclogic.deathbreakdown.client.ClientRecap;
import com.cosmiclogic.deathbreakdown.client.ClientSelfTest;
import com.cosmiclogic.deathbreakdown.client.ConfigScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;

/** Client side on Fabric: keys, the HUD, the death screen button, the recap packet and Mod Menu's "Config" button. */
public class FabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        for (KeyMapping k : ClientRecap.KEYS) {
            //#if MC >= 26.1
            net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(k);
            //#else
            net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(k);
            //#endif
        }
        ClientTickEvents.END_CLIENT_TICK.register(mc -> ClientRecap.onKey());
        registerHud();
        //#if MC >= 26.1
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> ClientRecap.onScreenInit(screen, b -> Screens.getWidgets(screen).add(b)));
        //#else
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> ClientRecap.onScreenInit(screen, b -> Screens.getButtons(screen).add(b)));
        //#endif
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> ClientRecap.clear());

        //#if MC >= 1.20.5
        ClientPlayNetworking.registerGlobalReceiver(RecapPayload.TYPE, (payload, context) -> context.client().execute(() -> ClientRecap.receive(payload.data())));
        ClientRecap.serverHasMod = () -> ClientPlayNetworking.canSend(RecapPayload.TYPE);
        //#else
        ClientPlayNetworking.registerGlobalReceiver(DeathBreakdownFabric.ID, (mc, handler, buf, sender) -> {
            String data = buf.readUtf(32767);
            mc.execute(() -> ClientRecap.receive(data));
        });
        ClientRecap.serverHasMod = () -> ClientPlayNetworking.canSend(DeathBreakdownFabric.ID);
        //#endif

        // CI only: check that Mod Menu's "Config" button for Death Breakdown opens the settings screen.
        ClientSelfTest.loaderCheck = FabricClient::modMenuCheck;
    }

    private static void registerHud() {
        //#if MC >= 26.4
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
                net.minecraft.resources.Identifier.fromNamespaceAndPath(DeathBreakdown.MOD_ID, "death_hud"), ClientHud::render);
        //#elif MC >= 1.21.11
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
                net.minecraft.resources.Identifier.fromNamespaceAndPath(DeathBreakdown.MOD_ID, "death_hud"), (g, delta) -> ClientHud.render(g));
        //#elif MC >= 1.20
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((g, delta) -> ClientHud.render(g));
        //#else
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((pose, delta) -> ClientHud.render(pose));
        //#endif
    }

    /** null when Mod Menu isn't installed; "ok ..." when its Config button opens our settings; otherwise what went wrong. */
    static String modMenuCheck() {
        if (!FabricLoader.getInstance().isModLoaded("modmenu")) return null;
        try {
            for (net.fabricmc.loader.api.entrypoint.EntrypointContainer<Object> e
                    : FabricLoader.getInstance().getEntrypointContainers("modmenu", Object.class)) {
                if (!e.getProvider().getMetadata().getId().equals(DeathBreakdown.MOD_ID)) continue;
                Object factory = e.getEntrypoint().getClass().getMethod("getModConfigScreenFactory").invoke(e.getEntrypoint());
                java.lang.reflect.Method create = null;
                for (java.lang.reflect.Method m : factory.getClass().getMethods()) if (m.getName().equals("create") && m.getParameterCount() == 1) create = m;
                if (create == null) return "Mod Menu factory has no create()";
                create.setAccessible(true);
                Object screen = create.invoke(factory, new Object[]{null});
                return screen instanceof ConfigScreen ? "ok (Mod Menu Config button opens the settings)" : "Mod Menu gave " + screen;
            }
            return "no modmenu entry for deathbreakdown";
        } catch (Throwable t) {
            return "Mod Menu check: " + t;
        }
    }
}
