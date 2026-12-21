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
 * the legacy assembly (CNA's thorium fuel, 12 Nuclear Fuel to an assembly), uranium and thorium assemblies, the
 * thorium blanket, CANDU bundles, and a channel's load of pebble-bed fuel pebbles.
 * <p>
 * Once any of its life is used an assembly is hot: it keeps making decay heat until it has cooled in a
 * {@link SpentFuelRackBlock}. Its cooled form is a separate item, which the reprocessing recipes take.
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

    /** An assembly coming out of a channel with the given life left: hot again if it burnt any since it went in. */
    public static ItemStack discharged(ItemStack stack, int remaining) {
        if (remaining(stack) != Math.max(0, remaining)) stack.remove(Registration.COOLING_LEFT.get());
        return withRemaining(stack, remaining);
    }

    /**
     * Ticks under water until an assembly has cooled; 0 for fresh or cooled ones. With no stored value (just discharged,
     * or spent before cooling existed) it is the full time, in proportion to burnup.
     */
    public static int coolingLeft(ItemStack stack) {
        if (!isAssembly(stack)) return 0;
        Integer stored = stack.get(Registration.COOLING_LEFT.get());
        int full = (int) Math.ceil(CnaConfig.params().spentCoolingTicks * Math.clamp(burnup(stack, remaining(stack)), 0, 1));
        return stored == null ? full : Math.clamp(stored, 0, full);
    }

    /** True for an assembly that still makes decay heat. */
    public static boolean isHot(ItemStack stack) {
        return coolingLeft(stack) > 0;
    }

    /** Cools an assembly for some ticks under water. Once it has cooled fully this returns its cooled form. */
    public static ItemStack cool(ItemStack stack, int ticks) {
        int left = coolingLeft(stack) - ticks;
        stack.set(Registration.COOLING_LEFT.get(), Math.max(0, left));
        return left > 0 ? stack : cooledForm(stack);
    }

    /**
     * What a cooled assembly is. Any life it had left is given up, except a blanket taken out too early: it has not bred
     * enough U-233 to be worth reprocessing, so it stays a blanket that can go back into a reactor.
     */
    private static ItemStack cooledForm(ItemStack stack) {
        FuelKind kind = kind(stack);
        if (!kind.drivesCore() && burnup(stack, remaining(stack)) < CnaConfig.params().blanketMinIrradiation) return stack;
        return new ItemStack(cooledItem(kind));
    }

    /** The item a spent assembly of this kind becomes once it has cooled. */
    public static Item cooledItem(FuelKind kind) {
        return switch (kind) {
            case LEGACY -> Registration.COOLED_LEGACY_FUEL_ASSEMBLY.get();
            case NATURAL_URANIUM -> Registration.COOLED_NATURAL_URANIUM_FUEL_ASSEMBLY.get();
            case LEU_2 -> Registration.COOLED_LEU2_FUEL_ASSEMBLY.get();
            case LEU_45 -> Registration.COOLED_LEU45_FUEL_ASSEMBLY.get();
            case THORIUM_U233 -> Registration.COOLED_THORIUM_FUEL_ASSEMBLY.get();
            case THORIUM_BLANKET -> Registration.COOLED_THORIUM_BLANKET_ASSEMBLY.get();
            case CANDU_NATURAL -> Registration.COOLED_NATURAL_URANIUM_FUEL_BUNDLE.get();
            case CANDU_THORIUM -> Registration.COOLED_THORIUM_FUEL_BUNDLE.get();
            case CANDU_BLANKET -> Registration.COOLED_THORIUM_BLANKET_BUNDLE.get();
            case PEBBLE_LEU -> Registration.COOLED_LEU12_FUEL_PEBBLE.get();
            case PEBBLE_THORIUM -> Registration.COOLED_THORIUM_FUEL_PEBBLE.get();
        };
    }

    public static boolean isAssembly(ItemStack stack) {
        return stack.getItem() instanceof FuelAssemblyItem;
    }

    /** A thorium blanket, which breeds U-233 instead of driving the core. */
    public static boolean isBlanket(ItemStack stack) {
        return isAssembly(stack) && !kind(stack).drivesCore();
    }

    /** A load of fuel pebbles: it goes into a pebble bed through a Pebble Hopper. */
    public static boolean isPebble(ItemStack stack) {
        return isAssembly(stack) && kind(stack).pebble();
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
        int cooling = coolingLeft(stack);
        if (cooling > 0) tooltip.add(Component.translatable("cnaadditions.tooltip.assembly.hot", formatTicks(cooling)).withStyle(ChatFormatting.RED));
        int damage = com.cnaadditions.reactor.control.ReactorControllerBlockEntity.fuelDamage(stack);
        if (damage > 0) {
            var p = com.cnaadditions.CnaConfig.params();
            if (com.cnaadditions.reactor.control.ReactorControllerBlockEntity.failed(stack, p)) {
                tooltip.add(Component.translatable("cnaadditions.tooltip.fuel_failed").withStyle(ChatFormatting.RED));
            } else {
                double share = damage / (p.fuelDamageLimit * 20 * 100);
                tooltip.add(Component.translatable("cnaadditions.tooltip.fuel_damage", String.format(Locale.ROOT, "%.0f%%", share * 100))
                        .withStyle(ChatFormatting.GOLD));
            }
        }
        String info = "cnaadditions.tooltip." + BuiltInRegistries.ITEM.getKey(this).getPath();
        tooltip.add(Component.translatable(info).withStyle(ChatFormatting.DARK_GRAY));
        if (kind != FuelKind.LEGACY && kind != FuelKind.LEU_2 && kind != FuelKind.LEU_45) tooltip.add(Component.translatable(info + ".1").withStyle(ChatFormatting.DARK_GRAY));
    }

    public static String formatTicks(int ticks) {
        int minutes = ticks / 1200;
        return minutes >= 60 ? String.format(Locale.ROOT, "%dh %02dm", minutes / 60, minutes % 60) : minutes + "m";
    }
}
