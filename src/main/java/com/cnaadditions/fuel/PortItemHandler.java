package com.cnaadditions.fuel;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.IItemHandler;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlockEntity;

/**
 * Item access to a refuelling port for funnels, chutes and hoppers. Slots 0-3 take fresh assemblies or CNA Nuclear
 * Fuel (packed 12 to an assembly when needed); slots 4-5 hold assemblies taken out of the reactor, and are the only
 * ones automation can pull from (apart from anything a port cannot use, so it never jams). A port feeding pressure tubes
 * (a CANDU core) takes only CANDU bundles, any other port only assemblies and Nuclear Fuel.
 */
public final class PortItemHandler implements IItemHandler {
    private final SimpleContainer container;
    private final BlockEntity owner;

    public PortItemHandler(SimpleContainer container, BlockEntity owner) {
        this.container = container;
        this.owner = owner;
    }

    @Override
    public int getSlots() {
        return container.getContainerSize();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return container.getItem(slot);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty() || !isItemValid(slot, stack)) return stack;
        if (FuelAssemblyItem.isBlanket(stack) && RefuellingPort.hasBlanket(container)) return stack;
        ItemStack current = container.getItem(slot);
        int limit = Math.min(getSlotLimit(slot), stack.getMaxStackSize());
        if (!current.isEmpty() && (!ItemStack.isSameItemSameComponents(current, stack) || current.getCount() >= limit)) return stack;
        int move = Math.min(stack.getCount(), limit - current.getCount());
        if (!simulate) {
            if (current.isEmpty()) container.setItem(slot, stack.copyWithCount(move));
            else current.grow(move);
            owner.setChanged();
        }
        return stack.copyWithCount(stack.getCount() - move);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        ItemStack current = container.getItem(slot);
        if (current.isEmpty() || amount <= 0) return ItemStack.EMPTY;
        if (RefuellingPort.isInputSlot(slot) && usable(current)) return ItemStack.EMPTY;
        int move = Math.min(amount, current.getCount());
        ItemStack out = current.copyWithCount(move);
        if (!simulate) {
            current.shrink(move);
            if (current.isEmpty()) container.setItem(slot, ItemStack.EMPTY);
            owner.setChanged();
        }
        return out;
    }

    @Override
    public int getSlotLimit(int slot) {
        return container.getMaxStackSize();
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return RefuellingPort.isInputSlot(slot) && usable(stack);
    }

    private boolean usable(ItemStack stack) {
        return owner instanceof ReactorFuelAcceptorBlockEntity port ? RefuellingPort.usable(port, stack) : RefuellingPort.isPortFuel(stack);
    }
}
