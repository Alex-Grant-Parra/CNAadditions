package com.cnaadditions.reactor.control;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * A large explosion that does not stall the server. Vanilla's explosion still traces its rays, hurts and pushes
 * entities, and plays its sound and particles, but the blocks it would break are only recorded. They are then
 * removed a few hundred a tick, nearest first, with no item drops; whatever comes after (debris landing) runs once
 * the crater is finished. A blast still in progress when the server stops is not resumed.
 */
public final class Blast {
    private static final Map<ResourceKey<Level>, ArrayDeque<Job>> JOBS = new HashMap<>();

    private Blast() {}

    /**
     * Sets off a blast. {@code breaks} says which of the blocks the rays reach may go (null: none); {@code after} runs
     * once they are gone (at once if none). Returns how many blocks were queued.
     */
    public static int detonate(ServerLevel level, Vec3 at, float radius, Predicate<BlockPos> breaks, Runnable after) {
        Set<BlockPos> reached = new HashSet<>();
        ExplosionDamageCalculator capture = new ExplosionDamageCalculator() {
            @Override
            public boolean shouldBlockExplode(Explosion explosion, BlockGetter getter, BlockPos pos, BlockState state, float power) {
                if (!state.isAir() && state.getDestroySpeed(getter, pos) >= 0) reached.add(pos.immutable());
                return false; // vanilla breaks nothing; the queue does it
            }
        };
        // BLOCK interaction only so clients show the large explosion; nothing is broken by vanilla.
        level.explode(null, null, capture, at.x, at.y, at.z, radius, false, Level.ExplosionInteraction.BLOCK);
        List<BlockPos> blocks = new ArrayList<>();
        if (breaks != null) for (BlockPos pos : reached) if (breaks.test(pos)) blocks.add(pos);
        if (blocks.isEmpty()) {
            if (after != null) after.run();
            return 0;
        }
        blocks.sort(Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(at)));
        JOBS.computeIfAbsent(level.dimension(), k -> new ArrayDeque<>()).add(new Job(blocks, after));
        return blocks.size();
    }

    /** Blocks still waiting to be removed in a level. */
    public static int pending(ServerLevel level) {
        ArrayDeque<Job> jobs = JOBS.get(level.dimension());
        if (jobs == null) return 0;
        int n = 0;
        for (Job j : jobs) n += j.blocks.size() - j.next;
        return n;
    }

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        ArrayDeque<Job> jobs = JOBS.get(level.dimension());
        if (jobs == null || jobs.isEmpty()) return;
        int budget = Math.max(1, com.cnaadditions.CnaConfig.params().blastBlocksPerTick);
        while (budget > 0 && !jobs.isEmpty()) {
            Job job = jobs.peek();
            while (budget > 0 && job.next < job.blocks.size()) {
                BlockPos pos = job.blocks.get(job.next++);
                budget--;
                if (!level.isLoaded(pos)) continue;
                BlockState state = level.getBlockState(pos);
                if (state.isAir() || state.getDestroySpeed(level, pos) < 0) continue;
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
            if (job.next >= job.blocks.size()) {
                jobs.poll();
                if (job.after != null) job.after.run();
            }
        }
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        JOBS.clear();
    }

    private static final class Job {
        final List<BlockPos> blocks;
        final Runnable after;
        int next;

        Job(List<BlockPos> blocks, Runnable after) {
            this.blocks = blocks;
            this.after = after;
        }
    }
}
