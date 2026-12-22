package com.cnaadditions.waste;

import com.cnaadditions.Registration;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Holds Intermediate and Low Level Waste while it decays; see {@link WasteCaskBlockEntity}. */
public class WasteCaskBlock extends Block implements IBE<WasteCaskBlockEntity>, IWrenchable {
    public WasteCaskBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        IBE.onRemove(state, level, pos, newState);
    }

    /** Right-click with a waste block to put it in. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!WasteCaskBlockEntity.decays(held)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        return onBlockEntityUseItemOn(level, pos, cask -> {
            if (level.isClientSide) return ItemInteractionResult.SUCCESS;
            if (!cask.insert(held.copyWithCount(1))) return ItemInteractionResult.FAIL;
            if (!player.getAbilities().instabuild) held.shrink(1);
            return ItemInteractionResult.SUCCESS;
        });
    }

    /** Right-click with an empty hand to take a decayed block; sneaking takes a decaying one when none is done. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        return onBlockEntityUse(level, pos, cask -> {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            ItemStack out = cask.take(player.isShiftKeyDown());
            if (!out.isEmpty()) player.getInventory().placeItemBackInInventory(out);
            return InteractionResult.SUCCESS;
        });
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** How full the cask is, as a chest reads. */
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof WasteCaskBlockEntity cask)) return 0;
        int n = cask.count();
        return n == 0 ? 0 : 1 + n * 14 / WasteCaskBlockEntity.SLOTS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("cnaadditions.tooltip.waste_cask", WasteCaskBlockEntity.SLOTS).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.waste_cask.1").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public Class<WasteCaskBlockEntity> getBlockEntityClass() {
        return WasteCaskBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends WasteCaskBlockEntity> getBlockEntityType() {
        return Registration.WASTE_CASK_BE.get();
    }
}
