package com.cnaadditions.radiation;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.common.util.INBTSerializable;

/**
 * The radiation dose a living entity carries (saved), and the rate it was last exposed to (not saved). The dose rises
 * with exposure and falls back with a half-life; a player who dies starts again with none.
 */
public final class RadiationDose implements INBTSerializable<CompoundTag> {
    /** mSv absorbed, after armour, less what the body has recovered. */
    public double dose;
    /** mSv/s at the entity before armour, over the last pulse: what a Geiger Counter reads. */
    public double rate;
    /** mSv/s absorbed after armour over the last pulse. */
    public double absorbedRate;
    /** Accumulators for the pulse in progress. */
    double pulseAmbient, pulseAbsorbed;

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("dose", dose);
        return tag;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag tag) {
        dose = tag.getDouble("dose");
    }
}
