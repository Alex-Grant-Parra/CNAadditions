package com.cnaadditions.reactor.control;

import com.cnaadditions.Registration;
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
 * Comparator output only: it never powers neighbours directly, so it cannot SCRAM a controller or move a control
 * rod it happens to touch.
 */
public class NeutronDetectorBlock extends ReactorPartBlock implements IBE<NeutronDetectorBlockEntity> {
    public NeutronDetectorBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof NeutronDetectorBlockEntity be ? be.signal() : 0;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("cnaadditions.tooltip.neutron_detector").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public Class<NeutronDetectorBlockEntity> getBlockEntityClass() {
        return NeutronDetectorBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends NeutronDetectorBlockEntity> getBlockEntityType() {
        return Registration.NEUTRON_DETECTOR_BE.get();
    }
}
