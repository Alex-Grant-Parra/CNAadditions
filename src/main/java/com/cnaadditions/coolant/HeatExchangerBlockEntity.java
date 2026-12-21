package com.cnaadditions.coolant;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.reactor.physics.ReactorType.Coolant;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.antarcticgardens.cna.config.CNAConfig;
import org.antarcticgardens.cna.content.heat.HeatBlockEntity;
import org.antarcticgardens.cna.content.heat.heater.HeaterBlock;
import org.antarcticgardens.cna.content.heat.heater.HeaterBlockEntity;
import org.antarcticgardens.cna.content.heat.pipe.HeatPipeBlockEntity;
import org.antarcticgardens.cna.content.heat.pump.HeatPumpBlockEntity;

/**
 * Closes a reactor's coolant loop. Hot coolant piped in (steam or hot CO2) gives up its heat and leaves as cold
 * coolant (water or CO2) for the pumps to return to the reactor. The heat goes into a CNA heat store that heat pipes,
 * stirling engines and heat pumps draw from, exactly as from a reactor heat vent. When nothing draws the heat away the
 * store fills, the exchanger stops, and hot coolant backs up into the reactor, which then trips.
 * <p>
 * CNA moves heat by averaging neighbours once a second, which cannot carry a reactor's output far: a grid of heaters
 * fed through one face would starve while the store sat full. So the exchanger also feeds its heat network (the heat
 * pipes, heat pumps and CNA Heaters connected to it) directly: just before the heaters' once a second update it tops
 * every block of it up to four times a heater's seething need, from the store and then by turning more hot coolant
 * over. Four times, because CNA updates heaters one after another, each averaging with neighbours that may already
 * have spent theirs; with that much, every heater still seethes. A reactor's whole output can then be put to work just
 * by adding heaters.
 */
public class HeatExchangerBlockEntity extends SmartBlockEntity implements HeatBlockEntity, IHaveGoggleInformation {
    public static final int CAPACITY = 8000;
    /**
     * The exchanger stops taking hot coolant once its heat store reaches this: CNA's full 10,000. CNA's pipes, heaters
     * and engines overheat only above it, never at it.
     */
    public static final float HEAT_LIMIT = 10_000;
    /** Most hot coolant converted per tick. */
    public static final int RATE = 500;
    /** Ticks over which the conversion rate is counted. */
    static final int WINDOW = 20;
    /** Most blocks of heat network the exchanger follows to find heaters. */
    static final int MAX_NETWORK = 512;
    /** Heat per second for each comparator level: one seething CNA Heater's worth. */
    public static final float COMPARATOR_STEP = 500;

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
    private float heat;
    private int transferIn, syncIn;
    private boolean dirty;
    /** Counted over the current window; the rates below are the last full window, per second. */
    private int windowTicks, windowMb;
    private double windowHeat;
    private int mbPerSecond;
    private float heatPerSecond;
    private int signal;
    /** Heaters on this exchanger's heat network, and the whole network (pipes, pumps and heaters). */
    private final List<HeaterBlockEntity> heaters = new ArrayList<>();
    private final List<HeatBlockEntity> network = new ArrayList<>();
    private int scanIn, heatersFed, clientHeaters;

    public HeatExchangerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    public IFluidHandler fluidHandler() {
        return handler;
    }

    private boolean acceptsHot(FluidStack stack) {
        Coolant kind = CoolantFluids.hotKind(stack);
        // A PWR's loop water stays in its loop: a Steam Generator passes its heat on.
        if (kind == Coolant.NONE || kind == Coolant.PRESSURISED_WATER) return false;
        if (!cold.isEmpty() && CoolantFluids.coldKind(cold.getFluid()) != kind) return false;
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
        exchange();
        // CNA heaters update once a second, on game ticks divisible by 20: top them up on the tick before.
        if (level.getGameTime() % 20 == 19) feedHeaters();
        if (++windowTicks >= WINDOW) closeWindow();
        if (++transferIn >= 10) {
            transferIn = 0;
            HeatBlockEntity.transferAround(this);
        }
        if (--syncIn <= 0 && dirty) {
            syncIn = 10;
            dirty = false;
            sendData();
        }
    }

    /** Turns hot coolant into cold coolant while the heat store has room. */
    private void exchange() {
        Coolant kind = CoolantFluids.hotKind(hot.getFluid());
        if (kind == Coolant.NONE) return;
        Fluid out = CoolantFluids.cold(kind);
        if (out == null || (!cold.isEmpty() && !cold.getFluid().is(out))) return;
        double perMb = kind.heatPerMb(CnaConfig.params());
        int n = Math.min(Math.min(hot.getFluidAmount(), cold.getSpace()), RATE);
        n = Math.min(n, (int) Math.floor((heatLimit() - heat) / perMb));
        if (n <= 0) return;
        hot.drain(n, IFluidHandler.FluidAction.EXECUTE);
        cold.fill(new FluidStack(out, n), IFluidHandler.FluidAction.EXECUTE);
        heat += (float) (n * perMb);
        windowMb += n;
        windowHeat += n * perMb;
        changed();
    }

    /** {@link #HEAT_LIMIT}, or lower when CNA's overheating multiplier makes its blocks break sooner. */
    private static float heatLimit() {
        double multiplier = CNAConfig.getServer().overheatingMultiplier.get();
        return multiplier > 0 ? (float) Math.min(HEAT_LIMIT, HEAT_LIMIT * multiplier) : HEAT_LIMIT;
    }

    /**
     * Brings every block of the network up to four times a heater's seething need, first from the heat store and then by
     * converting more hot coolant. Short of heat, each block gets the same share of what it lacks.
     */
    private void feedHeaters() {
        if (--scanIn <= 0 || network.stream().anyMatch(b -> ((BlockEntity) b).isRemoved())) scanNetwork();
        if (heaters.isEmpty()) {
            heatersFed = 0;
            return;
        }
        countSeething();
        double seething = 500 * CNAConfig.getServer().heaterRequiredHeatMultiplier.get();
        double target = 4 * seething;
        double need = 0;
        for (HeatBlockEntity b : network) need += Math.max(0, target - b.getHeat());
        if (need <= 0) return;
        double available = Math.max(0, heat);
        Coolant kind = CoolantFluids.hotKind(hot.getFluid());
        Fluid out = kind == Coolant.NONE ? null : CoolantFluids.cold(kind);
        double perMb = kind == Coolant.NONE ? 0 : kind.heatPerMb(CnaConfig.params());
        int convert = 0;
        if (available < need && out != null && perMb > 0 && (cold.isEmpty() || cold.getFluid().is(out))) {
            convert = Math.min(Math.min(hot.getFluidAmount(), cold.getSpace()), RATE * 20);
            convert = Math.min(convert, (int) Math.ceil((need - available) / perMb));
        }
        if (convert > 0) {
            hot.drain(convert, IFluidHandler.FluidAction.EXECUTE);
            cold.fill(new FluidStack(out, convert), IFluidHandler.FluidAction.EXECUTE);
            available += convert * perMb;
            windowMb += convert;
            windowHeat += convert * perMb;
        }
        double share = Math.min(1, available / need);
        double given = 0;
        for (HeatBlockEntity b : network) {
            double lack = Math.max(0, target - b.getHeat());
            if (lack <= 0) continue;
            b.addHeat((float) (lack * share));
            given += lack * share;
        }
        heat = (float) Math.max(0, available - given);
        changed();
    }

    /**
     * Counts the heaters whose blaze is seething. This runs on the tick before the heaters' update, so it shows the
     * result of their last one. A heater's own heat says nothing here: CNA averages it with its neighbours before the
     * heater pays for its level, so one topped up past seething can still fall back to kindled.
     */
    private void countSeething() {
        int fed = 0;
        for (HeaterBlockEntity h : heaters)
            if (h.getBlockState().getValue(HeaterBlock.STRENGTH) == HeatLevel.SEETHING) fed++;
        if (fed != heatersFed) changed();
        heatersFed = fed;
    }

    /** Follows CNA heat pipes, heat pumps and heaters from this exchanger, as CNA's own heat sharing connects them. */
    private void scanNetwork() {
        scanIn = 5;
        heaters.clear();
        network.clear();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockEntity> queue = new ArrayDeque<>();
        seen.add(worldPosition);
        queue.add(this);
        while (!queue.isEmpty() && seen.size() < MAX_NETWORK) {
            BlockEntity at = queue.poll();
            HeatBlockEntity self = (HeatBlockEntity) at;
            for (Direction d : Direction.values()) {
                BlockPos next = at.getBlockPos().relative(d);
                if (seen.contains(next) || !level.isLoaded(next)) continue;
                BlockEntity be = level.getBlockEntity(next);
                if (!(be instanceof HeaterBlockEntity || be instanceof HeatPipeBlockEntity || be instanceof HeatPumpBlockEntity)) continue;
                HeatBlockEntity hbe = (HeatBlockEntity) be;
                if (!hbe.canAdd(d) || !self.canAdd(d.getOpposite())) continue;
                seen.add(next);
                queue.add(be);
                network.add(hbe);
                if (be instanceof HeaterBlockEntity h) heaters.add(h);
            }
        }
    }

    /** Heaters on the heat network, and how many of them were seething after their last update. */
    public int heaterCount() {
        return heaters.size();
    }

    public int heatersFed() {
        return heatersFed;
    }

    /** Publishes the last second's conversion and updates comparators when their level changes. */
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
        int s = comparatorLevel(heatPerSecond);
        if (s != signal) {
            signal = s;
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }

    /** One level per {@link #COMPARATOR_STEP} heat per second, rounded up so any conversion reads at least 1. */
    public static int comparatorLevel(float heatPerSecond) {
        if (heatPerSecond <= 0) return 0;
        return (int) Math.min(15, Math.ceil(heatPerSecond / COMPARATOR_STEP - 1e-6));
    }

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
    public float getHeat() {
        return heat;
    }

    @Override
    public void addHeat(float amount) {
        heat += amount;
        changed();
    }

    @Override
    public void setHeat(float amount) {
        heat = amount;
        changed();
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.put("Hot", hot.writeToNBT(registries, new CompoundTag()));
        tag.put("Cold", cold.writeToNBT(registries, new CompoundTag()));
        tag.putFloat("Heat", heat);
        tag.putInt("MbPerSecond", mbPerSecond);
        tag.putFloat("HeatPerSecond", heatPerSecond);
        tag.putInt("Signal", signal);
        if (clientPacket) {
            tag.putInt("Heaters", heaters.size());
            tag.putInt("HeatersFed", heatersFed);
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        hot.readFromNBT(registries, tag.getCompound("Hot"));
        cold.readFromNBT(registries, tag.getCompound("Cold"));
        heat = tag.getFloat("Heat");
        mbPerSecond = tag.getInt("MbPerSecond");
        heatPerSecond = tag.getFloat("HeatPerSecond");
        signal = tag.getInt("Signal");
        if (clientPacket) {
            clientHeaters = tag.getInt("Heaters");
            heatersFed = tag.getInt("HeatersFed");
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.heat_exchanger")).withStyle(ChatFormatting.WHITE));
        HeatBlockEntity.addToolTips(this, tooltip);
        Component fluid = hot.isEmpty() ? Component.translatable("cnaadditions.goggles.hot_coolant") : hot.getFluid().getHoverName();
        tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.converting", mbPerSecond, fluid))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.heat_output",
                        Math.round(heatPerSecond), signal)).withStyle(heatPerSecond > 0 ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY));
        if (clientHeaters > 0)
            tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.heaters_fed", heatersFed, clientHeaters))
                    .withStyle(heatersFed < clientHeaters ? ChatFormatting.GOLD : ChatFormatting.GRAY));
        if (clientHeaters > 0 && heatersFed < clientHeaters) {
            double want = clientHeaters * 500 * CNAConfig.getServer().heaterRequiredHeatMultiplier.get();
            tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.heaters_short",
                    Math.round(want))).withStyle(ChatFormatting.DARK_GRAY));
        }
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
