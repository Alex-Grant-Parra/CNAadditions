package com.cnaadditions.selftest;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.plant.ReactorBuilder;
import com.cnaadditions.plant.ReactorBuilder.Plant;
import com.cnaadditions.client.ponder.PonderLayouts;
import com.cnaadditions.coolant.CoolantPortBlockEntity;
import com.cnaadditions.coolant.EmergencyRadiatorBlockEntity;
import com.cnaadditions.coolant.CoolantFluids;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.cnaadditions.reactor.physics.Params;
import com.cnaadditions.reactor.physics.ReactorType;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

/**
 * Places every plant of {@code /cnaadditions build} through the command itself, then checks each is recognised, runs
 * without tripping and that its pumps carry hot coolant to the radiator and back.
 */
final class BuildSelfTest {
    static final int START = 610, END = START + 900;
    private static final Map<Plant, BlockPos> origins = new EnumMap<>(Plant.class);
    private static final Map<Plant, Integer> dumped = new EnumMap<>(Plant.class);
    private static double savedFill, savedMelt, savedFreeze;

    private BuildSelfTest() {}

    static void tick(ServerLevel level, int tick, BlockPos origin, BiConsumer<String, Boolean> check) {
        int t = tick - START;
        if (t == 0) place(level, origin, check);
        // Boil coolant in each port as a core at power does; a real core takes minutes to get there.
        if (t > 40 && t <= 600) for (Plant plant : origins.keySet()) boil(level, plant);
        if (t == 600) loops(level, check);
        if (t == 880) running(level, check);
    }

    private static void place(ServerLevel level, BlockPos origin, BiConsumer<String, Boolean> check) {
        Params p = CnaConfig.params();
        savedFill = p.msrFillRate;
        savedMelt = p.msrPlugMeltSeconds;
        savedFreeze = p.msrPlugFreezeSeconds;
        p.msrFillRate = 2000;
        p.msrPlugFreezeSeconds = 0.5;
        int i = 0;
        for (Plant plant : Plant.values()) {
            BlockPos feet = origin.offset(i++ * 24, 1, 0);
            var box = ReactorBuilder.blueprint(plant).bounds();
            for (int cx = -2; cx <= 2; cx++)
                for (int cz = -1; cz <= 2; cz++)
                    level.setChunkForced((feet.getX() >> 4) + cx, (feet.getZ() >> 4) + cz, true);
            // Facing south (yaw 0): the plant stands two blocks ahead.
            int x = feet.getX() - (box.minX() + box.maxX()) / 2, z = feet.getZ() + 2 - box.minZ(), y = feet.getY() - box.minY();
            BlockPos o = new BlockPos(x, y, z);
            BoundingBox at = box.moved(x, y, z);
            for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-11, 0, -2), feet.offset(11, 18, 20))) // the test world is kept between runs
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            var source = level.getServer().createCommandSourceStack().withLevel(level).withPosition(Vec3.atBottomCenterOf(feet)).withSuppressedOutput();
            String command = "cnaadditions build " + plant.name().toLowerCase(java.util.Locale.ROOT);
            check.accept("/" + command + " builds a " + at.getXSpan() + "x" + at.getYSpan() + "x" + at.getZSpan() + " plant", run(level, source, command) > 0);
            check.accept("... and then refuses to build over it", run(level, source, command) == 0);
            origins.put(plant, o);
        }
    }

    private static int run(ServerLevel level, net.minecraft.commands.CommandSourceStack source, String command) {
        try {
            return level.getServer().getCommands().getDispatcher().execute(command, source);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            return 0;
        }
    }

    private static BlockPos port(Plant plant) {
        return switch (plant) {
            case RBMK, MAGNOX -> PonderLayouts.LOOP_PORT;
            case CANDU -> PonderLayouts.CANDU_COOLANT;
            case PWR -> new BlockPos(2, 3, 2);
            case PEBBLE_BED -> PonderLayouts.PEBBLE_COOLANT;
            case MSR -> null;
        };
    }

    private static void boil(ServerLevel level, Plant plant) {
        BlockPos at = port(plant);
        if (at == null || !(level.getBlockEntity(origins.get(plant).offset(at)) instanceof CoolantPortBlockEntity port)) return;
        var kind = port.coolant();
        if (kind == ReactorType.Coolant.NONE) return;
        if (plant == Plant.PWR) kind = ReactorType.Coolant.PRESSURISED_WATER;
        int taken = port.takeCold(Math.min(10, port.hotRoom())).getAmount();
        port.putHot(kind, taken);
        dumped.merge(plant, taken, Integer::sum);
    }

    private static void loops(ServerLevel level, BiConsumer<String, Boolean> check) {
        for (Plant plant : origins.keySet()) {
            BlockPos at = port(plant);
            if (at == null) continue;
            BlockPos o = origins.get(plant);
            CoolantPortBlockEntity port = (CoolantPortBlockEntity) level.getBlockEntity(o.offset(at));
            int radiators = 0, held = 0;
            for (BlockPos pos : ReactorBuilder.blueprint(plant).blocks.keySet())
                if (level.getBlockEntity(o.offset(pos)) instanceof EmergencyRadiatorBlockEntity r) {
                    radiators++;
                    held += r.fluidHandler().getFluidInTank(0).getAmount() + r.fluidHandler().getFluidInTank(1).getAmount();
                }
            int boiled = dumped.getOrDefault(plant, 0);
            check.accept(String.format("%s loop circulates: %d mB boiled, port %d mB cold and %d mB hot, radiator holds %d mB",
                    plant, boiled, port.coldAmount(), port.hotAmount(), held),
                    radiators == 1 && boiled > 2000 && port.coldAmount() > CoolantPortBlockEntity.CAPACITY / 2 && port.hotAmount() < 2000);
        }
    }

    private static void running(ServerLevel level, BiConsumer<String, Boolean> check) {
        Params p = CnaConfig.params();
        for (Plant plant : origins.keySet()) {
            BlockPos o = origins.get(plant);
            ReactorControllerBlockEntity c = null;
            for (BlockPos pos : ReactorBuilder.blueprint(plant).blocks.keySet())
                if (level.getBlockEntity(o.offset(pos)) instanceof ReactorControllerBlockEntity found) c = found;
            ReactorType expected = plant == Plant.MSR ? ReactorType.MOLTEN_SALT : ReactorType.valueOf(plant.name());
            check.accept(String.format("%s plant runs: %s, %s, power %.4f, trip %s, %.1f bar", plant, c.reactorType(), c.status(), c.core().power(),
                    c.core().tripReason(), c.pressure()), c.reactorType() == expected && c.status().operating && !c.core().tripped() && c.core().power() > 0);
        }
        p.msrFillRate = savedFill;
        p.msrPlugMeltSeconds = savedMelt;
        p.msrPlugFreezeSeconds = savedFreeze;
    }
}
