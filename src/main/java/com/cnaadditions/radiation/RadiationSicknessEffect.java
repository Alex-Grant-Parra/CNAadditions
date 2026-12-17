package com.cnaadditions.radiation;

import com.cnaadditions.CnaAdditions;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

/**
 * Radiation sickness, kept on an entity for as long as its dose is over a stage's threshold. The amplifier is the stage
 * less one: 0 mild, 1 sick, 2 severe, 3 lethal. Milk takes it away only until the next radiation pulse puts it back,
 * because the dose stays. Severe sickness does a point of damage every 4 seconds, about what a well-fed player heals;
 * lethal sickness does 3 points every 2 seconds.
 */
public class RadiationSicknessEffect extends MobEffect {
    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(CnaAdditions.MOD_ID, "radiation"));

    public RadiationSicknessEffect() {
        super(MobEffectCategory.HARMFUL, 0x7FCC33);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return amplifier >= 2; // the pulse refreshes the effect, so its duration cannot time the damage: the entity's age does
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity.level().isClientSide || entity.tickCount % (amplifier >= 3 ? 40 : 80) != 0) return true;
        DamageSource source = new DamageSource(entity.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE));
        entity.hurt(source, amplifier >= 3 ? 3f : 1f);
        return true;
    }
}
