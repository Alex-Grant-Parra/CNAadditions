package com.cnaadditions.selftest;

import java.util.Arrays;
import com.cnaadditions.reactor.physics.ReactorType;
import com.cnaadditions.reactor.ReactorStatusDisplaySource;
import com.cnaadditions.reactor.ReactorDisplayOptions;
import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.fuel.FuelAssemblyItem;
import com.cnaadditions.fuel.FuelChannel;
import com.cnaadditions.reactor.ReactorDisplaySources;
import com.cnaadditions.reactor.control.ControlRodBlockEntity;
import com.cnaadditions.reactor.control.ControlledRod;
import com.cnaadditions.reactor.control.NeutronDetectorBlockEntity;
import com.cnaadditions.reactor.control.ReactorControllerBlock;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.cnaadditions.reactor.control.ReactorReadout;
import com.cnaadditions.reactor.control.ReactorStructure;
import com.cnaadditions.reactor.physics.OverrideMode;
import com.cnaadditions.reactor.physics.Params;
import com.cnaadditions.reactor.physics.ReactorCore;
import com.cnaadditions.reactor.physics.TripReason;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;

/**
 * In-world checks of the Reactor Controller, run from {@link SelfTest}. Builds, seen from above (y = 0..1):
 * <pre>
 *   x: -1  0  1  2  3
 *   z0     R  R  R        R = CNA reactor rod, 2 tall
 *   z1  K  R  B  R  K2    B = boron carbide control rod, 2 tall; K, K2 = controllers
 *   z2     R  R  R
 * </pre>
 * plus a neutron detector north of the middle column and a lone CNA rod far away (no controller).
 */
final class ControllerSelfTest {
    private static final int FUEL = 100_000;
    private static BlockPos o;
    private static final List<BlockPos> fuelRods = new ArrayList<>();
    private static BlockPos lone, controllerA, controllerB, detector;
    private static ReactorControllerBlockEntity primary;
    private static int fuelAtBreak;

    private ControllerSelfTest() {}

    static void tick(ServerLevel level, int tick, BlockPos origin, BiConsumer<String, Boolean> check) {
        switch (tick) {
            case 20 -> build(level, origin);
            case 100 -> checkRunning(level, check);
            case 101 -> {
                // Take the rival controller away again, then SCRAM by redstone.
                BlockPos secondary = primary.getBlockPos().equals(controllerA) ? controllerB : controllerA;
                level.setBlock(secondary, Blocks.AIR.defaultBlockState(), 3);
                level.setBlock(scramPos(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            }
            case 105 -> check.accept("redstone on the controller's side trips it: " + primary.core().tripReason(),
                    primary.status() == ReactorControllerBlockEntity.Status.TRIPPED && primary.core().tripReason() == TripReason.MANUAL);
            case 106 -> {
                ControlRodBlockEntity rod = controlRod(level, 0);
                check.accept("control rods are dropping in: " + rod.drive(), rod.drive() == ControlRodBlockEntity.Drive.SCRAM);
            }
            case 110 -> {
                // An Override Panel on top of a fuel channel, nowhere near a controller.
                level.setBlock(panelPos(), Registration.OPERATOR_OVERRIDE_PANEL.get().defaultBlockState(), 3);
                level.setBlock(panelPos().above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            }
            case 160 -> {
                ScrollValueBehaviour target = primary.getBehaviour(ScrollValueBehaviour.TYPE);
                target.setValue(130);
                check.accept("a panel against any reactor block switches its override on: " + primary.overrides() + ", target " + target.getValue(),
                        primary.overrides().contains(OverrideMode.OVERPOWER) && target.getValue() == 130);
                level.setBlock(panelPos().above(), Blocks.AIR.defaultBlockState(), 3);
            }
            case 163 -> {
                ScrollValueBehaviour target = primary.getBehaviour(ScrollValueBehaviour.TYPE);
                int after = target.getValue();
                target.setValue(130);
                check.accept("with Overpower off the front panel drops to 100 and stops there: " + after + ", then " + target.getValue(),
                        primary.overrides().isEmpty() && after == 100 && target.getValue() == 100);
                level.setBlock(panelPos(), Blocks.AIR.defaultBlockState(), 3);
            }
            case 175 -> {
                double in = Math.min(controlRod(level, 0).insertion(), controlRod(level, 1).insertion());
                check.accept("boron carbide rods fully in within 3.5 s of SCRAM: " + in, in >= 0.999);
                check.accept("trip reset is refused while the SCRAM signal is on: " + primary.interact(false).getString(),
                        primary.core().tripped());
                level.setBlock(scramPos(), Blocks.AIR.defaultBlockState(), 3);
            }
            case 180 -> {
                String reply = primary.interact(false).getString();
                check.accept("trip reset by right-click once the signal is off: " + reply, !primary.core().tripped());
            }
            case 185 -> {
                fuelAtBreak = rod(level, fuelRods.getFirst()).fuel;
                level.setBlock(primary.getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
            }
            case 205 -> {
                ReactorRodBlockEntity rod = rod(level, fuelRods.getFirst());
                check.accept("breaking the controller hands rods back to CNA: owner " + ((ControlledRod) rod).cnaadditions$getController(),
                        ((ControlledRod) rod).cnaadditions$getController() == null);
                int burnt = fuelAtBreak - rod.fuel;
                check.accept("... which burn fuel at CNA's rate again: " + burnt + " ticks of fuel in 20 ticks", burnt >= 18);
            }
            default -> {}
        }
    }

    private static void build(ServerLevel level, BlockPos origin) {
        o = origin;
        for (int cx = -1; cx <= 1; cx++)
            for (int cz = -1; cz <= 1; cz++)
                level.setChunkForced((o.getX() >> 4) + cx, (o.getZ() >> 4) + cz, true);
        for (int x = -3; x <= 12; x++)
            for (int y = -1; y <= 4; y++)
                for (int z = -3; z <= 12; z++)
                    level.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
        Block rodBlock = cna("reactor_rod");
        fuelRods.clear();
        for (int x = 0; x <= 2; x++)
            for (int z = 0; z <= 2; z++)
                for (int y = 0; y <= 1; y++) {
                    BlockPos pos = o.offset(x, y, z);
                    if (x == 1 && z == 1) {
                        level.setBlock(pos, Registration.BORON_CARBIDE_CONTROL_ROD.get().defaultBlockState(), 3);
                        continue;
                    }
                    level.setBlock(pos, rodBlock.defaultBlockState(), 3);
                    rod(level, pos).fuel = FUEL;
                    fuelRods.add(pos);
                }
        controllerA = o.offset(-1, 0, 1);
        controllerB = o.offset(3, 0, 1);
        level.setBlock(controllerA, Registration.REACTOR_CONTROLLER.get().defaultBlockState().setValue(ReactorControllerBlock.FACING, Direction.WEST), 3);
        level.setBlock(controllerB, Registration.REACTOR_CONTROLLER.get().defaultBlockState().setValue(ReactorControllerBlock.FACING, Direction.EAST), 3);
        detector = o.offset(1, 0, -1);
        level.setBlock(detector, Registration.NEUTRON_DETECTOR.get().defaultBlockState(), 3);
        if (level.getBlockEntity(detector) instanceof NeutronDetectorBlockEntity d)
            d.getBehaviour(ScrollValueBehaviour.TYPE).setValue(NeutronDetectorBlockEntity.Mode.LOG_POWER.ordinal());
        lone = o.offset(10, 0, 10);
        level.setBlock(lone, rodBlock.defaultBlockState(), 3);
        rod(level, lone).fuel = 1000;
    }

    private static void checkRunning(ServerLevel level, BiConsumer<String, Boolean> check) {
        ReactorControllerBlockEntity a = (ReactorControllerBlockEntity) level.getBlockEntity(controllerA);
        ReactorControllerBlockEntity b = (ReactorControllerBlockEntity) level.getBlockEntity(controllerB);
        boolean aSecondary = a.status() == ReactorControllerBlockEntity.Status.SECONDARY;
        boolean bSecondary = b.status() == ReactorControllerBlockEntity.Status.SECONDARY;
        check.accept("two controllers on one reactor: exactly one in charge (" + a.status() + ", " + b.status() + ")", aSecondary != bSecondary);
        primary = aSecondary ? b : a;
        check.accept("controller takes the reactor: " + primary.status(), primary.status() == ReactorControllerBlockEntity.Status.STARTING
                || primary.status() == ReactorControllerBlockEntity.Status.SHUT_DOWN);

        int owned = 0, minFuel = Integer.MAX_VALUE;
        for (BlockPos pos : fuelRods) {
            ReactorRodBlockEntity rod = rod(level, pos);
            if (primary.getBlockPos().equals(((ControlledRod) rod).cnaadditions$getController())) owned++;
            minFuel = Math.min(minFuel, rod.fuel);
        }
        check.accept("controller owns all 16 fuel rods: " + owned, owned == 16);
        check.accept("controlled rods do not burn fuel at CNA's fixed rate at low power: " + (FUEL - minFuel) + " ticks used",
                FUEL - minFuel <= 2);
        check.accept("a rod with no controller keeps CNA's behaviour: fuel 1000 -> " + rod(level, lone).fuel, rod(level, lone).fuel <= 1000 - 50);

        ControlRodBlockEntity cr = controlRod(level, 0);
        check.accept(String.format("regulator withdraws the control rods for start-up: %s, %.0f%% in", cr.drive(), cr.insertion() * 100),
                cr.drive() == ControlRodBlockEntity.Drive.AUTOMATIC && cr.insertion() < 0.95);
        // All rods in, with the fuel actually loaded: 16 legacy assemblies, two boron carbide rods of full worth.
        Params p = CnaConfig.params();
        double kSum = 0;
        for (BlockPos pos : fuelRods) kSum += p.legacyK(((FuelChannel) rod(level, pos)).cnaadditions$burnup());
        double allIn = ReactorCore.fuelReactivity(16, kSum, p) - 2 * p.boronWorth;
        check.accept(String.format("start-up approach: reactivity %.2f $ is above the all-rods-in %.2f $",
                        primary.core().reactivity() / p.beta, allIn / p.beta),
                primary.core().reactivity() > allIn + 0.005 && primary.core().power() >= 1e-5);

        NeutronDetectorBlockEntity d = (NeutronDetectorBlockEntity) level.getBlockEntity(detector);
        int analog = level.getBlockState(detector).getAnalogOutputSignal(level, detector);
        check.accept("neutron detector (log range) gives a comparator signal: " + analog, analog > 0 && analog == d.signal());
        check.accept("detector never powers neighbours directly", level.getBlockState(detector).getSignal(level, detector, Direction.UP) == 0);

        ReactorControllerBlockEntity found = ReactorStructure.findController(level, fuelRods.get(3));
        check.accept("a Display Link on any reactor block finds the controller", found == primary);
        List<DisplaySource> sources = DisplaySource.getAll(level, fuelRods.get(3));
        check.accept("every reactor part offers all three reactor display sources", BuiltInRegistries.BLOCK.stream()
                .filter(ReactorStructure::isPart)
                .allMatch(part -> DisplaySource.BY_BLOCK.get(part).containsAll(List.of(ReactorDisplaySources.MAP.get(),
                        ReactorDisplaySources.STATUS.get(), ReactorDisplaySources.CONTROL.get()))));
        check.accept("reactor blocks offer the controller display source", sources.contains(ReactorDisplaySources.CONTROL.get()));
        check.accept("controller offers all three reactor sources",
                DisplaySource.getAll(level, primary.getBlockPos()).containsAll(List.of(ReactorDisplaySources.MAP.get(),
                        ReactorDisplaySources.STATUS.get(), ReactorDisplaySources.CONTROL.get())));
        check.accept("a CANDU lists moderator readings but no salt or pressure vessel ones", listed(ReactorType.CANDU,
                ReactorReadout.Stat.MODERATOR, ReactorReadout.Stat.TRITIUM, ReactorReadout.Stat.STEAM_VOID)
                && unlisted(ReactorType.CANDU, ReactorReadout.Stat.SALT_LOOP, ReactorReadout.Stat.SALT_TEMPERATURE,
                        ReactorReadout.Stat.LOOP_PRESSURE, ReactorReadout.Stat.OUTAGE, ReactorReadout.Stat.ORM));
        check.accept("a molten salt reactor lists salt readings but none about fuel channels or coolant ports",
                listed(ReactorType.MOLTEN_SALT, ReactorReadout.Stat.SALT_LOOP, ReactorReadout.Stat.SALT_TEMPERATURE, ReactorReadout.Stat.POWER)
                        && unlisted(ReactorType.MOLTEN_SALT, ReactorReadout.Stat.FUELLED_RODS, ReactorReadout.Stat.COOLANT_FLOW,
                                ReactorReadout.Stat.HYDROGEN, ReactorReadout.Stat.MODERATOR));
        check.accept("a PWR lists its pressure and outage, and only a vent-cooled core lists vent heat",
                listed(ReactorType.PWR, ReactorReadout.Stat.LOOP_PRESSURE, ReactorReadout.Stat.OUTAGE)
                        && ReactorDisplayOptions.applies(ReactorStatusDisplaySource.Stat.VENT_HEAT, ReactorType.UNCLASSIFIED)
                        && !ReactorDisplayOptions.applies(ReactorStatusDisplaySource.Stat.VENT_HEAT, ReactorType.PWR));
        double burnup = primary.readout().getDouble("Burnup");
        check.accept(String.format("controller reads the legacy assemblies made from the rods' old fuel: %d fuelled, mean burnup %.1f%%",
                        primary.readout().getInt("Fuelled"), burnup * 100),
                primary.readout().getInt("Fuelled") == 16 && burnup > 0.70 && burnup < 0.72);
        check.accept("a core without graphite stays Unclassified, cooled by vents: " + primary.reactorType(),
                primary.reactorType() == com.cnaadditions.reactor.physics.ReactorType.UNCLASSIFIED);
        String status = new ReactorReadout(primary.readout(), primary.autoRestart()).value(ReactorReadout.Stat.STATUS).getString();
        check.accept("status readout: " + status, status.equals("cnaadditions.status.starting") || status.contains("Raising"));
    }

    private static BlockPos panelPos() {
        return o.offset(0, 2, 0);
    }

    private static BlockPos scramPos() {
        Direction facing = primary.getBlockState().getValue(ReactorControllerBlock.FACING);
        return primary.getBlockPos().relative(facing.getClockWise());
    }

    private static ControlRodBlockEntity controlRod(ServerLevel level, int y) {
        return (ControlRodBlockEntity) level.getBlockEntity(o.offset(1, y, 1));
    }

    private static ReactorRodBlockEntity rod(ServerLevel level, BlockPos pos) {
        return (ReactorRodBlockEntity) level.getBlockEntity(pos);
    }

    private static Block cna(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create_new_age", id));
    }

    private static boolean listed(ReactorType type, ReactorReadout.Stat... stats) {
        return Arrays.stream(stats).allMatch(s -> ReactorDisplayOptions.applies(s, type, false));
    }

    private static boolean unlisted(ReactorType type, ReactorReadout.Stat... stats) {
        return Arrays.stream(stats).noneMatch(s -> ReactorDisplayOptions.applies(s, type, false));
    }
}
