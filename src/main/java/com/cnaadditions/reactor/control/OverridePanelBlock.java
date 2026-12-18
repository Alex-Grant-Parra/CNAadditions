package com.cnaadditions.reactor.control;

import com.cnaadditions.Registration;
import com.simibubi.create.foundation.block.IBE;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.entity.BlockEntityType;

public class OverridePanelBlock extends ReactorPartBlock implements IBE<OverridePanelBlockEntity> {
    public OverridePanelBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("cnaadditions.tooltip.operator_override_panel").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.operator_override_panel.2").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public Class<OverridePanelBlockEntity> getBlockEntityClass() {
        return OverridePanelBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends OverridePanelBlockEntity> getBlockEntityType() {
        return Registration.OVERRIDE_PANEL_BE.get();
    }
}
