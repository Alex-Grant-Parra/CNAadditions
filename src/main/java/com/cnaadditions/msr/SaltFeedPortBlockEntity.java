package com.cnaadditions.msr;

import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Takes salt into a running or drained molten salt plant, so feeding is automatable: funnels, chutes and Mechanical
 * Arms put frozen salt (Carrier Salt, Thorium Salt, Fuel Salt, Frozen Fuel Salt blocks from a leak) and enriching capsules into it. Salt goes into the plant's
 * pool while its Drain Tanks have room for all of it; a capsule only while the core asks for fissile make-up (or while
 * it is not running), at most one every few seconds, and never past the highest concentration.
 * <p>
 * Comparator: 15 while the core asks for fissile make-up.
 */
public class SaltFeedPortBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    private final IItemHandler handler = new Handler();
    /** The controller of the plant this port belongs to, set by the controller as it scans the plant. */
    @Nullable
    private BlockPos controller;
    private int signal;

    public SaltFeedPortBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    public IItemHandler itemHandler() {
        return handler;
    }

    public void link(BlockPos controller) {
        this.controller = controller.immutable();
    }

    @Nullable
    private ReactorControllerBlockEntity controller() {
        return controller != null && level != null && level.getBlockEntity(controller) instanceof ReactorControllerBlockEntity c ? c : null;
    }

    public int comparator() {
        return signal;
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide || level.getGameTime() % 10 != 0) return;
        ReactorControllerBlockEntity c = controller();
        int s = c != null && c.msrWantsFissile() ? 15 : 0;
        if (s != signal) {
            signal = s;
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.feed_port")).withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.literal("    ").append(Component.translatable(signal > 0 ? "cnaadditions.goggles.feed_port.wants"
                : "cnaadditions.goggles.feed_port.ok")).withStyle(signal > 0 ? ChatFormatting.GOLD : ChatFormatting.GRAY));
        return true;
    }

    /** One slot that is always empty: what goes in is melted into the plant at once. */
    private final class Handler implements IItemHandler {
        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack.isEmpty()) return stack;
            ReactorControllerBlockEntity c = controller();
            if (c == null || !c.msrFeed(stack, simulate)) return stack;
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
            return SaltFeed.of(stack) != null || stack.has(com.cnaadditions.Registration.SALT_CONTENT.get());
        }
    }
}
