package com.cosmiclogic.deathbreakdown.fabric;

import com.cosmiclogic.deathbreakdown.DeathBreakdown;
import com.cosmiclogic.deathbreakdown.RecapCommand;
import com.cosmiclogic.deathbreakdown.ServerTracker;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
//#if MC >= 1.20.5
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
//#else
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
//#endif

import java.nio.file.Path;

/** Death Breakdown on Fabric: the same server side as Forge/NeoForge; damage comes from two small mixins. */
public class DeathBreakdownFabric implements ModInitializer {
    //#if MC < 1.20.5
    /** The recap channel. The server also listens on it (and ignores what comes in), so clients can tell it has the mod. */
    public static final ResourceLocation ID = new ResourceLocation(DeathBreakdown.MOD_ID, "recap");
    //#endif

    @Override
    public void onInitialize() {
        DeathBreakdown.init(new DeathBreakdown.Platform() {
            @Override public String loaderName() { return "Fabric"; }
            @Override public Path configDir() { return FabricLoader.getInstance().getConfigDir(); }
            @Override public boolean canReceiveRecap(ServerPlayer p) {
                //#if MC >= 1.20.5
                return ServerPlayNetworking.canSend(p, RecapPayload.TYPE);
                //#else
                return ServerPlayNetworking.canSend(p, ID);
                //#endif
            }
            @Override public void sendRecap(ServerPlayer p, String data) {
                //#if MC >= 1.20.5
                ServerPlayNetworking.send(p, new RecapPayload(data));
                //#else
                FriendlyByteBuf buf = PacketByteBufs.create();
                buf.writeUtf(data, 32767);
                ServerPlayNetworking.send(p, ID, buf);
                //#endif
            }
        });
        // Players without the mod can still join (Fabric channels are optional); they get the chat summary instead.
        //#if MC >= 26.1
        PayloadTypeRegistry.clientboundPlay().register(RecapPayload.TYPE, RecapPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(RecapPayload.TYPE, RecapPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RecapPayload.TYPE, (payload, context) -> { });
        //#elif MC >= 1.20.5
        PayloadTypeRegistry.playS2C().register(RecapPayload.TYPE, RecapPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(RecapPayload.TYPE, RecapPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RecapPayload.TYPE, (payload, context) -> { });
        //#else
        ServerPlayNetworking.registerGlobalReceiver(ID, (server, player, handler, buf, sender) -> { });
        //#endif

        //#if MC >= 26.1
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> ServerTracker.onLogin(handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ServerTracker.onLogout(handler.getPlayer()));
        //#else
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> ServerTracker.onLogin(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ServerTracker.onLogout(handler.player));
        //#endif

        //#if MC >= 1.19
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((dispatcher, registries, env) -> RecapCommand.register(dispatcher));
        //#else
        net.fabricmc.fabric.api.command.v1.CommandRegistrationCallback.EVENT.register((dispatcher, dedicated) -> RecapCommand.register(dispatcher));
        //#endif
    }

    /** From the Player mixin: the damage before armor, like Forge's LivingHurtEvent; the parts use vanilla's formulas. */
    public static void onHurt(Object player, DamageSource src, float amount) {
        if (player instanceof ServerPlayer) ServerTracker.recordComputed((ServerPlayer) player, src, amount);
    }

    /** From the ServerPlayer mixin, when the player really dies (after totems). */
    public static void onDeath(ServerPlayer player, DamageSource src) {
        ServerTracker.onDeath(player, src);
    }
}
