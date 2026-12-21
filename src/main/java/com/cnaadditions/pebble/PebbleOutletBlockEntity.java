package com.cnaadditions.pebble;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.fuel.FuelAssemblyItem;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.cnaadditions.reactor.physics.Params;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.CenteredSideValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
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
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;

/**
 * The bottom of a pebble column: the discharge machine and the burnup sorter. At a steady pace, set so each pebble
 * passes through the core about {@link Params#pebblePasses} times in its life, it takes the bottom load out, and the
 * column moves down one channel while its Pebble Hopper puts the next load in at the top. Its burnup sensor sorts what
 * comes out:
 * <ul>
 *   <li>below the discharge burnup (the setting on its side, 90% by default), the load goes round again: automation
 *   takes it from the outlet's sides and carries it back up to the hopper;</li>
 *   <li>at or past it, or failed, the load is spent: it comes out of the bottom, hot, for a Spent Fuel Rack.</li>
 * </ul>
 * A load that is going round again comes out only when the hopper has another to put in, so the core never runs
 * short; a spent one comes out regardless. A redstone pulse takes one out at once; a steady signal holds the column.
 * <p>
 * Comparator: the bottom load's burnup, as a fuel channel shows it.
 */
public class PebbleOutletBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public static final int SLOTS = 8;

    private final ItemStackHandler returning = buffer(), spent = buffer();
    private ScrollValueBehaviour dischargeSetting;
    private int timer = -1, interval, checkIn, signal, columnHeight;
    private boolean powered;
    private double lastBurnup = -1;
    private boolean lastSpent;
    private String status = "cnaadditions.pebble_outlet.status.no_column";
    private boolean dirty;

    public PebbleOutletBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    private ItemStackHandler buffer() {
        return new ItemStackHandler(SLOTS) {
            @Override
            public int getSlotLimit(int slot) {
                return 1;
            }

            @Override
            protected void onContentsChanged(int slot) {
                dirty = true;
                setChanged();
            }
        };
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        dischargeSetting = new ScrollValueBehaviour(Component.translatable("cnaadditions.pebble_outlet.discharge"), this,
                new CenteredSideValueBoxTransform((state, side) -> side.getAxis().isHorizontal()))
                .between(50, 100)
                .withFormatter(v -> v + "%");
        dischargeSetting.setValue(90);
        behaviours.add(dischargeSetting);
    }

    /** Sides give the loads going round again; the bottom gives spent ones; no side takes anything in. */
    public IItemHandler itemHandler(@Nullable Direction side) {
        if (side == Direction.DOWN) return new Out(spent);
        if (side == null) return new Out(returning, spent);
        return new Out(returning);
    }

    /** Burnup at or past which a load is spent, 0.5 to 1. */
    public double dischargeBurnup() {
        return dischargeSetting.getValue() / 100.0;
    }

    public void setDischargeBurnup(int percent) {
        dischargeSetting.setValue(Math.clamp(percent, 50, 100));
    }

    public int returningCount() {
        return count(returning);
    }

    public int spentCount() {
        return count(spent);
    }

    public int signal() {
        return signal;
    }

    public String status() {
        return status;
    }

    /** Burnup of the last load taken out, or -1 when none has been. */
    public double lastBurnup() {
        return lastBurnup;
    }

    /** Ticks until the next load is due out; -1 when there is no column. */
    public int timeToNext() {
        return timer;
    }

    private static int count(ItemStackHandler h) {
        int n = 0;
        for (int i = 0; i < SLOTS; i++) if (!h.getStackInSlot(i).isEmpty()) n++;
        return n;
    }

    private static int room(ItemStackHandler h) {
        for (int i = 0; i < SLOTS; i++) if (h.getStackInSlot(i).isEmpty()) return i;
        return -1;
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        Params p = CnaConfig.params();
        boolean now = level.hasNeighborSignal(worldPosition);
        boolean pulse = now && !powered;
        powered = now;
        if (timer > 0 && !powered) timer--;
        if (pulse) {
            discharge(p);
            checkIn = 0;
        }
        if (--checkIn > 0) return;
        checkIn = 10;
        List<ReactorRodBlockEntity> column = PebbleColumn.above(level, worldPosition);
        columnHeight = column.size();
        if (column.isEmpty()) {
            setStatus("cnaadditions.pebble_outlet.status.no_column");
            timer = -1;
        } else {
            interval = PebbleColumn.interval(column, p);
            if (timer < 0 || timer > interval) timer = interval;
            // Held by redstone, unless the pulse that started it could not take a load out: that says why.
            if (powered) {
                if (!status.endsWith("waiting") && !status.endsWith("full")) setStatus("cnaadditions.pebble_outlet.status.held");
            }
            else if (timer == 0) {
                if (discharge(p)) timer = interval;
            } else if (!status.endsWith("waiting") && !status.endsWith("full")) setStatus("cnaadditions.pebble_outlet.status.running");
        }
        int level15 = column.isEmpty() ? 0 : PebbleColumn.channel(column.getLast()).cnaadditions$comparator();
        if (level15 != signal) {
            signal = level15;
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
        if (dirty) {
            dirty = false;
            sendData();
        }
    }

    private void setStatus(String s) {
        if (s.equals(status)) return;
        status = s;
        dirty = true;
    }

    /** Takes the bottom load out and sorts it, if it can. Returns true when one came out. */
    public boolean discharge(Params p) {
        List<ReactorRodBlockEntity> column = PebbleColumn.above(level, worldPosition);
        if (column.isEmpty()) return false;
        ReactorRodBlockEntity bottom = column.getLast();
        var ch = PebbleColumn.channel(bottom);
        if (!ch.cnaadditions$hasAssembly()) {
            setStatus("cnaadditions.pebble_outlet.status.empty");
            return false;
        }
        ItemStack load = FuelAssemblyItem.discharged(ch.cnaadditions$assembly().copy(), ch.cnaadditions$remaining());
        double burnup = FuelAssemblyItem.burnup(load, FuelAssemblyItem.remaining(load));
        boolean isSpent = !FuelAssemblyItem.isLoadable(load) || burnup >= dischargeBurnup() - 1e-9
                || ReactorControllerBlockEntity.failed(load, p);
        ItemStackHandler into = isSpent ? spent : returning;
        int slot = room(into);
        if (slot < 0) {
            setStatus(isSpent ? "cnaadditions.pebble_outlet.status.spent_full" : "cnaadditions.pebble_outlet.status.return_full");
            return false;
        }
        PebbleHopperBlockEntity hopper = PebbleColumn.hopper(level, column);
        ItemStack refill = hopper == null ? ItemStack.EMPTY : hopper.peekNext();
        // A load still worth using stays in until there is one to take its place, so the core is never short.
        if (!isSpent && refill.isEmpty()) {
            setStatus("cnaadditions.pebble_outlet.status.waiting");
            return false;
        }
        if (!refill.isEmpty()) hopper.takeNext();
        ItemStack out = PebbleColumn.shift(column, refill);
        into.setStackInSlot(slot, out);
        lastBurnup = burnup;
        lastSpent = isSpent;
        setStatus("cnaadditions.pebble_outlet.status.running");
        dirty = true;
        setChanged();
        return true;
    }

    @Override
    public void destroy() {
        super.destroy();
        for (ItemStackHandler h : List.of(returning, spent))
            for (int i = 0; i < SLOTS; i++)
                Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), h.getStackInSlot(i));
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.put("Returning", returning.serializeNBT(registries));
        tag.put("Spent", spent.serializeNBT(registries));
        tag.putInt("Timer", timer);
        tag.putInt("Interval", interval);
        tag.putBoolean("Powered", powered);
        tag.putDouble("LastBurnup", lastBurnup);
        tag.putBoolean("LastSpent", lastSpent);
        tag.putString("Status", status);
        tag.putInt("Signal", signal);
        tag.putInt("Height", columnHeight);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        returning.deserializeNBT(registries, tag.getCompound("Returning"));
        spent.deserializeNBT(registries, tag.getCompound("Spent"));
        timer = tag.contains("Timer") ? tag.getInt("Timer") : -1;
        interval = tag.getInt("Interval");
        powered = tag.getBoolean("Powered");
        lastBurnup = tag.contains("LastBurnup") ? tag.getDouble("LastBurnup") : -1;
        lastSpent = tag.getBoolean("LastSpent");
        if (tag.contains("Status")) status = tag.getString("Status");
        signal = tag.getInt("Signal");
        columnHeight = tag.getInt("Height");
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(line(Component.translatable("block.cnaadditions.pebble_outlet"), ChatFormatting.WHITE));
        boolean bad = !status.endsWith("running");
        tooltip.add(line(Component.translatable(status), bad ? ChatFormatting.GOLD : ChatFormatting.AQUA));
        if (columnHeight > 0) {
            tooltip.add(line(Component.translatable("cnaadditions.goggles.pebble.column", columnHeight), ChatFormatting.GRAY));
            if (timer >= 0) tooltip.add(line(Component.translatable("cnaadditions.goggles.pebble_outlet.next",
                    FuelAssemblyItem.formatTicks(timer), FuelAssemblyItem.formatTicks(interval)), ChatFormatting.GRAY));
        }
        tooltip.add(line(Component.translatable("cnaadditions.goggles.pebble_outlet.discharge", dischargeSetting.getValue() + "%"), ChatFormatting.GRAY));
        if (lastBurnup >= 0) tooltip.add(line(Component.translatable(lastSpent ? "cnaadditions.goggles.pebble_outlet.last_spent" : "cnaadditions.goggles.pebble_outlet.last_return",
                String.format(Locale.ROOT, "%.0f%%", lastBurnup * 100)), ChatFormatting.GRAY));
        tooltip.add(line(Component.translatable("cnaadditions.goggles.pebble_outlet.held", returningCount(), spentCount(), SLOTS), ChatFormatting.GRAY));
        return true;
    }

    private static Component line(Component text, ChatFormatting colour) {
        return Component.literal("    ").append(text).withStyle(colour);
    }

    /** Lets automation take loads out of one or both buffers; nothing goes in. */
    private static final class Out implements IItemHandler {
        private final ItemStackHandler[] parts;

        Out(ItemStackHandler... parts) {
            this.parts = parts;
        }

        private ItemStackHandler part(int slot) {
            return parts[Math.min(slot / SLOTS, parts.length - 1)];
        }

        @Override
        public int getSlots() {
            return SLOTS * parts.length;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return part(slot).getStackInSlot(slot % SLOTS);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return part(slot).extractItem(slot % SLOTS, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false;
        }
    }
}
