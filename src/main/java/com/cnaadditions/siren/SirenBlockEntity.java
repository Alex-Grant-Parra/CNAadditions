package com.cnaadditions.siren;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Lets a client keep one looping sound for each siren. Nothing is saved: the signal is in the block state. */
public class SirenBlockEntity extends BlockEntity {
    /** Client only: the sound playing for this siren, or null. */
    public Object sound;

    public SirenBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** Redstone strength of the block behind, 0 when silent. */
    public int power() {
        return getBlockState().hasProperty(SirenBlock.POWER) ? getBlockState().getValue(SirenBlock.POWER) : 0;
    }
}
