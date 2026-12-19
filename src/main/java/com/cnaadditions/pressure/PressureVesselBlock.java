package com.cnaadditions.pressure;

import com.cnaadditions.reactor.control.ReactorPartBlock;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** The thick steel wall of a PWR-style reactor: built as a closed shell around the fuel channels ({@link PressureVessel}). */
public class PressureVesselBlock extends ReactorPartBlock {
    public PressureVesselBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("cnaadditions.tooltip.pressure_vessel").withStyle(ChatFormatting.GRAY));
        for (int i = 1; i <= 3; i++)
            tooltip.add(Component.translatable("cnaadditions.tooltip.pressure_vessel." + i).withStyle(i == 3 ? ChatFormatting.RED : ChatFormatting.DARK_GRAY));
    }
}
