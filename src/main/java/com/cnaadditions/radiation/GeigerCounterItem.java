package com.cnaadditions.radiation;

import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import com.cnaadditions.compat.curios.CuriosCompat;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.antarcticgardens.cna.CNASounds;

/**
 * Held in either hand or worn on the belt (with Curios), clicks faster the stronger the radiation, and shows the dose
 * rate where you stand (before armour), how much of it your armour stops (or that you are immune) and the dose you carry, with its sickness stage, above the hotbar.
 */
public class GeigerCounterItem extends Item {
    private static final ChatFormatting[] STAGE_COLOURS = {ChatFormatting.GREEN, ChatFormatting.YELLOW, ChatFormatting.GOLD, ChatFormatting.RED, ChatFormatting.DARK_RED};

    public GeigerCounterItem(Properties properties) {
        super(properties);
    }

    private static final boolean CURIOS = ModList.get().isLoaded("curios");

    /**
     * Each server tick: a player holding a Geiger Counter in either hand, or wearing one in a Curios slot such as the
     * belt, hears it click and (unless they have hidden it) sees the reading.
     */
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !carries(player)) return;
        RadiationDose dose = player.getExistingData(RadiationContent.DOSE).orElse(null);
        double rate = dose == null ? 0 : dose.rate;
        Level level = player.level();
        if (GeigerSettings.get(player, GeigerSettings.Option.CLICKS) && level.random.nextDouble() < clicksPerSecond(rate) / 20) {
            // Only the carrier hears it, so each player's setting decides what they hear.
            player.playNotifySound(CNASounds.GEIGER_COUNTER.getMainEvent(), SoundSource.PLAYERS, 0.6f, 0.9f + level.random.nextFloat() * 0.2f);
        }
        if (player.tickCount % 10 == 0 && GeigerSettings.get(player, GeigerSettings.Option.READING))
            player.displayClientMessage(reading(rate, protectionText(player), dose == null ? 0 : dose.dose), true);
    }

    /**
     * Clicks per second at a dose rate (mSv/s): rising with the square root, so weak fields are clearly audible and
     * strong ones still sound different. About 2 at 0.01 mSv/s, 6 at 0.1, 13 at 0.4, a click every tick from 1.
     */
    public static double clicksPerSecond(double rate) {
        return rate <= 0 ? 0 : Math.min(20, 20 * Math.sqrt(rate));
    }

    /** True when the player holds a Geiger Counter or wears one in a Curios slot. */
    public static boolean carries(Player player) {
        if (player.getMainHandItem().getItem() instanceof GeigerCounterItem || player.getOffhandItem().getItem() instanceof GeigerCounterItem) return true;
        return CURIOS && CuriosCompat.wearsGeigerCounter(player);
    }

    /** Sneak-right-click opens the counter's menu. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) return InteractionResultHolder.pass(stack);
        if (player instanceof ServerPlayer server) GeigerSettings.openMenu(server);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** How much of the radiation is kept off the player: "Immune" when all of it, else the share their armour stops. */
    public static Component protectionText(LivingEntity player) {
        if (RadiationField.isImmune(player))
            return Component.translatable("cnaadditions.geiger.immune").withStyle(ChatFormatting.AQUA);
        // Rounded down, so anything short of immune never reads 100%.
        int percent = (int) Math.floor(Radiation.protection(player) * 100 + 1e-6);
        return Component.translatable("cnaadditions.geiger.protection", percent)
                .withStyle(percent > 0 ? ChatFormatting.AQUA : ChatFormatting.GRAY);
    }

    public static Component reading(double rate, Component protection, double dose) {
        int stage = Radiation.params().stage(dose);
        MutableComponent text = Component.translatable("cnaadditions.geiger.rate", formatRate(rate))
                .withStyle(rate >= 1 ? ChatFormatting.RED : rate >= 0.1 ? ChatFormatting.YELLOW : ChatFormatting.GREEN);
        text.append(Component.literal("  ·  ").withStyle(ChatFormatting.DARK_GRAY));
        text.append(protection);
        text.append(Component.literal("  ·  ").withStyle(ChatFormatting.DARK_GRAY));
        text.append(Component.translatable("cnaadditions.geiger.dose", formatDose(dose),
                Component.translatable("cnaadditions.radiation.stage." + stage)).withStyle(STAGE_COLOURS[stage]));
        return text;
    }

    /**
     * Dose rate in mSv/s (or R/h and mR/h in Soviet units). No "µ" prefix: many resource pack fonts draw it like an
     * "m", which made µSv/s readings look a thousand times stronger.
     */
    public static String formatRate(double rate) {
        if (Radiation.params().units == RadiationParams.Units.SOVIET) {
            double rPerHour = rate * 3600 / RadiationParams.MSV_PER_ROENTGEN;
            if (rPerHour >= 100) return String.format(Locale.ROOT, "%.0f R/h", rPerHour);
            if (rPerHour >= 1) return String.format(Locale.ROOT, "%.1f R/h", rPerHour);
            return scaled(rPerHour * 1000, "mR/h");
        }
        if (rate >= 1000) return String.format(Locale.ROOT, "%.1f Sv/s", rate / 1000);
        return scaled(rate, "mSv/s");
    }

    /** About three significant figures, down to 0.001; anything weaker reads as zero. */
    private static String scaled(double value, String unit) {
        if (value >= 100) return String.format(Locale.ROOT, "%.0f %s", value, unit);
        if (value >= 10) return String.format(Locale.ROOT, "%.1f %s", value, unit);
        if (value >= 1) return String.format(Locale.ROOT, "%.2f %s", value, unit);
        if (value >= 0.0005) return String.format(Locale.ROOT, "%.3f %s", value, unit);
        return "0 " + unit;
    }

    public static String formatDose(double dose) {
        if (Radiation.params().units == RadiationParams.Units.SOVIET) {
            double r = dose / RadiationParams.MSV_PER_ROENTGEN;
            return r >= 1 ? String.format(Locale.ROOT, "%.1f R", r) : String.format(Locale.ROOT, "%.0f mR", r * 1000);
        }
        return dose >= 1000 ? String.format(Locale.ROOT, "%.2f Sv", dose / 1000) : String.format(Locale.ROOT, "%.0f mSv", dose);
    }
}
