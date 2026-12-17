package com.cnaadditions.fuel;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlock;

/**
 * Loading a channel by hand: right-click a CNA reactor rod with an assembly to load it into an empty channel;
 * sneak-right-click with an empty hand takes the assembly out, but only while the rod is not lit (not making heat).
 */
public final class FuelEvents {
    private FuelEvents() {}

    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        if (!(level.getBlockEntity(event.getPos()) instanceof FuelChannel ch)) return;
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();
        BlockState state = level.getBlockState(event.getPos());
        if (FuelAssemblyItem.isAssembly(held) && !ch.cnaadditions$hasAssembly()) {
            if (!level.isClientSide) {
                ch.cnaadditions$load(held.copyWithCount(1));
                if (!player.getAbilities().instabuild) held.shrink(1);
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        } else if (held.isEmpty() && player.isShiftKeyDown() && ch.cnaadditions$hasAssembly()) {
            if (state.hasProperty(ReactorRodBlock.ACTIVE) && state.getValue(ReactorRodBlock.ACTIVE)) {
                if (!level.isClientSide) player.displayClientMessage(Component.translatable("cnaadditions.channel.too_hot"), true);
            } else if (!level.isClientSide) {
                player.setItemInHand(event.getHand(), ch.cnaadditions$unload());
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        }
    }
}
