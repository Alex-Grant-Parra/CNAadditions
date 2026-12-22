package com.cnaadditions.msr;

import com.cnaadditions.Registration;
import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** An electromagnetic isotope separator, turned by a cogwheel. See {@link CalutronBlockEntity}. */
public class CalutronBlock extends KineticBlock implements IBE<CalutronBlockEntity> {
    public CalutronBlock(Properties properties) {
        super(properties);
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return Direction.Axis.Y;
    }

    @Override
    public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return face.getAxis() == Direction.Axis.Y;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** Progress of the separation under way, 0 to 15. */
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof CalutronBlockEntity be ? be.comparator() : 0;
    }

    @Override
    public Class<CalutronBlockEntity> getBlockEntityClass() {
        return CalutronBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends CalutronBlockEntity> getBlockEntityType() {
        return Registration.CALUTRON_BE.get();
    }
}
