package com.cnaadditions.compat.jei;

import com.cnaadditions.CnaAdditions;
import com.cnaadditions.Registration;
import com.cnaadditions.compat.jei.CnaJeiPlugin.CentrifugeRecipe;
import com.cnaadditions.enrichment.GasCentrifugeBlockEntity;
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

/** Natural uranium hexafluoride enriched to LEU in a Gas Centrifuge column, with depleted tails. */
final class CentrifugeCategory implements IRecipeCategory<CentrifugeRecipe> {
    static final RecipeType<CentrifugeRecipe> TYPE = RecipeType.create(CnaAdditions.MOD_ID, "gas_centrifuge", CentrifugeRecipe.class);
    static final int WIDTH = 170, HEIGHT = 100;
    private final IDrawable icon;

    CentrifugeCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemLike(Registration.GAS_CENTRIFUGE.get());
    }

    @Override
    public RecipeType<CentrifugeRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("cnaadditions.jei.centrifuge");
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
    public void setRecipe(IRecipeLayoutBuilder builder, CentrifugeRecipe recipe, IFocusGroup focuses) {
        JeiSlots.fluid(builder, RecipeIngredientRole.INPUT, 6, 6, ProcessFluids.UF6.get(), recipe.feed(),
                "cnaadditions.jei.centrifuge.feed");
        JeiSlots.fluid(builder, RecipeIngredientRole.OUTPUT, 64, 6, recipe.made().hexafluoride(), recipe.product(),
                "cnaadditions.jei.centrifuge.product");
        JeiSlots.fluid(builder, RecipeIngredientRole.OUTPUT, 86, 6, ProcessFluids.DEPLETED_UF6.get(), recipe.tails(),
                "cnaadditions.jei.centrifuge.tails");
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, CentrifugeRecipe recipe, IFocusGroup focuses) {
        builder.addAnimatedRecipeArrow(80).setPosition(32, 6);
        List<FormattedText> lines = List.of(
                Component.translatable("cnaadditions.jei.centrifuge.column", recipe.blocks(), recipe.rpm(), recipe.below() + 1),
                Component.translatable("cnaadditions.jei.centrifuge.minimum", recipe.above()),
                Component.translatable("cnaadditions.jei.centrifuge.assays", GasCentrifugeBlockEntity.percent(recipe.productAssay()),
                        GasCentrifugeBlockEntity.percent(recipe.tailsAssay()), JeiSlots.number(recipe.made().assay * 100)),
                Component.translatable("cnaadditions.jei.centrifuge.stress", JeiSlots.number(recipe.stress()),
                        JeiSlots.number(recipe.feedPerSecond())));
        builder.addText(lines, WIDTH - 4, HEIGHT - 30).setPosition(2, 30).setColor(0xFF555555);
    }
}
