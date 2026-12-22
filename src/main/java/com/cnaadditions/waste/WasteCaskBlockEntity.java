package com.cnaadditions.waste;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.fuel.FuelAssemblyItem;
import com.cnaadditions.reactor.physics.Params;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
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

/**
 * Sixteen waste blocks, each decaying on its own clock. A Cladding Scrap Block (Intermediate) becomes a Low Level Waste
 * Block, and that becomes Dark Glass, which is inert. A block that has decayed one step stays put, ready to be taken out;
 * automation can only take those, and another cask carries on from there. An unloaded cask holds still.
 */
public class WasteCaskBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public static final int SLOTS = 16;
    private static final int STEP = 20;

    private final ItemStackHandler items = new ItemStackHandler(SLOTS) {
        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return decays(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            left[slot] = ticksFor(getStackInSlot(slot), CnaConfig.params());
            changed();
        }
    };
    private final IItemHandler automation = new Automation();
    /** Ticks each slot still has to decay; 0 for an empty slot or a finished one. */
    private final int[] left = new int[SLOTS];
    private int stepIn = STEP;
    private boolean dirty;

    public WasteCaskBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    public static boolean decays(ItemStack stack) {
        return stack.is(Registration.CLADDING_SCRAP_BLOCK.get().asItem()) || stack.is(Registration.LOW_LEVEL_WASTE_BLOCK.get().asItem());
    }

    private static int ticksFor(ItemStack stack, Params p) {
        if (stack.is(Registration.CLADDING_SCRAP_BLOCK.get().asItem())) return p.intermediateDecayTicks;
        return stack.is(Registration.LOW_LEVEL_WASTE_BLOCK.get().asItem()) ? p.lowDecayTicks : 0;
    }

    private static ItemStack decayed(ItemStack stack) {
        return new ItemStack(stack.is(Registration.CLADDING_SCRAP_BLOCK.get().asItem())
                ? Registration.LOW_LEVEL_WASTE_BLOCK.get() : Registration.DARK_GLASS.get());
    }

    public IItemHandler itemHandler() {
        return automation;
    }

    private boolean done(int slot) {
        return !items.getStackInSlot(slot).isEmpty() && left[slot] <= 0;
    }

    public int count() {
        int n = 0;
        for (int i = 0; i < SLOTS; i++) if (!items.getStackInSlot(i).isEmpty()) n++;
        return n;
    }

    public int doneCount() {
        int n = 0;
        for (int i = 0; i < SLOTS; i++) if (done(i)) n++;
        return n;
    }

    /** Puts one waste block into a free slot; false when there is none. */
    public boolean insert(ItemStack stack) {
        for (int i = 0; i < SLOTS; i++) if (items.insertItem(i, stack, false).isEmpty()) return true;
        return false;
    }

    /** Takes a decayed block, or with {@code anyway} a decaying one when none is done. */
    public ItemStack take(boolean anyway) {
        for (int i = 0; i < SLOTS; i++) if (done(i)) return items.extractItem(i, 1, false);
        if (anyway) for (int i = 0; i < SLOTS; i++) if (!items.getStackInSlot(i).isEmpty()) return items.extractItem(i, 1, false);
        return ItemStack.EMPTY;
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide || --stepIn > 0) return;
        stepIn = STEP;
        for (int i = 0; i < SLOTS; i++) {
            if (left[i] <= 0) continue;
            left[i] -= STEP;
            if (left[i] <= 0) {
                // Setting the slot starts the product's own clock; here it stays finished until it is moved on.
                items.setStackInSlot(i, decayed(items.getStackInSlot(i)));
                left[i] = 0;
            }
            dirty = true;
            setChanged();
        }
        if (dirty) {
            dirty = false;
            sendData();
        }
    }

    private void changed() {
        dirty = true;
        setChanged();
        if (level != null) level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }

    @Override
    public void destroy() {
        super.destroy();
        for (int i = 0; i < SLOTS; i++)
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), items.getStackInSlot(i));
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.put("Items", items.serializeNBT(registries));
        tag.putIntArray("Left", left);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        items.deserializeNBT(registries, tag.getCompound("Items"));
        int[] saved = tag.getIntArray("Left");
        for (int i = 0; i < SLOTS; i++) left[i] = i < saved.length ? saved[i] : 0;
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(line(Component.translatable("block.cnaadditions.waste_cask"), ChatFormatting.WHITE));
        tooltip.add(line(Component.translatable("cnaadditions.goggles.cask.contents", count() - doneCount(), doneCount(), SLOTS), ChatFormatting.GRAY));
        int next = Integer.MAX_VALUE;
        for (int i = 0; i < SLOTS; i++) if (left[i] > 0) next = Math.min(next, left[i]);
        if (next != Integer.MAX_VALUE)
            tooltip.add(line(Component.translatable("cnaadditions.goggles.cask.next", FuelAssemblyItem.formatTicks(next)), ChatFormatting.GOLD));
        return true;
    }

    private static Component line(Component text, ChatFormatting colour) {
        return Component.literal("    ").append(text).withStyle(colour);
    }

    /** Funnels and chutes put waste in and take only decayed blocks out. */
    private final class Automation implements IItemHandler {
        @Override
        public int getSlots() {
            return SLOTS;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return items.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return items.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return done(slot) ? items.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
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
