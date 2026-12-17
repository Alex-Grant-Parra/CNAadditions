package com.cnaadditions.coolant;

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
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/**
 * A reactor's coolant connection. Pipes fill its cold tank with water or carbon dioxide and drain hot coolant (steam
 * or hot CO2) from its hot tank; the Reactor Controller moves coolant from one to the other as it carries the core's
 * heat away. A port holds one coolant at a time.
 */
public class CoolantPortBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public static final int CAPACITY = 8000;

    private final FluidTank cold = new FluidTank(CAPACITY, this::acceptsCold) {
        @Override
        protected void onContentsChanged() {
            changed();
        }
    };
    private final FluidTank hot = new FluidTank(CAPACITY, s -> CoolantFluids.hotKind(s) != Coolant.NONE) {
        @Override
        protected void onContentsChanged() {
            changed();
        }
    };
    private final IFluidHandler handler = new Handler();
    private boolean dirty;
    private int syncIn;

    public CoolantPortBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    public IFluidHandler fluidHandler() {
        return handler;
    }

    private boolean acceptsCold(FluidStack stack) {
        Coolant kind = CoolantFluids.coldKind(stack);
        Coolant held = coolant();
        return kind != Coolant.NONE && (held == Coolant.NONE || held == kind);
    }

    /** The coolant this port holds, cold or hot; NONE when empty. */
    public Coolant coolant() {
        if (!cold.isEmpty()) return CoolantFluids.coldKind(cold.getFluid());
        if (!hot.isEmpty()) return CoolantFluids.hotKind(hot.getFluid());
        return Coolant.NONE;
    }

    public int coldAmount() {
        return cold.getFluidAmount();
    }

    public int hotRoom() {
        return hot.getSpace();
    }

    public int hotAmount() {
        return hot.getFluidAmount();
    }

    /** Takes cold coolant for the core; returns the amount taken. */
    public int takeCold(int mb) {
        return cold.drain(mb, IFluidHandler.FluidAction.EXECUTE).getAmount();
    }

    /** Puts hot coolant made in the core; returns the amount stored. */
    public int putHot(Coolant coolant, int mb) {
        if (mb <= 0 || coolant == Coolant.NONE) return 0;
        return hot.fill(new FluidStack(CoolantFluids.hot(coolant), mb), IFluidHandler.FluidAction.EXECUTE);
    }

    private void changed() {
        dirty = true;
        setChanged();
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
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
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        cold.readFromNBT(registries, tag.getCompound("Cold"));
        hot.readFromNBT(registries, tag.getCompound("Hot"));
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.coolant_port")).withStyle(ChatFormatting.WHITE));
        tooltip.add(tankLine("cnaadditions.goggles.coolant_cold", cold));
        tooltip.add(tankLine("cnaadditions.goggles.coolant_hot", hot));
        return true;
    }

    static Component tankLine(String key, FluidTank tank) {
        Component fluid = tank.isEmpty() ? Component.translatable("cnaadditions.goggles.tank_empty") : tank.getFluid().getHoverName();
        return Component.literal("    ").append(Component.translatable(key, fluid, tank.getFluidAmount(), tank.getCapacity()))
                .withStyle(ChatFormatting.GRAY);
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
            return tank == 0 && acceptsCold(stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return cold.fill(resource, action);
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return hot.drain(resource, action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return hot.drain(maxDrain, action);
        }
    }
}
