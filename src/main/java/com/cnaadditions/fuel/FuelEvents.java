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
 * A pressure tube (a channel touching a Calandria Tank) takes only CANDU bundles, any other channel only assemblies.
 */
public final class FuelEvents {
    private FuelEvents() {}

    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        if (!(level.getBlockEntity(event.getPos()) instanceof FuelChannel ch)) return;
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();
        BlockState state = level.getBlockState(event.getPos());
        boolean moving = FuelAssemblyItem.isAssembly(held) || (held.isEmpty() && player.isShiftKeyDown() && ch.cnaadditions$hasAssembly());
        if (moving && !level.isClientSide && level.getBlockEntity(event.getPos()) instanceof org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity channel) {
            var vessel = RefuellingPort.vessel(channel);
            if (vessel != null && !vessel.openForFuel()) {
                player.displayClientMessage(Component.translatable("cnaadditions.channel.vessel_closed"), true);
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.FAIL);
                return;
            }
        }
        if (FuelAssemblyItem.isAssembly(held) && !ch.cnaadditions$hasAssembly()) {
            boolean tube = level.getBlockEntity(event.getPos()) instanceof org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity rod
                    && RefuellingPort.pressureTube(rod);
            if (!RefuellingPort.fits(held, tube)) {
                // A bundle is too short for an ordinary channel's fittings, an assembly too long for a pressure tube.
                String why = FuelAssemblyItem.isPebble(held) ? "cnaadditions.channel.pebbles_via_hopper"
                        : tube ? "cnaadditions.channel.needs_bundle" : "cnaadditions.channel.needs_assembly";
                if (!level.isClientSide) player.displayClientMessage(Component.translatable(why), true);
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
                return;
            }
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
