package com.cosmiclogic.deathbreakdown.fabric.mixin;

import com.cosmiclogic.deathbreakdown.fabric.DeathBreakdownFabric;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The damage a player takes, before armor: the same point where Forge fires LivingHurtEvent (the start of
 * Player.actuallyHurt, after shields and invulnerability frames). Only reads; changes nothing.
 */
@Mixin(Player.class)
public abstract class PlayerHurtMixin {
    //#if MC >= 1.21.2
    @Inject(method = "actuallyHurt", at = @At("HEAD"))
    private void deathbreakdown$hurt(net.minecraft.server.level.ServerLevel level, DamageSource source, float amount, CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (!self.isInvulnerableTo(level, source)) DeathBreakdownFabric.onHurt(self, source, amount);
    }
    //#else
    @Inject(method = "actuallyHurt", at = @At("HEAD"))
    private void deathbreakdown$hurt(DamageSource source, float amount, CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (!self.isInvulnerableTo(source)) DeathBreakdownFabric.onHurt(self, source, amount);
    }
    //#endif
}
