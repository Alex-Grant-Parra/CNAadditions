package com.cnaadditions.tritium;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.coolant.CalandriaBlockEntity;
import com.cnaadditions.coolant.CoolantPortBlockEntity;
import com.cnaadditions.fuel.ProcessFluids;
import com.cnaadditions.msr.OffGasTankBlockEntity;
import com.cnaadditions.reactor.physics.Params;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/**
 * A Tritium Removal Unit, after the plant that strips tritium from CANDU heavy water (catalytic exchange and cryogenic
 * distillation). Against one or more Calandria Tanks, while turning, it processes a side stream of their heavy water
 * (up to {@link Params#tritiumRemovalThroughput} mB/t at {@link Params#tritiumRemovalFullRpm}, less when slower), takes
 * most of the tritium out and hands the heavy water straight back. The tritium collects as tritium gas, which pipes can
 * draw from any face. With its tank full it stops. Tanks share their tritium, so one unit cleans a whole vessel.
 * Against a molten salt reactor's Off-gas Tank, it takes out the tritium the Sparger carried there.
 */
public class TritiumRemovalUnitBlockEntity extends KineticBlockEntity {
    public static final int CAPACITY = 4000;

    public enum Status {
        NO_SPEED, NO_CALANDRIA, FULL, RUNNING;

        public String key() {
            return "cnaadditions.tritium_removal.status." + name().toLowerCase(Locale.ROOT);
        }
    }

    private final FluidTank gas = new FluidTank(CAPACITY, s -> s.getFluid().isSame(ProcessFluids.TRITIUM.get())) {
        @Override
        protected void onContentsChanged() {
            changed();
        }
    };
    private final IFluidHandler handler = new Handler();
    /** Tritium taken out but less than 1 mB of gas yet, curies. */
    private double carry;
    private Status status = Status.NO_CALANDRIA;
    /** Curies removed per hour, averaged over the last second; and the tritium concentration of the tanks it serves. */
    private double ciPerHour, concentration;
    private double windowCi;
    private int windowTicks, signal, syncIn;
    private boolean dirty;

    public TritiumRemovalUnitBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public IFluidHandler fluidHandler() {
        return handler;
    }

    public int comparator() {
        return signal;
    }

    public int gasAmount() {
        return gas.getFluidAmount();
    }

    public Status status() {
        return status;
    }

    private void changed() {
        dirty = true;
        setChanged();
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        run(CnaConfig.params());
        int s = gas.isEmpty() ? 0 : Math.clamp((int) Math.ceil(gas.getFluidAmount() * 15.0 / CAPACITY), 1, 15);
        if (s != signal) {
            signal = s;
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
        if (--syncIn <= 0 && dirty) {
            syncIn = 10;
            dirty = false;
            sendData();
        }
    }

    private void run(Params p) {
        List<CalandriaBlockEntity> tanks = new ArrayList<>();
        double c = 0;
        for (Direction d : Direction.values())
            if (level.getBlockEntity(worldPosition.relative(d)) instanceof CalandriaBlockEntity t && t.amount() > 0) {
                tanks.add(t);
                c += t.tritiumConcentration();
            }
        List<OffGasTankBlockEntity> offGas = new ArrayList<>();
        for (Direction d : Direction.values())
            if (level.getBlockEntity(worldPosition.relative(d)) instanceof OffGasTankBlockEntity t) offGas.add(t);
        double share = Math.min(1, Math.abs(getSpeed()) / Math.max(1, p.tritiumRemovalFullRpm));
        Status st;
        double removed = 0;
        if (tanks.isEmpty() && offGas.isEmpty()) st = Status.NO_CALANDRIA;
        else if (share <= 0) st = Status.NO_SPEED;
        else if (gas.getSpace() <= 0) st = Status.FULL;
        else {
            st = Status.RUNNING;
            double each = tanks.isEmpty() ? 0 : p.tritiumRemovalThroughput * share / tanks.size();
            for (CalandriaBlockEntity t : tanks) removed += t.removeTritium(each, p.tritiumRemovalEfficiency);
            for (OffGasTankBlockEntity t : offGas) removed += t.removeTritium(p.msrTritiumStripPerTick * share / offGas.size());
            carry += removed / Math.max(1e-9, p.tritiumCiPerMb);
            int n = (int) Math.floor(carry);
            if (n > 0) {
                int filled = gas.fill(new FluidStack(ProcessFluids.TRITIUM.get(), n), IFluidHandler.FluidAction.EXECUTE);
                carry -= filled;
                if (filled < n) carry = Math.min(carry, 1); // the rest is lost up the stack: the tank is full
            }
        }
        windowCi += removed;
        if (++windowTicks >= 20) {
            ciPerHour = windowCi / windowTicks * 72000;
            windowCi = 0;
            windowTicks = 0;
            changed();
        }
        double conc = tanks.isEmpty() ? 0 : c / tanks.size();
        if (st != status || Math.abs(conc - concentration) > 0.05) changed();
        status = st;
        concentration = conc;
    }

    /** Pipes draw tritium gas from any face; nothing goes in. */
    private class Handler implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int t) {
            return gas.getFluid();
        }

        @Override
        public int getTankCapacity(int t) {
            return CAPACITY;
        }

        @Override
        public boolean isFluidValid(int t, FluidStack stack) {
            return false;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return gas.drain(resource, action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return gas.drain(maxDrain, action);
        }
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.put("Gas", gas.writeToNBT(registries, new CompoundTag()));
        tag.putDouble("Carry", carry);
        tag.putString("Status", status.name());
        tag.putDouble("CiPerHour", ciPerHour);
        tag.putDouble("Concentration", concentration);
        tag.putInt("Signal", signal);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        gas.readFromNBT(registries, tag.getCompound("Gas"));
        carry = tag.getDouble("Carry");
        try {
            status = Status.valueOf(tag.getString("Status"));
        } catch (IllegalArgumentException e) {
            status = Status.NO_CALANDRIA;
        }
        ciPerHour = tag.getDouble("CiPerHour");
        concentration = tag.getDouble("Concentration");
        signal = tag.getInt("Signal");
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(line(Component.translatable("block.cnaadditions.tritium_removal_unit"), ChatFormatting.WHITE));
        Component st = status == Status.NO_SPEED
                ? Component.translatable(status.key(), (int) Math.round(CnaConfig.params().tritiumRemovalFullRpm))
                : Component.translatable(status.key());
        tooltip.add(line(st, status == Status.RUNNING ? ChatFormatting.GREEN : ChatFormatting.GOLD));
        if (status != Status.NO_CALANDRIA)
            tooltip.add(line(Component.translatable("cnaadditions.goggles.tritium_removal.moderator",
                    String.format(Locale.ROOT, "%.1f", concentration)), ChatFormatting.GRAY));
        tooltip.add(line(Component.translatable("cnaadditions.goggles.tritium_removal.rate",
                String.format(Locale.ROOT, "%.1f", ciPerHour)), ChatFormatting.GRAY));
        tooltip.add(CoolantPortBlockEntity.tankLine("cnaadditions.goggles.tritium_removal.gas", gas));
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        return true;
    }

    private static Component line(Component c, ChatFormatting style) {
        return Component.literal("    ").append(c).withStyle(style);
    }
}
