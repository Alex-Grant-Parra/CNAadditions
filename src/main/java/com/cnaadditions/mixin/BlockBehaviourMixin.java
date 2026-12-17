package com.cnaadditions.mixin;

import com.cnaadditions.PatchedWaterloggable;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Makes a waterlogged patched block report a still water source as its fluid, like vanilla waterlogged blocks. */
@Mixin(BlockBehaviour.class)
public abstract class BlockBehaviourMixin {

    @Inject(method = "getFluidState", at = @At("HEAD"), cancellable = true)
    private void cnaadditions$waterFluid(BlockState state, CallbackInfoReturnable<FluidState> cir) {
        if (PatchedWaterloggable.isWaterlogged(state)) {
            cir.setReturnValue(Fluids.WATER.getSource(false));
        }
    }
}
