package com.cnaadditions.compat.jei;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluid;

final class JeiSlots {
    private JeiSlots() {}

    /** A fluid slot showing {@code amount} mB, with one extra tooltip line saying where it goes in or comes out. */
    static void fluid(IRecipeLayoutBuilder builder, RecipeIngredientRole role, int x, int y, Fluid fluid, int amount, String hintKey) {
        var slot = builder.addSlot(role, x, y)
                .setFluidRenderer(amount, false, 16, 16)
                .addFluidStack(fluid, amount)
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable(hintKey)));
        slot.setStandardSlotBackground();
    }

    /** A number with no decimals when it is whole. */
    static String number(double v) {
        return v == Math.rint(v) ? Integer.toString((int) v) : String.format("%.1f", v);
    }
}
