package com.cnaadditions.reactor.control;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.reactor.physics.OverrideMode;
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
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Operator Override Panel: placed against any block of a reactor, it switches off the trips guarding one override mode
 * (picked with its scroll value) while it gets a redstone signal. Several panels stack.
 */
public class OverridePanelBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public enum Mode implements INamedIconOptions {
        OVERPOWER(AllIcons.I_PRIORITY_VERY_HIGH, OverrideMode.OVERPOWER),
        XENON(AllIcons.I_PRIORITY_LOW, OverrideMode.XENON),
        FAST_START(AllIcons.I_REFRESH, OverrideMode.FAST_START),
        LOW_FLOW(AllIcons.I_STOP, OverrideMode.LOW_FLOW);

        private final AllIcons icon;
        public final OverrideMode override;

        Mode(AllIcons icon, OverrideMode override) {
            this.icon = icon;
            this.override = override;
        }

        @Override
        public AllIcons getIcon() {
            return icon;
        }

        @Override
        public String getTranslationKey() {
            return "cnaadditions.override." + name().toLowerCase(Locale.ROOT);
        }
    }

    private ScrollOptionBehaviour<Mode> mode;

    public OverridePanelBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        mode = new ScrollOptionBehaviour<>(Mode.class, Component.translatable("cnaadditions.override.mode"), this, new CenteredSideValueBoxTransform());
        behaviours.add(mode);
    }

    public OverrideMode override() {
        return mode.get().override;
    }

    /** True while redstone powers the panel. */
    public boolean active() {
        return level != null && level.hasNeighborSignal(worldPosition);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.operator_override_panel")).withStyle(ChatFormatting.WHITE));
        Component name = Component.translatable(override().key());
        if (!CnaConfig.params().overridesAllowed) {
            tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.override.disabled", name)).withStyle(ChatFormatting.GRAY));
        } else if (active()) {
            tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.override.on", name)).withStyle(ChatFormatting.RED));
        } else {
            tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.override.off", name)).withStyle(ChatFormatting.GRAY));
        }
        return true;
    }
}
