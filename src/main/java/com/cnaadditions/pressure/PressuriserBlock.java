package com.cnaadditions.pressure;

import com.cnaadditions.Registration;
import com.cnaadditions.reactor.control.ReactorPartBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Keeps a PWR-style loop under pressure with the heat of the block below it. Comparator: the loop's pressure. */
public class PressuriserBlock extends ReactorPartBlock implements IBE<PressuriserBlockEntity> {
    public PressuriserBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof PressuriserBlockEntity be ? be.signal() : 0;
    }

    @Override
    public Class<PressuriserBlockEntity> getBlockEntityClass() {
        return PressuriserBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends PressuriserBlockEntity> getBlockEntityType() {
        return Registration.PRESSURISER_BE.get();
    }
}
