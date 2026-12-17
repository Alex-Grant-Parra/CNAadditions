package com.cnaadditions.mixin;

import com.cnaadditions.Registration;
import com.cnaadditions.fuel.FuelAssemblyItem;
import com.cnaadditions.fuel.FuelChannel;
import com.cnaadditions.reactor.control.ControlledRod;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import net.minecraft.core.BlockPos;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hands a CNA reactor rod to a Reactor Controller. While a controller owns the rod, the controller adds its heat
 * and burns its fuel; this tick keeps the rest of CNA's rod behaviour (overheating, meltdown, heat sharing between
 * rods, radiation, the lit state). A rod whose controller's chunk is not ticking holds completely still. A rod with
 * no controller, or whose controller is gone or no longer claims it, runs CNA's own tick unchanged.
 * <p>
 * The rod is also a fuel channel holding one assembly. While loaded, CNA's {@code fuel} field is the assembly's
 * remaining life. Fuel already in a rod from before assemblies existed becomes a legacy assembly with that life.
 */
@Mixin(ReactorRodBlockEntity.class)
public abstract class ReactorRodBlockEntityMixin extends BlockEntity implements ControlledRod, FuelChannel {
    @Shadow int twoSeconds;
    @Shadow private boolean working;
    @Shadow public float heat;
    @Shadow public int fuel;

    @Unique private BlockPos cnaadditions$controller;
    @Unique private ItemStack cnaadditions$assembly = ItemStack.EMPTY;
    @Unique private double cnaadditions$burnCarry;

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

    @Override
    public boolean cnaadditions$coolantCooled() {
        BlockPos owner = cnaadditions$controller;
        if (owner == null || level == null || !level.isLoaded(owner)) return false;
        return level.getBlockEntity(owner) instanceof ReactorControllerBlockEntity c && c.controls(worldPosition) && c.reactorType().coolantCooled();
    }

    // ------------------------------------------------------------------ fuel channel

    @Override
    public ItemStack cnaadditions$assembly() {
        cnaadditions$syncFuel();
        return cnaadditions$assembly;
    }

    @Override
    public int cnaadditions$remaining() {
        cnaadditions$syncFuel();
        return cnaadditions$assembly.isEmpty() ? 0 : Math.max(fuel, 0);
    }

    @Override
    public void cnaadditions$load(ItemStack assembly) {
        cnaadditions$syncFuel();
        if (!cnaadditions$assembly.isEmpty() || assembly.isEmpty()) return;
        cnaadditions$assembly = assembly.copyWithCount(1);
        fuel = FuelAssemblyItem.remaining(cnaadditions$assembly);
        cnaadditions$burnCarry = 0;
        cnaadditions$changed();
    }

    @Override
    public ItemStack cnaadditions$unload() {
        cnaadditions$syncFuel();
        if (cnaadditions$assembly.isEmpty()) return ItemStack.EMPTY;
        ItemStack out = FuelAssemblyItem.withRemaining(cnaadditions$assembly, fuel);
        cnaadditions$assembly = ItemStack.EMPTY;
        fuel = 0;
        cnaadditions$burnCarry = 0;
        cnaadditions$changed();
        return out;
    }

    @Override
    public double cnaadditions$burnCarry() {
        return cnaadditions$burnCarry;
    }

    @Override
    public void cnaadditions$setBurnCarry(double carry) {
        cnaadditions$burnCarry = carry;
    }

    @Unique
    private void cnaadditions$changed() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    /**
     * Keeps {@code fuel} and the assembly in step. Fuel with no assembly (an old world, or another mod writing the
     * field) becomes a legacy assembly with that much life; with no assembly a channel holds no fuel. Run on every
     * access, so a controller that reads the rod before the rod's own first tick already sees the assembly.
     */
    @Unique
    private void cnaadditions$syncFuel() {
        if (cnaadditions$assembly.isEmpty() && fuel > 0) {
            cnaadditions$assembly = new ItemStack(Registration.LEGACY_FUEL_ASSEMBLY.get());
            setChanged();
        } else if (!cnaadditions$assembly.isEmpty() && fuel < 0) {
            fuel = 0;
        }
    }

    // ------------------------------------------------------------------ tick

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void cnaadditions$controlledTick(BlockPos pos, Level world, BlockState state, CallbackInfo ci) {
        cnaadditions$syncFuel();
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
        if (!cnaadditions$assembly.isEmpty()) tag.put("cnaadditions:assembly", cnaadditions$assembly.save(registries));
    }

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void cnaadditions$loadNbt(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        cnaadditions$controller = NbtUtils.readBlockPos(tag, "cnaadditions:controller").orElse(null);
        cnaadditions$assembly = tag.contains("cnaadditions:assembly")
                ? ItemStack.parseOptional(registries, tag.getCompound("cnaadditions:assembly")) : ItemStack.EMPTY;
    }

    @Inject(method = "addToGoggleTooltip", at = @At("TAIL"), remap = false)
    private void cnaadditions$goggles(List<Component> tooltip, boolean sneaking, CallbackInfoReturnable<Boolean> cir) {
        if (cnaadditions$assembly.isEmpty()) {
            tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.channel_empty")).withStyle(ChatFormatting.GRAY));
            return;
        }
        int remaining = cnaadditions$remaining();
        tooltip.add(Component.literal("    ").append(cnaadditions$assembly.getItem().getName(FuelAssemblyItem.withRemaining(cnaadditions$assembly.copy(), remaining)))
                .withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.tooltip.assembly.burnup",
                String.format(Locale.ROOT, "%.1f%%", FuelAssemblyItem.burnup(remaining) * 100))).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.tooltip.assembly.life",
                FuelAssemblyItem.formatTicks(remaining))).withStyle(ChatFormatting.GRAY));
    }
}
