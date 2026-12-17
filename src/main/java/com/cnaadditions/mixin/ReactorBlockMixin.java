package com.cnaadditions.mixin;

import com.cnaadditions.fuel.FuelChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.antarcticgardens.cna.content.nuclear.reactor.ReactorBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A fuel channel that is broken drops the assembly it held. */
@Mixin(ReactorBlock.class)
public abstract class ReactorBlockMixin {
    @Inject(method = "onRemove", at = @At("HEAD"))
    private void cnaadditions$dropAssembly(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved, CallbackInfo ci) {
        if (level.isClientSide || state.is(newState.getBlock())) return;
        if (level.getBlockEntity(pos) instanceof FuelChannel ch && ch.cnaadditions$hasAssembly()) {
            ItemStack stack = ch.cnaadditions$unload();
            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
        }
    }
}
