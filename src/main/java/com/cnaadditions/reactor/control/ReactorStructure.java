package com.cnaadditions.reactor.control;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Map;
import com.cnaadditions.msr.SaltPart;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import com.cnaadditions.coolant.CalandriaBlock;
import com.cnaadditions.coolant.CoolantPortBlock;
import com.cnaadditions.pebble.PebbleHopperBlock;
import com.cnaadditions.pebble.PebbleOutletBlock;
import com.cnaadditions.pressure.PressureVessel;
import com.cnaadditions.pressure.PressureVesselBlock;
import com.cnaadditions.pressure.PressuriserBlock;
import com.cnaadditions.pressure.ReliefValveBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.antarcticgardens.cna.content.nuclear.reactor.ReactorBlock;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlock;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;

/**
 * Every reactor part connected face-to-face: CNA's reactor blocks plus this mod's controller, control rods and
 * neutron detectors. One flood fill, cached by the controller and refreshed every few seconds.
 */
public final class ReactorStructure {
    public static final int MAX_BLOCKS = 4096;

    public final List<BlockPos> fuelRods = new ArrayList<>();
    public final List<BlockPos> controlRods = new ArrayList<>();
    public final List<BlockPos> controllers = new ArrayList<>();
    public final List<BlockPos> coolantPorts = new ArrayList<>();
    public final Set<BlockPos> graphite = new HashSet<>();
    public final Set<BlockPos> calandria = new HashSet<>();
    public final List<BlockPos> pressurisers = new ArrayList<>();
    public final List<BlockPos> reliefValves = new ArrayList<>();
    public final List<BlockPos> refuellingPorts = new ArrayList<>();
    public final List<BlockPos> pebbleHoppers = new ArrayList<>();
    public final List<BlockPos> pebbleOutlets = new ArrayList<>();
    /** Operator Override Panels standing against any part. Not parts themselves, so a panel never joins two reactors. */
    public final Set<BlockPos> overridePanels = new HashSet<>();
    /** Molten salt plant blocks, by kind. */
    public final Map<SaltPart.Kind, List<BlockPos>> salt = new EnumMap<>(SaltPart.Kind.class);
    /** Every block that can hold pressure, and whether any of them is a Pressure Vessel block. */
    public final Set<BlockPos> shell = new HashSet<>();
    public boolean hasVessel;
    private final Set<BlockPos> fuelRodSet = new HashSet<>();
    /** Chunks the reactor occupies; the reactor runs only while all of them tick. */
    public final Set<Long> chunks = new HashSet<>();
    /** A neighbouring position was in an unloaded chunk, so part of the reactor may be missing. */
    public boolean incomplete;
    public boolean truncated;

    public static boolean isPart(Block block) {
        return block instanceof ReactorBlock || block instanceof ControlRodBlock || block instanceof ReactorControllerBlock
                || block instanceof NeutronDetectorBlock || block instanceof GraphiteBlock || block instanceof CoolantPortBlock
                || block instanceof CalandriaBlock || block instanceof PressureVesselBlock || block instanceof PressuriserBlock
                || block instanceof ReliefValveBlock || block instanceof PebbleHopperBlock || block instanceof PebbleOutletBlock
                || block instanceof SaltPart;
    }

    public static ReactorStructure scan(Level level, BlockPos start) {
        ReactorStructure s = new ReactorStructure();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        if (!level.isLoaded(start) || !isPart(level.getBlockState(start).getBlock())) return s;
        seen.add(start.immutable());
        queue.add(start.immutable());
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            s.chunks.add(ChunkPos.asLong(pos));
            Block block = level.getBlockState(pos).getBlock();
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof ReactorRodBlockEntity) {
                s.fuelRods.add(pos);
                s.fuelRodSet.add(pos);
            }
            else if (block instanceof ControlRodBlock) s.controlRods.add(pos);
            else if (block instanceof ReactorControllerBlock) s.controllers.add(pos);
            else if (block instanceof CoolantPortBlock) s.coolantPorts.add(pos);
            else if (block instanceof GraphiteBlock) s.graphite.add(pos);
            else if (block instanceof CalandriaBlock) s.calandria.add(pos);
            else if (block instanceof PressureVesselBlock) s.hasVessel = true;
            else if (block instanceof PressuriserBlock) s.pressurisers.add(pos);
            else if (block instanceof ReliefValveBlock) s.reliefValves.add(pos);
            else if (block instanceof PebbleHopperBlock) s.pebbleHoppers.add(pos);
            else if (block instanceof PebbleOutletBlock) s.pebbleOutlets.add(pos);
            else if (block instanceof ReactorFuelAcceptorBlock) s.refuellingPorts.add(pos);
            else if (block instanceof SaltPart part) s.salt.computeIfAbsent(part.saltKind(), k -> new ArrayList<>()).add(pos);
            if (PressureVessel.isShell(level.getBlockState(pos))) s.shell.add(pos);
            for (Direction d : Direction.values()) {
                BlockPos next = pos.relative(d);
                if (seen.contains(next)) continue;
                if (!level.isLoaded(next)) {
                    s.incomplete = true;
                    continue;
                }
                Block neighbour = level.getBlockState(next).getBlock();
                if (neighbour instanceof OverridePanelBlock) s.overridePanels.add(next);
                if (!isPart(neighbour)) continue;
                if (seen.size() >= MAX_BLOCKS) {
                    s.truncated = true;
                    continue;
                }
                seen.add(next);
                queue.add(next);
            }
        }
        return s;
    }

    /** The salt plant blocks of a kind (empty when there are none). */
    public List<BlockPos> salt(SaltPart.Kind kind) {
        return salt.getOrDefault(kind, List.of());
    }

    /** True when this is (or tries to be) a molten salt reactor: it has a Core Vessel and no CNA fuel channels. */
    public boolean moltenSalt() {
        return fuelRods.isEmpty() && !salt(SaltPart.Kind.VESSEL_WALL).isEmpty();
    }

    /** Faces of the fuel channel at pos that touch graphite. */
    public int graphiteFaces(BlockPos pos) {
        int n = 0;
        for (Direction d : Direction.values()) if (graphite.contains(pos.relative(d))) n++;
        return n;
    }

    /** Faces of the fuel channel at pos that touch a Calandria Tank. */
    public int calandriaFaces(BlockPos pos) {
        int n = 0;
        for (Direction d : Direction.values()) if (calandria.contains(pos.relative(d))) n++;
        return n;
    }

    /** True when the fuel channel at pos runs horizontally: no other channel directly above or below it. */
    public boolean horizontal(BlockPos pos) {
        return !fuelRodSet.contains(pos.above()) && !fuelRodSet.contains(pos.below());
    }

    /** The controller in charge: the one with the lowest position, so two controllers never fight over a reactor. */
    @Nullable
    public BlockPos primaryController() {
        BlockPos best = null;
        for (BlockPos p : controllers) if (best == null || p.asLong() < best.asLong()) best = p;
        return best;
    }

    /** The controller in charge of the reactor that pos belongs to, if any. */
    @Nullable
    public static ReactorControllerBlockEntity findController(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof ReactorControllerBlockEntity self) {
            BlockPos primary = level.getBlockEntity(self.primaryPos()) instanceof ReactorControllerBlockEntity ? self.primaryPos() : pos;
            return level.getBlockEntity(primary) instanceof ReactorControllerBlockEntity c ? c : self;
        }
        BlockPos primary = scan(level, pos).primaryController();
        return primary != null && level.getBlockEntity(primary) instanceof ReactorControllerBlockEntity c ? c : null;
    }
}
