package com.cnaadditions.compat.jei;

import com.cnaadditions.CnaAdditions;
import com.cnaadditions.Registration;
import com.cnaadditions.compat.jei.CnaJeiPlugin.ElectrolysisRecipe;
import com.cnaadditions.enrichment.ElectrolysisCellBlockEntity;
import com.cnaadditions.fuel.ProcessFluids;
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
import net.minecraft.world.level.material.Fluid;

/** Hydrogen fluoride split into fluorine and hydrogen by an Electrolysis Cell. */
final class ElectrolysisCategory implements IRecipeCategory<ElectrolysisRecipe> {
    static final RecipeType<ElectrolysisRecipe> TYPE = RecipeType.create(CnaAdditions.MOD_ID, "electrolysis", ElectrolysisRecipe.class);
    static final int WIDTH = 170, HEIGHT = 76;
    private final IDrawable icon;

    ElectrolysisCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemLike(Registration.ELECTROLYSIS_CELL.get());
    }

    @Override
    public RecipeType<ElectrolysisRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("cnaadditions.jei.electrolysis");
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
    public void setRecipe(IRecipeLayoutBuilder builder, ElectrolysisRecipe recipe, IFocusGroup focuses) {
        JeiSlots.fluid(builder, RecipeIngredientRole.INPUT, 6, 6, ProcessFluids.HYDROGEN_FLUORIDE.get(), recipe.hf(),
                "cnaadditions.jei.electrolysis.hf");
        JeiSlots.fluid(builder, RecipeIngredientRole.OUTPUT, 64, 6, ProcessFluids.FLUORINE.get(), recipe.fluorine(),
                "cnaadditions.jei.electrolysis.fluorine");
        Fluid hydrogen = ElectrolysisCellBlockEntity.hydrogenFluid();
        if (hydrogen != null)
            JeiSlots.fluid(builder, RecipeIngredientRole.OUTPUT, 86, 6, hydrogen, recipe.hydrogen(),
                    "cnaadditions.jei.electrolysis.hydrogen");
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, ElectrolysisRecipe recipe, IFocusGroup focuses) {
        builder.addAnimatedRecipeArrow(40).setPosition(32, 6);
        List<FormattedText> lines = List.of(
                Component.translatable("cnaadditions.jei.electrolysis.energy", recipe.energy(), ElectrolysisCellBlockEntity.FE_PER_MB),
                Component.translatable("cnaadditions.jei.electrolysis.rate", ElectrolysisCellBlockEntity.RATE * 20),
                Component.translatable("cnaadditions.jei.electrolysis.power"));
        builder.addText(lines, WIDTH - 4, HEIGHT - 30).setPosition(2, 30).setColor(0xFF555555);
    }
}
