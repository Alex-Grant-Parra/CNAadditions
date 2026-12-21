package com.cnaadditions.msr;

import com.cnaadditions.coolant.CoolantFluids;
import com.cnaadditions.coolant.CoolantPortBlockEntity;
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
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/**
 * The Primary Heat Exchanger: fuel salt flows through its tubes, coolant salt round them, so no fuel ever leaves the
 * loop. Pipes fill its cold tank with coolant salt and drain hot coolant salt from it, for the existing Heat Exchanger to
 * turn back into cold coolant salt and heat for CNA heat pipes.
 * <p>
 * It regulates by itself, cooling only as much as holds the core inlet at 565 C. A redstone signal sets it to cool
 * flat out (as opening a real plant's radiator doors): the salt coming back to the core then gets colder, a cold slug.
 */
public class PrimaryExchangerBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public static final int CAPACITY = 8000;
    /** Most coolant salt turned over per tick. */
    public static final int RATE = 500;

    private final FluidTank cold = new FluidTank(CAPACITY, CoolantFluids::isCoolantSalt) {
        @Override
        protected void onContentsChanged() {
            changed();
        }
    };
    private final FluidTank hot = new FluidTank(CAPACITY, s -> s.getFluid().isSame(CoolantFluids.HOT_COOLANT_SALT.get())) {
        @Override
        protected void onContentsChanged() {
            changed();
        }
    };
    private final IFluidHandler handler = new Handler();
    private boolean dirty;
    private int syncIn, signal;

    public PrimaryExchangerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    public IFluidHandler fluidHandler() {
        return handler;
    }

    /** Coolant salt it can heat this tick, mB. */
    public int available() {
        return Math.min(RATE, Math.min(cold.getFluidAmount(), hot.getSpace()));
    }

    /** Heats coolant salt: takes it from the cold tank and puts it in the hot one. Returns the amount. */
    public int heat(int mb) {
        int n = Math.min(mb, available());
        if (n <= 0) return 0;
        cold.drain(n, IFluidHandler.FluidAction.EXECUTE);
        hot.fill(new FluidStack(CoolantFluids.HOT_COOLANT_SALT.get(), n), IFluidHandler.FluidAction.EXECUTE);
        return n;
    }

    /** True when redstone sets it to cool flat out. */
    public boolean forced() {
        return level != null && level.hasNeighborSignal(worldPosition);
    }

    public int coldAmount() {
        return cold.getFluidAmount();
    }

    public int hotAmount() {
        return hot.getFluidAmount();
    }

    public int comparator() {
        return signal;
    }

    private void changed() {
        dirty = true;
        setChanged();
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        int s = hot.isEmpty() ? 0 : Math.clamp((int) Math.ceil(hot.getFluidAmount() * 15.0 / CAPACITY), 1, 15);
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

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.put("Cold", cold.writeToNBT(registries, new CompoundTag()));
        tag.put("Hot", hot.writeToNBT(registries, new CompoundTag()));
        tag.putInt("Signal", signal);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        cold.readFromNBT(registries, tag.getCompound("Cold"));
        hot.readFromNBT(registries, tag.getCompound("Hot"));
        signal = tag.getInt("Signal");
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.primary_exchanger")).withStyle(ChatFormatting.WHITE));
        tooltip.add(CoolantPortBlockEntity.tankLine("cnaadditions.goggles.coolant_cold", cold));
        tooltip.add(CoolantPortBlockEntity.tankLine("cnaadditions.goggles.coolant_hot", hot));
        if (forced()) tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.exchanger_forced")).withStyle(ChatFormatting.GOLD));
        return true;
    }

    /** Pipes: fill goes to the cold tank, drain comes from the hot tank. */
    private final class Handler implements IFluidHandler {
        @Override
        public int getTanks() {
            return 2;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return tank == 0 ? cold.getFluid() : hot.getFluid();
        }

        @Override
        public int getTankCapacity(int tank) {
            return CAPACITY;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return tank == 0 && CoolantFluids.isCoolantSalt(stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return cold.fill(resource, action);
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            if (resource.isEmpty() || !FluidStack.isSameFluidSameComponents(hot.getFluid(), resource)) return FluidStack.EMPTY;
            return hot.drain(resource, action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return hot.drain(maxDrain, action);
        }
    }
}
