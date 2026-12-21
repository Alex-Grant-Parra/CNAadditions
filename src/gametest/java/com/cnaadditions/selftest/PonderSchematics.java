package com.cnaadditions.selftest;

import com.cnaadditions.client.ponder.PonderLayouts;
import com.cnaadditions.coolant.CoolantPortBlockEntity;
import com.cnaadditions.Registration;
import com.cnaadditions.pressure.SteamGeneratorBlockEntity;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.cnaadditions.reactor.physics.ReactorType;
import com.cnaadditions.siren.SirenBlock;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import com.cnaadditions.coolant.HeatExchangerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;

/**
 * Builds each Ponder scene's layout ({@link PonderLayouts}) in the test world and saves it as the scene schematic,
 * into the folder named by -Dcnaadditions.ponderdir (the mod's assets/cnaadditions/ponder). A file is rewritten only
 * when its content changes. Then checks that the layouts the guides teach really work: the controller scene's reactor
 * is accepted by its controller, and the graphite core is recognised as RBMK-style once it has water.
 */
final class PonderSchematics {
    private static final int SPACING = 12;
    private static final Map<String, BlockPos> origins = new LinkedHashMap<>();

    private static final int LOOP_WATER = 4000;
    private static final int PUMP_RPM = Integer.getInteger("cnaadditions.pumprpm", 128);
    private static double loopConverted;

    private PonderSchematics() {}

    static void tick(ServerLevel level, int tick, BlockPos origin, BiConsumer<String, Boolean> check) {
        if (tick > 60 && tick <= 240) {
            boil(level);
            drainExchanger(level);
            steamLoop(level);
        }
        if (tick >= FuelLineSelfTest.START) FuelLineSelfTest.tick(level, tick, origins, check);
        switch (tick) {
            case 30 -> build(level, origin, check);
            case 60 -> fullPower(level, check);
            case 150 -> sirenOn(level, check);
            case 160 -> sirenOff(level, check);
            case 200 -> verify(level, check);
            case 240 -> {
                verifyLoop(level, check);
                verifySteamLoop(level, check);
            }
            default -> {}
        }
    }

    /** The coolant loop's controller recognises its core. */
    private static void fullPower(ServerLevel level, BiConsumer<String, Boolean> check) {
        BlockPos o = origins.get("coolant_loop");
        if (!(level.getBlockEntity(o.offset(PonderLayouts.LOOP_CONTROLLER)) instanceof ReactorControllerBlockEntity c)) {
            check.accept("ponder coolant loop has its controller", false);
            return;
        }
        check.accept(String.format("ponder coolant loop is an RBMK-style core its controller runs (%s, %s)", c.reactorType(), c.status()),
                c.reactorType() == ReactorType.RBMK && c.status().operating);
    }

    /**
     * Boils water in the port as a core at power does (TypesSelfTest covers the reactor doing it; raising a real core
     * to power takes minutes). 20 mB a tick is about 900 heat a tick, a large core's worth.
     */
    private static void boil(ServerLevel level) {
        if (level.getBlockEntity(origins.get("coolant_loop").offset(PonderLayouts.LOOP_PORT)) instanceof CoolantPortBlockEntity port) {
            int taken = port.takeCold(Math.min(20, port.hotRoom())).getAmount();
            port.putHot(ReactorType.Coolant.WATER, taken);
        }
    }

    /** Something using all the exchanger's heat, as a player's engines would; counts the steam it turned to water. */
    private static void drainExchanger(ServerLevel level) {
        BlockPos o = origins.get("coolant_loop");
        if (o != null && level.getBlockEntity(o.offset(PonderLayouts.LOOP_EXCHANGER)) instanceof HeatExchangerBlockEntity ex) {
            loopConverted += ex.getHeat() / com.cnaadditions.CnaConfig.params().waterHeatPerMb;
            ex.setHeat(0);
        }
    }

    /**
     * Real Create pumps and pipes: the steam must reach the exchanger and the water come back, so the port keeps most
     * of its water although far more than that has been boiled.
     */
    private static void verifyLoop(ServerLevel level, BiConsumer<String, Boolean> check) {
        BlockPos o = origins.get("coolant_loop");
        CoolantPortBlockEntity port = (CoolantPortBlockEntity) level.getBlockEntity(o.offset(PonderLayouts.LOOP_PORT));
        HeatExchangerBlockEntity ex = (HeatExchangerBlockEntity) level.getBlockEntity(o.offset(PonderLayouts.LOOP_EXCHANGER));
        String state = String.format("%.0f mB of steam turned back to water; port %d mB water, %d mB steam; exchanger %d mB steam, %d mB water",
                loopConverted, port.coldAmount(), port.hotAmount(), ex.fluidHandler().getFluidInTank(0).getAmount(),
                ex.fluidHandler().getFluidInTank(1).getAmount());
        int lost = LOOP_WATER - port.coldAmount();
        check.accept("ponder coolant loop circulates through real pumps and pipes: " + state, loopConverted > 1000 && lost < loopConverted / 4);
        BlockPos exPos = o.offset(PonderLayouts.LOOP_EXCHANGER);
        int comparator = level.getBlockState(exPos).getAnalogOutputSignal(level, exPos);
        double perMb = com.cnaadditions.CnaConfig.params().waterHeatPerMb;
        check.accept(String.format("heat exchanger reports its conversion: %d mB/s, %.0f heat/s, comparator %d",
                        ex.mbPerSecond(), ex.heatPerSecond(), comparator),
                ex.mbPerSecond() > 0 && Math.abs(ex.heatPerSecond() - ex.mbPerSecond() * perMb) <= perMb
                        && comparator == HeatExchangerBlockEntity.comparatorLevel(ex.heatPerSecond()) && comparator > 0);
    }

    private static double steamLoopHeat;

    /** A core's worth of pressurised water (24 mB a tick) from the steam generator scene's port, and something using the heat. */
    private static void steamLoop(ServerLevel level) {
        BlockPos o = origins.get("steam_generator");
        if (o == null) return;
        if (level.getBlockEntity(o.offset(PonderLayouts.SG_PORT)) instanceof CoolantPortBlockEntity port)
            port.putHot(ReactorType.Coolant.PRESSURISED_WATER, port.takeCold(Math.min(24, port.hotRoom())).getAmount());
        if (level.getBlockEntity(o.offset(PonderLayouts.SG_EXCHANGER)) instanceof HeatExchangerBlockEntity ex) {
            steamLoopHeat += ex.getHeat();
            ex.setHeat(0);
        }
    }

    /** Both loops close through real pumps and pipes: heat arrives at the exchanger and neither loop loses its water. */
    private static void verifySteamLoop(ServerLevel level, BiConsumer<String, Boolean> check) {
        BlockPos o = origins.get("steam_generator");
        CoolantPortBlockEntity port = (CoolantPortBlockEntity) level.getBlockEntity(o.offset(PonderLayouts.SG_PORT));
        SteamGeneratorBlockEntity g = (SteamGeneratorBlockEntity) level.getBlockEntity(o.offset(PonderLayouts.SG));
        double made = 180 * 24 * com.cnaadditions.CnaConfig.params().pwrHeatPerMb;
        int feed = g.fluidHandler(Direction.DOWN).getFluidInTank(0).getAmount();
        check.accept(String.format("ponder steam generator layout: both loops run through real pumps; %.0f of %.0f heat reached the exchanger, port %d mB water, generator %d mB water and %.0f bar",
                steamLoopHeat, made, port.coldAmount(), feed, g.pressure()), steamLoopHeat > made * 0.5 && port.coldAmount() > LOOP_WATER / 2 && feed > 1000
                && g.pressure() < com.cnaadditions.CnaConfig.params().steamNominal);
        if (level.getBlockEntity(origins.get("pwr").offset(PonderLayouts.PWR_CONTROLLER)) instanceof ReactorControllerBlockEntity c)
            check.accept(String.format("ponder PWR layout is a sealed PWR-style core with its pressure rising (%s, %s, %.1f bar, %d working Relief Valves)",
                    c.reactorType(), c.status(), c.pressure(), c.readout().getInt("ReliefValves")), c.reactorType() == ReactorType.PWR && c.status().operating
                    && c.pressure() > 4 && c.readout().getInt("ReliefValves") == 1 && c.readout().getBoolean("AutoRefuel"));
        else check.accept("ponder PWR layout has its controller", false);
    }

    private static int siren(ServerLevel level) {
        BlockState s = level.getBlockState(origins.get("siren").offset(PonderLayouts.SIREN));
        return s.hasProperty(SirenBlock.POWER) ? s.getValue(SirenBlock.POWER) : -1;
    }

    private static void lever(ServerLevel level, boolean on) {
        BlockPos pos = origins.get("siren").offset(PonderLayouts.SIREN_LEVER);
        BlockState s = level.getBlockState(pos);
        if (s.getValue(BlockStateProperties.POWERED) != on) ((net.minecraft.world.level.block.LeverBlock) s.getBlock()).pull(s, level, pos, null);
    }

    private static void sirenOn(ServerLevel level, BiConsumer<String, Boolean> check) {
        int before = siren(level);
        // Power beside it, but not behind it.
        BlockPos side = origins.get("siren").offset(PonderLayouts.SIREN).north();
        level.setBlock(side, Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        int beside = siren(level);
        level.setBlock(side, Blocks.AIR.defaultBlockState(), 3);
        check.accept("a Siren is silent with no signal behind it (" + before + ") and ignores one at its side (" + beside + ")", before == 0 && beside == 0);
        lever(level, true);
        check.accept("... a lever on the block behind it sets it off at strength " + siren(level), siren(level) == 15);
        lever(level, false);
        // The scene's alarm: the comparator reads the Relief Valve, which is open while its Steam Generator is over pressure.
        BlockPos pos = origins.get("siren").offset(PonderLayouts.SIREN_GENERATOR);
        check.accept("... and stops when it is off: " + siren(level), siren(level) == 0);
        if (level.getBlockEntity(pos) instanceof SteamGeneratorBlockEntity g) {
            CompoundTag tag = g.saveWithoutMetadata(level.registryAccess());
            tag.putInt("Steam", 11_000);
            g.loadWithComponents(tag, level.registryAccess());
        }
        // A weaker signal, and one block losing its support.
        BlockPos o = origins.get("siren").offset(0, 1, 4);
        level.setBlock(o, Blocks.COMPOSTER.defaultBlockState().setValue(BlockStateProperties.LEVEL_COMPOSTER, 5), 3);
        level.setBlock(o.east().below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(o.east(), Blocks.COMPARATOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST), 3);
        level.setBlock(o.east(2), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(o.east(2).above(), Registration.SIREN.get().defaultBlockState(), 3);
        level.getBlockState(o.east()).tick(level, o.east(), level.random);
    }

    private static void sirenOff(ServerLevel level, BiConsumer<String, Boolean> check) {
        check.accept("ponder siren layout: the Relief Valve opening sets the Siren off through the comparator: " + siren(level), siren(level) == 15);
        BlockPos top = origins.get("siren").offset(2, 2, 4);
        BlockState s = level.getBlockState(top);
        int weak = s.hasProperty(SirenBlock.POWER) ? s.getValue(SirenBlock.POWER) : -1;
        check.accept("a Siren takes the strength of the signal behind it (5): " + weak, weak == 5);
        level.setBlock(top.below(), Blocks.AIR.defaultBlockState(), 3);
        check.accept("... and drops off when its block goes: " + level.getBlockState(top), level.getBlockState(top).isAir());
        for (int x = 0; x <= 2; x++) level.setBlock(origins.get("siren").offset(x, 1, 4), Blocks.AIR.defaultBlockState(), 3);
        check.accept("recipe cnaadditions:siren is loaded", level.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("cnaadditions", "siren")).isPresent());
    }

    private static void build(ServerLevel level, BlockPos origin, BiConsumer<String, Boolean> check) {
        String dir = System.getProperty("cnaadditions.ponderdir");
        int i = 0;
        for (String scene : PonderLayouts.PLATES.keySet()) {
            BlockPos o = origin.offset(i++ * SPACING, 0, 0);
            origins.put(scene, o);
            int size = PonderLayouts.PLATES.get(scene);
            for (int cx = -1; cx <= 1; cx++)
                for (int cz = -1; cz <= 1; cz++)
                    level.setChunkForced((o.getX() >> 4) + cx, (o.getZ() >> 4) + cz, true);
            for (BlockPos p : BlockPos.betweenClosed(o.offset(-1, 0, -1), o.offset(size, PonderLayouts.height(scene), size)))
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
            List<BlockPos> placed = new ArrayList<>();
            PonderLayouts.build(scene, (pos, state) -> {
                level.setBlock(o.offset(pos), state, 3);
                placed.add(o.offset(pos));
            });
            // Pipes and other connecting blocks take their shape from neighbours placed after them.
            for (BlockPos p : placed) {
                BlockState s = level.getBlockState(p);
                BlockState shaped = Block.updateFromNeighbourShapes(s, level, p);
                if (shaped != s) level.setBlock(p, shaped, 2);
            }
            StructureTemplate template = new StructureTemplate();
            template.fillFromWorld(level, o, new Vec3i(size, PonderLayouts.height(scene), size), false, null);
            CompoundTag tag = template.save(new CompoundTag());
            if (dir == null) {
                check.accept("ponder schematic " + scene + " built (not saved: no -Dcnaadditions.ponderdir)", true);
                continue;
            }
            Path file = Path.of(dir, scene + ".nbt");
            try {
                boolean same = Files.exists(file) && NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).equals(tag);
                if (!same) {
                    Files.createDirectories(file.getParent());
                    NbtIo.writeCompressed(tag, file);
                }
                check.accept("ponder schematic " + scene + (same ? " is up to date" : " written to " + file), true);
            } catch (IOException e) {
                check.accept("ponder schematic " + scene + " could not be saved: " + e, false);
            }
        }
        // Give the layouts what the scenes say they run with: fuel in every rod, water in the graphite core's port.
        for (String scene : List.of("reactor_controller", "graphite_core")) {
            BlockPos o = origins.get(scene);
            int size = PonderLayouts.PLATES.get(scene);
            for (BlockPos p : BlockPos.betweenClosed(o, o.offset(size, 1, size)))
                if (level.getBlockEntity(p) instanceof ReactorRodBlockEntity rod) rod.fuel = 200_000;
        }
        if (level.getBlockEntity(origins.get("graphite_core").offset(PonderLayouts.COOLANT_PORT)) instanceof CoolantPortBlockEntity port)
            port.fluidHandler().fill(new FluidStack(Fluids.WATER, 8000), FluidAction.EXECUTE);
        // The fuel cycle's cores: natural uranium and CO2, with a thorium blanket in the channel its scene points at.
        var co2 = BuiltInRegistries.FLUID.get(ResourceLocation.fromNamespaceAndPath("tfmg", "carbon_dioxide"));
        for (String scene : List.of("choosing_fuel", "thorium_blanket")) {
            BlockPos o = origins.get(scene);
            int size = PonderLayouts.PLATES.get(scene);
            for (BlockPos p : BlockPos.betweenClosed(o, o.offset(size, 1, size))) {
                boolean blanket = scene.equals("thorium_blanket") && p.equals(o.offset(PonderLayouts.BLANKET));
                if (level.getBlockEntity(p) instanceof com.cnaadditions.fuel.FuelChannel rod)
                    rod.cnaadditions$load(new net.minecraft.world.item.ItemStack(blanket ? com.cnaadditions.Registration.THORIUM_BLANKET_ASSEMBLY.get()
                            : com.cnaadditions.Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get()));
            }
            BlockPos port = o.offset(scene.equals("choosing_fuel") ? PonderLayouts.FUEL_PORT : PonderLayouts.BLANKET_COOLANT);
            if (level.getBlockEntity(port) instanceof CoolantPortBlockEntity be) be.fluidHandler().fill(new FluidStack(co2, 8000), FluidAction.EXECUTE);
        }
        // The coolant loop: fuel, water, and a creative motor turning each pump through a cogwheel above it.
        BlockPos loop = origins.get("coolant_loop");
        for (BlockPos p : BlockPos.betweenClosed(loop, loop.offset(9, 1, 9)))
            if (level.getBlockEntity(p) instanceof ReactorRodBlockEntity rod) rod.fuel = com.cnaadditions.CnaConfig.params().legacyLifeTicks;
        if (level.getBlockEntity(loop.offset(PonderLayouts.LOOP_PORT)) instanceof CoolantPortBlockEntity port)
            port.fluidHandler().fill(new FluidStack(Fluids.WATER, LOOP_WATER), FluidAction.EXECUTE);
        power(level, loop.offset(PonderLayouts.STEAM_PUMP), Direction.Axis.Z, Direction.SOUTH);
        power(level, loop.offset(PonderLayouts.WATER_PUMP), Direction.Axis.X, Direction.EAST);
        // The heavy-water core: full tanks, natural uranium bundles, heavy water in the coolant port.
        BlockPos candu = origins.get("calandria");
        for (BlockPos p : BlockPos.betweenClosed(candu, candu.offset(9, 4, 9))) {
            if (level.getBlockEntity(p) instanceof com.cnaadditions.coolant.CalandriaBlockEntity tank)
                tank.fluidHandler().fill(new FluidStack(com.cnaadditions.coolant.CoolantFluids.HEAVY_WATER.get(), com.cnaadditions.coolant.CalandriaBlockEntity.CAPACITY), FluidAction.EXECUTE);
            if (level.getBlockEntity(p) instanceof com.cnaadditions.fuel.FuelChannel rod)
                rod.cnaadditions$load(new net.minecraft.world.item.ItemStack(com.cnaadditions.Registration.NATURAL_URANIUM_FUEL_BUNDLE.get()));
        }
        if (level.getBlockEntity(candu.offset(PonderLayouts.CANDU_COOLANT)) instanceof CoolantPortBlockEntity port)
            port.fluidHandler().fill(new FluidStack(com.cnaadditions.coolant.CoolantFluids.HEAVY_WATER.get(), 8000), FluidAction.EXECUTE);
        // The PWR: LEU 4.5% in its channels, water in its port, and a burner with fuel.
        BlockPos pwr = origins.get("pwr");
        for (BlockPos p : BlockPos.betweenClosed(pwr, pwr.offset(8, 7, 8)))
            if (level.getBlockEntity(p) instanceof com.cnaadditions.fuel.FuelChannel rod)
                rod.cnaadditions$load(new net.minecraft.world.item.ItemStack(com.cnaadditions.Registration.LEU45_FUEL_ASSEMBLY.get()));
        if (level.getBlockEntity(pwr.offset(PonderLayouts.PWR_COOLANT)) instanceof CoolantPortBlockEntity port)
            port.fluidHandler().fill(new FluidStack(Fluids.WATER, 8000), FluidAction.EXECUTE);
        PwrSelfTest.fuelBurner(level, pwr.offset(PonderLayouts.PWR_PRESSURISER).below());
        // The pebble bed: LEU 12% pebbles in its columns and helium in its port.
        BlockPos pebble = origins.get("pebble_bed");
        for (BlockPos p : BlockPos.betweenClosed(pebble, pebble.offset(8, 7, 8)))
            if (level.getBlockEntity(p) instanceof com.cnaadditions.fuel.FuelChannel rod)
                rod.cnaadditions$load(new net.minecraft.world.item.ItemStack(com.cnaadditions.Registration.LEU12_FUEL_PEBBLE.get()));
        if (level.getBlockEntity(pebble.offset(PonderLayouts.PEBBLE_COOLANT)) instanceof CoolantPortBlockEntity port)
            port.fluidHandler().fill(new FluidStack(com.cnaadditions.coolant.CoolantFluids.HELIUM.get(), 8000), FluidAction.EXECUTE);
        // Its steam loop: water in the port and the generator, and every pump turning.
        BlockPos sg = origins.get("steam_generator");
        if (level.getBlockEntity(sg.offset(PonderLayouts.SG_PORT)) instanceof CoolantPortBlockEntity port)
            port.fluidHandler().fill(new FluidStack(Fluids.WATER, LOOP_WATER), FluidAction.EXECUTE);
        if (level.getBlockEntity(sg.offset(PonderLayouts.SG)) instanceof SteamGeneratorBlockEntity g)
            g.fluidHandler(Direction.DOWN).fill(new FluidStack(Fluids.WATER, 2000), FluidAction.EXECUTE);
        power(level, sg.offset(PonderLayouts.SG_HOT[1]), Direction.Axis.X, Direction.EAST);
        power(level, sg.offset(PonderLayouts.SG_RETURN_PUMP), Direction.Axis.X, Direction.EAST);
        power(level, sg.offset(PonderLayouts.SG_STEAM_PUMP), Direction.Axis.X, Direction.EAST);
        power(level, sg.offset(PonderLayouts.SG_FEED_PUMP), Direction.Axis.X, Direction.EAST, Direction.SOUTH);
        // The centrifuge column: full speed, natural UF6 into the feed stage the scene points at.
        BlockPos col = origins.get("gas_centrifuge");
        if (level.getBlockEntity(col.offset(PonderLayouts.CENTRIFUGE_MOTOR)) instanceof com.simibubi.create.foundation.blockEntity.SmartBlockEntity motor) {
            var speed = motor.getBehaviour(com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour.TYPE);
            if (speed != null) speed.setValue(256);
        }
        var feed = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,
                col.offset(2, PonderLayouts.FEED_Y, 2), Direction.WEST);
        if (feed != null) feed.fill(new FluidStack(com.cnaadditions.fuel.ProcessFluids.UF6.get(), 1000), FluidAction.EXECUTE);
    }

    /** A cogwheel on top of the pump, turned by a creative motor beside it on the pump's axis. */
    private static void power(ServerLevel level, BlockPos pump, Direction.Axis axis, Direction motorFacing) {
        power(level, pump, axis, motorFacing, Direction.UP);
    }

    /** As above, with the cogwheel on the given side of the pump. */
    private static void power(ServerLevel level, BlockPos pump, Direction.Axis axis, Direction motorFacing, Direction side) {
        BlockPos cog = pump.relative(side);
        level.setBlock(cog, BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", "cogwheel")).defaultBlockState()
                .setValue(BlockStateProperties.AXIS, axis), 3);
        level.setBlock(cog.relative(motorFacing.getOpposite()), BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", "creative_motor"))
                .defaultBlockState().setValue(BlockStateProperties.FACING, motorFacing), 3);
        if (level.getBlockEntity(cog.relative(motorFacing.getOpposite())) instanceof com.simibubi.create.foundation.blockEntity.SmartBlockEntity motor) {
            var speed = motor.getBehaviour(com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour.TYPE);
            if (speed != null) speed.setValue(PUMP_RPM);
        }
    }

    private static void verify(ServerLevel level, BiConsumer<String, Boolean> check) {
        BlockPos col = origins.get("gas_centrifuge");
        if (level.getBlockEntity(col.offset(2, PonderLayouts.COLUMN_BOTTOM, 2)) instanceof com.cnaadditions.enrichment.GasCentrifugeBlockEntity c)
            check.accept(String.format("ponder centrifuge layout makes LEU as the scene says (%s, product %.2f%%, %.1f mB)",
                    c.status(), c.productAssay() * 100, c.productAmount()),
                    c.status() == com.cnaadditions.enrichment.GasCentrifugeBlockEntity.Status.RUNNING && c.productAssay() >= 0.02 && c.productAmount() > 0);
        else check.accept("ponder centrifuge layout has its column", false);
        if (level.getBlockEntity(origins.get("reactor_controller").offset(PonderLayouts.CONTROLLER)) instanceof ReactorControllerBlockEntity c)
            check.accept(String.format("ponder controller layout: the controller runs it (%s, shutdown margin %.3f, power %.4f)",
                    c.status(), c.shutdownMargin(), c.core().power()), c.status().operating && !c.core().tripped());
        else check.accept("ponder controller layout has its controller", false);
        if (level.getBlockEntity(origins.get("graphite_core").offset(PonderLayouts.CORE_CONTROLLER)) instanceof ReactorControllerBlockEntity c)
            check.accept(String.format("ponder graphite layout is an RBMK-style core (%s, %.0f%% moderated, %s)",
                    c.reactorType(), c.moderation() * 100, c.status()), c.reactorType() == ReactorType.RBMK && c.status().operating);
        else check.accept("ponder graphite layout has its controller", false);
        if (level.getBlockEntity(origins.get("calandria").offset(PonderLayouts.CANDU_CONTROLLER)) instanceof ReactorControllerBlockEntity c)
            check.accept(String.format("ponder calandria layout is a CANDU-style core (%s, %.0f%% moderated, %s, moderator %.2f)",
                    c.reactorType(), c.moderation() * 100, c.status(), c.readout().getDouble("Moderator")),
                    c.reactorType() == ReactorType.CANDU && c.status().operating && c.readout().getDouble("Moderator") > 0.99);
        else check.accept("ponder calandria layout has its controller", false);
        if (level.getBlockEntity(origins.get("pebble_bed").offset(PonderLayouts.PEBBLE_CONTROLLER)) instanceof ReactorControllerBlockEntity c)
            check.accept(String.format("ponder pebble bed layout is a pebble bed with all four columns flowing (%s, %.0f%% moderated, %s, %d columns)",
                    c.reactorType(), c.moderation() * 100, c.status(), c.pebbleColumns()),
                    c.reactorType() == ReactorType.PEBBLE_BED && c.status().operating && c.pebbleColumns() == 4);
        else check.accept("ponder pebble bed layout has its controller", false);
        if (level.getBlockEntity(origins.get("msr").offset(PonderLayouts.MSR_CONTROLLER)) instanceof ReactorControllerBlockEntity c) {
            var m = c.plant();
            check.accept(String.format("ponder molten salt layout is a complete plant (%s, %s, problem %s, %d drain tanks, %d+%d heaters)", c.reactorType(), c.status(),
                    m == null ? "no plant" : m.problem, m == null ? 0 : m.drains.size(), m == null ? 0 : m.loopHeaters.size(), m == null ? 0 : m.drainHeaters.size()),
                    c.reactorType() == ReactorType.MOLTEN_SALT && c.status().operating && m != null && m.valid() && m.drains.size() == PonderLayouts.MSR_DRAINS.length
                            && m.loopHeaters.size() == 1 && m.drainHeaters.size() == 1 && m.fanRunning(level));
        } else check.accept("ponder molten salt layout has its controller", false);
    }
}
