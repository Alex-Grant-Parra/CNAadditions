package com.cnaadditions.selftest;

import com.cnaadditions.CnaAdditions;
import com.cnaadditions.compat.jei.CnaJeiPlugin;
import com.cnaadditions.enrichment.ElectrolysisCellBlockEntity;
import com.cnaadditions.fuel.ProcessFluids;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.core.registries.BuiltInRegistries;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Dev-only, run in-world by the Ponder screenshot run: every item of this mod and every process fluid must be the
 * output of at least one recipe JEI shows, so each step of the fuel chain can be looked up. Writes
 * cnaadditions-jeitest.txt.
 */
final class JeiSelfTest {
    private JeiSelfTest() {}

    static void run() {
        List<String> lines = new ArrayList<>();
        IJeiRuntime jei = CnaJeiPlugin.runtime();
        int failures = 0;
        if (jei == null) {
            lines.add("FAIL  JEI runtime is not available");
            failures++;
        } else {
            for (Item item : BuiltInRegistries.ITEM) {
                if (!BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(CnaAdditions.MOD_ID)) continue;
                String name = BuiltInRegistries.ITEM.getKey(item).toString();
                // Sequenced assembly's in-between items are shown inside that recipe, not as its output.
                if (item instanceof SequencedAssemblyItem) failures += checkShown(jei, lines, new ItemStack(item), name);
                else failures += check(jei, lines, VanillaTypes.ITEM_STACK, new ItemStack(item), name);
            }
            List<Fluid> fluids = new ArrayList<>(ProcessFluids.ALL.stream().map(e -> (Fluid) e.get()).toList());
            Fluid hydrogen = ElectrolysisCellBlockEntity.hydrogenFluid();
            if (hydrogen != null) fluids.add(hydrogen);
            for (Fluid fluid : fluids)
                failures += check(jei, lines, NeoForgeTypes.FLUID_STACK, new FluidStack(fluid, 1000), BuiltInRegistries.FLUID.getKey(fluid).toString());
        }
        lines.add(failures == 0 ? "ALL PASSED" : failures + " FAILED");
        try {
            Files.write(Path.of("cnaadditions-jeitest.txt"), lines);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        lines.forEach(l -> System.out.println("[cnaadditions-jeitest] " + l));
    }

    private static int checkShown(IJeiRuntime jei, List<String> lines, ItemStack stack, String name) {
        java.util.Set<String> categories = new java.util.TreeSet<>();
        for (RecipeIngredientRole role : RecipeIngredientRole.values()) {
            var focus = jei.getJeiHelpers().getFocusFactory().createFocus(role, VanillaTypes.ITEM_STACK, stack);
            jei.getRecipeManager().createRecipeCategoryLookup().limitFocus(List.of(focus)).get()
                    .forEach(c -> categories.add(c.getRecipeType().getUid().toString()));
        }
        // Create draws these inside its sequenced assembly page rather than as JEI ingredients, as with its own.
        lines.add("INFO  " + name + " (in-between item of a sequenced assembly) is listed in: "
                + (categories.isEmpty() ? "nothing (Create draws it in the assembly page)" : String.join(", ", categories)));
        return 0;
    }

    /** Opens JEI on the recipes that make the given fluid or item, for a screenshot. False when JEI is not running. */
    static boolean showMaking(Object made) {
        IJeiRuntime jei = CnaJeiPlugin.runtime();
        if (jei == null) return false;
        var focus = jei.getJeiHelpers().getFocusFactory();
        if (made instanceof Fluid fluid) jei.getRecipesGui().show(focus.createFocus(RecipeIngredientRole.OUTPUT, NeoForgeTypes.FLUID_STACK, new FluidStack(fluid, 1000)));
        else jei.getRecipesGui().show(focus.createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, new ItemStack((Item) made)));
        return true;
    }

    private static <V> int check(IJeiRuntime jei, List<String> lines, IIngredientType<V> type, V ingredient, String name) {
        var focus = jei.getJeiHelpers().getFocusFactory().createFocus(RecipeIngredientRole.OUTPUT, type, ingredient);
        String categories = jei.getRecipeManager().createRecipeCategoryLookup().limitFocus(List.of(focus)).get()
                .map(c -> c.getRecipeType().getUid().toString()).collect(Collectors.joining(", "));
        boolean ok = !categories.isEmpty();
        lines.add((ok ? "PASS  " : "FAIL  ") + name + " is made in: " + (ok ? categories : "nothing JEI shows"));
        return ok ? 0 : 1;
    }
}
