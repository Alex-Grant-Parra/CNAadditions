package com.cnaadditions.fuel;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.reactor.physics.FuelKind;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * A fuel assembly: what a fuel channel (CNA reactor rod) holds. It goes in fresh and comes out spent; its remaining
 * life, in ticks at full power, is stored on the stack. A stack with no value is fresh.
 * <p>
 * Each assembly item is one {@link FuelKind}, which sets its life and its reactivity in each type of core:
 * the legacy assembly (CNA's thorium fuel, 12 Nuclear Fuel to an assembly) and the natural uranium assembly.
 */
public class FuelAssemblyItem extends Item {
    private final FuelKind kind;

    public FuelAssemblyItem(FuelKind kind, Properties properties) {
        super(properties.stacksTo(1));
        this.kind = kind;
    }

    public FuelKind kind() {
        return kind;
    }

    /** The fuel kind of an assembly stack; legacy for anything else. */
    public static FuelKind kind(ItemStack stack) {
        return stack.getItem() instanceof FuelAssemblyItem a ? a.kind : FuelKind.LEGACY;
    }

    /** Life of a fresh assembly of this stack's kind, in ticks at full power. */
    public static int life(ItemStack stack) {
        return Math.max(1, kind(stack).lifeTicks(CnaConfig.params()));
    }

    /** Ticks of full-power life left in an assembly stack. */
    public static int remaining(ItemStack stack) {
        Integer value = stack.get(Registration.FUEL_REMAINING.get());
        int life = life(stack);
        return value == null ? life : Math.clamp(value, 0, life);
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

    /** Share of the assembly's life used, 0 to 1, with the given life left. */
    public static double burnup(ItemStack assembly, int remaining) {
        return 1 - (double) remaining / life(assembly);
    }

    @Override
    public Component getName(ItemStack stack) {
        return remaining(stack) <= 0 ? Component.translatable(getDescriptionId() + ".spent") : super.getName(stack);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return remaining(stack) < life(stack);
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13f * remaining(stack) / life(stack));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return Mth.hsvToRgb(Math.max(0f, (float) remaining(stack) / life(stack)) / 3f, 1f, 1f);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int remaining = remaining(stack);
        tooltip.add(Component.translatable("cnaadditions.tooltip.assembly.burnup",
                String.format(Locale.ROOT, "%.1f%%", burnup(stack, remaining) * 100)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.assembly.life", formatTicks(remaining)).withStyle(ChatFormatting.GRAY));
        String info = "cnaadditions.tooltip." + BuiltInRegistries.ITEM.getKey(this).getPath();
        tooltip.add(Component.translatable(info).withStyle(ChatFormatting.DARK_GRAY));
        if (kind == FuelKind.NATURAL_URANIUM) tooltip.add(Component.translatable(info + ".1").withStyle(ChatFormatting.DARK_GRAY));
    }

    public static String formatTicks(int ticks) {
        int minutes = ticks / 1200;
        return minutes >= 60 ? String.format(Locale.ROOT, "%dh %02dm", minutes / 60, minutes % 60) : minutes + "m";
    }
}
