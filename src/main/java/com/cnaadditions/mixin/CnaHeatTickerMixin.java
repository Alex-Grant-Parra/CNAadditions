package com.cnaadditions.mixin;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.antarcticgardens.cna.content.heat.heater.HeaterBlock;
import org.antarcticgardens.cna.content.heat.pipe.HeatPipeBlock;
import org.antarcticgardens.cna.content.heat.pump.HeatPumpBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * CNA runs its heater, heat pipe and heat pump updates on the client as well as the server. The client's copy of the
 * heat is only resynced every 160 ticks, so in between a client heater spends heat it never receives and shows itself
 * dropping to kindled or fading while the server keeps it seething, and a client heat pump reads as pumping nothing.
 * The server already sends every heater level change, so these updates now run on the server only.
 */
@Mixin({HeaterBlock.class, HeatPipeBlock.class, HeatPumpBlock.class})
public abstract class CnaHeatTickerMixin {
    @Inject(method = "getTicker", at = @At("HEAD"), cancellable = true)
    private <T extends BlockEntity> void cnaadditions$serverOnly(Level level, BlockState state, BlockEntityType<T> type,
                                                                CallbackInfoReturnable<BlockEntityTicker<T>> cir) {
        if (level.isClientSide) cir.setReturnValue(null);
    }
}
