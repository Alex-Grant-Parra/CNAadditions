package com.cnaadditions.msr;

import com.cnaadditions.Registration;
import com.cnaadditions.radiation.Radiation;
import com.cnaadditions.radiation.RadiationField;
import com.cnaadditions.reactor.control.ReactorStructure;
import com.cnaadditions.reactor.physics.Params;
import com.cnaadditions.reactor.physics.ReactorCore;
import com.cnaadditions.reactor.physics.SaltLoop;
import com.simibubi.create.content.kinetics.fan.EncasedFanBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * One molten salt plant as its controller sees it: the Core Vessel (a hollow box of Core Vessel Walls, Salt Ports and
 * Control Rod Thimbles, filled with Sealed Graphite), the loop the fuel salt flows round outside it (High-Temperature Pipes, Salt
 * Pumps, Primary Heat Exchangers, Spargers, Salt Feed Ports and a Freeze Plug at its lowest point), the Drain Tanks
 * under the plug, and the Salt Heaters, Off-gas Tanks and the plug's fan that serve them.
 * <p>
 * {@link #scan} checks the build and works out its size; the other methods read the world for the salt model each tick
 * and put its results back (hot coolant salt, helium used, the plug's state, radiation).
 */
public final class MsrPlant {
    public static final int MIN_SIDE = 5, MAX_SIDE = 9;

    /** What is wrong with the build, if anything. */
    public enum Problem {
        NONE, VESSEL_SHAPE, VESSEL_SIZE, VESSEL_GAP, VESSEL_INTERIOR, THIMBLE_PLACE, NO_BOTTOM_PORT, NO_TOP_PORT, LOOP_OPEN,
        NO_PUMP, NO_EXCHANGER, NO_PLUG, PLUG_NOT_LOWEST, NO_DRAIN_TANK;

        public String key() {
            return "cnaadditions.msr_problem." + name().toLowerCase(Locale.ROOT);
        }
    }

    public Problem problem = Problem.NONE;
    @Nullable
    public BlockPos problemAt;
    /** Vessel corners (outer), interior sides, Sealed Graphite Blocks and channels. */
    public BlockPos min, max;
    public int sideX, sideY, sideZ, graphite, channels;
    public double coreVolume, loopVolume, drainCapacity;
    public final List<BlockPos> thimbles = new ArrayList<>(), pumps = new ArrayList<>(), exchangers = new ArrayList<>(), plugs = new ArrayList<>(),
            drains = new ArrayList<>(), loopHeaters = new ArrayList<>(), drainHeaters = new ArrayList<>(), spargers = new ArrayList<>(),
            offGas = new ArrayList<>(), feeds = new ArrayList<>(), processors = new ArrayList<>(), decayTanks = new ArrayList<>();
    /** Every block that holds fuel salt: the vessel shell and the loop (a leak happens where one goes missing). */
    public final Set<BlockPos> shell = new LinkedHashSet<>(), loop = new LinkedHashSet<>();
    private double coolantCarry;

    public boolean valid() {
        return problem == Problem.NONE;
    }

    public double meanSide() {
        return (sideX + sideY + sideZ) / 3.0;
    }

    /** Heat of the core per tick at 100%. */
    public double ratedHeat(double baseRodHeat, Params p) {
        return channels * baseRodHeat * p.msrHeat;
    }

    /** Where the core's middle is. */
    public BlockPos centre() {
        return min == null ? BlockPos.ZERO : new BlockPos((min.getX() + max.getX()) / 2, (min.getY() + max.getY()) / 2, (min.getZ() + max.getZ()) / 2);
    }

    // ------------------------------------------------------------------ the build

    public static MsrPlant scan(Level level, ReactorStructure s, Params p) {
        MsrPlant m = new MsrPlant();
        m.check(level, s, p);
        return m;
    }

    private void fail(Problem why, @Nullable BlockPos at) {
        problem = why;
        problemAt = at == null ? null : at.immutable();
    }

    private void check(Level level, ReactorStructure s, Params p) {
        Set<BlockPos> walls = new HashSet<>(s.salt(SaltPart.Kind.VESSEL_WALL));
        Set<BlockPos> ports = new HashSet<>(s.salt(SaltPart.Kind.SALT_PORT));
        Set<BlockPos> thimbleSet = new HashSet<>(s.salt(SaltPart.Kind.ROD_THIMBLE));
        Set<BlockPos> sealed = new HashSet<>(s.salt(SaltPart.Kind.SEALED_GRAPHITE));
        Set<BlockPos> outer = new HashSet<>(walls);
        outer.addAll(ports);
        outer.addAll(thimbleSet);
        int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
        for (BlockPos b : outer) {
            x0 = Math.min(x0, b.getX()); y0 = Math.min(y0, b.getY()); z0 = Math.min(z0, b.getZ());
            x1 = Math.max(x1, b.getX()); y1 = Math.max(y1, b.getY()); z1 = Math.max(z1, b.getZ());
        }
        if (outer.isEmpty()) {
            fail(Problem.VESSEL_SHAPE, null);
            return;
        }
        min = new BlockPos(x0, y0, z0);
        max = new BlockPos(x1, y1, z1);
        sideX = x1 - x0 - 1;
        sideY = y1 - y0 - 1;
        sideZ = z1 - z0 - 1;
        if (Math.min(sideX, Math.min(sideY, sideZ)) < MIN_SIDE || Math.max(sideX, Math.max(sideY, sideZ)) > MAX_SIDE) {
            fail(Problem.VESSEL_SIZE, null);
            return;
        }
        boolean bottomPort = false, topPort = false;
        for (BlockPos b : BlockPos.betweenClosed(min, max)) {
            boolean edge = b.getX() == x0 || b.getX() == x1 || b.getY() == y0 || b.getY() == y1 || b.getZ() == z0 || b.getZ() == z1;
            if (edge) {
                if (!outer.contains(b)) {
                    fail(Problem.VESSEL_GAP, b);
                    return;
                }
                if (thimbleSet.contains(b) && b.getY() != y1) {
                    fail(Problem.THIMBLE_PLACE, b);
                    return;
                }
                if (ports.contains(b) && b.getY() == y0) bottomPort = true;
                if (ports.contains(b) && b.getY() == y1) topPort = true;
                shell.add(b.immutable());
            } else if (!sealed.contains(b)) {
                fail(Problem.VESSEL_INTERIOR, b);
                return;
            }
        }
        graphite = sideX * sideY * sideZ;
        channels = Math.max(1, graphite / Math.max(1, p.msrGraphitePerChannel));
        coreVolume = graphite * (double) p.msrSaltPerGraphite;
        thimbles.addAll(thimbleSet);
        if (!bottomPort) {
            fail(Problem.NO_BOTTOM_PORT, null);
            return;
        }
        if (!topPort) {
            fail(Problem.NO_TOP_PORT, null);
            return;
        }

        // The loop: everything salt can flow through, reached from the ports.
        Set<BlockPos> loopKinds = new HashSet<>();
        for (SaltPart.Kind k : SaltPart.Kind.values()) if (k.loop()) loopKinds.addAll(s.salt(k));
        Set<BlockPos> reached = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        List<BlockPos> portList = new ArrayList<>(ports);
        queue.add(portList.getFirst());
        Set<BlockPos> portsReached = new HashSet<>();
        portsReached.add(portList.getFirst());
        while (!queue.isEmpty()) {
            BlockPos at = queue.poll();
            for (Direction d : Direction.values()) {
                BlockPos next = at.relative(d);
                // Salt passes a pump only from end to end.
                if (!open(level, at, d) || !open(level, next, d)) continue;
                if (loopKinds.contains(next) && reached.add(next)) queue.add(next);
                else if (ports.contains(next) && !ports.contains(at) && portsReached.add(next)) queue.add(next);
            }
        }
        for (BlockPos port : ports)
            if (!portsReached.contains(port)) {
                fail(Problem.LOOP_OPEN, port);
                return;
            }
        loop.addAll(reached);
        int lowest = Integer.MAX_VALUE;
        for (BlockPos b : reached) {
            Block block = level.getBlockState(b).getBlock();
            SaltPart.Kind k = block instanceof SaltPart part ? part.saltKind() : SaltPart.Kind.SALT_PIPE;
            switch (k) {
                case SALT_PUMP -> pumps.add(b);
                case PRIMARY_EXCHANGER -> exchangers.add(b);
                case FREEZE_PLUG -> plugs.add(b);
                case SPARGER -> spargers.add(b);
                case FEED_PORT -> feeds.add(b);
                default -> {}
            }
            if (k != SaltPart.Kind.FREEZE_PLUG) lowest = Math.min(lowest, b.getY());
            loopVolume += switch (k) {
                case SALT_PIPE -> p.msrSaltPerPipe;
                case SALT_PUMP -> p.msrSaltPerPump;
                case PRIMARY_EXCHANGER -> p.msrSaltPerExchanger;
                default -> p.msrSaltPerPart;
            };
        }
        loopVolume += ports.size() * (double) p.msrSaltPerPart;
        if (pumps.isEmpty()) {
            fail(Problem.NO_PUMP, null);
            return;
        }
        if (exchangers.isEmpty()) {
            fail(Problem.NO_EXCHANGER, null);
            return;
        }
        if (plugs.isEmpty()) {
            fail(Problem.NO_PLUG, null);
            return;
        }
        for (BlockPos plug : plugs) if (plug.getY() > Math.min(lowest, min.getY())) {
            fail(Problem.PLUG_NOT_LOWEST, plug);
            return;
        }
        // Drain Tanks: under a plug, and touching each other.
        Set<BlockPos> tankSet = new HashSet<>(s.salt(SaltPart.Kind.DRAIN_TANK));
        Set<BlockPos> drainSet = new LinkedHashSet<>();
        for (BlockPos plug : plugs) if (tankSet.contains(plug.below()) && drainSet.add(plug.below())) queue.add(plug.below());
        while (!queue.isEmpty()) {
            BlockPos at = queue.poll();
            for (Direction d : Direction.values()) if (tankSet.contains(at.relative(d)) && drainSet.add(at.relative(d))) queue.add(at.relative(d));
        }
        if (drainSet.isEmpty()) {
            fail(Problem.NO_DRAIN_TANK, plugs.getFirst().below());
            return;
        }
        drains.addAll(drainSet);
        drainCapacity = drains.size() * (double) p.msrDrainTankCapacity;
        for (BlockPos h : s.salt(SaltPart.Kind.SALT_HEATER)) {
            boolean onDrain = false, onLoop = false;
            for (Direction d : Direction.values()) {
                onDrain |= drainSet.contains(h.relative(d));
                onLoop |= reached.contains(h.relative(d));
            }
            if (onDrain) drainHeaters.add(h);
            else if (onLoop) loopHeaters.add(h);
        }
        offGas.addAll(s.salt(SaltPart.Kind.OFF_GAS_TANK));
        // Salt Processing Units beside the loop, and the Decay Tanks touching them or each other.
        for (BlockPos unit : s.salt(SaltPart.Kind.PROCESSOR))
            for (Direction d : Direction.values())
                if (reached.contains(unit.relative(d))) {
                    processors.add(unit);
                    break;
                }
        Set<BlockPos> decaySet = new HashSet<>(s.salt(SaltPart.Kind.DECAY_TANK));
        Set<BlockPos> held = new LinkedHashSet<>();
        queue.addAll(processors);
        while (!queue.isEmpty()) {
            BlockPos at = queue.poll();
            for (Direction d : Direction.values()) if (decaySet.contains(at.relative(d)) && held.add(at.relative(d))) queue.add(at.relative(d));
        }
        decayTanks.addAll(held);
    }

    /** False when the block at {@code pos} is a pump turned across the direction {@code d}. */
    private static boolean open(Level level, BlockPos pos, Direction d) {
        BlockState state = level.getBlockState(pos);
        return !(state.getBlock() instanceof SaltPumpBlock) || SaltPumpBlock.carries(state, d);
    }

    /** Salt the loop holds when full: the core and the rest. */
    public double fullVolume() {
        return coreVolume + loopVolume;
    }

    /** Loop blocks outside the vessel (for their heat capacity and heat loss). */
    public int loopBlocks() {
        return loop.size() + 2;
    }

    // ------------------------------------------------------------------ each tick: reading the world

    /**
     * What the salt model needs from the world this tick.
     *
     * @param thermal fission plus decay heat, and {@code fission} fission alone, share of full power
     */
    public SaltLoop.Inputs inputs(Level level, double thermal, double fission, boolean wantFill, boolean skim, double ratedHeat, Params p) {
        SaltLoop.Inputs in = new SaltLoop.Inputs();
        in.channels = channels;
        in.coreVolume = coreVolume;
        in.loopVolume = loopVolume;
        in.loopBlocks = loopBlocks();
        in.graphiteBlocks = graphite;
        in.drainTanks = drains.size();
        in.ratedHeat = ratedHeat;
        in.thermalPower = thermal;
        in.fissionPower = fission;
        for (BlockPos pos : pumps) if (level.getBlockEntity(pos) instanceof SaltPumpBlockEntity pump) in.pumpFlow += pump.flow();
        double perMb = p.coolantSaltHeatPerMb;
        for (BlockPos pos : exchangers)
            if (level.getBlockEntity(pos) instanceof PrimaryExchangerBlockEntity ex) {
                in.exchangerCapacity += ex.available() * perMb;
                in.exchangerForced |= ex.forced();
            }
        in.exchangerCapacity = Math.max(0, in.exchangerCapacity - coolantCarry * perMb);
        double[] loopH = heaters(level, loopHeaters, p), drainH = heaters(level, drainHeaters, p);
        in.loopHeat = loopH[0];
        in.loopHeaterMax = loopH[1];
        in.drainHeat = drainH[0];
        in.drainHeaterMax = drainH[1];
        in.fanRunning = fanRunning(level);
        in.wantFill = wantFill;
        in.helium = helium(level);
        in.meanSide = meanSide();
        in.sparging = !spargerTanks(level).isEmpty();
        for (BlockPos pos : processors) if (level.getBlockEntity(pos) instanceof SaltProcessorBlockEntity unit) in.processing += unit.capacity();
        in.paCapacity = decayTanks.size() * p.msrDecayTankCapacity;
        in.skim = skim;
        return in;
    }

    /** Heat per tick of a set of Salt Heaters, and the hottest the hottest of them can bring things to. */
    private static double[] heaters(Level level, List<BlockPos> heaters, Params p) {
        double heat = 0, max = 20;
        for (BlockPos h : heaters) {
            HeatLevel lvl = BlazeBurnerBlock.getHeatLevelOf(level.getBlockState(h.below()));
            if (lvl == HeatLevel.SEETHING) {
                heat += p.msrSuperHeaterHeat;
                max = Math.max(max, p.msrSuperHeaterMaxTemp);
            } else if (lvl == HeatLevel.KINDLED || lvl == HeatLevel.FADING) {
                heat += p.msrHeaterHeat;
                max = Math.max(max, p.msrHeaterMaxTemp);
            }
        }
        return new double[] {heat, max};
    }

    /** True when an Encased Fan beside a Freeze Plug is turning. */
    public boolean fanRunning(Level level) {
        for (BlockPos plug : plugs)
            for (Direction d : Direction.values())
                if (level.getBlockEntity(plug.relative(d)) instanceof EncasedFanBlockEntity fan && fan.getSpeed() != 0) return true;
        return false;
    }

    /** Helium in the plant's Off-gas Tanks, mB. */
    public double helium(Level level) {
        double total = 0;
        for (BlockPos pos : offGas) if (level.getBlockEntity(pos) instanceof OffGasTankBlockEntity t) total += t.helium();
        return total;
    }

    /** Spargers with helium to bubble through the salt: an Off-gas Tank beside them that holds some. */
    public List<OffGasTankBlockEntity> spargerTanks(Level level) {
        List<OffGasTankBlockEntity> tanks = new ArrayList<>();
        for (BlockPos sp : spargers)
            for (Direction d : Direction.values())
                if (level.getBlockEntity(sp.relative(d)) instanceof OffGasTankBlockEntity t && t.helium() > 0) {
                    tanks.add(t);
                    break;
                }
        return tanks;
    }

    // ------------------------------------------------------------------ each tick: writing back

    /**
     * After the salt step: the heat the Primary Heat Exchangers took becomes hot coolant salt; helium pushed salt up;
     * the Spargers swept fission gas into the Off-gas Tanks; the Freeze Plugs show their state; the core radiates.
     */
    public void apply(Level level, SaltLoop salt, ReactorCore core, boolean sparging, Params p) {
        coolantCarry += salt.exchanged() / p.coolantSaltHeatPerMb;
        int mb = (int) Math.floor(coolantCarry);
        if (mb > 0) {
            int moved = 0;
            for (BlockPos pos : exchangers)
                if (moved < mb && level.getBlockEntity(pos) instanceof PrimaryExchangerBlockEntity ex) moved += ex.heat(mb - moved);
            coolantCarry -= moved;
            coolantCarry = Math.min(coolantCarry, 1);
        }
        double gas = salt.heliumUsed();
        for (BlockPos pos : offGas)
            if (gas > 0 && level.getBlockEntity(pos) instanceof OffGasTankBlockEntity t) {
                double take = Math.min(gas, t.helium());
                if (t.useHelium(take)) gas -= take;
            }
        if (sparging) {
            List<OffGasTankBlockEntity> tanks = spargerTanks(level);
            for (OffGasTankBlockEntity t : tanks) {
                t.useHelium(p.msrSpargerHeliumPerHour / 72_000);
                t.addGas(core.power() * channels * 0.01 / tanks.size());
                t.addTritium(core.power() * channels * p.msrTritiumCiPerChannelHour / 72_000 / tanks.size());
            }
        }
        // What the processing took out goes to the units, each in step with its speed.
        double working = 0;
        List<SaltProcessorBlockEntity> units = new ArrayList<>();
        for (BlockPos pos : processors)
            if (level.getBlockEntity(pos) instanceof SaltProcessorBlockEntity unit && unit.capacity() > 0) {
                units.add(unit);
                working += unit.capacity();
            }
        if (salt.filled() && salt.flow() > 0.05)
            for (SaltProcessorBlockEntity unit : units) {
                double share = unit.capacity() / working;
                unit.treat(salt.removedProducts() * share, salt.skimmedSeed() * share, salt.skimmedU233() * share);
            }
        boolean melted = salt.plug() > 0.5, drain = salt.drainDemand();
        for (BlockPos pos : plugs) {
            BlockState st = level.getBlockState(pos);
            if (st.getBlock() instanceof FreezePlugBlock && (st.getValue(FreezePlugBlock.MELTED) != melted || st.getValue(FreezePlugBlock.DRAIN) != drain))
                level.setBlock(pos, st.setValue(FreezePlugBlock.MELTED, melted).setValue(FreezePlugBlock.DRAIN, drain), 3);
        }
        if (level instanceof ServerLevel server && level.getGameTime() % 20 == 0) {
            // The fuel is in the salt: the core radiates with its power, and the loop's pumps and exchangers with the
            // salt flowing through them (delayed neutrons and short-lived fission products).
            double out = salt.inLoop() > 0 ? core.thermalPower() : 0;
            double tank = salt.salt() > salt.inLoop() ? core.decayHeat() : 0;
            Radiation.emit(server, centre(), RadiationField.channelStrength(out) * Math.sqrt(channels), 60);
            for (BlockPos pos : pumps) Radiation.emit(server, pos, RadiationField.channelStrength(out) * 0.5, 60);
            for (BlockPos pos : exchangers) Radiation.emit(server, pos, RadiationField.channelStrength(out) * 0.5, 60);
            if (!drains.isEmpty()) Radiation.emit(server, drains.getFirst(), RadiationField.channelStrength(tank) * Math.sqrt(channels), 60);
        }
    }

    /** A block that held fuel salt and is gone (broken, or blown away), or null. */
    @Nullable
    public BlockPos missingPart(Level level) {
        for (BlockPos pos : loop) if (!(level.getBlockState(pos).getBlock() instanceof SaltPart)) return pos;
        for (BlockPos pos : shell) if (!(level.getBlockState(pos).getBlock() instanceof SaltPart)) return pos;
        return null;
    }

    /** Puts the spilled salt down as Frozen Fuel Salt blocks around a hole, on the first free places found. */
    public static int spill(Level level, BlockPos hole, SaltContent lost) {
        // A block for every 4 buckets, up to 16, and at least one for any spill: they share out all that was lost.
        int blocks = lost.mb() <= 0 ? 0 : (int) Math.clamp(Math.round(lost.mb() / 4000), 1, 16);
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        queue.add(hole);
        seen.add(hole);
        List<BlockPos> floors = new ArrayList<>();
        int placed = 0;
        while (!queue.isEmpty() && placed < blocks && seen.size() < 512) {
            BlockPos at = queue.poll();
            BlockState st = level.getBlockState(at);
            if (st.isAir() || st.canBeReplaced()) {
                // Salt runs down: put it on the floor under this place.
                BlockPos floor = at;
                while (floor.getY() > level.getMinBuildHeight() && floor.getY() > at.getY() - 8 && level.getBlockState(floor.below()).canBeReplaced()) floor = floor.below();
                if (level.getBlockState(floor).canBeReplaced()) {
                    level.setBlockAndUpdate(floor, Registration.FROZEN_FUEL_SALT.get().defaultBlockState());
                    floors.add(floor);
                    placed++;
                }
            }
            for (Direction d : Direction.values()) {
                BlockPos next = at.relative(d);
                if (seen.add(next) && (level.getBlockState(next).canBeReplaced() || next.equals(hole))) queue.add(next);
            }
        }
        for (BlockPos pos : floors)
            if (level.getBlockEntity(pos) instanceof FrozenSaltBlockEntity be) be.setContent(lost.split(floors.size()));
        return placed;
    }
}
