package com.cnaadditions.pebble;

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

/** The bottom of a pebble column; see {@link PebbleOutletBlockEntity}. Its sides give pebbles going round again, its bottom spent ones. */
public class PebbleOutletBlock extends Block implements IBE<PebbleOutletBlockEntity>, IWrenchable {
    public PebbleOutletBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        IBE.onRemove(state, level, pos, newState);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof PebbleOutletBlockEntity be ? be.signal() : 0;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("cnaadditions.tooltip.pebble_outlet").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.pebble_outlet.1").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.pebble_outlet.2").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public Class<PebbleOutletBlockEntity> getBlockEntityClass() {
        return PebbleOutletBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends PebbleOutletBlockEntity> getBlockEntityType() {
        return Registration.PEBBLE_OUTLET_BE.get();
    }
}
