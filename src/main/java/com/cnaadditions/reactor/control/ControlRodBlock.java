package com.cnaadditions.reactor.control;

import com.cnaadditions.Registration;
import com.cnaadditions.reactor.physics.RodType;
import com.simibubi.create.foundation.block.IBE;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.core.Direction;

/**
 * A control rod channel. Placed among CNA reactor rods; its worth grows with the number of fuel rods next to it.
 * Without a redstone signal the Reactor Controller's regulator drives it; a signal of 1-15 sets its insertion by
 * hand (1 = fully withdrawn, 15 = fully inserted). SCRAM always drops it in, by gravity, whatever the signal.
 */
public class ControlRodBlock extends ReactorPartBlock implements IBE<ControlRodBlockEntity> {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.AXIS;
    public final RodType type;

    public ControlRodBlock(RodType type, Properties properties) {
        super(properties);
        this.type = type;
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.Y).setValue(WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(AXIS);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return withWater(defaultBlockState().setValue(AXIS, context.getClickedFace().getAxis()), context);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        Direction.Axis axis = state.getValue(AXIS);
        if (axis == Direction.Axis.Y || rotation == Rotation.NONE || rotation == Rotation.CLOCKWISE_180) return state;
        return state.setValue(AXIS, axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        String key = type == RodType.GRAPHITE_TIPPED ? "graphite_tipped" : "boron_carbide";
        tooltip.add(Component.translatable("cnaadditions.tooltip." + key).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.control_rod").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public Class<ControlRodBlockEntity> getBlockEntityClass() {
        return ControlRodBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends ControlRodBlockEntity> getBlockEntityType() {
        return Registration.CONTROL_ROD_BE.get();
    }
}
