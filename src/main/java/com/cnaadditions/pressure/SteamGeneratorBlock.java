package com.cnaadditions.pressure;

import com.cnaadditions.Registration;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Boils clean water with the heat of a PWR-style core's pressurised water. Sides: primary loop. Bottom: water in. Top: steam out. */
public class SteamGeneratorBlock extends Block implements IBE<SteamGeneratorBlockEntity>, IWrenchable {
    public SteamGeneratorBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("cnaadditions.tooltip.steam_generator").withStyle(ChatFormatting.GRAY));
        for (int i = 1; i <= 3; i++)
            tooltip.add(Component.translatable("cnaadditions.tooltip.steam_generator." + i).withStyle(i == 3 ? ChatFormatting.RED : ChatFormatting.DARK_GRAY));
    }

    /** Breaking one under pressure lets its steam out at once. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof SteamGeneratorBlockEntity be) be.release();
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof SteamGeneratorBlockEntity be ? be.signal() : 0;
    }

    @Override
    public Class<SteamGeneratorBlockEntity> getBlockEntityClass() {
        return SteamGeneratorBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends SteamGeneratorBlockEntity> getBlockEntityType() {
        return Registration.STEAM_GENERATOR_BE.get();
    }
}
