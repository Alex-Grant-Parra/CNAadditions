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

/** Holds a molten salt reactor's helium and the fission gas its Sparger sweeps out. See {@link OffGasTankBlockEntity}. */
public class OffGasTankBlock extends ReactorPartBlock implements IBE<OffGasTankBlockEntity>, SaltPart {
    public OffGasTankBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
    }

    @Override
    public Kind saltKind() {
        return Kind.OFF_GAS_TANK;
    }

    /** Breaking the tank lets its fission gas out, as fallout around it. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof OffGasTankBlockEntity be) be.release();
        IBE.onRemove(state, level, pos, newState);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** How full its helium tank is. */
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof OffGasTankBlockEntity be ? be.comparator() : 0;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        for (int i = 0; i < 3; i++)
            tooltip.add(Component.translatable("cnaadditions.tooltip.off_gas_tank" + (i == 0 ? "" : "." + i))
                    .withStyle(i == 0 ? ChatFormatting.GRAY : ChatFormatting.DARK_GRAY));
    }

    @Override
    public Class<OffGasTankBlockEntity> getBlockEntityClass() {
        return OffGasTankBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends OffGasTankBlockEntity> getBlockEntityType() {
        return Registration.OFF_GAS_TANK_BE.get();
    }
}
