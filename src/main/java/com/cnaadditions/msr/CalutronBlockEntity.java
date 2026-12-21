package com.cnaadditions.msr;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.reactor.physics.Params;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Containers;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * A calutron, after the separators of Oak Ridge's Y-12 plant: CNA Netherite Magnets bend a beam of ions in a vacuum
 * chamber, and the lighter isotope lands in its own collector. It is the only source of Lithium-7 and of HEU 33%.
 * <ul>
 *   <li>Lithium: one lithium ingot gives one Lithium-7, and now and then a Lithium-6 from the tail.</li>
 *   <li>Uranium: three LEU 12% uranium tetrafluoride give one HEU 33% and two depleted uranium oxide.</li>
 * </ul>
 * It runs only at 256 RPM, where it draws 2,949,120 SU (ten of Create's largest boilers): in practice only a fission
 * reactor can drive it. Below that it does nothing. Funnels put feed in from any face and take the products out.
 * <p>
 * Comparator: progress of the separation under way.
 */
public class CalutronBlockEntity extends KineticBlockEntity {
    public static final TagKey<Item> LITHIUM = ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "ingots/lithium"));
    public static final float FULL_RPM = 256;

    private final ItemStackHandler input = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return feedable(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            changed();
        }
    };
    private final ItemStackHandler output = new ItemStackHandler(3) {
        @Override
        protected void onContentsChanged(int slot) {
            changed();
        }
    };
    private final IItemHandler handler = new Handler();
    private int progress, signal, syncIn;
    private boolean dirty;

    public CalutronBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public IItemHandler itemHandler() {
        return handler;
    }

    public static boolean feedable(ItemStack stack) {
        return stack.is(LITHIUM) || stack.is(Registration.LEU12_URANIUM_TETRAFLUORIDE.get());
    }

    private static boolean uranium(ItemStack stack) {
        return stack.is(Registration.LEU12_URANIUM_TETRAFLUORIDE.get());
    }

    /** True while it is turning fast enough to separate. */
    public boolean running() {
        return Math.abs(getSpeed()) >= FULL_RPM - 0.01f;
    }

    public int comparator() {
        return signal;
    }

    public ItemStack output(int slot) {
        return output.getStackInSlot(slot);
    }

    public int progress() {
        return progress;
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
        ItemStack feed = input.getStackInSlot(0);
        boolean u = uranium(feed);
        int need = u ? 3 : 1, time = u ? p.calutronUraniumTicks : p.calutronLithiumTicks;
        if (!running() || feed.getCount() < need || !roomFor(u)) {
            if (feed.isEmpty() && progress != 0) {
                progress = 0;
                changed();
            }
        } else if (++progress >= time) {
            progress = 0;
            input.extractItem(0, need, false);
            if (u) {
                put(new ItemStack(Registration.HEU33_URANIUM_TETRAFLUORIDE.get()));
                put(new ItemStack(Registration.DEPLETED_URANIUM_OXIDE.get(), 2));
            } else {
                put(new ItemStack(Registration.LITHIUM_7.get()));
                if (level.random.nextInt(10) == 0) put(new ItemStack(Registration.LITHIUM_6.get()));
            }
            changed();
        } else if (progress % 20 == 0) {
            dirty = true;
        }
        int s = progress == 0 ? 0 : Math.clamp((int) Math.ceil(progress * 15.0 / time), 1, 15);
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

    private boolean roomFor(boolean uranium) {
        ItemStack[] products = uranium
                ? new ItemStack[] {new ItemStack(Registration.HEU33_URANIUM_TETRAFLUORIDE.get()), new ItemStack(Registration.DEPLETED_URANIUM_OXIDE.get(), 2)}
                : new ItemStack[] {new ItemStack(Registration.LITHIUM_7.get()), new ItemStack(Registration.LITHIUM_6.get())};
        for (ItemStack s : products) {
            ItemStack left = s;
            for (int i = 0; i < output.getSlots() && !left.isEmpty(); i++) left = output.insertItem(i, left, true);
            if (!left.isEmpty()) return false;
        }
        return true;
    }

    private void put(ItemStack stack) {
        for (int i = 0; i < output.getSlots() && !stack.isEmpty(); i++) stack = output.insertItem(i, stack, false);
    }

    /** Drops what it holds when broken. */
    @Override
    public void destroy() {
        super.destroy();
        if (level == null) return;
        for (ItemStackHandler h : List.of(input, output))
            for (int i = 0; i < h.getSlots(); i++) Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), h.getStackInSlot(i));
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.put("Input", input.serializeNBT(registries));
        tag.put("Output", output.serializeNBT(registries));
        tag.putInt("Progress", progress);
        tag.putInt("Signal", signal);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        input.deserializeNBT(registries, tag.getCompound("Input"));
        output.deserializeNBT(registries, tag.getCompound("Output"));
        progress = tag.getInt("Progress");
        signal = tag.getInt("Signal");
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.calutron")).withStyle(ChatFormatting.WHITE));
        ItemStack feed = input.getStackInSlot(0);
        Params p = CnaConfig.params();
        if (!running())
            tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.calutron.slow", (int) FULL_RPM,
                    String.format(Locale.ROOT, "%,.0f", p.calutronStress * FULL_RPM))).withStyle(ChatFormatting.GOLD));
        else if (feed.isEmpty())
            tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.calutron.idle")).withStyle(ChatFormatting.GRAY));
        else {
            int time = uranium(feed) ? p.calutronUraniumTicks : p.calutronLithiumTicks;
            tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.calutron.separating", feed.getHoverName(),
                    String.format(Locale.ROOT, "%.0f%%", progress * 100.0 / time))).withStyle(ChatFormatting.GREEN));
        }
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        return true;
    }

    /** Feed goes in from any face; products come out from any face. */
    private final class Handler implements IItemHandler {
        @Override
        public int getSlots() {
            return 1 + output.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot == 0 ? input.getStackInSlot(0) : output.getStackInSlot(slot - 1);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (slot != 0) return stack;
            ItemStack held = input.getStackInSlot(0);
            if (!held.isEmpty() && !ItemStack.isSameItemSameComponents(held, stack)) return stack;
            return input.insertItem(0, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return slot == 0 ? ItemStack.EMPTY : output.extractItem(slot - 1, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 && feedable(stack);
        }
    }
}
