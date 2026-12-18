package com.cnaadditions.coolant;

import com.cnaadditions.reactor.physics.ReactorType.Coolant;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import javax.annotation.Nullable;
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
 * A reactor's coolant connection. Pipes fill its cold tank with water or carbon dioxide; the Reactor Controller draws
 * the core's flow from it. Heat leaves as hot coolant (steam or hot CO2) in the hot tank, and the rest of the flow,
 * still cold, in the return tank, for a circulation pump to send back to the inlet. A pipe on the bottom face drains
 * return coolant, as from an RBMK's downcomers; pipes on every other face drain hot coolant. A port holds one coolant
 * at a time.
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
    private final FluidTank ret = new FluidTank(CAPACITY, s -> CoolantFluids.coldKind(s) != Coolant.NONE) {
        @Override
        protected void onContentsChanged() {
            changed();
        }
    };
    private final IFluidHandler hotHandler = new Handler(hot), returnHandler = new Handler(ret);
    private boolean dirty;
    private int syncIn;

    public CoolantPortBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    /** The handler a pipe on a top or side face sees. */
    public IFluidHandler fluidHandler() {
        return hotHandler;
    }

    /** The pipe-facing handler for a side: the bottom gives return coolant, every other face hot coolant. */
    public IFluidHandler fluidHandler(@Nullable Direction side) {
        return side == Direction.DOWN ? returnHandler : hotHandler;
    }

    private boolean acceptsCold(FluidStack stack) {
        Coolant kind = CoolantFluids.coldKind(stack);
        Coolant held = coolant();
        return kind != Coolant.NONE && (held == Coolant.NONE || held == kind);
    }

    /** The coolant this port holds, in any tank; NONE when empty. */
    public Coolant coolant() {
        if (!cold.isEmpty()) return CoolantFluids.coldKind(cold.getFluid());
        if (!ret.isEmpty()) return CoolantFluids.coldKind(ret.getFluid());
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

    public int returnRoom() {
        return ret.getSpace();
    }

    public int returnAmount() {
        return ret.getFluidAmount();
    }

    /** Takes cold coolant for the core; returns what was taken (the exact fluid, to send back as return coolant). */
    public FluidStack takeCold(int mb) {
        return cold.drain(mb, IFluidHandler.FluidAction.EXECUTE);
    }

    /** Puts hot coolant made in the core; returns the amount stored. */
    public int putHot(Coolant coolant, int mb) {
        return putHot(coolant, mb, false);
    }

    /**
     * Puts hot coolant made in the core; contaminated steam (from failed fuel) also contaminates the steam already in
     * the tank. Returns the amount stored.
     */
    public int putHot(Coolant coolant, int mb, boolean contaminated) {
        if (mb <= 0 || coolant == Coolant.NONE) return 0;
        var fluid = contaminated && coolant == Coolant.WATER ? CoolantFluids.CONTAMINATED_STEAM.get() : CoolantFluids.hot(coolant);
        if (!hot.isEmpty() && !hot.getFluid().getFluid().isSame(fluid) && fluid.isSame(CoolantFluids.CONTAMINATED_STEAM.get())) {
            hot.setFluid(new FluidStack(fluid, hot.getFluidAmount()));
        }
        return hot.fill(new FluidStack(fluid, mb), IFluidHandler.FluidAction.EXECUTE);
    }

    /** Puts coolant that went through the core without taking heat; returns the amount stored. */
    public int putReturn(FluidStack stack) {
        if (stack.isEmpty()) return 0;
        return ret.fill(stack, IFluidHandler.FluidAction.EXECUTE);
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
        tag.put("Return", ret.writeToNBT(registries, new CompoundTag()));
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        cold.readFromNBT(registries, tag.getCompound("Cold"));
        hot.readFromNBT(registries, tag.getCompound("Hot"));
        ret.readFromNBT(registries, tag.getCompound("Return"));
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.coolant_port")).withStyle(ChatFormatting.WHITE));
        tooltip.add(tankLine("cnaadditions.goggles.coolant_cold", cold));
        tooltip.add(tankLine("cnaadditions.goggles.coolant_hot", hot));
        tooltip.add(tankLine("cnaadditions.goggles.coolant_return", ret));
        return true;
    }

    static Component tankLine(String key, FluidTank tank) {
        Component fluid = tank.isEmpty() ? Component.translatable("cnaadditions.goggles.tank_empty") : tank.getFluid().getHoverName();
        return Component.literal("    ").append(Component.translatable(key, fluid, tank.getFluidAmount(), tank.getCapacity()))
                .withStyle(ChatFormatting.GRAY);
    }

    /** Pipes: fill goes to the cold tank; drain comes from the face's outlet tank. */
    private final class Handler implements IFluidHandler {
        private final FluidTank out;

        Handler(FluidTank out) {
            this.out = out;
        }

        @Override
        public int getTanks() {
            return 2;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return switch (tank) {
                case 0 -> cold.getFluid();
                default -> out.getFluid();
            };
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
            if (resource.isEmpty()) return FluidStack.EMPTY;
            return FluidStack.isSameFluidSameComponents(out.getFluid(), resource) ? out.drain(resource, action) : FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return out.drain(maxDrain, action);
        }
    }
}
