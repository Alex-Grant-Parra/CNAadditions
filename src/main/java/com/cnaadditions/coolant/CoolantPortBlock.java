package com.cnaadditions.coolant;

import com.cnaadditions.Registration;
import com.cnaadditions.reactor.control.ReactorPartBlock;
import com.simibubi.create.foundation.block.IBE;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** A reactor's coolant connection: cold coolant in, hot coolant out. Part of the reactor structure. */
public class CoolantPortBlock extends ReactorPartBlock implements IBE<CoolantPortBlockEntity> {
    public CoolantPortBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("cnaadditions.tooltip.coolant_port").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.coolant_port.2").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public Class<CoolantPortBlockEntity> getBlockEntityClass() {
        return CoolantPortBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends CoolantPortBlockEntity> getBlockEntityType() {
        return Registration.COOLANT_PORT_BE.get();
    }
}
