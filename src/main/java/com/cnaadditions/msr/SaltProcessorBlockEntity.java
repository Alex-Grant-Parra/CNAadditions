package com.cnaadditions.msr;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.coolant.CoolantPortBlockEntity;
import com.cnaadditions.fuel.ProcessFluids;
import com.cnaadditions.reactor.physics.Params;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * A Salt Processing Unit, after the on-site reprocessing plant designed for the Molten Salt Breeder Reactor. Beside the
 * loop, turned from below and fed with fluorine, it treats a side stream of the running salt: fission products leave as
 * liquid waste (to be made into glass), protactinium goes to the Decay Tanks beside it, and fissile above the target
 * concentration is skimmed off: the seed charge's uranium as LEU 12% hexafluoride, bred U-233 as Uranium-233 Oxide.
 * <p>
 * It also takes Frozen Fuel Salt cleaned up after a leak, and gets some of its U-233 back.
 * <p>
 * Fluorine goes in and waste comes out at the sides; uranium hexafluoride comes out of the top. Funnels put Frozen Fuel
 * Salt in and take the oxide out. Comparator: how full the oxide slot is.
 */
public class SaltProcessorBlockEntity extends KineticBlockEntity {
    public static final int CAPACITY = 4000;

    public enum Status {
        NO_SPEED, NO_FLUORINE, FULL, IDLE, RUNNING;

        public String key() {
            return "cnaadditions.salt_processor.status." + name().toLowerCase(Locale.ROOT);
        }
    }

    private final FluidTank fluorine = tank(ProcessFluids.FLUORINE);
    private final FluidTank uf6 = tank(ProcessFluids.LEU12_UF6);
    private final FluidTank waste = tank(ProcessFluids.FISSION_PRODUCT_WASTE);
    private final ItemStackHandler salvage = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.is(Registration.FROZEN_FUEL_SALT.get().asItem());
        }

        @Override
        protected void onContentsChanged(int slot) {
            changed();
        }
    };
    private final ItemStackHandler oxide = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            changed();
        }
    };
    private final IFluidHandler top = new Handler(true), sides = new Handler(false);
    private final IItemHandler items = new Items();
    /** Fluorine used, waste and UF6 made but not yet 1 mB, and U-233 recovered but not yet one oxide. */
    private double fluorineCarry, wasteCarry, uf6Carry, oxideCarry;
    /** Game tick it last treated the loop's salt. */
    private long treatedAt = -100;
    private int salvageTicks, signal, syncIn;
    private Status status = Status.NO_SPEED;
    private boolean dirty;

    public SaltProcessorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    private FluidTank tank(ProcessFluids.Entry fluid) {
        return new FluidTank(CAPACITY, s -> s.getFluid().isSame(fluid.get())) {
            @Override
            protected void onContentsChanged() {
                changed();
            }
        };
    }

    public IFluidHandler fluidHandler(@Nullable Direction side) {
        return side == Direction.UP ? top : sides;
    }

    public IItemHandler itemHandler() {
        return items;
    }

    public int comparator() {
        return signal;
    }

    public Status status() {
        return status;
    }

    public ItemStack oxide() {
        return oxide.getStackInSlot(0);
    }

    public int waste() {
        return waste.getFluidAmount();
    }

    public int uf6() {
        return uf6.getFluidAmount();
    }

    private void changed() {
        dirty = true;
        setChanged();
    }

    private double speedShare(Params p) {
        return Math.min(1, Math.abs(getSpeed()) / Math.max(1, p.msrProcessorFullRpm));
    }

    private boolean roomForProducts() {
        return waste.getSpace() > 0 && uf6.getSpace() > 0 && oxide.getStackInSlot(0).getCount() < 64;
    }

    /** How much of a full speed unit this one can give the loop now: none with no speed, fluorine or room. */
    public double capacity() {
        Params p = CnaConfig.params();
        return fluorine.getFluidAmount() > 0 && roomForProducts() ? speedShare(p) : 0;
    }

    /**
     * One tick of treating the loop's salt.
     *
     * @param products fission products this unit took out, units
     * @param seed     the seed's U-235 it skimmed, units
     * @param u233     bred U-233 it skimmed, units
     */
    public void treat(double products, double seed, double u233) {
        Params p = CnaConfig.params();
        treatedAt = level.getGameTime();
        fluorineCarry += p.msrProcessorFluorinePerHour * speedShare(p) / 72_000;
        wasteCarry += products * p.msrProcessorWastePerUnit;
        uf6Carry += seed * p.msrProcessorUf6PerUnit;
        oxideCarry += u233;
        flush();
    }

    /** Moves whole amounts from the carries into the tanks and the slot. */
    private void flush() {
        int used = (int) Math.floor(fluorineCarry);
        if (used > 0) {
            fluorine.drain(used, IFluidHandler.FluidAction.EXECUTE);
            fluorineCarry -= used;
        }
        wasteCarry = fill(waste, ProcessFluids.FISSION_PRODUCT_WASTE, wasteCarry);
        uf6Carry = fill(uf6, ProcessFluids.LEU12_UF6, uf6Carry);
        while (oxideCarry >= 1 && oxide.insertItem(0, new ItemStack(Registration.URANIUM_233_OXIDE.get()), false).isEmpty()) oxideCarry -= 1;
    }

    private static double fill(FluidTank tank, ProcessFluids.Entry fluid, double carry) {
        int n = (int) Math.floor(carry);
        return n > 0 ? carry - tank.fill(new FluidStack(fluid.get(), n), IFluidHandler.FluidAction.EXECUTE) : carry;
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        Params p = CnaConfig.params();
        boolean treating = level.getGameTime() - treatedAt <= 2;
        boolean salvaging = salvage(p);
        Status st = speedShare(p) <= 0 ? Status.NO_SPEED
                : treating || salvaging ? Status.RUNNING
                : !roomForProducts() ? Status.FULL
                : fluorine.getFluidAmount() <= 0 ? Status.NO_FLUORINE : Status.IDLE;
        if (st != status) {
            status = st;
            changed();
        }
        int s = oxide.getStackInSlot(0).isEmpty() ? 0 : Math.clamp((int) Math.ceil(oxide.getStackInSlot(0).getCount() * 15.0 / 64), 1, 15);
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

    /** Works on one block of Frozen Fuel Salt; true while it does. */
    private boolean salvage(Params p) {
        if (salvage.getStackInSlot(0).isEmpty()) {
            salvageTicks = 0;
            return false;
        }
        if (speedShare(p) <= 0 || fluorine.getFluidAmount() < p.msrSalvageFluorine || waste.getSpace() < p.msrSalvageWaste
                || oxide.getStackInSlot(0).getCount() >= 64)
            return false;
        if (++salvageTicks >= p.msrSalvageTicks / speedShare(p)) {
            salvageTicks = 0;
            SaltContent held = salvage.getStackInSlot(0).get(Registration.SALT_CONTENT.get());
            salvage.extractItem(0, 1, false);
            fluorine.drain(p.msrSalvageFluorine, IFluidHandler.FluidAction.EXECUTE);
            wasteCarry += p.msrSalvageWaste;
            // A block with no record gives one oxide, as before.
            oxideCarry += held == null ? 1 : Math.min(1, held.u233() / p.msrCapsuleFissile);
            flush();
        }
        return true;
    }

    /** Drops what it holds when broken. */
    @Override
    public void destroy() {
        super.destroy();
        if (level == null) return;
        for (ItemStackHandler h : List.of(salvage, oxide))
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), h.getStackInSlot(0));
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.put("Fluorine", fluorine.writeToNBT(registries, new CompoundTag()));
        tag.put("Uf6", uf6.writeToNBT(registries, new CompoundTag()));
        tag.put("Waste", waste.writeToNBT(registries, new CompoundTag()));
        tag.put("Salvage", salvage.serializeNBT(registries));
        tag.put("Oxide", oxide.serializeNBT(registries));
        tag.putDouble("FluorineCarry", fluorineCarry);
        tag.putDouble("WasteCarry", wasteCarry);
        tag.putDouble("Uf6Carry", uf6Carry);
        tag.putDouble("OxideCarry", oxideCarry);
        tag.putInt("SalvageTicks", salvageTicks);
        tag.putString("Status", status.name());
        tag.putInt("Signal", signal);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        fluorine.readFromNBT(registries, tag.getCompound("Fluorine"));
        uf6.readFromNBT(registries, tag.getCompound("Uf6"));
        waste.readFromNBT(registries, tag.getCompound("Waste"));
        salvage.deserializeNBT(registries, tag.getCompound("Salvage"));
        oxide.deserializeNBT(registries, tag.getCompound("Oxide"));
        fluorineCarry = tag.getDouble("FluorineCarry");
        wasteCarry = tag.getDouble("WasteCarry");
        uf6Carry = tag.getDouble("Uf6Carry");
        oxideCarry = tag.getDouble("OxideCarry");
        salvageTicks = tag.getInt("SalvageTicks");
        try {
            status = Status.valueOf(tag.getString("Status"));
        } catch (IllegalArgumentException e) {
            status = Status.NO_SPEED;
        }
        signal = tag.getInt("Signal");
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.salt_processor")).withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.literal("    ").append(Component.translatable(status.key()))
                .withStyle(status == Status.RUNNING ? ChatFormatting.GREEN : ChatFormatting.GOLD));
        tooltip.add(CoolantPortBlockEntity.tankLine("cnaadditions.goggles.salt_processor.fluorine", fluorine));
        tooltip.add(CoolantPortBlockEntity.tankLine("cnaadditions.goggles.salt_processor.uf6", uf6));
        tooltip.add(CoolantPortBlockEntity.tankLine("cnaadditions.goggles.salt_processor.waste", waste));
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        return true;
    }

    /** Sides take fluorine and give waste; the top gives uranium hexafluoride. */
    private final class Handler implements IFluidHandler {
        private final boolean up;

        private Handler(boolean up) {
            this.up = up;
        }

        @Override
        public int getTanks() {
            return up ? 1 : 2;
        }

        @Override
        public FluidStack getFluidInTank(int t) {
            return up ? uf6.getFluid() : t == 0 ? fluorine.getFluid() : waste.getFluid();
        }

        @Override
        public int getTankCapacity(int t) {
            return CAPACITY;
        }

        @Override
        public boolean isFluidValid(int t, FluidStack stack) {
            return !up && t == 0 && fluorine.isFluidValid(stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return up ? 0 : fluorine.fill(resource, action);
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return (up ? uf6 : waste).drain(resource, action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return (up ? uf6 : waste).drain(maxDrain, action);
        }
    }

    /** Frozen Fuel Salt goes in; Uranium-233 Oxide comes out. */
    private final class Items implements IItemHandler {
        @Override
        public int getSlots() {
            return 2;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot == 0 ? salvage.getStackInSlot(0) : oxide.getStackInSlot(0);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return slot == 0 && salvage.isItemValid(0, stack) ? salvage.insertItem(0, stack, simulate) : stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return slot == 1 ? oxide.extractItem(0, amount, simulate) : ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 && salvage.isItemValid(0, stack);
        }
    }
}
