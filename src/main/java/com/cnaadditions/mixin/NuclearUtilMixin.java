package com.cnaadditions.mixin;

import com.cnaadditions.radiation.Radiation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.antarcticgardens.cna.content.nuclear.NuclearUtil;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces Create: New Age's radiation (poisoning for anyone in sight within a radius, unless wearing leather) with the
 * radiation field. A lit reactor rod with no Reactor Controller becomes an emitter at full strength; corium is radioactive
 * through the block data map, so its own call is dropped. With radiation turned off in the config CNA's rule stays.
 */
@Mixin(NuclearUtil.class)
public abstract class NuclearUtilMixin {
    @Inject(method = "createRadiation", at = @At("HEAD"), cancellable = true, remap = false)
    private static void cnaadditions$field(int radius, Level level, BlockPos pos, CallbackInfo ci) {
        if (!Radiation.params().enabled) return;
        ci.cancel();
        if (level instanceof ServerLevel server && level.getBlockState(pos).getBlock() instanceof ReactorRodBlock) {
            Radiation.emit(server, pos, Radiation.params().rodStrength, 60);
        }
    }
}
