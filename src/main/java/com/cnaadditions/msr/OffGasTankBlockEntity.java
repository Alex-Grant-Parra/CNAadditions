package com.cnaadditions.msr;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.coolant.CoolantFluids;
import com.cnaadditions.coolant.CoolantPortBlockEntity;
import com.cnaadditions.radiation.Fallout;
import com.cnaadditions.reactor.physics.Params;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/**
 * A molten salt reactor's gas system. Pipes fill it with helium: the cover gas that pushes the salt up from the Drain
 * Tanks into the loop, and the gas a Sparger bubbles through the salt. The xenon and krypton the Sparger carries off
 * are held here while they decay (a half-life of minutes). Breaking the tank lets them out as fallout.
 * <p>
 * Comparator: how full its helium tank is.
 */
public class OffGasTankBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public static final int CAPACITY = 8000;

    private final FluidTank helium = new FluidTank(CAPACITY, s -> s.is(CoolantFluids.HELIUM_TAG)) {
        @Override
        protected void onContentsChanged() {
            changed();
        }
    };
    /** Fission gas held, in units of what a full-power channel sweeps out in 100 ticks. */
    private double gas;
    /** Tritium swept out with it, curies. It does not decay away; a Tritium Removal Unit takes it out. */
    private double tritium;
    /** Helium used but less than 1 mB yet. */
    private double carry;
    private boolean dirty;
    private int syncIn, signal;

    public OffGasTankBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    public IFluidHandler fluidHandler() {
        return helium;
    }

    public int helium() {
        return helium.getFluidAmount();
    }

    /** Uses helium; whole mB come out of the tank, the rest is carried over. Returns false when there was not enough. */
    public boolean useHelium(double mb) {
        if (mb <= 0) return true;
        if (helium.getFluidAmount() + carry < mb) return false;
        carry += mb;
        int n = (int) Math.floor(carry);
        if (n > 0) {
            helium.drain(n, IFluidHandler.FluidAction.EXECUTE);
            carry -= n;
        }
        return true;
    }

    /** Fission gas swept out of the salt into this tank. */
    public void addGas(double units) {
        if (units > 0) {
            gas += units;
            changed();
        }
    }

    public void addTritium(double curies) {
        if (curies > 0) {
            tritium += curies;
            changed();
        }
    }

    public double tritium() {
        return tritium;
    }

    /** Takes up to {@code curies} of tritium out, and returns what was taken. */
    public double removeTritium(double curies) {
        double taken = Math.min(tritium, curies);
        if (taken > 0) {
            tritium -= taken;
            changed();
        }
        return taken;
    }

    public double gas() {
        return gas;
    }

    public int comparator() {
        return signal;
    }

    /** Lets the fission gas out, as when the tank is broken. */
    public void release() {
        Params p = CnaConfig.params();
        double units = gas, curies = tritium;
        gas = 0;
        tritium = 0;
        if ((units > 0 || curies > 0) && level instanceof ServerLevel server && p.offGasFallout > 0 && p.explosionFallout)
            Fallout.get(server).deposit(server, worldPosition, Math.min(p.falloutMax, units * p.offGasFallout + curies * p.msrTritiumFallout), 2);
    }

    private void changed() {
        dirty = true;
        setChanged();
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        if (gas > 0) {
            gas *= Math.exp(-Math.log(2) / (CnaConfig.params().offGasHalfLife * 20));
            if (gas < 1e-3) gas = 0;
        }
        int s = helium.isEmpty() ? 0 : Math.clamp((int) Math.ceil(helium.getFluidAmount() * 15.0 / CAPACITY), 1, 15);
        if (s != signal) {
            signal = s;
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
        if (level.getGameTime() % 20 == 0) dirty = true;
        if (--syncIn <= 0 && dirty) {
            syncIn = 10;
            dirty = false;
            sendData();
        }
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.put("Helium", helium.writeToNBT(registries, new CompoundTag()));
        tag.putDouble("Gas", gas);
        tag.putDouble("Tritium", tritium);
        tag.putDouble("Carry", carry);
        tag.putInt("Signal", signal);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        helium.readFromNBT(registries, tag.getCompound("Helium"));
        gas = tag.getDouble("Gas");
        tritium = tag.getDouble("Tritium");
        carry = tag.getDouble("Carry");
        signal = tag.getInt("Signal");
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.off_gas_tank")).withStyle(ChatFormatting.WHITE));
        tooltip.add(CoolantPortBlockEntity.tankLine("cnaadditions.goggles.off_gas.helium", helium));
        tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.off_gas.gas",
                String.format(Locale.ROOT, "%.0f", gas))).withStyle(gas > 0 ? ChatFormatting.GOLD : ChatFormatting.GRAY));
        tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.off_gas.tritium",
                String.format(Locale.ROOT, "%.0f", tritium))).withStyle(ChatFormatting.GRAY));
        return true;
    }
}
