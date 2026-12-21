package com.cnaadditions.compat.jei;

import com.cnaadditions.CnaAdditions;
import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.fuel.FuelAssemblyItem;
import com.cnaadditions.reactor.physics.FuelKind;
import java.util.ArrayList;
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

/** A spent assembly cooling in a Spent Fuel Rack until it can be reprocessed. */
final class SpentCoolingCategory implements IRecipeCategory<SpentCoolingCategory.Cooling> {
    static final RecipeType<Cooling> TYPE = RecipeType.create(CnaAdditions.MOD_ID, "spent_cooling", Cooling.class);
    private static final int WIDTH = 170, HEIGHT = 82;
    private final IDrawable icon;

    record Cooling(ItemStack spent, ItemStack cooled, boolean blanket) {}

    SpentCoolingCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemLike(Registration.SPENT_FUEL_RACK.get());
    }

    static List<Cooling> recipes() {
        List<Cooling> list = new ArrayList<>();
        for (FuelAssemblyItem item : List.of(Registration.LEGACY_FUEL_ASSEMBLY.get(), Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get(),
                Registration.LEU2_FUEL_ASSEMBLY.get(), Registration.LEU45_FUEL_ASSEMBLY.get(), Registration.THORIUM_FUEL_ASSEMBLY.get(), Registration.THORIUM_BLANKET_ASSEMBLY.get(),
                Registration.NATURAL_URANIUM_FUEL_BUNDLE.get(), Registration.THORIUM_FUEL_BUNDLE.get(), Registration.THORIUM_BLANKET_BUNDLE.get(),
                Registration.LEU12_FUEL_PEBBLE.get(), Registration.THORIUM_FUEL_PEBBLE.get()))
            list.add(new Cooling(FuelAssemblyItem.withRemaining(new ItemStack(item), 0),
                    new ItemStack(FuelAssemblyItem.cooledItem(item.kind())), !item.kind().drivesCore()));
        return list;
    }

    @Override
    public RecipeType<Cooling> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("cnaadditions.jei.spent_cooling");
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
    public void setRecipe(IRecipeLayoutBuilder builder, Cooling recipe, IFocusGroup focuses) {
        builder.addSlot(RecipeIngredientRole.INPUT, 6, 6).addItemStack(recipe.spent()).setStandardSlotBackground();
        builder.addSlot(RecipeIngredientRole.OUTPUT, 64, 6).addItemStack(recipe.cooled()).setStandardSlotBackground();
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, Cooling recipe, IFocusGroup focuses) {
        builder.addAnimatedRecipeArrow(200).setPosition(32, 6);
        var p = CnaConfig.params();
        List<FormattedText> lines = new ArrayList<>();
        lines.add(Component.translatable("cnaadditions.jei.spent_cooling.time", FuelAssemblyItem.formatTicks(p.spentCoolingTicks)));
        lines.add(Component.translatable("cnaadditions.jei.spent_cooling.water"));
        if (recipe.blanket()) lines.add(Component.translatable("cnaadditions.jei.spent_cooling.blanket", Math.round(p.blanketMinIrradiation * 100)));
        builder.addText(lines, WIDTH - 4, HEIGHT - 30).setPosition(2, 30).setColor(0xFF555555);
    }
}
