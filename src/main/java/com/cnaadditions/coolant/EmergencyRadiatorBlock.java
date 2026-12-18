package com.cnaadditions.coolant;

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

/** Hot coolant in, cold coolant out, the heat thrown away. Stands anywhere on the loop, like a Heat Exchanger. */
public class EmergencyRadiatorBlock extends Block implements IBE<EmergencyRadiatorBlockEntity>, IWrenchable {
    public EmergencyRadiatorBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("cnaadditions.tooltip.emergency_radiator").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.emergency_radiator.2").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.emergency_radiator.3").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** One level per 500 heat a second being dumped, up to 15: the Heat Exchanger's scale. */
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof EmergencyRadiatorBlockEntity be ? be.signal() : 0;
    }

    @Override
    public Class<EmergencyRadiatorBlockEntity> getBlockEntityClass() {
        return EmergencyRadiatorBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends EmergencyRadiatorBlockEntity> getBlockEntityType() {
        return Registration.EMERGENCY_RADIATOR_BE.get();
    }
}
