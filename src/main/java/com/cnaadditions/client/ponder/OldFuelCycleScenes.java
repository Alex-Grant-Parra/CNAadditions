package com.cnaadditions.client.ponder;

import static com.cnaadditions.client.ponder.PonderLayouts.*;

import com.cnaadditions.Registration;
import com.cnaadditions.fuel.ProcessFluids;
import com.simibubi.create.content.kinetics.mixer.MechanicalMixerBlockEntity;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.kinetics.press.PressingBehaviour;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/**
 * The Ponder scenes of the fuel cycle: uranium from ore, making fuel, choosing it, breeding U-233, recycling and waste.
 * Positions come from {@link PonderLayouts}; the self-test runs the same machines for real.
 */
final class OldFuelCycleScenes {
    private static final float SPEED = 64;

    private OldFuelCycleScenes() {}

    // ------------------------------------------------------------------ Uranium from ore

    static void uraniumOre(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = begin(builder, "uranium_ore", "Getting uranium from thorium", 0.75f, -1.5f);
        for (BlockPos basin : new BlockPos[] {LEACH, PRECIPITATE, REDUCE}) spinMixer(scene, util, basin);

        scene.world().showSection(station(util, LEACH).add(util.select().fromTo(6, 2, 1, 6, 2, 2)), Direction.DOWN);
        scene.idle(15);
        item(scene, util, LEACH, cna("thorium"));
        mix(scene, LEACH);
        say(scene, "Create: New Age's Thorium holds a little uranium. A heated mixer leaches it out with sulfuric acid", util.vector().topOf(LEACH), null, true);

        scene.world().showSection(util.select().position(ORE_COLLECTOR), Direction.DOWN);
        scene.idle(15);
        fill(scene, ORE_COLLECTOR, ProcessFluids.URANYL_SULFATE.get(), 250);
        say(scene, "Put an empty basin one block lower beside it. The finished products pour over, and unused acid stays behind",
                util.vector().topOf(ORE_COLLECTOR), PonderPalette.GREEN, true);
        item(scene, util, ORE_COLLECTOR, new ItemStack(Registration.LEACHED_THORIUM.get()));
        say(scene, "Take the Leached Thorium out with a funnel. It can still be crushed just like Thorium, so you lose nothing",
                util.vector().topOf(ORE_COLLECTOR), null, false);

        scene.world().showSection(station(util, PRECIPITATE).add(pump(util, ORE_PUMP)), Direction.DOWN);
        spinPump(scene, util, ORE_PUMP);
        scene.idle(15);
        say(scene, "Pump the uranyl sulfate on to a second mixer, which needs no heat. Each Thorium gives 10 mB", util.vector().topOf(ORE_PUMP), PonderPalette.BLUE, true);
        say(scene, "Never pump straight from a mixer's own basin: the pump takes the acid before it has done its work", util.vector().topOf(LEACH), PonderPalette.RED, false);
        item(scene, util, PRECIPITATE, new ItemStack(Registration.YELLOWCAKE.get()));
        fill(scene, PRECIPITATE, ProcessFluids.URANYL_SULFATE.get(), 500);
        mix(scene, PRECIPITATE);
        say(scene, "250 mB and one Limesand make Yellowcake. That is the uranium from 25 Thorium", util.vector().topOf(PRECIPITATE), null, true);
        item(scene, util, PRECIPITATE, new ItemStack(Registration.TRIURANIUM_OCTOXIDE.get()));
        say(scene, "Blast the Yellowcake with a fan blowing through lava, or in a blast furnace, to make Triuranium Octoxide", util.vector().topOf(PRECIPITATE), null, false);

        scene.world().showSection(station(util, REDUCE).add(util.select().fromTo(1, 2, 1, 1, 2, 2)), Direction.DOWN);
        scene.idle(15);
        item(scene, util, REDUCE, new ItemStack(Registration.URANIUM_DIOXIDE.get()));
        mix(scene, REDUCE);
        say(scene, "Last, a heated mixer turns it into Uranium Dioxide with 100 mB of hydrogen", util.vector().topOf(REDUCE), null, true);
        say(scene, "Coal and water make hydrogen in a heated mixer. Electrolysis Cells also give some off", util.vector().topOf(1, 2, 1), null, false);
        say(scene, "Press Uranium Dioxide into natural uranium fuel, or enrich it in Gas Centrifuges to make stronger fuel", util.vector().topOf(REDUCE), PonderPalette.GREEN, true);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Making fuel

    static void fuelMaking(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = begin(builder, "fuel_making", "Making fuel assemblies", 0.75f, -1);
        BlockPos press = PRESS_DEPOT.above(2), deployer = DEPLOYER_DEPOT.above(2), lava = FAN_DEPOT.south();
        turn(scene, util, -1, press, press.south(), lava.south(), lava.south(2), deployer, deployer.south(), CRAFTER_COG, CRAFTER_COG.south(),
                CRAFTER_DEPOT.above(2), CRAFTER_DEPOT.above(4));
        turn(scene, util, 1, CRAFTER_DEPOT.above(1), CRAFTER_DEPOT.above(3));

        scene.world().showSection(util.select().position(PRESS_DEPOT).add(util.select().fromTo(7, 3, 4, 7, 3, 5)), Direction.DOWN);
        scene.idle(15);
        onDepot(scene, PRESS_DEPOT, new ItemStack(Registration.URANIUM_DIOXIDE.get()));
        say(scene, "Uranium and thorium fuels are all made the same way. They start as a powder, such as Uranium Dioxide", util.vector().topOf(PRESS_DEPOT), null, true);
        press(scene, press, PressingBehaviour.Mode.BELT);
        scene.idle(30);
        onDepot(scene, PRESS_DEPOT, new ItemStack(Registration.GREEN_FUEL_PELLET.get(), 2));
        say(scene, "A Mechanical Press turns each powder into two green pellets", util.vector().topOf(PRESS_DEPOT), null, false);

        scene.world().showSection(util.select().fromTo(4, 1, 4, 6, 1, 7), Direction.DOWN);
        scene.idle(15);
        onDepot(scene, FAN_DEPOT, new ItemStack(Registration.GREEN_FUEL_PELLET.get(), 2));
        say(scene, "Harden them with a fan blowing through lava, or in a blast furnace", util.vector().topOf(FAN_DEPOT), null, true);
        onDepot(scene, FAN_DEPOT, new ItemStack(Registration.URANIUM_FUEL_PELLET.get(), 2));
        scene.idle(20);

        scene.world().showSection(util.select().position(DEPLOYER_DEPOT).add(util.select().fromTo(3, 3, 4, 3, 3, 5)), Direction.DOWN);
        scene.idle(15);
        onDepot(scene, DEPLOYER_DEPOT, new ItemStack(Registration.CLADDING_TUBE.get()));
        item(scene, util, deployer, new ItemStack(Registration.URANIUM_FUEL_PELLET.get()));
        scene.world().moveDeployer(deployer, 1, 25);
        scene.idle(26);
        onDepot(scene, DEPLOYER_DEPOT, new ItemStack(Registration.INCOMPLETE_URANIUM_FUEL_ROD.get()));
        scene.world().moveDeployer(deployer, -1, 25);
        say(scene, "Deploy four pellets into a Cladding Tube, then press it once more to seal the fuel rod", util.vector().topOf(DEPLOYER_DEPOT), null, true);
        onDepot(scene, DEPLOYER_DEPOT, new ItemStack(Registration.THORIUM_BLANKET_ROD.get()));
        say(scene, "Thorium Blanket Rods skip the pellets: deploy two Radioactive Thorium into the tube, then press it", util.vector().topOf(DEPLOYER_DEPOT), null, false);

        scene.world().showSection(util.select().fromTo(1, 1, 4, 1, 5, 4).add(util.select().fromTo(0, 2, 4, 0, 2, 5)), Direction.DOWN);
        scene.idle(15);
        Vec3 crafters = util.vector().blockSurface(CRAFTER_DEPOT.above(3), Direction.WEST);
        item(scene, util, CRAFTER_DEPOT.above(4), new ItemStack(Registration.URANIUM_FUEL_ROD.get(), 4));
        say(scene, "Four rods in a column of four Mechanical Crafters make one fuel assembly. In all, it takes eight powder", crafters, null, true);
        onDepot(scene, CRAFTER_DEPOT, new ItemStack(Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get()));
        item(scene, util, PRESS_DEPOT, new ItemStack(Registration.THORIUM_FUEL_POWDER.get()));
        say(scene, "For thorium fuel, mix one Uranium-233 Oxide with three Radioactive Thorium to make four powder", util.vector().topOf(PRESS_DEPOT), PonderPalette.BLUE, true);
        item(scene, util, CRAFTER_DEPOT.above(4), new ItemStack(Registration.LEGACY_FUEL_ASSEMBLY.get()));
        say(scene, "Legacy fuel needs none of this: craft 12 Nuclear Fuel into an assembly, or put it loose into a Refuelling Port", crafters, PonderPalette.GREEN, false);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Making fuel pebbles

    static void pebbleMaking(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = begin(builder, "pebble_making", "Making fuel pebbles", 0.75f, -0.5f);
        BlockPos press = PEBBLE_PRESS.above(2), lava = PEBBLE_FAN_DEPOT.south();
        turn(scene, util, -1, press, press.south(), lava.south(), lava.south(2));
        spinMixer(scene, util, COATER);

        scene.world().showSection(station(util, COATER).add(util.select().fromTo(COATER.north(2), COATER.north())), Direction.DOWN);
        scene.idle(15);
        item(scene, util, COATER, new ItemStack(Registration.LEU12_URANIUM_DIOXIDE.get()));
        say(scene, "Pebble fuel starts as Uranium Dioxide (LEU 12 percent). Set a centrifuge column to 12 percent: it needs about 11 blocks above the feed",
                util.vector().topOf(COATER), null, true);
        item(scene, util, COATER, new ItemStack(Registration.GRAPHITE.get()));
        fill(scene, COATER, BuiltInRegistries.FLUID.get(ResourceLocation.fromNamespaceAndPath("tfmg", "creosote")), 50);
        mix(scene, COATER);
        say(scene, "A superheated mixer coats it in carbon, cracked from 50 mB of Creosote, with a Graphite: Coated Fuel Particles", util.vector().topOf(COATER), null, true);
        say(scene, "Each particle is its own tiny containment. It keeps its fission products in far past any heat the reactor reaches",
                util.vector().topOf(COATER), PonderPalette.GREEN, false);
        item(scene, util, COATER, new ItemStack(Registration.THORIUM_FUEL_POWDER.get(), 2));
        say(scene, "Thorium particles take two Thorium Fuel Powder in place of the uranium", util.vector().topOf(COATER), PonderPalette.BLUE, false);

        scene.world().showSection(util.select().fromTo(PEBBLE_PRESS, press.south()), Direction.DOWN);
        scene.idle(15);
        item(scene, util, PEBBLE_PRESS, new ItemStack(Registration.LEU12_COATED_PARTICLES.get(), 4));
        press(scene, press, PressingBehaviour.Mode.BASIN);
        scene.idle(30);
        say(scene, "They pour into a basin one block lower, where a press packs four particles and four Graphite into a green pebble",
                util.vector().topOf(PEBBLE_PRESS), null, true);

        scene.world().showSection(util.select().fromTo(2, 1, 3, 4, 1, 6), Direction.DOWN);
        scene.idle(15);
        onDepot(scene, PEBBLE_FAN_DEPOT, new ItemStack(Registration.LEU12_GREEN_FUEL_PEBBLE.get()));
        say(scene, "Fire it with a fan blowing through lava, or in a blast furnace", util.vector().topOf(PEBBLE_FAN_DEPOT), null, true);
        onDepot(scene, PEBBLE_FAN_DEPOT, new ItemStack(Registration.LEU12_FUEL_PEBBLE.get()));
        scene.idle(20);
        say(scene, "One Fuel Pebbles item is a whole channel's load. It goes into a Pebble Hopper, never a refuelling port",
                util.vector().topOf(PEBBLE_FAN_DEPOT), PonderPalette.GREEN, false);
        item(scene, util, PEBBLE_PRESS, new ItemStack(Registration.COOLED_LEU12_FUEL_PEBBLE.get()));
        say(scene, "Spent pebbles cool in a Spent Fuel Rack. Then Crushing Wheels free the fuel from the graphite for recycling, giving back most of the graphite",
                util.vector().topOf(PEBBLE_PRESS), null, true);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Choosing a fuel

    static void choosingFuel(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = begin(builder, "choosing_fuel", "Choosing a fuel", 0.8f, 0);
        scene.world().showSection(util.select().fromTo(1, 1, 2, 1, 1, 5), Direction.DOWN);
        scene.idle(15);
        item(scene, util, PLAIN_ROD, new ItemStack(Registration.LEGACY_FUEL_ASSEMBLY.get()));
        say(scene, "Legacy fuel, made from Nuclear Fuel, runs in any reactor, even without graphite or a Reactor Controller",
                util.vector().topOf(PLAIN_ROD), null, true);

        BlockPos rod = new BlockPos(7, 1, 3);
        scene.world().showSection(util.select().fromTo(4, 1, 3, 8, 1, 5).add(util.select().position(FUEL_CONTROLLER)), Direction.DOWN);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(5, 1, 1, 5, 3, 2), Direction.DOWN);
        scene.idle(15);
        say(scene, "Every other fuel needs a graphite core, and the coolant decides which ones work", util.vector().topOf(FUEL_PORT), null, true);
        item(scene, util, rod, new ItemStack(Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get()));
        say(scene, "Natural uranium needs no enriching, but it works only with carbon dioxide. It is the weakest fuel, so build a bigger core",
                util.vector().topOf(rod), null, true);
        item(scene, util, rod, new ItemStack(Registration.LEU2_FUEL_ASSEMBLY.get()));
        say(scene, "LEU (2 percent) works with water or carbon dioxide and lasts half as long again. Making it takes Gas Centrifuges",
                util.vector().topOf(rod), null, true);
        item(scene, util, rod, new ItemStack(Registration.THORIUM_FUEL_ASSEMBLY.get()));
        say(scene, "Thorium fuel also works with both and lasts as long as LEU. It needs U-233, and recycling returns nearly all of it",
                util.vector().topOf(rod), null, true);
        item(scene, util, rod, new ItemStack(Registration.THORIUM_BLANKET_ASSEMBLY.get()));
        say(scene, "A Thorium Blanket is not a fuel. Put one among fuel channels and it turns into U-233", util.vector().topOf(rod), PonderPalette.BLUE, false);
        say(scene, "Water gives the most heat. With carbon dioxide there is less heat, but every fuel lasts twice as long",
                util.vector().topOf(FUEL_PORT), PonderPalette.GREEN, true);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Thorium blankets

    static void thoriumBlanket(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = begin(builder, "thorium_blanket", "Breeding U-233 with thorium blankets", 0.75f, -0.5f);
        scene.world().showSection(util.select().fromTo(1, 1, 2, 7, 1, 6), Direction.DOWN);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(0, 1, 3, 0, 2, 6), Direction.EAST);
        scene.idle(15);
        say(scene, "A Thorium Blanket turns thorium into U-233, which starts thorium fuel. It needs the neutrons of a running reactor",
                util.vector().topOf(4, 1, 4), null, true);
        scene.overlay().showOutline(PonderPalette.BLUE, "blanket", util.select().position(BLANKET), 190);
        scene.overlay().showControls(util.vector().topOf(BLANKET), Pointing.DOWN, 60).rightClick().withItem(new ItemStack(Registration.THORIUM_BLANKET_ASSEMBLY.get()));
        say(scene, "Load it into a fuel channel like any assembly. The other channels keep their normal fuel", util.vector().topOf(BLANKET), PonderPalette.BLUE, true);
        say(scene, "It absorbs neutrons and makes less than a third of a fuel channel's heat, so use only one or two in a core of about 24 channels",
                util.vector().topOf(BLANKET), PonderPalette.RED, false);

        scene.world().showSection(util.select().fromTo(BLANKET.above(), BLANKET.above(2)), Direction.DOWN);
        scene.idle(15);
        say(scene, "A Refuelling Port set to auto-swap trades a finished blanket for a fresh one. It never swaps fuel for a blanket, or a blanket for fuel",
                util.vector().blockSurface(BLANKET.above(), Direction.WEST), null, true);
        say(scene, "A port holds only one spare blanket, so they can never crowd out the fuel", util.vector().centerOf(BLANKET.above(2)), null, false);
        say(scene, "Taking blankets out by hand? Wait until the burnup in the tooltip is at least 90 percent, or there is too little U-233 to recycle",
                util.vector().topOf(BLANKET.above()), PonderPalette.RED, true);
        item(scene, util, BLANKET.above(2), new ItemStack(Registration.URANIUM_233_OXIDE.get(), 2));
        say(scene, "Cool it in a Spent Fuel Rack and recycle it. One blanket gives 2 U-233: enough for one Thorium Fuel Assembly",
                util.vector().topOf(BLANKET.above()), PonderPalette.GREEN, true);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Recycling

    static void reprocessing(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = begin(builder, "reprocessing", "Recycling spent fuel", 0.75f, 0);
        turn(scene, util, -1, SAW, SAW.south());
        spinMixer(scene, util, DISSOLVER);
        spinMixer(scene, util, SEPARATOR);

        scene.world().showSection(util.select().fromTo(6, 1, 4, 7, 1, 5), Direction.DOWN);
        scene.idle(15);
        item(scene, util, SAW, new ItemStack(Registration.COOLED_LEU2_FUEL_ASSEMBLY.get()));
        say(scene, "Spent fuel must first cool in a Spent Fuel Rack. Then a Mechanical Saw cuts it into chopped fuel and Cladding Hulls",
                util.vector().topOf(SAW), null, true);
        onDepot(scene, SAW_DEPOT, new ItemStack(Registration.CHOPPED_LEU2_FUEL.get(), 2));
        say(scene, "Only the chopped fuel goes on. Sort out the hulls with a filter, or they will clog the next basin", util.vector().topOf(SAW_DEPOT), PonderPalette.RED, false);

        scene.world().showSection(station(util, DISSOLVER).add(util.select().fromTo(5, 3, 2, 5, 3, 3)), Direction.DOWN);
        scene.idle(15);
        item(scene, util, DISSOLVER, new ItemStack(Registration.CHOPPED_LEU2_FUEL.get()));
        mix(scene, DISSOLVER);
        say(scene, "A heated mixer dissolves each piece in 250 mB of sulfuric acid", util.vector().topOf(DISSOLVER), null, true);

        scene.world().showSection(station(util, SEPARATOR), Direction.DOWN);
        scene.idle(15);
        fill(scene, SEPARATOR, ProcessFluids.DISSOLVED_LEU2.get(), 500);
        mix(scene, SEPARATOR);
        say(scene, "The dissolved fuel pours into a basin one block lower. A second mixer, with no heat, separates the useful material from the waste",
                util.vector().topOf(SEPARATOR), null, true);
        scene.world().showSection(util.select().position(COLLECTOR), Direction.DOWN);
        scene.idle(15);
        fill(scene, COLLECTOR, ProcessFluids.FISSION_PRODUCT_WASTE.get(), 500);
        say(scene, "That pours into a third, empty basin. Take the solids out of it with a funnel", util.vector().topOf(COLLECTOR), PonderPalette.GREEN, false);
        item(scene, util, COLLECTOR, new ItemStack(Registration.URANIUM_DIOXIDE.get()));
        say(scene, "LEU fuel gives back natural uranium, to use or enrich again. Natural uranium fuel gives back only depleted uranium",
                util.vector().topOf(COLLECTOR), null, true);
        item(scene, util, COLLECTOR, new ItemStack(Registration.URANIUM_233_OXIDE.get()));
        say(scene, "Thorium fuel, Thorium Blankets and legacy fuel give back U-233 and thorium, ready to make new thorium fuel",
                util.vector().topOf(COLLECTOR), PonderPalette.GREEN, false);

        scene.world().showSection(util.select().fromTo(0, 1, 4, 2, 1, 4).add(util.select().fromTo(2, 1, 5, 3, 1, 5)), Direction.EAST);
        spinPump(scene, util, WASTE_PUMP);
        scene.idle(15);
        say(scene, "Pump the liquid waste away to be made into glass. If it has nowhere to go, recycling stops",
                util.vector().topOf(WASTE_TANK), PonderPalette.RED, true);
        say(scene, "Pump only from the last basin. A pump on a mixer's basin takes the acid or the dissolved fuel before it is used",
                util.vector().topOf(WASTE_PUMP), PonderPalette.RED, false);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Waste

    static void waste(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = begin(builder, "waste", "Storing nuclear waste", 0.8f, -0.5f);
        BlockPos press = COMPACTOR.above(2);
        turn(scene, util, 1, press, press.south());
        spinMixer(scene, util, GLASS);

        scene.world().showSection(station(util, GLASS).add(util.select().fromTo(4, 2, 1, 4, 2, 2)), Direction.DOWN);
        scene.idle(15);
        item(scene, util, GLASS, new ItemStack(Items.SAND));
        fill(scene, GLASS, ProcessFluids.FISSION_PRODUCT_WASTE.get(), 500);
        mix(scene, GLASS);
        say(scene, "Recycling leaves liquid waste. A heated mixer locks 250 mB of it into glass with one Sand", util.vector().topOf(GLASS), null, true);
        item(scene, util, GLASS, new ItemStack(Registration.VITRIFIED_WASTE.get()));
        say(scene, "One spent assembly leaves two Vitrified Waste. Legacy fuel leaves one", util.vector().topOf(GLASS), null, false);

        scene.world().showSection(util.select().fromTo(COMPACTOR, press.south()), Direction.DOWN);
        scene.idle(15);
        compact(scene, util, new ItemStack(Registration.VITRIFIED_WASTE.get(), 4), VITRIFIED);
        say(scene, "It pours into a basin one block lower, where a press compacts every four into a Vitrified Waste Block", util.vector().topOf(COMPACTOR), null, true);
        compact(scene, util, new ItemStack(Registration.CLADDING_HULL.get(), 9), SCRAP);
        say(scene, "A press also makes nine Cladding Hulls into a Cladding Scrap Block", util.vector().topOf(SCRAP), null, false);
        compact(scene, util, new ItemStack(Registration.DEPLETED_URANIUM_OXIDE.get(), 9), DEPLETED);
        say(scene, "Nine Depleted Uranium Oxide, from recycling or enrichment, make a Depleted Uranium Block", util.vector().topOf(DEPLETED), null, false);
        say(scene, "Vitrified Waste Blocks are High Level Waste. They never decay, and are safe to pile up: nothing heats up or melts",
                util.vector().topOf(VITRIFIED), PonderPalette.GREEN, true);
        scene.world().showSection(util.select().position(WASTE_ENGINE), Direction.DOWN);
        scene.world().setKineticSpeed(util.select().position(WASTE_ENGINE), 2);
        scene.idle(10);
        say(scene, "A Stirling Engine on top turns 2 RPM for each block in the column under it, up to eight: 64 SU a block, forever",
                util.vector().topOf(WASTE_ENGINE), null, true);
        scene.world().showSection(util.select().position(CASK), Direction.DOWN);
        scene.idle(15);
        say(scene, "Cladding Scrap is Intermediate Level Waste. A Waste Cask holds sixteen blocks while they decay into Low Level Waste",
                util.vector().topOf(CASK), null, true);
        item(scene, util, CASK, new ItemStack(Registration.LOW_LEVEL_WASTE_BLOCK.get()));
        say(scene, "Put Low Level Waste back into a cask and it decays into harmless Dark Glass, to build with or throw away",
                util.vector().topOf(CASK), PonderPalette.GREEN, false);
        scene.markAsFinished();
    }

    private static void compact(CreateSceneBuilder scene, SceneBuildingUtil util, ItemStack items, BlockPos block) {
        item(scene, util, COMPACTOR, items);
        press(scene, COMPACTOR.above(2), PressingBehaviour.Mode.BASIN);
        scene.idle(30);
        scene.world().showSection(util.select().position(block), Direction.DOWN);
    }

    // ------------------------------------------------------------------ helpers

    private static CreateSceneBuilder begin(SceneBuilder builder, String id, String title, float scale, float offsetY) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("old_" + id, title);
        scene.configureBasePlate(0, 0, PLATES.get(id));
        scene.scaleSceneView(scale);
        scene.setSceneOffsetY(offsetY);
        scene.showBasePlate();
        scene.idle(10);
        return scene;
    }

    /** Shows a line of text, long enough to read, and waits for it to go. */
    private static void say(CreateSceneBuilder scene, String text, Vec3 at, PonderPalette colour, boolean keyFrame) {
        int ticks = Math.max(70, text.length());
        var line = scene.overlay().showText(ticks).text(text).pointAt(at).placeNearTarget();
        if (colour != null) line.colored(colour);
        if (keyFrame) line.attachKeyFrame();
        scene.idle(ticks + 10);
    }

    private static void item(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos pos, ItemStack stack) {
        scene.overlay().showControls(util.vector().topOf(pos), Pointing.DOWN, 60).withItem(stack);
    }

    private static void onDepot(CreateSceneBuilder scene, BlockPos depot, ItemStack stack) {
        scene.world().modifyBlockEntity(depot, DepotBlockEntity.class, be -> be.setHeldItem(stack.copy()));
    }

    /** A mixer's basin, what it stands on, and the mixer with its motor and cogwheel. */
    private static Selection station(SceneBuildingUtil util, BlockPos basin) {
        return util.select().fromTo(basin.atY(1), basin.above(2)).add(util.select().fromTo(basin.above().south(), basin.above(2).south()));
    }

    private static void spinMixer(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos basin) {
        turn(scene, util, 1, basin.above(2));
        turn(scene, util, -1, basin.above().south(), basin.above(2).south());
    }

    private static Selection pump(SceneBuildingUtil util, BlockPos pump) {
        return util.select().position(pump).add(util.select().fromTo(pump.south(), pump.south().east()));
    }

    private static void spinPump(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos pump) {
        turn(scene, util, 1, pump);
        turn(scene, util, -1, pump.south(), pump.south().east());
    }

    private static void turn(CreateSceneBuilder scene, SceneBuildingUtil util, int sign, BlockPos... machines) {
        for (BlockPos p : machines) scene.world().setKineticSpeed(util.select().position(p), sign * SPEED);
    }

    private static void fill(CreateSceneBuilder scene, BlockPos basin, Fluid fluid, int mb) {
        scene.world().modifyBlockEntity(basin, BasinBlockEntity.class, be -> be.inputTank.getPrimaryHandler().fill(new FluidStack(fluid, mb), FluidAction.EXECUTE));
    }

    /** Lowers the mixer over a basin. */
    private static void mix(CreateSceneBuilder scene, BlockPos basin) {
        scene.world().modifyBlockEntity(basin.above(2), MechanicalMixerBlockEntity.class, MechanicalMixerBlockEntity::startProcessingBasin);
    }

    private static void press(CreateSceneBuilder scene, BlockPos press, PressingBehaviour.Mode mode) {
        scene.world().modifyBlockEntity(press, MechanicalPressBlockEntity.class, be -> be.getPressingBehaviour().start(mode));
    }

    private static ItemStack cna(String id) {
        ItemLike item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("create_new_age", id));
        return new ItemStack(item);
    }
}
