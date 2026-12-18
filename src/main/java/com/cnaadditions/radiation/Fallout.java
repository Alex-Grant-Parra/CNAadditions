package com.cnaadditions.radiation;

import com.cnaadditions.CnaConfig;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Fallout from reactor explosions: a contamination level per chunk, in mSv/s at ground level in the open, that halves
 * every {@link com.cnaadditions.reactor.physics.Params#falloutHalfLifeDays} game days. It adds to the radiation field
 * for anything standing in the chunk; a roof overhead cuts it to a tenth.
 */
public final class Fallout extends SavedData {
    private static final String NAME = "cnaadditions_fallout";
    private static final long DAY = 24000;

    /** Chunk -> {level at the time, game time}. */
    private final Map<Long, double[]> chunks = new HashMap<>();

    public static Fallout get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Fallout::new, Fallout::load, null), NAME);
    }

    /** Spreads fallout around pos: peak mSv/s at the centre chunk, falling off linearly to nothing past radius chunks. */
    public void deposit(ServerLevel level, BlockPos pos, double peak, int radius) {
        long now = level.getGameTime();
        ChunkPos centre = new ChunkPos(pos);
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d > radius) continue;
            double add = peak * (1 - d / (radius + 1));
            long key = ChunkPos.asLong(centre.x + dx, centre.z + dz);
            double[] c = chunks.computeIfAbsent(key, k -> new double[] {0, now});
            c[0] = current(c, now) + add;
            c[1] = now;
        }
        setDirty();
    }

    /** Contamination of the chunk at pos now, mSv/s in the open. */
    public double level(ServerLevel level, BlockPos pos) {
        double[] c = chunks.get(ChunkPos.asLong(pos));
        return c == null ? 0 : current(c, level.getGameTime());
    }

    public boolean isEmpty() {
        return chunks.isEmpty();
    }

    /** Removes all fallout, as for a test that must leave the world clean. */
    public void clear() {
        if (!chunks.isEmpty()) setDirty();
        chunks.clear();
    }

    /** Drops chunks whose fallout has decayed away. */
    public void prune(ServerLevel level) {
        long now = level.getGameTime();
        if (chunks.values().removeIf(c -> current(c, now) < 1e-4)) setDirty();
    }

    private static double current(double[] c, long now) {
        double halfLife = Math.max(0.01, CnaConfig.params().falloutHalfLifeDays) * DAY;
        return c[0] * Math.pow(0.5, (now - c[1]) / halfLife);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        chunks.forEach((key, c) -> {
            CompoundTag e = new CompoundTag();
            e.putLong("Chunk", key);
            e.putDouble("Level", c[0]);
            e.putLong("Time", (long) c[1]);
            list.add(e);
        });
        tag.put("Chunks", list);
        return tag;
    }

    private static Fallout load(CompoundTag tag, HolderLookup.Provider registries) {
        Fallout f = new Fallout();
        for (Tag t : tag.getList("Chunks", Tag.TAG_COMPOUND)) {
            CompoundTag e = (CompoundTag) t;
            f.chunks.put(e.getLong("Chunk"), new double[] {e.getDouble("Level"), e.getLong("Time")});
        }
        return f;
    }
}
