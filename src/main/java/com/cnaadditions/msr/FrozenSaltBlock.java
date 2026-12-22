package com.cnaadditions.msr;

import com.cnaadditions.Registration;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Fuel salt that leaked and froze where it fell. It remembers what it holds. */
public class FrozenSaltBlock extends Block implements EntityBlock {
    public FrozenSaltBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FrozenSaltBlockEntity(pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        SaltContent c = stack.get(Registration.SALT_CONTENT.get());
        if (c == null) {
            tooltip.add(Component.translatable("cnaadditions.tooltip.frozen_salt.unknown").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        tooltip.add(Component.translatable("cnaadditions.tooltip.frozen_salt.holds", String.format(Locale.ROOT, "%.0f", c.mb()),
                String.format(Locale.ROOT, "%.2f", c.u233()), String.format(Locale.ROOT, "%.2f", c.u235()),
                String.format(Locale.ROOT, "%.2f", c.thorium())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.frozen_salt.feed").withStyle(ChatFormatting.DARK_GRAY));
    }
}
