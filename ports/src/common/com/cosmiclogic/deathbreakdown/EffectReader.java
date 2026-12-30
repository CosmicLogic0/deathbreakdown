package com.cosmiclogic.deathbreakdown;

import com.cosmiclogic.deathbreakdown.core.Effect;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
//#if MC >= 1.19.3 && MC < 1.20.5
import net.minecraft.core.registries.BuiltInRegistries;
//#elif MC < 1.19.3
import net.minecraft.core.Registry;
//#endif

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/** Reads the potion effects someone has into plain {@link Effect} (1.9.0). */
public final class EffectReader {
    private EffectReader() {}

    public static List<Effect> read(LivingEntity e) {
        Collection<MobEffectInstance> active = e.getActiveEffects();
        if (active.isEmpty()) return Collections.emptyList(); // nearly always: this runs ten times a second
        List<Effect> out = new ArrayList<>();
        for (MobEffectInstance i : active) {
            try {
                //#if MC >= 1.20.5
                MobEffect effect = i.getEffect().value();
                String id = i.getEffect().getRegisteredName();
                //#elif MC >= 1.19.3
                MobEffect effect = i.getEffect();
                String id = String.valueOf(BuiltInRegistries.MOB_EFFECT.getKey(effect));
                //#else
                MobEffect effect = i.getEffect();
                String id = String.valueOf(Registry.MOB_EFFECT.getKey(effect));
                //#endif
                int ticks = i.getDuration(); // below 0 = infinite
                out.add(new Effect(id, effect.getDisplayName().getString(), i.getAmplifier() + 1, ticks < 0 ? Effect.NO_END : ticks * 50L));
            } catch (RuntimeException ex) {
                // A modded effect that can't say what it is must not cost the player their recap.
            }
        }
        return out;
    }
}
