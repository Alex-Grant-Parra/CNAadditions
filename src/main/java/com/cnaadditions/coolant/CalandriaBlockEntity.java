package com.cnaadditions.coolant;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.radiation.Fallout;
import com.cnaadditions.reactor.physics.Moderator;
import com.cnaadditions.reactor.physics.Params;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
 * One Calandria Tank's heavy water. Pipes fill and drain it from any face. Each tick it pours into a tank below it with
 * room, and evens out with the tanks beside it, so a vessel of many tanks fills from the bottom and holds one level. A
 * fuel channel that touches the vessel is moderated in proportion to the heavy water in the whole of it.
 * <p>
 * The moderator also takes in a share of the channels' heat ({@link #addHeat}) and so warms up. From
 * {@link Params#moderatorHotTemp} the tank gives its heavy water to pipes as hot heavy water: a pump sending it through
 * a Heat Exchanger and back cools the vessel, as cold heavy water mixes in. Without that it settles where its own small
 * heat loss balances what it takes in; the controller's setback keeps that below boiling. Boiling (only possible with
 * the rods driven by hand) loses heavy water as vented steam, with its tritium.
 * <p>
 * Neutrons captured in deuterium make tritium, kept here as curies in the tank. It is no danger while sealed in;
 * breaking the tank or boiling the moderator lets it out as local fallout. It decays slowly; a Tritium Removal Unit
 * takes it out. The cooling loop is closed, so hot heavy water leaving takes no tritium with it (it comes back);
 * cold heavy water drained from the vessel takes its share.
 */
public class CalandriaBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public static final int CAPACITY = 1000;
    private static final Direction[] SIDES = {Direction.EAST, Direction.SOUTH};
    /** Share of the difference in temperature and tritium concentration two touching tanks even out each tick. */
    private static final double MIXING = 0.05;
    private static final double TICKS_PER_HOUR = 72000;
    /**
     * Most hot heavy water one tank gives to pipes in a tick, mB. A cooling loop needs very little (a channel warms well
     * under 1 mB a tick); without a limit a fast pump takes it out quicker than it comes back and the calandria runs low.
     */
    public static final int HOT_OUT_PER_TICK = 8;
    /** Hot heavy water given out in the tick {@link #hotOutTick}. */
    private int hotOut;
    private long hotOutTick = -1;

    private final FluidTank tank = new FluidTank(CAPACITY, CoolantFluids::isHeavyWater) {
        @Override
        protected void onContentsChanged() {
            changed();
        }
    };
    private final IFluidHandler handler = new Handler();
    /** Moderator temperature, degrees C. */
    private double temperature = Double.NaN;
    /** Tritium in the tank's heavy water, curies. */
    private double tritium;
    /** Heat added by the controller since the last tick. */
    private double pendingHeat;
    /** Part of a mB boiled off, carried to the next tick; tritium let out but not yet laid down as fallout. */
    private double boilCarry, vented;
    private boolean dirty;
    private int syncIn, signal, ventIn;
    // Shown on goggles: rounded values last sent.
    private int shownTemp = Integer.MIN_VALUE;
    private double shownTritium = -1;

    public CalandriaBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    public IFluidHandler fluidHandler() {
        return handler;
    }

    public int amount() {
        return tank.getFluidAmount();
    }

    /** Heavy water in the tank, 0 (empty) to 1 (full). */
    public double level() {
        return tank.getFluidAmount() / (double) CAPACITY;
    }

    /** True when the tank holds enough heavy water to count as full moderator. */
    public boolean full() {
        return level() >= CnaConfig.params().calandriaFullShare;
    }

    public int comparator() {
        return signal;
    }

    /** Moderator temperature, degrees C (the cold temperature when empty). */
    public double temperature() {
        return Double.isNaN(temperature) || tank.isEmpty() ? CnaConfig.params().moderatorColdTemp : temperature;
    }

    /** True when the tank gives hot heavy water to pipes. */
    public boolean hot() {
        return !tank.isEmpty() && temperature() >= CnaConfig.params().moderatorHotTemp;
    }

    /** Tritium in the tank, curies. */
    public double tritium() {
        return tritium;
    }

    /** Tritium concentration, curies per kilogram (1000 mB of heavy water counted as 1 kg). */
    public double tritiumConcentration() {
        return tank.isEmpty() ? 0 : tritium / (tank.getFluidAmount() / 1000.0);
    }

    /**
     * Heat from the fuel channels this tank touches, this tick. Neutron capture in the same heavy water makes tritium
     * in proportion. Nothing happens to an empty tank: there is no moderator to warm.
     */
    public void addHeat(double heat) {
        if (heat <= 0 || tank.isEmpty()) return;
        pendingHeat += heat;
        tritium += heat * CnaConfig.params().tritiumPerHeat;
    }

    /**
     * A Tritium Removal Unit processing this much heavy water: takes the given share of the tritium in it out of the
     * tank. Returns the curies removed.
     */
    public double removeTritium(double mb, double efficiency) {
        if (tank.isEmpty() || tritium <= 0 || mb <= 0) return 0;
        double share = Math.min(1, mb / tank.getFluidAmount()) * Math.clamp(efficiency, 0, 1);
        double taken = tritium * share;
        tritium -= taken;
        setChanged();
        return taken;
    }

    private void changed() {
        dirty = true;
        setChanged();
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        Params p = CnaConfig.params();
        if (Double.isNaN(temperature)) temperature = p.moderatorColdTemp;
        settle(p);
        thermal(p);
        int s = tank.isEmpty() ? 0 : Math.clamp((int) Math.ceil(level() * 15), 1, 15);
        if (s != signal) {
            signal = s;
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
        int t = (int) Math.round(temperature());
        double c = Math.round(tritiumConcentration() * 10) / 10.0;
        if (t != shownTemp || c != shownTritium) {
            shownTemp = t;
            shownTritium = c;
            dirty = true;
        }
        if (--syncIn <= 0 && dirty) {
            syncIn = 10;
            dirty = false;
            sendData();
        }
    }

    /** Heat in and out, boiling, and the decay of tritium. */
    private void thermal(Params p) {
        if (tank.isEmpty()) {
            temperature = p.moderatorColdTemp;
            tritium = 0;
            pendingHeat = 0;
            boilCarry = 0;
        } else {
            double mass = tank.getFluidAmount() * p.moderatorHeatCapacity;
            temperature = Moderator.warm(temperature, tank.getFluidAmount(), pendingHeat, p);
            pendingHeat = 0;
            if (temperature > p.moderatorBoil) boil(p, mass);
            if (tritium > 0) {
                tritium *= Math.pow(0.5, 1 / (Math.max(1e-6, p.tritiumHalfLifeHours) * TICKS_PER_HOUR));
                if (tritium < 1e-9) tritium = 0;
            }
            setChanged();
        }
        if (vented > 0 && (vented >= 1 || --ventIn <= 0)) {
            ventIn = 200;
            if (level instanceof ServerLevel server && p.tritiumFalloutPerCi > 0)
                Fallout.get(server).deposit(server, worldPosition, vented * p.tritiumFalloutPerCi, 1);
            vented = 0;
        }
    }

    /** Heat above the boiling point boils heavy water off as steam, which carries its share of tritium out. */
    private void boil(Params p, double mass) {
        double boiled = (temperature - p.moderatorBoil) * mass / Math.max(1e-6, p.moderatorLatent) + boilCarry;
        temperature = p.moderatorBoil;
        int n = Math.min((int) Math.floor(boiled), tank.getFluidAmount());
        boilCarry = boiled - n;
        if (n <= 0) return;
        double ci = tritium * n / tank.getFluidAmount();
        tritium -= ci;
        vented += ci;
        tank.drain(n, IFluidHandler.FluidAction.EXECUTE);
    }

    /** Lets all the tank's tritium out, as when the tank is broken. */
    public void release() {
        double ci = tritium + vented;
        tritium = 0;
        vented = 0;
        Params p = CnaConfig.params();
        if (ci > 0 && level instanceof ServerLevel server && p.tritiumFalloutPerCi > 0)
            Fallout.get(server).deposit(server, worldPosition, ci * p.tritiumFalloutPerCi, 1);
    }

    /**
     * Pours down into the tank below, then evens out with the tanks to the east and south (they do the west and north).
     * Heavy water moving between tanks takes its heat and tritium with it, and touching tanks share both a little.
     */
    private void settle(Params p) {
        if (level.getBlockEntity(worldPosition.below()) instanceof CalandriaBlockEntity below) {
            int n = Math.min(tank.getFluidAmount(), below.tank.getSpace());
            if (n > 0) moveTo(below, n, p);
            mix(below, p);
        }
        for (Direction d : SIDES) {
            if (!(level.getBlockEntity(worldPosition.relative(d)) instanceof CalandriaBlockEntity other)) continue;
            int diff = tank.getFluidAmount() - other.tank.getFluidAmount();
            if (Math.abs(diff) >= 2) {
                CalandriaBlockEntity from = diff > 0 ? this : other, to = diff > 0 ? other : this;
                from.moveTo(to, Math.abs(diff) / 2, p);
            }
            mix(other, p);
        }
    }

    /** Moves n mB of heavy water to another tank, with its heat and tritium. */
    private void moveTo(CalandriaBlockEntity to, int n, Params p) {
        int have = tank.getFluidAmount();
        n = Math.min(n, Math.min(have, to.tank.getSpace()));
        if (n <= 0) return;
        double ci = tritium * n / have;
        to.receive(n, temperature(), p);
        tritium -= ci;
        to.tritium += ci;
        tank.drain(n, IFluidHandler.FluidAction.EXECUTE);
    }

    /** Heavy water at the given temperature coming in: mixes with what is here. */
    private void receive(int n, double temp, Params p) {
        int have = tank.getFluidAmount();
        int added = tank.fill(new FluidStack(CoolantFluids.HEAVY_WATER.get(), n), IFluidHandler.FluidAction.EXECUTE);
        if (added <= 0) return;
        double current = have == 0 || Double.isNaN(temperature) ? temp : temperature;
        temperature = (current * have + temp * added) / (have + added);
    }

    /** Touching tanks share heat and tritium. */
    private void mix(CalandriaBlockEntity other, Params p) {
        int a = tank.getFluidAmount(), b = other.tank.getFluidAmount();
        if (a == 0 || b == 0) return;
        double m = Math.min(a, b);
        double dt = (temperature() - other.temperature()) * MIXING;
        if (Math.abs(dt) > 1e-6) {
            double q = dt * m; // in mB-degrees: both sides have the same heat capacity per mB
            temperature = temperature() - q / a;
            other.temperature = other.temperature() + q / b;
        }
        double dc = (tritiumConcentration() - other.tritiumConcentration()) * MIXING;
        if (Math.abs(dc) > 1e-12) {
            double ci = dc * m / 1000.0;
            tritium -= ci;
            other.tritium += ci;
        }
    }

    /**
     * Pipes see hot heavy water when the moderator is hot, otherwise heavy water. Heavy water and hot heavy water both go
     * in: hot heavy water at the temperature whose heat it carries.
     */
    private class Handler implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int t) {
            if (tank.isEmpty()) return FluidStack.EMPTY;
            return hot() ? new FluidStack(CoolantFluids.HOT_HEAVY_WATER.get(), tank.getFluidAmount()) : tank.getFluid();
        }

        @Override
        public int getTankCapacity(int t) {
            return CAPACITY;
        }

        @Override
        public boolean isFluidValid(int t, FluidStack stack) {
            return CoolantFluids.isHeavyWater(stack) || isHot(stack);
        }

        private static boolean isHot(FluidStack stack) {
            return !stack.isEmpty() && stack.getFluid().isSame(CoolantFluids.HOT_HEAVY_WATER.get());
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (!isFluidValid(0, resource)) return 0;
            Params p = CnaConfig.params();
            double temp = isHot(resource) ? p.moderatorColdTemp + p.heavyWaterHeatPerMb / p.moderatorHeatCapacity : p.moderatorColdTemp;
            int n = Math.min(resource.getAmount(), tank.getSpace());
            if (n <= 0 || action.simulate()) return Math.max(0, n);
            receive(n, temp, p);
            return n;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            FluidStack in = getFluidInTank(0);
            if (in.isEmpty() || !resource.getFluid().isSame(in.getFluid())) return FluidStack.EMPTY;
            return drain(resource.getAmount(), action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            if (tank.isEmpty() || maxDrain <= 0) return FluidStack.EMPTY;
            boolean hot = hot();
            int n = Math.min(maxDrain, tank.getFluidAmount());
            if (hot) {
                long now = level == null ? 0 : level.getGameTime();
                if (now != hotOutTick) {
                    hotOutTick = now;
                    hotOut = 0;
                }
                n = Math.min(n, HOT_OUT_PER_TICK - hotOut);
                if (n <= 0) return FluidStack.EMPTY;
            }
            if (action.execute()) {
                if (hot) hotOut += n;
                // The cooling loop is closed: its water comes back with the tritium. Cold heavy water taken away takes its share.
                if (!hot) tritium -= tritium * n / tank.getFluidAmount();
                tank.drain(n, FluidAction.EXECUTE);
            }
            return new FluidStack(hot ? CoolantFluids.HOT_HEAVY_WATER.get() : CoolantFluids.HEAVY_WATER.get(), n);
        }
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.put("Tank", tank.writeToNBT(registries, new CompoundTag()));
        tag.putInt("Signal", signal);
        if (!Double.isNaN(temperature)) tag.putDouble("Temperature", temperature);
        tag.putDouble("Tritium", tritium);
        if (!clientPacket) {
            tag.putDouble("BoilCarry", boilCarry);
            tag.putDouble("Vented", vented);
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        tank.readFromNBT(registries, tag.getCompound("Tank"));
        signal = tag.getInt("Signal");
        temperature = tag.contains("Temperature") ? tag.getDouble("Temperature") : Double.NaN;
        tritium = tag.getDouble("Tritium");
        if (!clientPacket) {
            boilCarry = tag.getDouble("BoilCarry");
            vented = tag.getDouble("Vented");
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        Params p = CnaConfig.params();
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.calandria_tank")).withStyle(ChatFormatting.WHITE));
        tooltip.add(CoolantPortBlockEntity.tankLine("cnaadditions.goggles.calandria_heavy_water", tank));
        if (!tank.isEmpty() && !full())
            tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.moderator_low")).withStyle(ChatFormatting.GOLD));
        if (!tank.isEmpty()) {
            double t = temperature();
            ChatFormatting style = t >= p.moderatorBoil - 0.05 ? ChatFormatting.RED : t > p.setbackStart ? ChatFormatting.GOLD : ChatFormatting.GRAY;
            tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.moderator_temp",
                    String.format(Locale.ROOT, "%.0f", t))).withStyle(style));
            if (t >= p.moderatorBoil - 0.05)
                tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.moderator_boiling")).withStyle(ChatFormatting.RED));
            else if (t > p.setbackStart)
                tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.moderator_setback")).withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.tritium_level",
                    String.format(Locale.ROOT, "%.1f", tritiumConcentration()))).withStyle(ChatFormatting.GRAY));
        }
        return true;
    }
}
