package com.cnaadditions.pressure;

import com.cnaadditions.Registration;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Boils clean water with the heat of a PWR-style core's pressurised water. Sides: primary loop. Bottom: water in. Top: steam out. */
public class SteamGeneratorBlock extends Block implements IBE<SteamGeneratorBlockEntity>, IWrenchable {
    public SteamGeneratorBlock(Properties properties) {
        super(properties);
    }

    /** Breaking one under pressure lets its steam out at once. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof SteamGeneratorBlockEntity be) be.release();
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof SteamGeneratorBlockEntity be ? be.signal() : 0;
    }

    @Override
    public Class<SteamGeneratorBlockEntity> getBlockEntityClass() {
        return SteamGeneratorBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends SteamGeneratorBlockEntity> getBlockEntityType() {
        return Registration.STEAM_GENERATOR_BE.get();
    }
}
