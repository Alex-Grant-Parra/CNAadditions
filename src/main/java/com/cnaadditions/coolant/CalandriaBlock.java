package com.cnaadditions.coolant;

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

/**
 * A section of a CANDU calandria: a tank of heavy water moderator around horizontal fuel channels. Part of the
 * reactor structure. Neighbouring tanks share their heavy water, which settles to the bottom, so one pipe fills the
 * whole vessel and draining it lowers the moderator level from the top.
 */
public class CalandriaBlock extends ReactorPartBlock implements IBE<CalandriaBlockEntity> {
    public CalandriaBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("cnaadditions.tooltip.calandria_tank").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.calandria_tank.1").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.calandria_tank.2").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.calandria_tank.3").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.calandria_tank.4").withStyle(ChatFormatting.DARK_GRAY));
    }

    /** Breaking a tank lets the tritium in its heavy water out, as fallout around it. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof CalandriaBlockEntity be) be.release();
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof CalandriaBlockEntity be ? be.comparator() : 0;
    }

    @Override
    public Class<CalandriaBlockEntity> getBlockEntityClass() {
        return CalandriaBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends CalandriaBlockEntity> getBlockEntityType() {
        return Registration.CALANDRIA_TANK_BE.get();
    }
}
