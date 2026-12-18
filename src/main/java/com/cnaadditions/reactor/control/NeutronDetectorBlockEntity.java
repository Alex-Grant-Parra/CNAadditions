package com.cnaadditions.reactor.control;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.reactor.physics.ReactorCore;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.CenteredSideValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.INamedIconOptions;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollOptionBehaviour;
import com.simibubi.create.foundation.gui.AllIcons;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Reads the reactor it touches and gives a comparator signal. Real plants use several detector ranges; the mode
 * picks one: linear power, log power (start-up range), period, or alarm.
 */
public class NeutronDetectorBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public enum Mode implements INamedIconOptions {
        LINEAR_POWER(AllIcons.I_PRIORITY_HIGH), LOG_POWER(AllIcons.I_PRIORITY_VERY_HIGH), PERIOD(AllIcons.I_REFRESH), ALARM(AllIcons.I_STOP), XENON(AllIcons.I_PRIORITY_LOW);

        private final AllIcons icon;

        Mode(AllIcons icon) {
            this.icon = icon;
        }

        @Override
        public AllIcons getIcon() {
            return icon;
        }

        @Override
        public String getTranslationKey() {
            return "cnaadditions.detector.mode." + name().toLowerCase(Locale.ROOT);
        }
    }

    private ScrollOptionBehaviour<Mode> mode;
    private BlockPos controller;
    private int findIn;
    private int signal;

    public NeutronDetectorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        mode = new ScrollOptionBehaviour<>(Mode.class, Component.translatable("cnaadditions.detector.mode"), this, new CenteredSideValueBoxTransform());
        behaviours.add(mode);
    }

    public int signal() {
        return signal;
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        if (--findIn <= 0) {
            findIn = 100;
            ReactorControllerBlockEntity c = ReactorStructure.findController(level, worldPosition);
            controller = c == null ? null : c.getBlockPos();
        }
        if (level.getGameTime() % 4 != 0) return;
        int next = 0;
        if (controller != null && level.getBlockEntity(controller) instanceof ReactorControllerBlockEntity c && c.status().operating) {
            next = compute(mode.get(), c);
        }
        if (next != signal) {
            signal = next;
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
            sendData();
        }
    }

    static int compute(Mode mode, ReactorControllerBlockEntity c) {
        ReactorCore core = c.core();
        double p = core.power();
        return switch (mode) {
            case LINEAR_POWER -> (int) Math.clamp(Math.round(p * 15), 0, 15);
            // Six decades, 2.5 per decade: the neutron source level (0.001%) reads 3, 100% reads 15.
            case LOG_POWER -> p <= 0 ? 0 : (int) Math.clamp(Math.round((Math.log10(p) + 6) * 2.5), 0, 15);
            case PERIOD -> {
                double period = core.period();
                if (period <= 0 || Double.isInfinite(period)) yield 0;
                yield (int) Math.clamp(Math.round(15 * CnaConfig.params().tripPeriod / period), 0, 15);
            }
            case ALARM -> {
                if (core.tripped()) yield 15;
                boolean warning = c.ormWarning(CnaConfig.params()) || core.coolingRatio() < 0.75 || !c.overrides().isEmpty();
                yield warning ? 8 : 0;
            }
            // 15 at 2.5 times the steady full-power level, about the peak after a trip from full power.
            case XENON -> CnaConfig.params().xenonDollars <= 0 ? 0 : (int) Math.clamp(Math.round(core.xenon() * 6), 0, 15);
        };
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putInt("Signal", signal);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        signal = tag.getInt("Signal");
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.neutron_detector")).withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.literal("    ").append(Component.translatable(mode.get().getTranslationKey())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.signal", signal)).withStyle(ChatFormatting.AQUA));
        return true;
    }
}
