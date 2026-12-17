package com.cnaadditions.reactor.control;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Nuclear graphite, the moderator of RBMK- and Magnox-style cores. Part of the reactor structure: a fuel channel
 * touching graphite on enough faces counts as moderated.
 */
public class GraphiteBlock extends ReactorPartBlock {
    public GraphiteBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("cnaadditions.tooltip.graphite_block").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.graphite_block.2").withStyle(ChatFormatting.DARK_GRAY));
    }
}
