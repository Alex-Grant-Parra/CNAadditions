package com.cnaadditions.selftest;

import static com.cnaadditions.client.ponder.PonderLayouts.*;

import com.cnaadditions.Registration;
import com.cnaadditions.fuel.FuelChannel;
import com.cnaadditions.fuel.ProcessFluids;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.cnaadditions.reactor.physics.ReactorType;
import com.simibubi.create.content.kinetics.crafter.MechanicalCrafterBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Runs the machines of the fuel cycle's Ponder scenes, as built by {@link PonderSchematics}: real saws, mixers, presses,
 * pumps, fans, deployers and crafters. The test only carries items between stations, as funnels and belts would.
 * <ul>
 *   <li>Recycling: a cooled thorium blanket is sawn, dissolved, pumped, separated, and its waste made into a block.</li>
 *   <li>Fuel: uranium oxide becomes pellets and a fuel rod; four rods become an assembly.</li>
 *   <li>Ore: thorium is leached, the solution pumped on and made into yellowcake; U3O8 is reduced with hydrogen.</li>
 * </ul>
 */
final class FuelLineSelfTest {
    static final int START = 62, END = 590;
    private static final Map<String, BlockPos> at = new TreeMap<>();
    /** What has come out of the machines so far, by item. */
    private static final Map<Item, Integer> got = new java.util.HashMap<>();
    private static int wasteMb, rodStage;
    private static boolean glassFed, scrapFed;

    private FuelLineSelfTest() {}

    static void tick(ServerLevel level, int tick, Map<String, BlockPos> origins, BiConsumer<String, Boolean> check) {
        if (tick == START) start(level, origins, check);
        if (tick > START + 10 && tick < END) {
            recycle(level);
            makeFuel(level);
            ore(level);
        }
        if (tick == 200) checkCores(level, check);
        if (tick == END) finish(level, check);
    }

    private static void start(ServerLevel level, Map<String, BlockPos> origins, BiConsumer<String, Boolean> check) {
        at.putAll(origins);
        for (String scene : new String[] {"uranium_ore", "fuel_making", "reprocessing", "waste"}) {
            BlockPos o = at.get(scene);
            for (BlockPos p : BlockPos.betweenClosed(o, o.offset(PLATES.get(scene), height(scene), PLATES.get(scene)))) {
                BlockEntity be = level.getBlockEntity(p);
                if (be instanceof BlazeBurnerBlockEntity burner) light(level, burner);
                else if (be instanceof SmartBlockEntity motor && BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).getPath().equals("creative_motor")) {
                    var speed = motor.getBehaviour(ScrollValueBehaviour.TYPE);
                    if (speed != null) speed.setValue(256);
                }
            }
        }
        Fluid acid = tagged("sulfuric_acid"), hydrogen = tagged("hydrogen");
        check.accept("the fuel line has sulfuric acid and hydrogen to work with: " + acid + ", " + hydrogen, acid != null && hydrogen != null);
        if (acid == null || hydrogen == null) return;
        fill(level, pos("reprocessing", DISSOLVER), acid, 500);
        put(level, pos("reprocessing", SAW), Registration.COOLED_THORIUM_BLANKET_ASSEMBLY.get(), 1);

        put(level, pos("fuel_making", PRESS_DEPOT), Registration.URANIUM_DIOXIDE.get(), 2);
        for (int y = 1; y <= 4; y++)
            if (level.getBlockEntity(pos("fuel_making", CRAFTER_DEPOT.above(y))) instanceof MechanicalCrafterBlockEntity c)
                c.getInventory().insertItem(0, new ItemStack(Registration.URANIUM_FUEL_ROD.get()), false);

        // One Thorium leaches 10 mB; the next mixer already holds the other 24 Thorium's worth.
        fill(level, pos("uranium_ore", LEACH), acid, 10);
        put(level, pos("uranium_ore", LEACH), item("create_new_age", "thorium"), 1);
        fill(level, pos("uranium_ore", PRECIPITATE), ProcessFluids.URANYL_SULFATE.get(), 240);
        put(level, pos("uranium_ore", PRECIPITATE), limesand(), 1);
        fill(level, pos("uranium_ore", REDUCE), hydrogen, 100);
        put(level, pos("uranium_ore", REDUCE), Registration.TRIURANIUM_OCTOXIDE.get(), 1);
    }

    private static void recycle(ServerLevel level) {
        ItemStack cut = takeDepot(level, pos("reprocessing", SAW_DEPOT));
        if (cut.is(Registration.CHOPPED_IRRADIATED_THORIUM.get())) put(level, pos("reprocessing", DISSOLVER), cut.getItem(), cut.getCount());
        empty(level, pos("reprocessing", COLLECTOR));
        wasteMb += drain(level, pos("reprocessing", WASTE_TANK), ProcessFluids.FISSION_PRODUCT_WASTE.get());

        // This blanket's waste, and the same again as if from a second one: enough for a block.
        if (!glassFed && wasteMb >= 500) {
            glassFed = true;
            fill(level, pos("waste", GLASS), ProcessFluids.FISSION_PRODUCT_WASTE.get(), 1000);
            put(level, pos("waste", GLASS), Items.SAND, 4);
        }
        collect(level, pos("waste", COMPACTOR));
        if (!scrapFed && count(Registration.VITRIFIED_WASTE_BLOCK.asItem()) > 0) {
            scrapFed = true;
            put(level, pos("waste", COMPACTOR), Registration.CLADDING_HULL.get(), 9);
        }
    }

    private static void makeFuel(ServerLevel level) {
        BlockPos press = pos("fuel_making", PRESS_DEPOT), fan = pos("fuel_making", FAN_DEPOT), deploy = pos("fuel_making", DEPLOYER_DEPOT);
        switch (rodStage) {
            case 0 -> { // pressed: 2 powder to 4 green pellets
                collect(level, press);
                if (count(Registration.GREEN_FUEL_PELLET.get()) >= 4) {
                    put(level, fan, Registration.GREEN_FUEL_PELLET.get(), 4);
                    rodStage++;
                }
            }
            case 1 -> { // fired
                if (held(level, fan).is(Registration.URANIUM_FUEL_PELLET.get())) {
                    ItemStack pellets = takeDepot(level, fan);
                    IItemHandler hand = level.getCapability(Capabilities.ItemHandler.BLOCK, deploy.above(2), Direction.UP);
                    if (hand != null) insert(hand, new ItemStack(pellets.getItem(), pellets.getCount()));
                    put(level, deploy, Registration.CLADDING_TUBE.get(), 1);
                    rodStage++;
                }
            }
            case 2 -> { // four pellets deployed: back under the press
                IItemHandler hand = level.getCapability(Capabilities.ItemHandler.BLOCK, deploy.above(2), Direction.UP);
                boolean empty = hand != null;
                for (int i = 0; hand != null && i < hand.getSlots(); i++) empty &= !hand.getStackInSlot(i).is(Registration.URANIUM_FUEL_PELLET.get());
                if (empty && held(level, deploy).is(Registration.INCOMPLETE_URANIUM_FUEL_ROD.get())) {
                    ItemStack rod = takeRaw(level, deploy);
                    if (level.getBlockEntity(press) instanceof DepotBlockEntity depot) depot.setHeldItem(rod);
                    rodStage++;
                }
            }
            default -> collect(level, press);
        }
        collect(level, pos("fuel_making", CRAFTER_DEPOT));
    }

    private static void ore(ServerLevel level) {
        empty(level, pos("uranium_ore", ORE_COLLECTOR));
        for (BlockPos basin : new BlockPos[] {PRECIPITATE, REDUCE}) collect(level, pos("uranium_ore", basin));
    }

    /** The cores of the two reactor scenes are ones their controllers run. */
    private static void checkCores(ServerLevel level, BiConsumer<String, Boolean> check) {
        for (String scene : new String[] {"choosing_fuel", "thorium_blanket"}) {
            BlockPos pos = pos(scene, scene.equals("choosing_fuel") ? FUEL_CONTROLLER : BLANKET_CONTROLLER);
            ReactorControllerBlockEntity c = level.getBlockEntity(pos) instanceof ReactorControllerBlockEntity be ? be : null;
            check.accept("ponder " + scene + " core runs with CO2 and natural uranium: " + (c == null ? "no controller" : c.reactorType() + ", " + c.status()),
                    c != null && c.reactorType() == ReactorType.MAGNOX && c.status().operating);
        }
        check.accept("... with a thorium blanket in one channel", level.getBlockEntity(pos("thorium_blanket", BLANKET)) instanceof FuelChannel f
                && f.cnaadditions$assembly().is(Registration.THORIUM_BLANKET_ASSEMBLY.get()));
    }

    private static void finish(ServerLevel level, BiConsumer<String, Boolean> check) {
        expect(check, "a real saw and stepped mixing basins recycle a thorium blanket into 2 U-233", Registration.URANIUM_233_OXIDE.get(), 2);
        expect(check, "... and its thorium", item("create_new_age", "radioactive_thorium"), 6);
        expect(check, "... and 4 hulls", Registration.CLADDING_HULL.get(), 4);
        check.accept("... and 500 mB of waste, pumped into the tank: " + wasteMb, wasteMb == 500);
        expect(check, "a real mixer makes the waste of two assemblies into glass, which a press compacts into a block", Registration.VITRIFIED_WASTE_BLOCK.asItem(), 1);
        expect(check, "... as it does nine hulls", Registration.CLADDING_SCRAP_BLOCK.asItem(), 1);
        expect(check, "a real press, fan and deployer make a fuel rod from uranium oxide (stage " + rodStage + ")", Registration.URANIUM_FUEL_ROD.get(), 1);
        expect(check, "real crafters make four rods into an assembly", Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get(), 1);
        expect(check, "a real mixer leaches thorium", Registration.LEACHED_THORIUM.get(), 1);
        expect(check, "... and, once the solution is pumped on, makes yellowcake", Registration.YELLOWCAKE.get(), 1);
        expect(check, "a real mixer reduces U3O8 with hydrogen", Registration.URANIUM_DIOXIDE.get(), 1);
    }

    private static void expect(BiConsumer<String, Boolean> check, String what, Item item, int atLeast) {
        check.accept(what + ": " + count(item) + " " + BuiltInRegistries.ITEM.getKey(item).getPath(), count(item) >= atLeast);
    }

    // ------------------------------------------------------------------ helpers

    private static int count(Item item) {
        return got.getOrDefault(item, 0);
    }

    private static BlockPos pos(String scene, BlockPos p) {
        return at.get(scene).offset(p);
    }

    /** Gives a burner fuel that outlasts the test. */
    private static void light(ServerLevel level, BlazeBurnerBlockEntity burner) {
        CompoundTag tag = burner.saveWithoutMetadata(level.registryAccess());
        tag.putInt("fuelLevel", 1);
        tag.putInt("burnTimeRemaining", 9000);
        burner.loadWithComponents(tag, level.registryAccess());
        burner.updateBlockState();
    }

    private static void fill(ServerLevel level, BlockPos pos, Fluid fluid, int mb) {
        IFluidHandler tanks = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, null);
        if (tanks != null) tanks.fill(new FluidStack(fluid, mb), FluidAction.EXECUTE);
    }

    private static int drain(ServerLevel level, BlockPos pos, Fluid fluid) {
        IFluidHandler tanks = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, null);
        return tanks == null ? 0 : tanks.drain(new FluidStack(fluid, 1000), FluidAction.EXECUTE).getAmount();
    }

    private static void put(ServerLevel level, BlockPos pos, ItemLike item, int n) {
        IItemHandler items = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.UP);
        if (items != null) insert(items, new ItemStack(item, n));
    }

    private static void insert(IItemHandler items, ItemStack stack) {
        ItemStack left = stack;
        for (int i = 0; i < items.getSlots() && !left.isEmpty(); i++) left = items.insertItem(i, left, false);
    }

    /** Takes everything from a collecting basin, as a funnel does. */
    private static void empty(ServerLevel level, BlockPos basin) {
        IItemHandler items = level.getCapability(Capabilities.ItemHandler.BLOCK, basin, null);
        for (int i = 0; items != null && i < items.getSlots(); i++) {
            ItemStack out = items.extractItem(i, 64, false);
            if (!out.isEmpty()) got.merge(out.getItem(), out.getCount(), Integer::sum);
        }
    }

    /** Takes whatever a basin or depot has finished, leaving what it still has to work on. */
    private static void collect(ServerLevel level, BlockPos pos) {
        IItemHandler items = level.getBlockEntity(pos) instanceof BasinBlockEntity basin ? basin.getOutputInventory()
                : level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        if (items == null) return;
        for (int i = 0; i < items.getSlots(); i++) {
            ItemStack s = items.getStackInSlot(i);
            boolean working = s.is(Registration.INCOMPLETE_URANIUM_FUEL_ROD.get()) || level.getBlockEntity(pos) instanceof DepotBlockEntity && s.is(Registration.URANIUM_DIOXIDE.get());
            if (s.isEmpty() || working) continue;
            ItemStack out = items.extractItem(i, 64, false);
            if (!out.isEmpty()) got.merge(out.getItem(), out.getCount(), Integer::sum);
        }
    }

    private static ItemStack held(ServerLevel level, BlockPos depot) {
        return level.getBlockEntity(depot) instanceof DepotBlockEntity d ? d.getHeldItem() : ItemStack.EMPTY;
    }

    private static ItemStack takeRaw(ServerLevel level, BlockPos depot) {
        ItemStack s = held(level, depot).copy();
        if (!s.isEmpty() && level.getBlockEntity(depot) instanceof DepotBlockEntity d) d.setHeldItem(ItemStack.EMPTY);
        return s;
    }

    private static ItemStack takeDepot(ServerLevel level, BlockPos depot) {
        ItemStack s = takeRaw(level, depot);
        if (!s.isEmpty()) got.merge(s.getItem(), s.getCount(), Integer::sum);
        return s;
    }

    private static Fluid tagged(String tag) {
        return BuiltInRegistries.FLUID.getTag(TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath("c", tag)))
                .flatMap(set -> set.stream().findFirst()).map(h -> h.value()).orElse(null);
    }

    private static Item limesand() {
        return BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "limesand")))
                .flatMap(set -> set.stream().findFirst()).map(h -> h.value()).orElse(Items.AIR);
    }

    private static Item item(String namespace, String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(namespace, id));
    }
}
