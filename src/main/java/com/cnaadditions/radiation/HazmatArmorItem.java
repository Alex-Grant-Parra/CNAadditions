package com.cnaadditions.radiation;

import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** A piece of the lead-lined hazmat suit. Its tooltip says what share of the dose it stops. */
public class HazmatArmorItem extends ArmorItem {
    public HazmatArmorItem(Holder<ArmorMaterial> material, Type type, Properties properties) {
        super(material, type, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        double share = Radiation.slotShare(getEquipmentSlot());
        boolean enchanted = context.level() != null && Radiation.radiationProtection(context.level(), stack) > 0;
        tooltip.add(Component.translatable("cnaadditions.tooltip.hazmat.piece",
                        String.format(Locale.ROOT, "%.1f%%", share * Radiation.pieceProtection(stack, enchanted ? 1 : 0) * 100))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.hazmat.suit", String.format(Locale.ROOT, "%.0f%%", Radiation.params().suitProtection * 100))
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
