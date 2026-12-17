package com.cnaadditions.radiation;

import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.antarcticgardens.cna.CNASounds;

/**
 * Held in either hand, clicks faster the stronger the radiation, and shows the dose rate where you stand (before
 * armour) and the dose you carry, with its sickness stage, above the hotbar.
 */
public class GeigerCounterItem extends Item {
    private static final ChatFormatting[] STAGE_COLOURS = {ChatFormatting.GREEN, ChatFormatting.YELLOW, ChatFormatting.GOLD, ChatFormatting.RED, ChatFormatting.DARK_RED};

    public GeigerCounterItem(Properties properties) {
        super(properties);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide || !(entity instanceof ServerPlayer player)) return;
        if (!selected && player.getOffhandItem() != stack) return;
        if (selected && player.getOffhandItem().getItem() instanceof GeigerCounterItem && player.getOffhandItem() != stack) return; // one reading
        RadiationDose dose = player.getExistingData(RadiationContent.DOSE).orElse(null);
        double rate = dose == null ? 0 : dose.rate;
        // Clicks per second: one at 0.1 mSv/s, up to nearly one a tick.
        double cps = Math.min(18, rate * 10);
        if (cps > 0 && level.random.nextDouble() < cps / 20) {
            CNASounds.GEIGER_COUNTER.playOnServer(level, player.blockPosition(), 0.6f, 0.9f + level.random.nextFloat() * 0.2f);
        }
        if (player.tickCount % 10 == 0) player.displayClientMessage(reading(rate, dose == null ? 0 : dose.dose), true);
    }

    public static Component reading(double rate, double dose) {
        int stage = Radiation.params().stage(dose);
        MutableComponent text = Component.translatable("cnaadditions.geiger.rate", formatRate(rate))
                .withStyle(rate >= 1 ? ChatFormatting.RED : rate >= 0.1 ? ChatFormatting.YELLOW : ChatFormatting.GREEN);
        text.append(Component.literal("  ·  ").withStyle(ChatFormatting.DARK_GRAY));
        text.append(Component.translatable("cnaadditions.geiger.dose", formatDose(dose),
                Component.translatable("cnaadditions.radiation.stage." + stage)).withStyle(STAGE_COLOURS[stage]));
        return text;
    }

    public static String formatRate(double rate) {
        if (rate >= 1000) return String.format(Locale.ROOT, "%.1f Sv/s", rate / 1000);
        if (rate >= 10) return String.format(Locale.ROOT, "%.0f mSv/s", rate);
        if (rate >= 0.1) return String.format(Locale.ROOT, "%.2f mSv/s", rate);
        return String.format(Locale.ROOT, "%.1f µSv/s", rate * 1000);
    }

    public static String formatDose(double dose) {
        return dose >= 1000 ? String.format(Locale.ROOT, "%.2f Sv", dose / 1000) : String.format(Locale.ROOT, "%.0f mSv", dose);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("cnaadditions.tooltip.geiger_counter").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.geiger_counter.1").withStyle(ChatFormatting.DARK_GRAY));
    }
}
