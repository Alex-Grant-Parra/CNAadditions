package com.cnaadditions.fuel;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * A fuel assembly: what a fuel channel (CNA reactor rod) holds. It goes in fresh and comes out spent; its remaining
 * life, in ticks at full power, is stored on the stack. A stack with no value is fresh.
 * <p>
 * Only the legacy assembly exists so far: CNA's thorium fuel, packed 12 Nuclear Fuel to an assembly. Its reactivity
 * falls with burnup (see {@link com.cnaadditions.reactor.physics.Params#legacyK}).
 */
public class FuelAssemblyItem extends Item {
    public FuelAssemblyItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static int life() {
        return CnaConfig.params().legacyLifeTicks;
    }

    /** Ticks of full-power life left in an assembly stack. */
    public static int remaining(ItemStack stack) {
        Integer value = stack.get(Registration.FUEL_REMAINING.get());
        return value == null ? life() : Math.clamp(value, 0, life());
    }

    public static ItemStack withRemaining(ItemStack stack, int remaining) {
        stack.set(Registration.FUEL_REMAINING.get(), Math.max(0, remaining));
        return stack;
    }

    public static boolean isAssembly(ItemStack stack) {
        return stack.getItem() instanceof FuelAssemblyItem;
    }

    /** An assembly with life left: something a port can load. */
    public static boolean isLoadable(ItemStack stack) {
        return isAssembly(stack) && remaining(stack) > 0;
    }

    /** Share of the assembly's life used, 0 to 1. */
    public static double burnup(int remaining) {
        return 1 - (double) remaining / life();
    }

    @Override
    public Component getName(ItemStack stack) {
        return remaining(stack) <= 0 ? Component.translatable(getDescriptionId() + ".spent") : super.getName(stack);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return remaining(stack) < life();
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13f * remaining(stack) / life());
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return Mth.hsvToRgb(Math.max(0f, (float) remaining(stack) / life()) / 3f, 1f, 1f);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int remaining = remaining(stack);
        tooltip.add(Component.translatable("cnaadditions.tooltip.assembly.burnup",
                String.format(Locale.ROOT, "%.1f%%", burnup(remaining) * 100)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.assembly.life", formatTicks(remaining)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.legacy_fuel_assembly").withStyle(ChatFormatting.DARK_GRAY));
    }

    public static String formatTicks(int ticks) {
        int minutes = ticks / 1200;
        return minutes >= 60 ? String.format(Locale.ROOT, "%dh %02dm", minutes / 60, minutes % 60) : minutes + "m";
    }
}
