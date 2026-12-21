package com.cnaadditions.msr;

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

/** Passes a molten salt reactor's heat from its fuel salt to clean coolant salt. See {@link PrimaryExchangerBlockEntity}. */
public class PrimaryExchangerBlock extends ReactorPartBlock implements IBE<PrimaryExchangerBlockEntity>, SaltPart {
    public PrimaryExchangerBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
    }

    @Override
    public Kind saltKind() {
        return Kind.PRIMARY_EXCHANGER;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        IBE.onRemove(state, level, pos, newState);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** How full its hot coolant salt tank is. */
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof PrimaryExchangerBlockEntity be ? be.comparator() : 0;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        for (int i = 0; i < 3; i++)
            tooltip.add(Component.translatable("cnaadditions.tooltip.primary_exchanger" + (i == 0 ? "" : "." + i))
                    .withStyle(i == 0 ? ChatFormatting.GRAY : ChatFormatting.DARK_GRAY));
    }

    @Override
    public Class<PrimaryExchangerBlockEntity> getBlockEntityClass() {
        return PrimaryExchangerBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends PrimaryExchangerBlockEntity> getBlockEntityType() {
        return Registration.PRIMARY_EXCHANGER_BE.get();
    }
}
