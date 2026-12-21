package com.cnaadditions.pebble;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.fuel.FuelAssemblyItem;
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
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;

/**
 * The top of a pebble column. It holds a queue of fuel pebble loads and lets them fall, first in first out, into the
 * channels below: into any that are empty (a few seconds apart, so a new core fills gradually), and into the top one
 * whenever the Pebble Outlet at the bottom takes a load out.
 * <p>
 * Pebbles coming round again (some of their life used) are always taken while there is room. Fresh pebbles are taken
 * only while the hopper is empty: then a line of fresh pebbles and the return line from the outlet can both feed it,
 * and fresh ones go in only as fast as spent ones leave, so the loop never fills up and stops.
 * <p>
 * Comparator: how full the queue is.
 */
public class PebbleHopperBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public static final int CAPACITY = 16;

    private final ItemStackHandler items = new ItemStackHandler(CAPACITY) {
        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return FuelAssemblyItem.isPebble(stack) && FuelAssemblyItem.isLoadable(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            changed();
        }
    };
    private final IItemHandler automation = new Automation();
    private int fillIn, checkIn, signal, columnHeight;
    private String status = "cnaadditions.pebble_hopper.status.no_column";
    private boolean dirty;

    public PebbleHopperBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    public IItemHandler itemHandler() {
        return automation;
    }

    /** Loads waiting in the queue. */
    public int count() {
        int n = 0;
        for (int i = 0; i < CAPACITY; i++) if (!items.getStackInSlot(i).isEmpty()) n++;
        return n;
    }

    public int signal() {
        return signal;
    }

    public String status() {
        return status;
    }

    /** The load that goes in next, without taking it; empty when the queue is. */
    public ItemStack peekNext() {
        return items.getStackInSlot(0);
    }

    /** Takes the next load out of the queue; the rest move up. */
    public ItemStack takeNext() {
        ItemStack next = items.getStackInSlot(0);
        if (next.isEmpty()) return ItemStack.EMPTY;
        for (int i = 0; i < CAPACITY - 1; i++) items.setStackInSlot(i, items.getStackInSlot(i + 1));
        items.setStackInSlot(CAPACITY - 1, ItemStack.EMPTY);
        return next;
    }

    /** True for pebbles that have not been in a reactor yet. */
    public static boolean fresh(ItemStack stack) {
        return FuelAssemblyItem.remaining(stack) >= FuelAssemblyItem.life(stack);
    }

    /** Whether the queue takes this load now (see the class comment). */
    public boolean accepts(ItemStack stack) {
        if (!items.isItemValid(0, stack)) return false;
        int n = count();
        return n < CAPACITY && (!fresh(stack) || n == 0);
    }

    /** Puts a load at the back of the queue; false when it is not taken. */
    public boolean insert(ItemStack stack) {
        if (!accepts(stack)) return false;
        items.setStackInSlot(count(), stack.copyWithCount(1));
        return true;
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
        if (fillIn > 0) fillIn--;
        if (--checkIn > 0) return;
        checkIn = 10;
        List<ReactorRodBlockEntity> column = PebbleColumn.below(level, worldPosition);
        columnHeight = column.size();
        String now;
        if (column.isEmpty()) now = "cnaadditions.pebble_hopper.status.no_column";
        else {
            // Loads already in the column fall into any gap at once; new ones go in a few seconds apart.
            PebbleColumn.settle(column);
            boolean topEmpty = !PebbleColumn.channel(column.getFirst()).cnaadditions$hasAssembly();
            if (topEmpty && !peekNext().isEmpty() && fillIn <= 0) {
                PebbleColumn.channel(column.getFirst()).cnaadditions$load(takeNext());
                PebbleColumn.settle(column);
                fillIn = (int) Math.round(p.pebbleFillSeconds * 20);
                topEmpty = !PebbleColumn.channel(column.getFirst()).cnaadditions$hasAssembly();
            }
            if (topEmpty) now = peekNext().isEmpty() ? "cnaadditions.pebble_hopper.status.needs_pebbles" : "cnaadditions.pebble_hopper.status.filling";
            else if (PebbleColumn.outlet(level, column) == null) now = "cnaadditions.pebble_hopper.status.no_outlet";
            else now = peekNext().isEmpty() ? "cnaadditions.pebble_hopper.status.waiting_fresh" : "cnaadditions.pebble_hopper.status.ready";
        }
        if (!now.equals(status)) {
            status = now;
            dirty = true;
        }
        int level15 = count() == 0 ? 0 : 1 + (int) Math.floor(14.0 * (count() - 1) / Math.max(1, CAPACITY - 1));
        if (level15 != signal) {
            signal = level15;
            this.level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
        if (dirty) {
            dirty = false;
            sendData();
        }
    }

    @Override
    public void destroy() {
        super.destroy();
        for (int i = 0; i < CAPACITY; i++)
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), items.getStackInSlot(i));
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.put("Items", items.serializeNBT(registries));
        tag.putInt("FillIn", fillIn);
        tag.putString("Status", status);
        tag.putInt("Signal", signal);
        tag.putInt("Height", columnHeight);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        items.deserializeNBT(registries, tag.getCompound("Items"));
        fillIn = tag.getInt("FillIn");
        if (tag.contains("Status")) status = tag.getString("Status");
        signal = tag.getInt("Signal");
        columnHeight = tag.getInt("Height");
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(line(Component.translatable("block.cnaadditions.pebble_hopper"), ChatFormatting.WHITE));
        boolean bad = status.endsWith("no_column") || status.endsWith("no_outlet") || status.endsWith("needs_pebbles");
        tooltip.add(line(Component.translatable(status), bad ? ChatFormatting.GOLD : ChatFormatting.AQUA));
        if (columnHeight > 0) tooltip.add(line(Component.translatable("cnaadditions.goggles.pebble.column", columnHeight), ChatFormatting.GRAY));
        int fresh = 0, used = 0;
        double total = 0;
        for (int i = 0; i < CAPACITY; i++) {
            ItemStack s = items.getStackInSlot(i);
            if (s.isEmpty()) continue;
            if (fresh(s)) fresh++;
            else used++;
            total += FuelAssemblyItem.burnup(s, FuelAssemblyItem.remaining(s));
        }
        tooltip.add(line(Component.translatable("cnaadditions.goggles.pebble_hopper.queue", fresh + used, CAPACITY, fresh, used), ChatFormatting.GRAY));
        if (used > 0) tooltip.add(line(Component.translatable("cnaadditions.goggles.pebble.mean_burnup",
                String.format(Locale.ROOT, "%.0f%%", total / (fresh + used) * 100)), ChatFormatting.GRAY));
        return true;
    }

    private static Component line(Component text, ChatFormatting colour) {
        return Component.literal("    ").append(text).withStyle(colour);
    }

    /** Funnels, chutes and belts put pebbles in at the back of the queue; nothing comes back out. */
    private final class Automation implements IItemHandler {
        @Override
        public int getSlots() {
            return CAPACITY;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return items.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack.isEmpty() || !accepts(stack)) return stack;
            if (!simulate) insert(stack);
            return stack.copyWithCount(stack.getCount() - 1);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return items.isItemValid(slot, stack);
        }
    }
}
