package com.cnaadditions.compat.jei;

import com.cnaadditions.CnaAdditions;
import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.enrichment.Cascade;
import com.cnaadditions.enrichment.ElectrolysisCellBlockEntity;
import com.cnaadditions.enrichment.GasCentrifugeBlockEntity;
import com.cnaadditions.enrichment.UraniumGrade;
import com.cnaadditions.reactor.physics.Params;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * Shows the steps that happen in this mod's own machines rather than in Create recipes: splitting hydrogen fluoride
 * in the Electrolysis Cell, enriching uranium hexafluoride in a Gas Centrifuge column, cooling spent fuel, and separating isotopes in the Calutron. Every other step of the
 * fuel chain is an ordinary Create or vanilla recipe, which JEI already lists.
 */
@JeiPlugin
public final class CnaJeiPlugin implements IModPlugin {
    private static @Nullable IJeiRuntime runtime;

    /** The JEI runtime once a world is loaded, for the dev self-test. */
    public static @Nullable IJeiRuntime runtime() {
        return runtime;
    }

    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(CnaAdditions.MOD_ID, "jei");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new ElectrolysisCategory(gui), new CentrifugeCategory(gui), new SpentCoolingCategory(gui), new CalutronCategory(gui));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(ElectrolysisCategory.TYPE, List.of(ElectrolysisRecipe.of(200), ElectrolysisRecipe.water(10_000)));
        registration.addRecipes(CentrifugeCategory.TYPE, GasCentrifugeBlockEntity.PRODUCTS.stream().map(g -> CentrifugeRecipe.reference(CnaConfig.params(), 1000, g)).toList());
        registration.addRecipes(SpentCoolingCategory.TYPE, SpentCoolingCategory.recipes());
        registration.addRecipes(CalutronCategory.TYPE, CalutronCategory.Recipe.all());
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalysts(ElectrolysisCategory.TYPE, Registration.ELECTROLYSIS_CELL.get());
        registration.addRecipeCatalysts(CentrifugeCategory.TYPE, Registration.GAS_CENTRIFUGE.get());
        registration.addRecipeCatalysts(SpentCoolingCategory.TYPE, Registration.SPENT_FUEL_RACK.get());
        registration.addRecipeCatalysts(CalutronCategory.TYPE, Registration.CALUTRON.get());
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
    }

    /**
     * {@code hf} mB of the feed (hydrogen fluoride, or water when {@code water}) split into the heavy product (fluorine,
     * or heavy water) and hydrogen, and the energy it takes.
     */
    public record ElectrolysisRecipe(boolean water, int hf, int fluorine, int hydrogen, int energy) {
        static ElectrolysisRecipe of(int hf) {
            return new ElectrolysisRecipe(false, hf, hf / 2, hf / 2, hf * ElectrolysisCellBlockEntity.FE_PER_MB);
        }

        static ElectrolysisRecipe water(int water) {
            int heavy = (int) Math.round(water * com.cnaadditions.CnaConfig.params().heavyWaterYield);
            return new ElectrolysisRecipe(true, water, heavy, water / 2, water * ElectrolysisCellBlockEntity.FE_PER_MB_WATER);
        }

        int fePerMb() {
            return water ? ElectrolysisCellBlockEntity.FE_PER_MB_WATER : ElectrolysisCellBlockEntity.FE_PER_MB;
        }

        int ratePerSecond() {
            return 20 * (water ? ElectrolysisCellBlockEntity.WATER_RATE : ElectrolysisCellBlockEntity.RATE);
        }
    }

    /**
     * What the shortest column that makes the product grade at full speed does with {@code feed} mB of natural UF6,
     * fed at its lowest stage that still has enough stages above it, plus three stripping stages below.
     */
    public record CentrifugeRecipe(UraniumGrade made, int feed, int product, int tails, double productAssay, double tailsAssay,
                                   int above, int below, int rpm, double stress, double feedPerSecond) {
        static final int BELOW = 3;

        static CentrifugeRecipe reference(Params p, int feed, UraniumGrade made) {
            double grade = made.assay;
            int above = Math.max(0, Cascade.stagesAbove(Cascade.NATURAL, p.centrifugeAlpha, grade));
            double xp = Cascade.productAssay(Cascade.NATURAL, p.centrifugeAlpha, above, p.maxAssay);
            double xw = Cascade.tailsAssay(Cascade.NATURAL, p.centrifugeAlpha, BELOW);
            Cascade.Step step = Cascade.step(feed, Cascade.NATURAL, xp, xw, grade, Double.MAX_VALUE, Double.MAX_VALUE);
            int product = (int) Math.round(step.product() * feed / step.feedUsed());
            return new CentrifugeRecipe(made, feed, product, feed - product, xp, xw, above, BELOW,
                    (int) Math.round(p.centrifugeFullRpm), p.centrifugeStress, p.centrifugeFeedRate * 20);
        }

        public int blocks() {
            return above + 1 + below;
        }
    }
}
