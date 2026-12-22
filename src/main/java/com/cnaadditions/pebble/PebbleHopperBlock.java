package com.cnaadditions.pebble;

import com.cnaadditions.Registration;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** The top of a pebble column; see {@link PebbleHopperBlockEntity}. Funnels and chutes feed it fuel pebbles. */
public class PebbleHopperBlock extends Block implements IBE<PebbleHopperBlockEntity>, IWrenchable {
    public PebbleHopperBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        IBE.onRemove(state, level, pos, newState);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof PebbleHopperBlockEntity be ? be.signal() : 0;
    }

    @Override
    public Class<PebbleHopperBlockEntity> getBlockEntityClass() {
        return PebbleHopperBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends PebbleHopperBlockEntity> getBlockEntityType() {
        return Registration.PEBBLE_HOPPER_BE.get();
    }
}
