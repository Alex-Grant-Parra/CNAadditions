package com.cnaadditions.fuel;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.reactor.physics.Params;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.antarcticgardens.cna.CNABlocks;

/**
 * Up to eight hot assemblies cooling in a pool. Under water (see {@link #underWater}) each one cools until it can be reprocessed, and then becomes
 * its cooled form, the only thing automation can pull out. Out of water nothing cools: the decay heat warms the rack
 * (see {@link Params#rackHeat}) until it melts into corium and takes the fuel with it. Fuel that is over half cooled
 * no longer makes enough heat for that. The comparator reads the rack's heat, so it can open a water valve.
 * <p>
 * Everything happens in ticks of this block, so an unloaded rack holds still: it neither cools nor heats up.
 */
public class SpentFuelRackBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public static final int SLOTS = 8;
    private static final int STEP = 20;

    private final ItemStackHandler items = new ItemStackHandler(SLOTS) {
        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return FuelAssemblyItem.isHot(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            dirty = true;
            setChanged();
        }
    };
    private final IItemHandler automation = new Automation();
    private double heat;
    private int signal;
    private int stepIn = STEP;
    private boolean dirty;

    public SpentFuelRackBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    public IItemHandler itemHandler() {
        return automation;
    }

    /** Waterlogged, with water sources (or waterlogged blocks) on all four sides and on top. Flowing water does not count. */
    public boolean underWater() {
        if (level == null || !getBlockState().getValue(SpentFuelRackBlock.WATERLOGGED)) return false;
        for (Direction side : Direction.values()) {
            if (side == Direction.DOWN) continue; // the pool floor
            FluidState fluid = level.getFluidState(worldPosition.relative(side));
            if (!fluid.is(FluidTags.WATER) || !fluid.isSource()) return false;
        }
        return true;
    }

    /** 0 cold, 1 melting. */
    public double heat() {
        return heat;
    }

    public int signal() {
        return signal;
    }

    public int hotCount() {
        int n = 0;
        for (int i = 0; i < SLOTS; i++) if (FuelAssemblyItem.isHot(items.getStackInSlot(i))) n++;
        return n;
    }

    public int cooledCount() {
        int n = 0;
        for (int i = 0; i < SLOTS; i++) if (cooled(i)) n++;
        return n;
    }

    /** The stored fuel's decay heat, in freshly discharged assemblies. */
    public double decayHeat() {
        double total = 0;
        int full = Math.max(1, CnaConfig.params().spentCoolingTicks);
        for (int i = 0; i < SLOTS; i++) total += Math.min(1, (double) FuelAssemblyItem.coolingLeft(items.getStackInSlot(i)) / full);
        return total;
    }

    private boolean cooled(int slot) {
        ItemStack s = items.getStackInSlot(slot);
        return !s.isEmpty() && !FuelAssemblyItem.isHot(s);
    }

    /** Puts one hot assembly into a free slot; false when there is none. */
    public boolean insert(ItemStack assembly) {
        for (int i = 0; i < SLOTS; i++) if (items.insertItem(i, assembly, false).isEmpty()) return true;
        return false;
    }

    /** Takes a cooled assembly, or with {@code hotToo} a hot one when none has cooled. */
    public ItemStack take(boolean hotToo) {
        for (int i = 0; i < SLOTS; i++) if (cooled(i)) return items.extractItem(i, 1, false);
        if (hotToo) for (int i = 0; i < SLOTS; i++) if (!items.getStackInSlot(i).isEmpty()) return items.extractItem(i, 1, false);
        return ItemStack.EMPTY;
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide || --stepIn > 0) return;
        stepIn = STEP;
        step(CnaConfig.params());
    }

    private void step(Params p) {
        boolean wet = underWater();
        double before = heat;
        heat = p.rackHeat(heat, decayHeat(), wet, STEP);
        if (heat < 1e-4) heat = 0;
        if (wet) {
            for (int i = 0; i < SLOTS; i++) {
                ItemStack s = items.getStackInSlot(i);
                if (FuelAssemblyItem.isHot(s)) items.setStackInSlot(i, FuelAssemblyItem.cool(s.copy(), STEP));
            }
        }
        if (heat >= 1) {
            if (p.rackMeltdown) {
                melt();
                return;
            }
            heat = 1;
        }
        if (heat != before) {
            dirty = true;
            setChanged();
        }
        if (heat > 0.5 && level instanceof ServerLevel server)
            server.sendParticles(ParticleTypes.LARGE_SMOKE, worldPosition.getX() + 0.5, worldPosition.getY() + 1.1, worldPosition.getZ() + 0.5, 4, 0.25, 0.1, 0.25, 0.01);

        int now = heat <= 0 ? 0 : Math.clamp(1 + (int) (heat * 14), 1, 15);
        if (now != signal) {
            signal = now;
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
        boolean glow = wet && hotCount() > 0;
        if (getBlockState().getValue(SpentFuelRackBlock.GLOWING) != glow)
            level.setBlock(worldPosition, getBlockState().setValue(SpentFuelRackBlock.GLOWING, glow), 3);
        if (dirty) {
            dirty = false;
            sendData();
        }
    }

    /** The fuel is lost in the corium, as in a reactor meltdown. */
    private void melt() {
        for (int i = 0; i < SLOTS; i++) items.setStackInSlot(i, ItemStack.EMPTY);
        level.playSound(null, worldPosition, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 2f, 0.6f);
        level.setBlock(worldPosition, CNABlocks.CORIUM.getDefaultState(), 3);
    }

    /** The block was broken: drop what it held. */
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
        tag.putDouble("Heat", heat);
        tag.putInt("Signal", signal);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        items.deserializeNBT(registries, tag.getCompound("Items"));
        heat = tag.getDouble("Heat");
        signal = tag.getInt("Signal");
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(line(Component.translatable("block.cnaadditions.spent_fuel_rack"), ChatFormatting.WHITE));
        int hot = hotCount();
        if (!underWater()) tooltip.add(line(Component.translatable(hot > 0 ? "cnaadditions.goggles.rack.dry" : "cnaadditions.goggles.rack.needs_water"),
                hot > 0 ? ChatFormatting.RED : ChatFormatting.GOLD));
        if (heat > 0) tooltip.add(line(Component.translatable("cnaadditions.goggles.rack.heat", String.format(Locale.ROOT, "%.0f%%", heat * 100)), ChatFormatting.RED));
        tooltip.add(line(Component.translatable("cnaadditions.goggles.rack.contents", hot, cooledCount(), SLOTS), ChatFormatting.GRAY));
        for (int i = 0; i < SLOTS; i++) {
            ItemStack s = items.getStackInSlot(i);
            if (s.isEmpty()) continue;
            Component state = FuelAssemblyItem.isHot(s)
                    ? Component.translatable("cnaadditions.goggles.rack.cooling", FuelAssemblyItem.formatTicks(FuelAssemblyItem.coolingLeft(s))).withStyle(ChatFormatting.GOLD)
                    : Component.translatable("cnaadditions.goggles.rack.cooled").withStyle(ChatFormatting.GREEN);
            tooltip.add(line(Component.empty().append(s.getHoverName()).append(": ").append(state), ChatFormatting.GRAY));
        }
        return true;
    }

    private static Component line(Component text, ChatFormatting colour) {
        return Component.literal("    ").append(text).withStyle(colour);
    }

    /** Funnels, chutes and ports put hot fuel in and take only cooled fuel out. */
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
            return cooled(slot) ? items.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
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
