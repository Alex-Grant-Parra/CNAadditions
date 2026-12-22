package com.cnaadditions.selftest;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.fuel.FuelAssemblyItem;
import com.cnaadditions.fuel.FuelChannel;
import com.cnaadditions.radiation.Radiation;
import com.cnaadditions.radiation.RadiationContent;
import com.cnaadditions.radiation.RadiationField;
import com.cnaadditions.fuel.PortMode;
import com.cnaadditions.fuel.ProcessFluids;
import com.cnaadditions.fuel.RefuellingPort;
import com.cnaadditions.fuel.SpentFuelRackBlock;
import com.cnaadditions.fuel.SpentFuelRackBlockEntity;
import com.mojang.authlib.GameProfile;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlock;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlockEntity;

/**
 * Phase 6, spent fuel and reprocessing, with cooling and melting sped up: racks under water (x 0), dry (x 3), dry and
 * then flooded (x 6) and broken (x 9); a port pushing spent fuel into a rack (x 12..14); a port with a blanket and fuel
 * (x 18); a Create basin separating dissolved fuel (x 22).
 */
final class SpentFuelSelfTest {
    private static final List<String> RECIPES = List.of("thorium/thorium_blanket_rod", "thorium/thorium_blanket_assembly", "thorium/thorium_fuel_powder",
            "thorium/thorium_green_fuel_pellet", "thorium/thorium_fuel_pellet", "thorium/thorium_fuel_rod", "thorium/thorium_fuel_assembly",
            "reprocessing/shearing_legacy_fuel", "reprocessing/shearing_natural_uranium_fuel", "reprocessing/shearing_leu2_fuel",
            "reprocessing/shearing_thorium_fuel", "reprocessing/shearing_thorium_blanket",
            "reprocessing/dissolving_natural_uranium_fuel", "reprocessing/dissolving_leu2_fuel", "reprocessing/dissolving_thorium_fuel",
            "reprocessing/dissolving_irradiated_thorium", "reprocessing/separating_natural_uranium_fuel", "reprocessing/separating_leu2_fuel",
            "reprocessing/separating_thorium_fuel", "reprocessing/separating_irradiated_thorium",
            "reprocessing/vitrified_waste", "reprocessing/vitrified_waste_block", "reprocessing/cladding_scrap_block", "spent_fuel_rack");
    private static BlockPos o, wet, dry, flooded, broken;
    private static int savedCooling;
    private static double savedMelt, savedInterval, hottest;
    private static int hottestSignal;

    private SpentFuelSelfTest() {}

    static void tick(ServerLevel level, int tick, BlockPos origin, BiConsumer<String, Boolean> check) {
        switch (tick) {
            case 160 -> build(level, origin, check);
            case 164 -> level.setBlock(o.offset(12, 1, 0), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            case 166 -> checkPush(level, check);
            case 205 -> checkCooling(level, check);
            case 206 -> {
                hottest = rack(level, flooded).heat();
                hottestSignal = level.getBlockState(flooded).getAnalogOutputSignal(level, flooded);
                level.setBlock(flooded, level.getBlockState(flooded).setValue(SpentFuelRackBlock.WATERLOGGED, true), 3);
                surround(level, flooded);
                level.destroyBlock(broken, false);
            }
            case 208 -> checkDrops(level, check);
            case 385 -> finish(level, check);
            default -> {}
        }
    }

    private static void build(ServerLevel level, BlockPos origin, BiConsumer<String, Boolean> check) {
        o = origin;
        for (int cx = -1; cx <= 2; cx++)
            for (int cz = -1; cz <= 1; cz++)
                level.setChunkForced((o.getX() >> 4) + cx, (o.getZ() >> 4) + cz, true);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-2, -1, -2), o.offset(25, 4, 2))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        level.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(30)).forEach(ItemEntity::discard);
        var p = CnaConfig.params();
        savedCooling = p.spentCoolingTicks;
        savedMelt = p.rackMeltTicks;
        savedInterval = p.portSwapInterval;
        p.spentCoolingTicks = 100;
        p.rackMeltTicks = 400; // four hot assemblies: about 5 s to melt
        p.portSwapInterval = 0.5;

        recipes(level, check);
        radiation(level, check);

        wet = rackAt(level, 0, true);
        dry = rackAt(level, 3, true); // one bucket in the rack and nothing round it
        level.setBlock(dry.below(), Blocks.BEDROCK.defaultBlockState(), 3); // CNA corium falls, and eats through weak floors
        flooded = rackAt(level, 6, false);
        broken = rackAt(level, 9, true);
        surround(level, wet);
        surround(level, broken);
        IItemHandler items = items(level, wet);
        ItemStack early = used(Registration.THORIUM_BLANKET_ASSEMBLY.get(), 0.5);
        check.accept("a rack refuses a fresh assembly and other items",
                insert(items, new ItemStack(Registration.LEU2_FUEL_ASSEMBLY.get())).getCount() == 1 && insert(items, new ItemStack(Items.DIRT)).getCount() == 1);
        boolean all = true;
        for (ItemStack s : List.of(used(Registration.LEGACY_FUEL_ASSEMBLY.get(), 1), used(Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get(), 1),
                used(Registration.LEU2_FUEL_ASSEMBLY.get(), 0.6), used(Registration.THORIUM_FUEL_ASSEMBLY.get(), 1),
                used(Registration.THORIUM_BLANKET_ASSEMBLY.get(), 1), early, used(Registration.LEGACY_FUEL_ASSEMBLY.get(), 1),
                used(Registration.LEGACY_FUEL_ASSEMBLY.get(), 1))) all &= insert(items, s).isEmpty();
        check.accept("a rack takes eight hot assemblies, whatever their kind or burnup, and no ninth",
                all && insert(items, used(Registration.LEGACY_FUEL_ASSEMBLY.get(), 1)).getCount() == 1);
        for (BlockPos pos : List.of(dry, flooded))
            for (int i = 0; i < 4; i++) insert(items(level, pos), used(Registration.LEGACY_FUEL_ASSEMBLY.get(), 1));
        insert(items(level, broken), used(Registration.LEU2_FUEL_ASSEMBLY.get(), 1));

        // Push-through: port, one channel, rack beyond it.
        Block rod = cna("reactor_rod"), port = cna("reactor_fuel_acceptor");
        BlockPos pushed = rackAt(level, 14, true);
        level.setBlock(o.offset(13, 0, 0), rod.defaultBlockState(), 3);
        level.setBlock(o.offset(12, 0, 0), port.defaultBlockState().setValue(ReactorFuelAcceptorBlock.FACING, Direction.WEST), 3);
        surround(level, pushed);
        channel(level, 13, 0).cnaadditions$load(used(Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get(), 1));
        RefuellingPort.setMode(port(level, 12, 0), PortMode.PUSH_THROUGH);
        port(level, 12, 0).container.setItem(0, new ItemStack(Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get()));

        // Auto-swap with a finished blanket and spent fuel in the line.
        for (int y = 0; y <= 1; y++) level.setBlock(o.offset(18, y, 0), rod.defaultBlockState(), 3);
        level.setBlock(o.offset(18, 2, 0), port.defaultBlockState().setValue(ReactorFuelAcceptorBlock.FACING, Direction.UP), 3);
        channel(level, 18, 1).cnaadditions$load(used(Registration.THORIUM_BLANKET_ASSEMBLY.get(), 1));
        channel(level, 18, 0).cnaadditions$load(used(Registration.LEU2_FUEL_ASSEMBLY.get(), 1));
        IItemHandler in = level.getCapability(Capabilities.ItemHandler.BLOCK, o.offset(18, 2, 0), Direction.UP);
        boolean first = insert(in, new ItemStack(Registration.THORIUM_BLANKET_ASSEMBLY.get())).isEmpty();
        boolean second = insert(in, new ItemStack(Registration.THORIUM_BLANKET_ASSEMBLY.get())).isEmpty();
        boolean fuel = insert(in, new ItemStack(Registration.LEU2_FUEL_ASSEMBLY.get())).isEmpty();
        check.accept("a port takes one thorium blanket at a time, so fuel always has room", first && !second && fuel);

        separate(level, check);
    }

    private static void checkPush(ServerLevel level, BiConsumer<String, Boolean> check) {
        SpentFuelRackBlockEntity r = rack(level, o.offset(14, 0, 0));
        check.accept("a push-through port pushes spent fuel straight into a rack: " + r.hotCount() + " in it, channel at "
                + channel(level, 13, 0).cnaadditions$burnup(), r.hotCount() == 1 && channel(level, 13, 0).cnaadditions$burnup() < 0.01);
    }

    private static void checkCooling(ServerLevel level, BiConsumer<String, Boolean> check) {
        IItemHandler items = items(level, wet);
        boolean nothing = true;
        for (int i = 0; i < items.getSlots(); i++)
            if (FuelAssemblyItem.isHot(items.getStackInSlot(i))) nothing &= items.extractItem(i, 1, true).isEmpty();
        SpentFuelRackBlockEntity r = rack(level, wet);
        check.accept(String.format("part way through cooling: %d hot, %d cooled; automation gets no hot fuel", r.hotCount(), r.cooledCount()),
                r.hotCount() > 0 && nothing);
        boolean all = r.underWater();
        for (Direction side : new Direction[] {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            BlockPos next = wet.relative(side);
            level.setBlock(next, Blocks.AIR.defaultBlockState(), 2 | 16); // no neighbour updates, so nothing flows back in
            all &= !r.underWater();
            level.setBlock(next, Blocks.WATER.defaultBlockState(), 2 | 16);
        }
        check.accept("a rack needs water on top and on every side", all && r.underWater());
        check.accept("a rack of hot fuel under water glows and stays cold",
                level.getBlockState(wet).getValue(SpentFuelRackBlock.GLOWING) && r.heat() == 0 && r.signal() == 0);
    }

    private static void checkDrops(ServerLevel level, BiConsumer<String, Boolean> check) {
        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(broken).inflate(2));
        ItemStack s = drops.isEmpty() ? ItemStack.EMPTY : drops.getFirst().getItem();
        check.accept("a broken rack drops its fuel, part cooled: " + s + " with " + FuelAssemblyItem.coolingLeft(s) + " of 100 ticks to go",
                drops.size() == 1 && FuelAssemblyItem.isHot(s) && FuelAssemblyItem.coolingLeft(s) < 100);
        drops.forEach(ItemEntity::discard);
    }

    private static void finish(ServerLevel level, BiConsumer<String, Boolean> check) {
        IItemHandler items = items(level, wet);
        List<Item> expected = List.of(Registration.COOLED_LEGACY_FUEL_ASSEMBLY.get(), Registration.COOLED_NATURAL_URANIUM_FUEL_ASSEMBLY.get(),
                Registration.COOLED_LEU2_FUEL_ASSEMBLY.get(), Registration.COOLED_THORIUM_FUEL_ASSEMBLY.get(),
                Registration.COOLED_THORIUM_BLANKET_ASSEMBLY.get(), Registration.THORIUM_BLANKET_ASSEMBLY.get());
        boolean right = true;
        StringBuilder got = new StringBuilder();
        for (int i = 0; i < expected.size(); i++) {
            ItemStack s = items.extractItem(i, 1, false);
            got.append(i == 0 ? "" : ", ").append(s);
            right &= s.is(expected.get(i));
            if (i == 5) check.accept("a blanket taken out half done cools but stays a blanket that can be loaded again",
                    s.is(expected.get(5)) && FuelAssemblyItem.isLoadable(s) && !FuelAssemblyItem.isHot(s) && insert(items, s).getCount() == 1);
        }
        check.accept("cooled assemblies come out ready for reprocessing: " + got, right);
        check.accept("the rack stops glowing once everything has cooled", !level.getBlockState(wet).getValue(SpentFuelRackBlock.GLOWING));

        boolean corium = level.getBlockState(dry).is(cna("corium")) || level.getBlockState(dry).is(cna("solid_corium"));
        check.accept("hot fuel in a rack with no water melts it into corium, and the fuel is lost: " + level.getBlockState(dry),
                corium && level.getEntitiesOfClass(ItemEntity.class, new AABB(dry).inflate(2)).isEmpty());
        SpentFuelRackBlockEntity r = level.getBlockEntity(flooded) instanceof SpentFuelRackBlockEntity be ? be : null;
        check.accept(String.format("flooding a hot rack in time saves it (was %.0f%% of the way, comparator %d, now %s)", hottest * 100, hottestSignal,
                r == null ? "gone" : String.format("%.0f%%, comparator %d", r.heat() * 100, r.signal())),
                hottest > 0 && hottest < 1 && hottestSignal > 0 && r != null && r.heat() < hottest / 3 && r.cooledCount() == 4);

        FuelChannel blanket = channel(level, 18, 1), fuel = channel(level, 18, 0);
        check.accept("auto-swap replaces a blanket with a blanket and fuel with fuel: " + blanket.cnaadditions$assembly() + ", " + fuel.cnaadditions$assembly(),
                FuelAssemblyItem.isBlanket(blanket.cnaadditions$assembly()) && blanket.cnaadditions$remaining() > 0
                        && fuel.cnaadditions$assembly().is(Registration.LEU2_FUEL_ASSEMBLY.get()) && fuel.cnaadditions$remaining() > 0);
        var p = CnaConfig.params();
        p.spentCoolingTicks = savedCooling;
        p.rackMeltTicks = savedMelt;
        p.portSwapInterval = savedInterval;
    }

    // ------------------------------------------------------------------ recipes

    private static void recipes(ServerLevel level, BiConsumer<String, Boolean> check) {
        for (String id : RECIPES) check.accept("recipe " + id + " is loaded", level.getRecipeManager().byKey(rl("cnaadditions", id)).isPresent());
        Item u233 = Registration.URANIUM_233_OXIDE.get();
        // One thorium assembly: 4 rods of 4 pellets, 2 pellets to a powder, 4 powder to a U-233.
        double in = 4 * 4 / 2.0 / 4;
        double back = expected(level, "reprocessing/shearing_thorium_fuel", Registration.CHOPPED_THORIUM_FUEL.get())
                * expected(level, "reprocessing/separating_thorium_fuel", u233);
        check.accept(String.format("reprocessing thorium fuel returns just under all of its U-233: %.2f of %.0f", back, in), back < in && back > 0.9 * in);
        double bred = expected(level, "reprocessing/shearing_thorium_blanket", Registration.CHOPPED_IRRADIATED_THORIUM.get())
                * expected(level, "reprocessing/separating_irradiated_thorium", u233);
        check.accept(String.format("one blanket breeds %.2f U-233, enough to start a thorium assembly", bred), bred >= in);
        for (var e : Map.of("natural_uranium_fuel", Registration.DEPLETED_URANIUM_OXIDE.get(), "leu2_fuel", Registration.URANIUM_DIOXIDE.get()).entrySet()) {
            double uranium = 2 * expected(level, "reprocessing/separating_" + e.getKey(), e.getValue());
            check.accept(String.format("%s: %.1f of its 8 uranium oxide come back", e.getKey(), uranium), uranium > 6 && uranium < 8);
        }
    }

    /** Mean number of an item a Create recipe gives. */
    private static double expected(ServerLevel level, String id, Item item) {
        double n = 0;
        for (ProcessingOutput out : recipe(level, id).getRollableResults()) if (out.getStack().is(item)) n += out.getStack().getCount() * out.getChance();
        return n;
    }

    private static ProcessingRecipe<?, ?> recipe(ServerLevel level, String id) {
        return (ProcessingRecipe<?, ?>) level.getRecipeManager().byKey(rl("cnaadditions", id)).orElseThrow().value();
    }

    /** A real Create basin accepts the fluid-only separation recipe and ends up with its waste. */
    private static void separate(ServerLevel level, BiConsumer<String, Boolean> check) {
        BlockPos pos = o.offset(22, 0, 0);
        level.setBlock(pos, BuiltInRegistries.BLOCK.get(rl("create", "basin")).defaultBlockState(), 3);
        BasinBlockEntity basin = (BasinBlockEntity) level.getBlockEntity(pos);
        IFluidHandler tanks = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, null);
        tanks.fill(new FluidStack(ProcessFluids.DISSOLVED_IRRADIATED_THORIUM.get(), 500), IFluidHandler.FluidAction.EXECUTE);
        var recipe = recipe(level, "reprocessing/separating_irradiated_thorium");
        boolean match = BasinRecipe.match(basin, recipe), applied = match && BasinRecipe.apply(basin, recipe);
        int waste = amount(tanks, ProcessFluids.FISSION_PRODUCT_WASTE.get()), left = amount(tanks, ProcessFluids.DISSOLVED_IRRADIATED_THORIUM.get());
        int u233 = 0, thorium = 0;
        IItemHandler items = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        for (int i = 0; i < items.getSlots(); i++) {
            ItemStack s = items.getStackInSlot(i);
            if (s.is(Registration.URANIUM_233_OXIDE.get())) u233 += s.getCount();
            if (BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().equals("radioactive_thorium")) thorium += s.getCount();
        }
        check.accept(String.format("a Create basin separates 500 mB of dissolved irradiated thorium: match %s, applied %s; %d U-233, %d thorium, %d mB waste, %d mB left",
                match, applied, u233, thorium, waste, left), applied && u233 == 1 && thorium >= 3 && waste == 250 && left == 0);
    }

    private static int amount(IFluidHandler tanks, Fluid fluid) {
        int n = 0;
        for (int i = 0; i < tanks.getTanks(); i++) if (tanks.getFluidInTank(i).is(fluid)) n += tanks.getFluidInTank(i).getAmount();
        return n;
    }

    // ------------------------------------------------------------------ radiation

    private static void radiation(ServerLevel level, BiConsumer<String, Boolean> check) {
        double fresh = carried(level, new ItemStack(Registration.LEU2_FUEL_ASSEMBLY.get()), false);
        double cooled = carried(level, new ItemStack(Registration.COOLED_LEU2_FUEL_ASSEMBLY.get()), false);
        double hot = carried(level, used(Registration.LEU2_FUEL_ASSEMBLY.get(), 1), false);
        double mild = Radiation.params().mildDose, halfLife = Radiation.params().doseHalfLifeMinutes * 60;
        // Carried forever, a rate r settles at a dose of r * halfLife / ln 2.
        check.accept(String.format("carrying a fresh assembly (%.4f mSv/s) or a cooled one (%.3f mSv/s) never reaches mild sickness", fresh, cooled),
                Math.max(fresh, cooled) * halfLife / Math.log(2) < mild);
        check.accept(String.format("carrying hot spent fuel is dangerous: %.0f mSv/s, mild sickness in %.0f s", hot, mild / hot), mild / hot < 60);
        check.accept("a full lead-lined hazmat suit stops 90% of the dose",
                Math.abs(protection(level, true) - 0.9) < 1e-9);
        check.accept("a leather suit no longer protects", protection(level, false) == 0);
    }

    private static double carried(ServerLevel level, ItemStack stack, boolean suit) {
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "spentfueltest"));
        player.getInventory().setItem(5, stack);
        return RadiationField.carried(player);
    }

    private static double protection(ServerLevel level, boolean lead) {
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "spentfueltest"));
        Item[] armour = lead
                ? new Item[]{RadiationContent.HAZMAT_BOOTS.get(), RadiationContent.HAZMAT_LEGGINGS.get(), RadiationContent.HAZMAT_CHESTPLATE.get(), RadiationContent.HAZMAT_HELMET.get()}
                : new Item[]{Items.LEATHER_BOOTS, Items.LEATHER_LEGGINGS, Items.LEATHER_CHESTPLATE, Items.LEATHER_HELMET};
        for (int i = 0; i < 4; i++) player.getInventory().armor.set(i, new ItemStack(armour[i]));
        return Radiation.protection(player);
    }

    // ------------------------------------------------------------------ helpers

    private static ItemStack used(FuelAssemblyItem item, double burnup) {
        ItemStack s = new ItemStack(item);
        return FuelAssemblyItem.withRemaining(s, (int) Math.round(FuelAssemblyItem.life(s) * (1 - burnup)));
    }

    private static BlockPos rackAt(ServerLevel level, int x, boolean water) {
        BlockPos pos = o.offset(x, 0, 0);
        level.setBlock(pos, Registration.SPENT_FUEL_RACK.get().defaultBlockState().setValue(SpentFuelRackBlock.WATERLOGGED, water), 3);
        return pos;
    }

    /** Water on top of a rack and on its sides, waterlogging equipment already there, with glass round the outside. */
    private static void surround(ServerLevel level, BlockPos rack) {
        List<BlockPos> water = new ArrayList<>();
        for (Direction side : new Direction[] {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            BlockPos p = rack.relative(side);
            var state = level.getBlockState(p);
            if (state.isAir() || state.is(Blocks.GLASS)) water.add(p);
            else if (state.hasProperty(BlockStateProperties.WATERLOGGED))
                level.setBlock(p, state.setValue(BlockStateProperties.WATERLOGGED, true), 3);
        }
        for (BlockPos p : water)
            for (Direction side : Direction.values())
                if (!water.contains(p.relative(side)) && level.getBlockState(p.relative(side)).isAir())
                    level.setBlock(p.relative(side), Blocks.GLASS.defaultBlockState(), 3);
        for (BlockPos p : water) level.setBlock(p, Blocks.WATER.defaultBlockState(), 3);
    }

    private static SpentFuelRackBlockEntity rack(ServerLevel level, BlockPos pos) {
        return (SpentFuelRackBlockEntity) level.getBlockEntity(pos);
    }

    private static IItemHandler items(ServerLevel level, BlockPos pos) {
        return level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.UP);
    }

    private static ItemStack insert(IItemHandler items, ItemStack stack) {
        ItemStack left = stack;
        for (int i = 0; i < items.getSlots() && !left.isEmpty(); i++) left = items.insertItem(i, left, false);
        return left;
    }

    private static FuelChannel channel(ServerLevel level, int x, int y) {
        return (FuelChannel) level.getBlockEntity(o.offset(x, y, 0));
    }

    private static ReactorFuelAcceptorBlockEntity port(ServerLevel level, int x, int y) {
        return (ReactorFuelAcceptorBlockEntity) level.getBlockEntity(o.offset(x, y, 0));
    }

    private static Block cna(String id) {
        return BuiltInRegistries.BLOCK.get(rl("create_new_age", id));
    }

    private static ResourceLocation rl(String ns, String path) {
        return ResourceLocation.fromNamespaceAndPath(ns, path);
    }
}
