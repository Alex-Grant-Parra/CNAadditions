package com.cnaadditions.enrichment;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.coolant.CoolantFluids;
import com.cnaadditions.fuel.ProcessFluids;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/**
 * Electrolysis with electricity, in one of two ways depending on what is piped in:
 * <ul>
 *   <li><b>Hydrogen fluoride</b> splits into fluorine and hydrogen (2 HF -> H2 + F2), as fluorine is made in industry:
 *   it is too reactive to come any other way.</li>
 *   <li><b>Water</b> is split for its hydrogen, and the heavy water in it, which splits more slowly, is left behind and
 *   builds up: {@link com.cnaadditions.reactor.physics.Params#heavyWaterYield} of each mB (heavy water was first made
 *   this way). Cheap in fluid, costly in power.</li>
 * </ul>
 * <ul>
 *   <li>Power: Forge Energy from any side, such as a Create: New Age electrical connector on the cell.</li>
 *   <li>The feed goes in through the sides, one fluid at a time. Hydrogen, lighter than air, leaves through the top;
 *   fluorine or heavy water, heavier, through the bottom.</li>
 *   <li>When the hydrogen tank is full the cell flares the surplus, so a full hydrogen line never stops it. When the
 *   bottom tank is full, or holds the other product, it stops.</li>
 * </ul>
 */
public class ElectrolysisCellBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public static final int CAPACITY = 4000;
    /** Most HF split per tick, and the energy each mB takes. */
    public static final int RATE = 10, FE_PER_MB = 20;
    /** Most water split per tick, and the energy each mB takes. */
    public static final int WATER_RATE = 50, FE_PER_MB_WATER = 4;
    public static final int ENERGY_CAPACITY = 20_000;
    private static final TagKey<Fluid> HYDROGEN = FluidTags.create(ResourceLocation.fromNamespaceAndPath("c", "hydrogen"));

    private final FluidTank hf = new FluidTank(CAPACITY, ElectrolysisCellBlockEntity::isFeed) {
        @Override
        protected void onContentsChanged() {
            changed();
        }
    };
    private final FluidTank fluorine = tank(), hydrogen = tank();
    private final Battery energy = new Battery();

    /** Takes energy from outside but gives none back; the cell spends it itself. */
    private final class Battery extends EnergyStorage {
        Battery() {
            super(ENERGY_CAPACITY, ENERGY_CAPACITY, 0);
        }

        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            int n = super.receiveEnergy(toReceive, simulate);
            if (n > 0 && !simulate) changed();
            return n;
        }

        void spend(int amount) {
            energy = Math.max(0, energy - amount);
        }
    }
    private final IFluidHandler sides = new Port(Port.Kind.INPUT), top = new Port(Port.Kind.HYDROGEN), bottom = new Port(Port.Kind.FLUORINE);
    /** mB of HF split per second over the last second. */
    private int window, windowTicks, perSecond, signal, syncIn;
    private boolean dirty;
    /** Half an mB of each gas is made per mB of HF; the halves carry over. */
    private boolean halfCarry;
    /** Heavy water collected but not yet a whole mB. */
    private double heavyCarry;

    public ElectrolysisCellBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    private FluidTank tank() {
        return new FluidTank(CAPACITY) {
            @Override
            protected void onContentsChanged() {
                changed();
            }
        };
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    public IFluidHandler fluidHandler(@Nullable Direction side) {
        if (side == Direction.UP) return top;
        if (side == Direction.DOWN) return bottom;
        return sides;
    }

    public IEnergyStorage energy() {
        return energy;
    }

    private void changed() {
        dirty = true;
        setChanged();
    }

    /** TFMG's hydrogen, the fluid the pack's other machines use, or null when there is none. */
    @Nullable
    public static Fluid hydrogenFluid() {
        for (Holder<Fluid> f : BuiltInRegistries.FLUID.getTagOrEmpty(HYDROGEN))
            if (f.value().isSource(f.value().defaultFluidState())) return f.value();
        return null;
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        split();
        if (++windowTicks >= 20) {
            if (perSecond != window) changed();
            perSecond = window;
            window = 0;
            windowTicks = 0;
            int f = fluorine.getFluidAmount() <= 0 ? 0 : Math.clamp(fluorine.getFluidAmount() * 14 / CAPACITY + 1, 1, 15);
            if (f != signal) {
                signal = f;
                level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
            }
        }
        if (--syncIn <= 0 && dirty) {
            syncIn = 10;
            dirty = false;
            sendData();
        }
    }

    /** HF or (light) water: what the cell splits. */
    public static boolean isFeed(FluidStack stack) {
        return stack.getFluid().isSame(ProcessFluids.HYDROGEN_FLUORIDE.get()) || isWater(stack);
    }

    private static boolean isWater(FluidStack stack) {
        return !stack.isEmpty() && stack.is(Tags.Fluids.WATER) && !CoolantFluids.isHeavyWater(stack);
    }

    /** True while the cell holds water to split for heavy water. */
    public boolean makingHeavyWater() {
        return isWater(hf.getFluid());
    }

    private void split() {
        if (makingHeavyWater()) splitWater();
        else splitHf();
    }

    /**
     * Splits water for its hydrogen, keeping the heavy water. Each two mB give one of hydrogen, and
     * {@link com.cnaadditions.reactor.physics.Params#heavyWaterYield} of each mB stays behind as heavy water.
     */
    private void splitWater() {
        if (!fluorine.isEmpty() && !CoolantFluids.isHeavyWater(fluorine.getFluid())) return; // fluorine still waiting below
        double yield = CnaConfig.params().heavyWaterYield;
        int n = Math.min(WATER_RATE, hf.getFluidAmount());
        n = Math.min(n, energy.getEnergyStored() / FE_PER_MB_WATER);
        if (yield > 0) n = Math.min(n, (int) Math.floor((fluorine.getSpace() - heavyCarry) / yield));
        if (n <= 0) return;
        hf.drain(n, IFluidHandler.FluidAction.EXECUTE);
        energy.spend(n * FE_PER_MB_WATER);
        heavyCarry += n * yield;
        int heavy = (int) Math.floor(heavyCarry);
        if (heavy > 0) {
            heavyCarry -= heavy;
            fluorine.fill(new FluidStack(CoolantFluids.HEAVY_WATER.get(), heavy), IFluidHandler.FluidAction.EXECUTE);
        }
        int gas = (n + (halfCarry ? 1 : 0)) / 2;
        halfCarry = (n + (halfCarry ? 1 : 0)) % 2 == 1;
        Fluid h2 = hydrogenFluid();
        if (gas > 0 && h2 != null) hydrogen.fill(new FluidStack(h2, gas), IFluidHandler.FluidAction.EXECUTE); // surplus is flared
        window += n;
        changed();
    }

    /** Splits as much HF as power and fluorine room allow. Two mB of HF give one of each gas. */
    private void splitHf() {
        if (!fluorine.isEmpty() && !fluorine.getFluid().getFluid().isSame(ProcessFluids.FLUORINE.get())) return; // heavy water still waiting below
        int n = Math.min(RATE, hf.getFluidAmount());
        n = Math.min(n, energy.getEnergyStored() / FE_PER_MB);
        n = Math.min(n, 2 * fluorine.getSpace() - (halfCarry ? 1 : 0));
        if (n <= 0) return;
        int gas = (n + (halfCarry ? 1 : 0)) / 2;
        halfCarry = (n + (halfCarry ? 1 : 0)) % 2 == 1;
        hf.drain(n, IFluidHandler.FluidAction.EXECUTE);
        energy.spend(n * FE_PER_MB);
        if (gas > 0) {
            fluorine.fill(new FluidStack(ProcessFluids.FLUORINE.get(), gas), IFluidHandler.FluidAction.EXECUTE);
            Fluid h2 = hydrogenFluid();
            if (h2 != null) hydrogen.fill(new FluidStack(h2, gas), IFluidHandler.FluidAction.EXECUTE); // surplus is flared
        }
        window += n;
        changed();
    }

    public int comparator() {
        return signal;
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.put("HF", hf.writeToNBT(registries, new CompoundTag()));
        tag.put("Fluorine", fluorine.writeToNBT(registries, new CompoundTag()));
        tag.put("Hydrogen", hydrogen.writeToNBT(registries, new CompoundTag()));
        tag.put("Energy", energy.serializeNBT(registries));
        tag.putInt("PerSecond", perSecond);
        tag.putInt("Signal", signal);
        tag.putBoolean("HalfCarry", halfCarry);
        tag.putDouble("HeavyCarry", heavyCarry);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        hf.readFromNBT(registries, tag.getCompound("HF"));
        fluorine.readFromNBT(registries, tag.getCompound("Fluorine"));
        hydrogen.readFromNBT(registries, tag.getCompound("Hydrogen"));
        if (tag.contains("Energy")) energy.deserializeNBT(registries, tag.get("Energy"));
        perSecond = tag.getInt("PerSecond");
        signal = tag.getInt("Signal");
        halfCarry = tag.getBoolean("HalfCarry");
        heavyCarry = tag.getDouble("HeavyCarry");
    }

    public int perSecond() {
        return perSecond;
    }

    public FluidTank hfTank() {
        return hf;
    }

    public FluidTank fluorineTank() {
        return fluorine;
    }

    public FluidTank hydrogenTank() {
        return hydrogen;
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.electrolysis_cell")).withStyle(ChatFormatting.WHITE));
        boolean water = makingHeavyWater() || CoolantFluids.isHeavyWater(fluorine.getFluid());
        tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.electrolysis.power",
                energy.getEnergyStored(), ENERGY_CAPACITY, water ? WATER_RATE * FE_PER_MB_WATER : RATE * FE_PER_MB)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("    ").append(Component.translatable(water ? "cnaadditions.goggles.electrolysis.rate_water"
                        : "cnaadditions.goggles.electrolysis.rate", perSecond))
                .withStyle(perSecond > 0 ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
        tooltip.add(tankLine(water ? "cnaadditions.goggles.electrolysis.water" : "cnaadditions.goggles.electrolysis.hf", hf));
        tooltip.add(tankLine(water ? "cnaadditions.goggles.electrolysis.heavy_water" : "cnaadditions.goggles.electrolysis.fluorine", fluorine));
        tooltip.add(tankLine("cnaadditions.goggles.electrolysis.hydrogen", hydrogen));
        return true;
    }

    private static Component tankLine(String key, FluidTank tank) {
        return Component.literal("    ").append(Component.translatable(key, tank.getFluidAmount(), tank.getCapacity())).withStyle(ChatFormatting.GRAY);
    }

    /** One face's view of the cell's tanks. */
    private final class Port implements IFluidHandler {
        enum Kind { INPUT, HYDROGEN, FLUORINE }

        private final Kind kind;

        Port(Kind kind) {
            this.kind = kind;
        }

        private FluidTank tank() {
            return switch (kind) {
                case INPUT -> hf;
                case HYDROGEN -> hydrogen;
                case FLUORINE -> fluorine;
            };
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int t) {
            return tank().getFluid();
        }

        @Override
        public int getTankCapacity(int t) {
            return CAPACITY;
        }

        @Override
        public boolean isFluidValid(int t, FluidStack stack) {
            return kind == Kind.INPUT && hf.isFluidValid(stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return kind == Kind.INPUT ? hf.fill(resource, action) : 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return kind == Kind.INPUT ? FluidStack.EMPTY : tank().drain(resource, action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return kind == Kind.INPUT ? FluidStack.EMPTY : tank().drain(maxDrain, action);
        }
    }
}
