package com.cnaadditions.fuel;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.antarcticgardens.cna.CNAEffects;
import org.antarcticgardens.cna.CNATags;

/**
 * Carrying hot spent fuel gives Create: New Age's radiation poisoning, with the same protection as beside a reactor rod
 * (a full set of CNA's hazmat armour). Machines handle it safely.
 */
public final class HotFuelRadiation {
    private static final int INTERVAL = 40, DURATION = 200;

    private HotFuelRadiation() {}

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || player.tickCount % INTERVAL != 0) return;
        if (player.isCreative() || player.isSpectator() || !carriesHotFuel(player) || protectedBySuit(player)) return;
        player.addEffect(new MobEffectInstance(CNAEffects.RADIATION_POISONING, DURATION, 1));
    }

    public static boolean carriesHotFuel(Player player) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) if (FuelAssemblyItem.isHot(inventory.getItem(i))) return true;
        return FuelAssemblyItem.isHot(player.containerMenu.getCarried());
    }

    private static boolean protectedBySuit(Player player) {
        for (ItemStack piece : player.getArmorSlots()) if (!piece.is(CNATags.Item.HAZMAT_SUIT.tag)) return false;
        return true;
    }
}
