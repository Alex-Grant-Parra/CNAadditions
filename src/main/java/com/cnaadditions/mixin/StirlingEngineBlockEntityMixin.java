package com.cnaadditions.mixin;

import com.cnaadditions.waste.WasteHeat;
import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import net.minecraft.world.level.Level;
import org.antarcticgardens.cna.content.heat.stirling.StirlingEngineBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * CNA's Stirling Engine only runs at 16 or 32 RPM. Standing on High Level Waste it instead turns 2 RPM for each block
 * in the column, so one block is worth 64 SU. The check replaces CNA's own heat step, which runs once a second.
 */
@Mixin(StirlingEngineBlockEntity.class)
public abstract class StirlingEngineBlockEntityMixin {
    @Shadow(remap = false)
    public float speed;

    @Inject(method = "tick", cancellable = true, at = @At(value = "INVOKE",
            target = "Lorg/antarcticgardens/cna/content/heat/HeatBlockEntity;transferAround(Lnet/minecraft/world/level/block/entity/BlockEntity;)V"))
    private void cnaadditions$wasteHeat(CallbackInfo ci) {
        GeneratingKineticBlockEntity self = (GeneratingKineticBlockEntity) (Object) this;
        Level level = self.getLevel();
        int blocks = WasteHeat.blocksUnder(level, self.getBlockPos());
        if (blocks == 0) return;
        ci.cancel();
        // The client is sent the speed; it has nothing to work out.
        float turns = blocks * WasteHeat.RPM_PER_BLOCK;
        if (level.isClientSide || speed == turns) return;
        speed = turns;
        self.updateGeneratedRotation();
        self.setChanged();
    }
}
