package com.cnaadditions.coolant;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.reactor.physics.ReactorType.Coolant;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/**
 * A Heat Exchanger with nowhere to put the heat: hot coolant piped in (steam or hot CO2) is cooled back into cold
 * coolant (water or CO2) and its heat is dumped to the air. It never fills up, so a reactor's loop keeps flowing when
 * the exchangers stop (no heat pipes, heaters all full) or while the plant is being built. Nothing can use the heat it
 * dumps, and it is not a CNA heat block: heat pipes do not connect to it.
 */
public class EmergencyRadiatorBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public static final int CAPACITY = HeatExchangerBlockEntity.CAPACITY;
    /** Most hot coolant cooled per tick, the same as an exchanger. */
    public static final int RATE = HeatExchangerBlockEntity.RATE;
    /** Ticks over which the cooling rate is counted. */
    static final int WINDOW = 20;

    private final FluidTank hot = new FluidTank(CAPACITY, this::acceptsHot) {
        @Override
        protected void onContentsChanged() {
            changed();
        }
    };
    private final FluidTank cold = new FluidTank(CAPACITY) {
        @Override
        protected void onContentsChanged() {
            changed();
        }
    };
    private final IFluidHandler handler = new Handler();
    private int syncIn;
    private boolean dirty;
    /** Counted over the current window; the rates below are the last full window, per second. */
    private int windowTicks, windowMb;
    private double windowHeat;
    private int mbPerSecond;
    private float heatPerSecond;
    private int signal;

    public EmergencyRadiatorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    public IFluidHandler fluidHandler() {
        return handler;
    }

    private boolean acceptsHot(FluidStack stack) {
        Coolant kind = CoolantFluids.hotKind(stack);
        if (kind == Coolant.NONE) return false;
        if (!cold.isEmpty() && CoolantFluids.coldKind(cold.getFluid()) != kind.cold()) return false;
        return hot.isEmpty() || hot.getFluid().getFluid().isSame(stack.getFluid());
    }

    private void changed() {
        dirty = true;
        setChanged();
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        cool();
        if (++windowTicks >= WINDOW) closeWindow();
        if (--syncIn <= 0 && dirty) {
            syncIn = 10;
            dirty = false;
            sendData();
        }
    }

    /** Turns hot coolant into cold coolant, limited only by the rate and room in the cold tank. */
    private void cool() {
        Coolant kind = CoolantFluids.hotKind(hot.getFluid());
        if (kind == Coolant.NONE) return;
        Fluid out = CoolantFluids.cold(kind);
        if (out == null || (!cold.isEmpty() && !cold.getFluid().is(out))) return;
        int n = Math.min(Math.min(hot.getFluidAmount(), cold.getSpace()), RATE);
        if (n <= 0) return;
        hot.drain(n, IFluidHandler.FluidAction.EXECUTE);
        cold.fill(new FluidStack(out, n), IFluidHandler.FluidAction.EXECUTE);
        windowMb += n;
        windowHeat += n * kind.heatPerMb(CnaConfig.params());
    }

    /** Publishes the last second's cooling and updates comparators when their level changes. */
    private void closeWindow() {
        double scale = 20.0 / windowTicks;
        int mb = (int) Math.round(windowMb * scale);
        float rate = (float) (windowHeat * scale);
        windowTicks = 0;
        windowMb = 0;
        windowHeat = 0;
        if (mb != mbPerSecond || Math.abs(rate - heatPerSecond) > 0.5f) {
            mbPerSecond = mb;
            heatPerSecond = rate;
            changed();
        }
        int s = HeatExchangerBlockEntity.comparatorLevel(heatPerSecond);
        if (s != signal) {
            signal = s;
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }

    /** Comparator level on the exchanger's scale: one per 500 heat a second dumped, so any cooling reads at least 1. */
    public int signal() {
        return signal;
    }

    public int mbPerSecond() {
        return mbPerSecond;
    }

    public float heatPerSecond() {
        return heatPerSecond;
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.put("Hot", hot.writeToNBT(registries, new CompoundTag()));
        tag.put("Cold", cold.writeToNBT(registries, new CompoundTag()));
        tag.putInt("MbPerSecond", mbPerSecond);
        tag.putFloat("HeatPerSecond", heatPerSecond);
        tag.putInt("Signal", signal);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        hot.readFromNBT(registries, tag.getCompound("Hot"));
        cold.readFromNBT(registries, tag.getCompound("Cold"));
        mbPerSecond = tag.getInt("MbPerSecond");
        heatPerSecond = tag.getFloat("HeatPerSecond");
        signal = tag.getInt("Signal");
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.emergency_radiator")).withStyle(ChatFormatting.WHITE));
        Component fluid = hot.isEmpty() ? Component.translatable("cnaadditions.goggles.hot_coolant") : hot.getFluid().getHoverName();
        tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.converting", mbPerSecond, fluid))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.heat_dumped",
                Math.round(heatPerSecond), signal)).withStyle(heatPerSecond > 0 ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY));
        tooltip.add(CoolantPortBlockEntity.tankLine("cnaadditions.goggles.coolant_hot", hot));
        tooltip.add(CoolantPortBlockEntity.tankLine("cnaadditions.goggles.coolant_cold", cold));
        return true;
    }

    /** Pipes: fill goes to the hot tank, drain comes from the cold tank. */
    private final class Handler implements IFluidHandler {
        @Override
        public int getTanks() {
            return 2;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return tank == 0 ? hot.getFluid() : cold.getFluid();
        }

        @Override
        public int getTankCapacity(int tank) {
            return CAPACITY;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return tank == 0 && acceptsHot(stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return hot.fill(resource, action);
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return cold.drain(resource, action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return cold.drain(maxDrain, action);
        }
    }
}
