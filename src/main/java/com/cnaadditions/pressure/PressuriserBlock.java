package com.cnaadditions.pressure;

import com.cnaadditions.Registration;
import com.cnaadditions.reactor.control.ReactorPartBlock;
import com.simibubi.create.foundation.block.IBE;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Keeps a PWR-style loop under pressure with the heat of the block below it. Comparator: the loop's pressure. */
public class PressuriserBlock extends ReactorPartBlock implements IBE<PressuriserBlockEntity> {
    public PressuriserBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof PressuriserBlockEntity be ? be.signal() : 0;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("cnaadditions.tooltip.pressuriser").withStyle(ChatFormatting.GRAY));
        for (int i = 1; i <= 5; i++)
            tooltip.add(Component.translatable("cnaadditions.tooltip.pressuriser." + i).withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public Class<PressuriserBlockEntity> getBlockEntityClass() {
        return PressuriserBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends PressuriserBlockEntity> getBlockEntityType() {
        return Registration.PRESSURISER_BE.get();
    }
}
