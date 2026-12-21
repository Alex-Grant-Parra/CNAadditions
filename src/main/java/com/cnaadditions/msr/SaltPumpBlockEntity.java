package com.cnaadditions.msr;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Pumps the fuel salt round its loop: |RPM| / 2 mB per tick, as a Create pump moves water. The controller adds up its
 * pumps; the flow through the core follows them with a few seconds of coastdown when they stop.
 */
public class SaltPumpBlockEntity extends KineticBlockEntity {
    public SaltPumpBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** Salt this pump moves, mB per tick. */
    public double flow() {
        return Math.abs(getSpeed()) / 2;
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.salt_pump")).withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.salt_pump.flow",
                String.format(Locale.ROOT, "%.0f", flow()))).withStyle(ChatFormatting.GRAY));
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        return true;
    }
}
