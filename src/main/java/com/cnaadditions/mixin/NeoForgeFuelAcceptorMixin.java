package com.cnaadditions.mixin;

import com.cnaadditions.fuel.PortItemHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import org.antarcticgardens.cna.neoforge.content.nuclear.reactor.fuelacceptor.NeoForgeReactorFuelAcceptorBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives the refuelling port its own item access: fuel in, spent assemblies out. */
@Mixin(NeoForgeReactorFuelAcceptorBlockEntity.class)
public abstract class NeoForgeFuelAcceptorMixin {
    @Shadow(remap = false) public IItemHandler capability;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void cnaadditions$portHandler(BlockEntityType<?> type, BlockPos pos, BlockState state, CallbackInfo ci) {
        NeoForgeReactorFuelAcceptorBlockEntity self = (NeoForgeReactorFuelAcceptorBlockEntity) (Object) this;
        capability = new PortItemHandler(self.container, self);
    }
}
