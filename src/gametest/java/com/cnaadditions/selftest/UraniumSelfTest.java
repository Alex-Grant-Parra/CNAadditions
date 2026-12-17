package com.cnaadditions.selftest;

import com.cnaadditions.Registration;
import com.cnaadditions.fuel.FuelAssemblyItem;
import com.cnaadditions.fuel.FuelChannel;
import com.cnaadditions.fuel.ProcessFluids;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlock;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;

/**
 * Phase 4, the uranium chain: every step's recipe loads (with TFMG present, as in the pack), TFMG's materials are in
 * the common tags the recipes read, and natural uranium does not fission in a CNA rod with no controller.
 */
final class UraniumSelfTest {
    private static final List<String> RECIPES = List.of("leaching", "leached_thorium_crushing", "yellowcake", "triuranium_octoxide",
            "hydrogen", "uranium_dioxide", "green_fuel_pellet", "uranium_fuel_pellet", "cladding_tube", "uranium_fuel_rod",
            "natural_uranium_fuel_assembly");
    private static BlockPos natural, legacy;
    private static int legacyStart;

    private UraniumSelfTest() {}

    static void tick(ServerLevel level, int tick, BlockPos origin, BiConsumer<String, Boolean> check) {
        switch (tick) {
            case 20 -> {
                level.setChunkForced(origin.getX() >> 4, origin.getZ() >> 4, true);
                recipes(level, check);
                natural = origin;
                legacy = origin.offset(4, 0, 0);
                ItemStack legacyFuel = new ItemStack(Registration.LEGACY_FUEL_ASSEMBLY.get());
                legacyStart = FuelAssemblyItem.life(legacyFuel);
                place(level, natural, new ItemStack(Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get()));
                place(level, legacy, legacyFuel);
            }
            case 120 -> {
                ReactorRodBlockEntity n = rod(level, natural), l = rod(level, legacy);
                FuelChannel nc = (FuelChannel) n, lc = (FuelChannel) l;
                int life = FuelAssemblyItem.life(nc.cnaadditions$assembly());
                check.accept(String.format("natural uranium in a CNA rod with no controller does not fission: heat %.0f, %d of %d ticks left, %s",
                                n.heat, nc.cnaadditions$remaining(), life, level.getBlockState(natural).getValue(ReactorRodBlock.ACTIVE) ? "lit" : "dark"),
                        n.heat == 0 && nc.cnaadditions$remaining() == life && !level.getBlockState(natural).getValue(ReactorRodBlock.ACTIVE));
                check.accept(String.format("... while legacy fuel in the same setup burns as in CNA: heat %.0f, %d ticks used",
                        l.heat, legacyStart - lc.cnaadditions$remaining()), l.heat > 0 && lc.cnaadditions$remaining() < legacyStart);
            }
            default -> {}
        }
    }

    private static void recipes(ServerLevel level, BiConsumer<String, Boolean> check) {
        for (String id : RECIPES) {
            var recipe = level.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("cnaadditions", "uranium/" + id));
            check.accept("uranium chain recipe " + id + " is loaded"
                    + recipe.map(RecipeHolder::value).map(r -> " (" + BuiltInRegistries.RECIPE_TYPE.getKey(r.getType()) + ")").orElse(""), recipe.isPresent());
        }
        Fluid acid = fluid("tfmg", "sulfuric_acid"), hydrogen = fluid("tfmg", "hydrogen");
        check.accept("TFMG sulfuric acid and hydrogen are in c:sulfuric_acid and c:hydrogen",
                acid.defaultFluidState().is(FluidTags.create(rl("c", "sulfuric_acid"))) && hydrogen.defaultFluidState().is(FluidTags.create(rl("c", "hydrogen"))));
        check.accept("TFMG limesand is in c:limesand", new ItemStack(BuiltInRegistries.ITEM.get(rl("tfmg", "limesand")))
                .is(ItemTags.create(rl("c", "limesand"))));
        check.accept("uranyl sulfate solution is registered as a fluid",
                BuiltInRegistries.FLUID.getKey(ProcessFluids.URANYL_SULFATE.get()).equals(rl("cnaadditions", "uranyl_sulfate_solution")));
    }

    private static void place(ServerLevel level, BlockPos pos, ItemStack assembly) {
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3); // the test world is kept between runs
        Block rod = BuiltInRegistries.BLOCK.get(rl("create_new_age", "reactor_rod"));
        level.setBlock(pos, rod.defaultBlockState(), 3);
        ((FuelChannel) rod(level, pos)).cnaadditions$load(assembly);
    }

    private static ReactorRodBlockEntity rod(ServerLevel level, BlockPos pos) {
        return (ReactorRodBlockEntity) level.getBlockEntity(pos);
    }

    private static Fluid fluid(String ns, String path) {
        return BuiltInRegistries.FLUID.get(rl(ns, path));
    }

    private static ResourceLocation rl(String ns, String path) {
        return ResourceLocation.fromNamespaceAndPath(ns, path);
    }
}
