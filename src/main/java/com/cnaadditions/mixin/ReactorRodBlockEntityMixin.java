package com.cnaadditions.mixin;

import com.cnaadditions.reactor.control.ControlledRod;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.antarcticgardens.cna.config.CNAConfig;
import org.antarcticgardens.cna.config.ServerConfig;
import org.antarcticgardens.cna.content.heat.HeatBlockEntity;
import org.antarcticgardens.cna.content.nuclear.NuclearUtil;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlock;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hands a CNA reactor rod to a Reactor Controller. While a controller owns the rod, the controller adds its heat
 * and burns its fuel; this tick keeps the rest of CNA's rod behaviour (overheating, meltdown, heat sharing between
 * rods, radiation, the lit state). A rod whose controller's chunk is not ticking holds completely still. A rod with
 * no controller, or whose controller is gone or no longer claims it, runs CNA's own tick unchanged.
 */
@Mixin(ReactorRodBlockEntity.class)
public abstract class ReactorRodBlockEntityMixin extends BlockEntity implements ControlledRod {
    @Shadow int twoSeconds;
    @Shadow private boolean working;
    @Shadow public float heat;
    @Shadow public int fuel;

    @Unique private BlockPos cnaadditions$controller;

    private ReactorRodBlockEntityMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Shadow
    static <T extends BlockEntity & HeatBlockEntity> void transferAroundRodOnly(T self) {
        throw new AssertionError();
    }

    @Override
    public BlockPos cnaadditions$getController() {
        return cnaadditions$controller;
    }

    @Override
    public void cnaadditions$setController(BlockPos controller) {
        cnaadditions$controller = controller == null ? null : controller.immutable();
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void cnaadditions$controlledTick(BlockPos pos, Level world, BlockState state, CallbackInfo ci) {
        BlockPos owner = cnaadditions$controller;
        if (owner == null) return;
        if (world.isClientSide) {
            ci.cancel(); // the server sends heat and fuel; don't predict CNA's legacy burn on the client
            return;
        }
        if (!world.isLoaded(owner) || !world.shouldTickBlocksAt(owner)) {
            ci.cancel(); // controller unloaded: hold still until it is back
            return;
        }
        if (!(world.getBlockEntity(owner) instanceof ReactorControllerBlockEntity controller) || !controller.controls(pos)) {
            cnaadditions$controller = null; // released: back to CNA's own behaviour from this tick
            setChanged();
            return;
        }
        ci.cancel();
        if (controller.isFrozen()) return;

        ReactorRodBlockEntity self = (ReactorRodBlockEntity) (Object) this;
        ServerConfig config = CNAConfig.getServer();
        double multiplier = config.overheatingMultiplier.get();
        if (multiplier > 0 && heat > 16000.0 * multiplier) {
            heat = (float) (heat - config.nuclearReactorRodHeatLoss.get());
            setChanged();
            float radius = config.radiationDamageExplosionScale.get().floatValue() * config.reactorOverheatExplosionMultiplier.get().floatValue();
            boolean fire = config.radiationDamageExplosionFire.get() && config.reactorOverheatExplosionMultiplier.get().floatValue() > 0;
            HeatBlockEntity.handleOverheat(self, () -> ((ReactorRodBlock) state.getBlock()).explode(world, pos, state, radius, fire));
            if (self.isRemoved()) return;
        }

        boolean active = controller.rodActive(fuel > 0);
        if (++twoSeconds > 40) {
            transferAroundRodOnly(self);
            twoSeconds = 0;
            if (active) NuclearUtil.createRadiation(8, world, pos);
        }
        if (active != working || state.getValue(ReactorRodBlock.ACTIVE) != active) {
            working = active;
            world.setBlock(pos, state.setValue(ReactorRodBlock.ACTIVE, active), 3);
        }
    }

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void cnaadditions$save(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        if (cnaadditions$controller != null) tag.put("cnaadditions:controller", NbtUtils.writeBlockPos(cnaadditions$controller));
    }

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void cnaadditions$load(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        cnaadditions$controller = NbtUtils.readBlockPos(tag, "cnaadditions:controller").orElse(null);
    }
}
