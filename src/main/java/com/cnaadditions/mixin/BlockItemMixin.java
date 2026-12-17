package com.cnaadditions.mixin;

import com.cnaadditions.PatchedWaterloggable;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Sets WATERLOGGED on placement when the target position holds a water source. Hooked here instead of in each
 * block's getStateForPlacement so it also works for patched blocks that don't override that method.
 */
@Mixin(BlockItem.class)
public abstract class BlockItemMixin {

    @Inject(method = "getPlacementState", at = @At("RETURN"), cancellable = true)
    private void cnaadditions$placeInWater(BlockPlaceContext context, CallbackInfoReturnable<BlockState> cir) {
        BlockState state = cir.getReturnValue();
        if (state != null && state.getBlock() instanceof PatchedWaterloggable && state.hasProperty(BlockStateProperties.WATERLOGGED)) {
            boolean inWaterSource = context.getLevel().getFluidState(context.getClickedPos()).getType() == Fluids.WATER;
            cir.setReturnValue(state.setValue(BlockStateProperties.WATERLOGGED, inWaterSource));
        }
    }
}
