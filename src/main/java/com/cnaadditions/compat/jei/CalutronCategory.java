package com.cnaadditions.compat.jei;

import com.cnaadditions.CnaAdditions;
import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.msr.CalutronBlockEntity;
import java.util.List;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/** The Calutron's two separations: lithium into Lithium-7, and LEU 12% into HEU 33%. */
final class CalutronCategory implements IRecipeCategory<CalutronCategory.Recipe> {
    static final RecipeType<Recipe> TYPE = RecipeType.create(CnaAdditions.MOD_ID, "calutron", Recipe.class);
    static final int WIDTH = 170, HEIGHT = 70;
    private final IDrawable icon;

    /** Feed, products (with the chance of the second), and ticks it takes. */
    record Recipe(Ingredient feed, int count, ItemStack product, ItemStack byproduct, float byproductChance, int ticks) {
        static List<Recipe> all() {
            var p = CnaConfig.params();
            return List.of(
                    new Recipe(Ingredient.of(CalutronBlockEntity.LITHIUM), 1, new ItemStack(Registration.LITHIUM_7.get()),
                            new ItemStack(Registration.LITHIUM_6.get()), 0.1f, p.calutronLithiumTicks),
                    new Recipe(Ingredient.of(Registration.LEU12_URANIUM_TETRAFLUORIDE.get()), 3, new ItemStack(Registration.HEU33_URANIUM_TETRAFLUORIDE.get()),
                            new ItemStack(Registration.DEPLETED_URANIUM_OXIDE.get(), 2), 1f, p.calutronUraniumTicks));
        }
    }

    CalutronCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemLike(Registration.CALUTRON.get());
    }

    @Override
    public RecipeType<Recipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("cnaadditions.jei.calutron");
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, Recipe recipe, IFocusGroup focuses) {
        builder.addSlot(RecipeIngredientRole.INPUT, 6, 6).setStandardSlotBackground()
                .addItemStacks(List.of(recipe.feed().getItems()).stream().map(s -> s.copyWithCount(recipe.count())).toList());
        builder.addSlot(RecipeIngredientRole.OUTPUT, 64, 6).setStandardSlotBackground().addItemStack(recipe.product());
        var side = builder.addSlot(RecipeIngredientRole.OUTPUT, 86, 6).setStandardSlotBackground().addItemStack(recipe.byproduct());
        if (recipe.byproductChance() < 1)
            side.addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("cnaadditions.jei.calutron.chance",
                    Math.round(recipe.byproductChance() * 100))));
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, Recipe recipe, IFocusGroup focuses) {
        builder.addAnimatedRecipeArrow(Math.max(20, recipe.ticks() / 20)).setPosition(32, 6);
        var p = CnaConfig.params();
        List<FormattedText> lines = List.of(
                Component.translatable("cnaadditions.jei.calutron.time", JeiSlots.number(recipe.ticks() / 20.0)),
                Component.translatable("cnaadditions.jei.calutron.power", (int) CalutronBlockEntity.FULL_RPM,
                        String.format(java.util.Locale.ROOT, "%,.0f", p.calutronStress * CalutronBlockEntity.FULL_RPM)));
        builder.addText(lines, WIDTH - 4, HEIGHT - 30).setPosition(2, 30).setColor(0xFF555555);
    }
}
