package com.cnaadditions.coolant;

import com.cnaadditions.CnaConfig;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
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
 * One Calandria Tank's heavy water. Pipes fill and drain it from any face (only heavy water goes in). Each tick it
 * pours into a tank below it with room, and evens out with the tanks beside it, so a vessel of many tanks fills from
 * the bottom and holds one level. A fuel channel is moderated in proportion to the heavy water in the tanks it touches.
 */
public class CalandriaBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public static final int CAPACITY = 1000;
    private static final Direction[] SIDES = {Direction.EAST, Direction.SOUTH};

    private final FluidTank tank = new FluidTank(CAPACITY, CoolantFluids::isHeavyWater) {
        @Override
        protected void onContentsChanged() {
            changed();
        }
    };
    private boolean dirty;
    private int syncIn, signal;

    public CalandriaBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    public IFluidHandler fluidHandler() {
        return tank;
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

    private void changed() {
        dirty = true;
        setChanged();
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        settle();
        int s = tank.isEmpty() ? 0 : Math.clamp((int) Math.ceil(level() * 15), 1, 15);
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

    /** Pours down into the tank below, then evens out with the tanks to the east and south (they do the west and north). */
    private void settle() {
        if (!tank.isEmpty() && level.getBlockEntity(worldPosition.below()) instanceof CalandriaBlockEntity below) {
            int n = Math.min(tank.getFluidAmount(), below.tank.getSpace());
            if (n > 0) below.tank.fill(tank.drain(n, IFluidHandler.FluidAction.EXECUTE), IFluidHandler.FluidAction.EXECUTE);
        }
        for (Direction d : SIDES) {
            if (!(level.getBlockEntity(worldPosition.relative(d)) instanceof CalandriaBlockEntity other)) continue;
            int diff = tank.getFluidAmount() - other.tank.getFluidAmount();
            if (Math.abs(diff) < 2) continue;
            CalandriaBlockEntity from = diff > 0 ? this : other, to = diff > 0 ? other : this;
            from.tank.drain(to.tank.fill(new FluidStack(CoolantFluids.HEAVY_WATER.get(), Math.abs(diff) / 2), IFluidHandler.FluidAction.EXECUTE),
                    IFluidHandler.FluidAction.EXECUTE);
        }
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.put("Tank", tank.writeToNBT(registries, new CompoundTag()));
        tag.putInt("Signal", signal);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        tank.readFromNBT(registries, tag.getCompound("Tank"));
        signal = tag.getInt("Signal");
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.calandria_tank")).withStyle(ChatFormatting.WHITE));
        tooltip.add(CoolantPortBlockEntity.tankLine("cnaadditions.goggles.calandria_heavy_water", tank));
        if (!tank.isEmpty() && !full())
            tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.moderator_low")).withStyle(ChatFormatting.GOLD));
        return true;
    }
}
