package com.cnaadditions.fuel;

import com.cnaadditions.Registration;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import com.simibubi.create.foundation.block.ProperWaterloggedBlock;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Holds hot spent fuel while it cools; see {@link SpentFuelRackBlockEntity}. It must be waterlogged to work, so it sits
 * in a pool. Under water, hot fuel makes it glow blue (Cherenkov light).
 */
public class SpentFuelRackBlock extends Block implements IBE<SpentFuelRackBlockEntity>, IWrenchable, ProperWaterloggedBlock {
    public static final BooleanProperty GLOWING = BooleanProperty.create("glowing");

    public SpentFuelRackBlock(Properties properties) {
        super(properties.lightLevel(s -> s.getValue(GLOWING) ? 9 : 0));
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false).setValue(GLOWING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder.add(WATERLOGGED, GLOWING));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return withWater(defaultBlockState(), context);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return fluidState(state);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        updateWater(level, state, pos);
        return state;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        IBE.onRemove(state, level, pos, newState);
    }

    /** Right-click with a hot assembly to put it in. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!FuelAssemblyItem.isHot(held)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        return onBlockEntityUseItemOn(level, pos, rack -> {
            if (level.isClientSide) return ItemInteractionResult.SUCCESS;
            if (!rack.insert(held.copyWithCount(1))) return ItemInteractionResult.FAIL;
            if (!player.getAbilities().instabuild) held.shrink(1);
            return ItemInteractionResult.SUCCESS;
        });
    }

    /** Right-click with an empty hand to take a cooled assembly; sneaking takes a hot one when none has cooled. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        return onBlockEntityUse(level, pos, rack -> {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            ItemStack out = rack.take(player.isShiftKeyDown());
            if (!out.isEmpty()) player.getInventory().placeItemBackInInventory(out);
            else if (rack.hotCount() > 0) player.displayClientMessage(Component.translatable("cnaadditions.rack.still_hot"), true);
            return InteractionResult.SUCCESS;
        });
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** How near to melting the rack is: 0 while it is safely under water. */
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof SpentFuelRackBlockEntity be ? be.signal() : 0;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("cnaadditions.tooltip.spent_fuel_rack", SpentFuelRackBlockEntity.SLOTS).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.spent_fuel_rack.1").withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("cnaadditions.tooltip.spent_fuel_rack.2").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public Class<SpentFuelRackBlockEntity> getBlockEntityClass() {
        return SpentFuelRackBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends SpentFuelRackBlockEntity> getBlockEntityType() {
        return Registration.SPENT_FUEL_RACK_BE.get();
    }
}
