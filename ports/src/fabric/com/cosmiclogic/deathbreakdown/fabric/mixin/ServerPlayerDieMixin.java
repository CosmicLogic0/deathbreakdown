package com.cosmiclogic.deathbreakdown.fabric.mixin;

import com.cosmiclogic.deathbreakdown.fabric.DeathBreakdownFabric;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A player really died (a totem would have stopped it before this): make the recap. Only reads; changes nothing. */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerDieMixin {
    @Inject(method = "die", at = @At("HEAD"))
    private void deathbreakdown$die(DamageSource source, CallbackInfo ci) {
        DeathBreakdownFabric.onDeath((ServerPlayer) (Object) this, source);
    }
}
