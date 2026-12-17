package com.cnaadditions;

import java.util.Arrays;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/**
 * Marker added to every block class listed in {@link com.cnaadditions.mixin.PatchedBlocksMixin}.
 * Extends SimpleWaterloggedBlock so those blocks get vanilla bucket and fluid-holding behaviour.
 * Unlisted subclasses of a listed class inherit this interface but never get the WATERLOGGED property,
 * so the bucket methods below do nothing for them instead of failing on the missing property.
 */
public interface PatchedWaterloggable extends SimpleWaterloggedBlock {

    /** True only for classes listed directly; subclasses of a listed class are not patched. */
    static boolean isListed(Object block) {
        return Arrays.asList(block.getClass().getInterfaces()).contains(PatchedWaterloggable.class);
    }

    static boolean isWaterlogged(BlockState state) {
        return state.getBlock() instanceof PatchedWaterloggable
                && state.hasProperty(BlockStateProperties.WATERLOGGED)
                && state.getValue(BlockStateProperties.WATERLOGGED);
    }

    @Override
    default boolean canPlaceLiquid(@Nullable Player player, BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) {
        return state.hasProperty(BlockStateProperties.WATERLOGGED)
                && SimpleWaterloggedBlock.super.canPlaceLiquid(player, level, pos, state, fluid);
    }

    @Override
    default boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluidState) {
        return state.hasProperty(BlockStateProperties.WATERLOGGED)
                && SimpleWaterloggedBlock.super.placeLiquid(level, pos, state, fluidState);
    }

    @Override
    default ItemStack pickupBlock(@Nullable Player player, LevelAccessor level, BlockPos pos, BlockState state) {
        return state.hasProperty(BlockStateProperties.WATERLOGGED)
                ? SimpleWaterloggedBlock.super.pickupBlock(player, level, pos, state)
                : ItemStack.EMPTY;
    }
}
