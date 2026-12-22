package com.cnaadditions.msr;

import com.cnaadditions.Registration;
import com.cnaadditions.reactor.control.ReactorPartBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Where fuel salt and fissile make-up go into a molten salt plant. See {@link SaltFeedPortBlockEntity}. */
public class SaltFeedPortBlock extends ReactorPartBlock implements IBE<SaltFeedPortBlockEntity>, SaltPart {
    public SaltFeedPortBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
    }

    @Override
    public Kind saltKind() {
        return Kind.FEED_PORT;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        IBE.onRemove(state, level, pos, newState);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** 15 while the core asks for fissile make-up. */
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof SaltFeedPortBlockEntity be ? be.comparator() : 0;
    }

    @Override
    public Class<SaltFeedPortBlockEntity> getBlockEntityClass() {
        return SaltFeedPortBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends SaltFeedPortBlockEntity> getBlockEntityType() {
        return Registration.SALT_FEED_PORT_BE.get();
    }
}
