package com.cnaadditions.pressure;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.reactor.physics.Params;
import com.cnaadditions.reactor.physics.PrimaryLoop;
import com.simibubi.create.api.boiler.BoilerHeater;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * Reads the heat under itself the way a Create boiler does, so anything that heats a boiler works: a Blaze Burner, a CNA
 * Heater, another mod's burner. The Reactor Controller owns the pressure ({@link PrimaryLoop}) and shows it here.
 */
public class PressuriserBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    private double pressure = PrimaryLoop.ATMOSPHERIC;
    private int heat;
    private int signal;
    /** Boric Acid waiting to be dosed into the loop: funnels and hands put it in. */
    private final ItemStackHandler acid = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.is(Registration.BORIC_ACID.get());
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            sendData();
        }
    };

    public PressuriserBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    /** Heat from below: 0 none (passive heat is too weak), 1 heated, 2 superheated. */
    public int heatLevel() {
        if (level == null) return 0;
        BlockPos below = worldPosition.below();
        float h = BoilerHeater.findHeat(level, below, level.getBlockState(below));
        return h >= 2 ? 2 : h >= 1 ? 1 : 0;
    }

    /** From the controller, twice a second: the loop's pressure. */
    public void show(double bar) {
        int h = heatLevel();
        if (Math.abs(bar - pressure) > 0.05 || h != heat) {
            pressure = bar;
            heat = h;
            setChanged();
            sendData();
        }
        int s = (int) Math.clamp(Math.round(15 * (bar - PrimaryLoop.ATMOSPHERIC) / CnaConfig.params().burstPressure), 0, 15);
        if (s != signal && level != null) {
            signal = s;
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }

    public ItemStackHandler acid() {
        return acid;
    }

    @Override
    public void destroy() {
        super.destroy();
        if (level != null) Block.popResource(level, worldPosition, acid.getStackInSlot(0));
    }

    public int signal() {
        return signal;
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putDouble("Pressure", pressure);
        tag.putInt("Heat", heat);
        tag.putInt("Signal", signal);
        tag.put("Acid", acid.serializeNBT(registries));
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        pressure = tag.contains("Pressure") ? tag.getDouble("Pressure") : PrimaryLoop.ATMOSPHERIC;
        heat = tag.getInt("Heat");
        signal = tag.getInt("Signal");
        if (tag.contains("Acid")) acid.deserializeNBT(registries, tag.getCompound("Acid"));
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        Params p = CnaConfig.params();
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.pressuriser")).withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.loop_pressure", bar(pressure), bar(p.nominalPressure)))
                .withStyle(pressure >= p.reliefOpen ? ChatFormatting.RED : pressure >= p.startPressure ? ChatFormatting.GREEN : ChatFormatting.GOLD));
        tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.pressuriser_heat." + heat))
                .withStyle(heat == 0 ? ChatFormatting.GOLD : ChatFormatting.GRAY));
        if (!acid.getStackInSlot(0).isEmpty())
            tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.boric_acid", acid.getStackInSlot(0).getCount()))
                    .withStyle(ChatFormatting.GRAY));
        if (pressure > PrimaryLoop.SAFE)
            tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.under_pressure")).withStyle(ChatFormatting.RED));
        return true;
    }

    public static String bar(double v) {
        return String.format(Locale.ROOT, "%.0f bar", v);
    }
}
