package com.cnaadditions.radiation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * The radiation field, worked out every {@value #PULSE} ticks for each level.
 * <p>
 * Sources:
 * <ul>
 *   <li>fuel channels, which report their own strength from the reactor's power and decay heat ({@link Radiation#emit});</li>
 *   <li>radioactive placed blocks (corium, waste blocks, depleted uranium), radioactive items and fluids in containers and
 *       tanks, dropped items, and what living entities carry. These are found near players only: radiation far from
 *       anyone needs no working out, and mobs there are left alone, as are entities in unloaded chunks.</li>
 * </ul>
 * Each source reaches every living entity within its range; the rate there is its strength over the squared distance,
 * halved for every half-value layer of blocks on the straight line between them. Armour then takes its share, and what
 * is left adds to the entity's dose. Placed blocks are gathered into 4-block cells, so a waste store of hundreds of
 * blocks is a handful of sources.
 */
public final class RadiationField {
    public static final int PULSE = 40;
    public static final double SECONDS = PULSE / 20.0;
    /** How far around each player containers, items and blocks are looked for. */
    private static final int SCAN = 32;
    /** Positions treated like players for finding sources: for tests and for anything that should be watched without one. */
    private static final Map<ServerLevel, Set<BlockPos>> OBSERVERS = new WeakHashMap<>();

    private record Source(Vec3 pos, double strength, Entity exclude) {}

    private RadiationField() {}

    public static void addObserver(ServerLevel level, BlockPos pos) {
        OBSERVERS.computeIfAbsent(level, l -> new HashSet<>()).add(pos.immutable());
    }

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % PULSE != 0) return;
        if (!Radiation.params().enabled) return;
        pulse(level);
    }

    /** One pulse: every source gives its dose, then every dosed entity recovers a little and feels its stage. */
    public static void pulse(ServerLevel level) {
        List<Source> sources = new ArrayList<>();
        Radiation.emitters(level).forEach((pos, e) -> sources.add(new Source(Vec3.atCenterOf(pos), e.strength(), null)));
        List<Vec3> observers = new ArrayList<>();
        for (Player p : level.players()) if (!p.isSpectator()) observers.add(p.position());
        for (BlockPos pos : OBSERVERS.getOrDefault(level, Collections.emptySet())) observers.add(Vec3.atCenterOf(pos));
        if (!observers.isEmpty()) gather(level, observers, sources);

        Set<LivingEntity> touched = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Source s : sources) irradiate(level, s, touched);
        falloutDose(level, touched);
        for (Entity e : level.getAllEntities()) {
            if (e instanceof LivingEntity living && (touched.contains(living) || living.hasData(RadiationContent.DOSE))) settle(living);
        }
    }

    // ------------------------------------------------------------------ finding sources

    private static void gather(ServerLevel level, List<Vec3> observers, List<Source> sources) {
        Set<Long> chunks = new HashSet<>();
        int minSection = Integer.MAX_VALUE, maxSection = Integer.MIN_VALUE;
        for (Vec3 o : observers) {
            int cx = SectionPos.blockToSectionCoord(o.x), cz = SectionPos.blockToSectionCoord(o.z), r = SCAN >> 4;
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) chunks.add(ChunkPos.asLong(cx + dx, cz + dz));
            minSection = Math.min(minSection, SectionPos.blockToSectionCoord(o.y - SCAN));
            maxSection = Math.max(maxSection, SectionPos.blockToSectionCoord(o.y + SCAN));
        }
        Map<Long, double[]> cells = new HashMap<>(); // 4-block cell -> {strength, weighted x, y, z}
        Set<Object> seenHandlers = Collections.newSetFromMap(new IdentityHashMap<>());
        for (long key : chunks) {
            int cx = ChunkPos.getX(key), cz = ChunkPos.getZ(key);
            if (!level.hasChunk(cx, cz)) continue;
            LevelChunk chunk = level.getChunk(cx, cz);
            scanBlocks(level, chunk, minSection, maxSection, cells);
            for (BlockEntity be : new ArrayList<>(chunk.getBlockEntities().values())) scanContainer(level, be, seenHandlers, cells);
        }
        cells.values().forEach(c -> sources.add(new Source(new Vec3(c[1] / c[0], c[2] / c[0], c[3] / c[0]), c[0], null)));

        Set<Entity> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Vec3 o : observers) {
            for (Entity e : level.getEntities((Entity) null, new AABB(o, o).inflate(SCAN), x -> x instanceof ItemEntity || x instanceof LivingEntity)) {
                if (!seen.add(e)) continue;
                double s = e instanceof ItemEntity item ? Radiation.stackStrength(item.getItem()) : carried((LivingEntity) e);
                if (s > 0) sources.add(new Source(e.position().add(0, e.getBbHeight() / 2, 0), s, e instanceof ItemEntity ? null : e));
                if (s > 0 && e instanceof LivingEntity carrier) dose(carrier, s); // what it carries, at arm's length
            }
        }
    }

    private static void scanBlocks(ServerLevel level, LevelChunk chunk, int minSection, int maxSection, Map<Long, double[]> cells) {
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            int sy = chunk.getSectionYFromSectionIndex(i);
            LevelChunkSection section = sections[i];
            if (sy < minSection || sy > maxSection || section.hasOnlyAir() || !section.maybeHas(Radiation::isRadioactive)) continue;
            int bx = chunk.getPos().getMinBlockX(), by = SectionPos.sectionToBlockCoord(sy), bz = chunk.getPos().getMinBlockZ();
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                BlockState state = section.getBlockState(x, y, z);
                double s = Radiation.blockStrength(state.getBlock());
                if (s > 0) addToCell(cells, bx + x + 0.5, by + y + 0.5, bz + z + 0.5, s * Radiation.params().strength);
            }
        }
    }

    private static void scanContainer(ServerLevel level, BlockEntity be, Set<Object> seen, Map<Long, double[]> cells) {
        BlockPos pos = be.getBlockPos();
        if (be.isRemoved()) return;
        double s = 0;
        IItemHandler items = storage(level, Capabilities.ItemHandler.BLOCK, be);
        if (items != null && seen.add(items)) for (int i = 0; i < items.getSlots(); i++) s += Radiation.stackStrength(items.getStackInSlot(i));
        IFluidHandler fluids = storage(level, Capabilities.FluidHandler.BLOCK, be);
        if (fluids != null && seen.add(fluids)) for (int i = 0; i < fluids.getTanks(); i++) s += Radiation.fluidStrength(fluids.getFluidInTank(i));
        if (s > 0) addToCell(cells, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, s);
    }

    /**
     * A block's storage seen from no particular side, or null if it has none. Some mods' blocks assume a side is always
     * given and throw without one (TFMG's Blast Stove does); those are skipped rather than taking the server down.
     */
    private static <T> T storage(ServerLevel level, BlockCapability<T, Direction> capability, BlockEntity be) {
        try {
            return level.getCapability(capability, be.getBlockPos(), be.getBlockState(), be, null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void addToCell(Map<Long, double[]> cells, double x, double y, double z, double s) {
        long key = BlockPos.asLong((int) Math.floor(x) >> 2, (int) Math.floor(y) >> 2, (int) Math.floor(z) >> 2);
        double[] c = cells.computeIfAbsent(key, k -> new double[4]);
        c[0] += s;
        c[1] += x * s;
        c[2] += y * s;
        c[3] += z * s;
    }

    /** What a living entity carries: a player's whole inventory, anything else's hands and armour. */
    public static double carried(LivingEntity entity) {
        double s = 0;
        if (entity instanceof Player p) {
            var inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) s += Radiation.stackStrength(inv.getItem(i));
            s += Radiation.stackStrength(p.containerMenu.getCarried());
        } else {
            for (ItemStack stack : entity.getAllSlots()) s += Radiation.stackStrength(stack);
        }
        return s;
    }

    // ------------------------------------------------------------------ dose

    private static void irradiate(ServerLevel level, Source s, Set<LivingEntity> touched) {
        double range = Radiation.range(s.strength);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(s.pos, s.pos).inflate(range), RadiationField::canTakeDose)) {
            if (e == s.exclude) continue;
            Vec3 target = e.getEyePosition();
            double d2 = Math.max(1, target.distanceToSqr(s.pos));
            double rate = s.strength / d2;
            if (rate < Radiation.CUTOFF * 0.1) continue;
            rate *= transmission(level, s.pos, target);
            if (rate < 1e-6) continue;
            dose(e, rate);
            touched.add(e);
        }
    }

    /** Fallout in the chunk an entity stands in doses it; a roof overhead cuts it to a tenth. */
    private static void falloutDose(ServerLevel level, Set<LivingEntity> touched) {
        Fallout fallout = Fallout.get(level);
        if (fallout.isEmpty()) return;
        if (level.getGameTime() % (PULSE * 50) == 0) fallout.prune(level);
        for (Entity e : level.getAllEntities()) {
            if (!(e instanceof LivingEntity living) || !canTakeDose(living)) continue;
            double rate = fallout.level(level, living.blockPosition()) * Radiation.params().strength;
            if (rate < 1e-4) continue;
            if (!level.canSeeSky(living.blockPosition().above())) rate *= 0.1;
            dose(living, rate);
            touched.add(living);
        }
    }

    public static boolean canTakeDose(LivingEntity e) {
        if (!e.isAlive() || e instanceof ArmorStand) return false;
        if (e instanceof Player p) return !p.isSpectator();
        return Radiation.params().affectsMobs;
    }

    /**
     * True when none of the radiation around an entity reaches it, whatever the reason: radiation is turned off, it is
     * in creative or spectator mode or otherwise invulnerable, or its armour stops all of it.
     */
    public static boolean isImmune(LivingEntity e) {
        if (!Radiation.params().enabled || e.isInvulnerable()) return true;
        if (e instanceof Player p && (p.isCreative() || p.isSpectator() || p.getAbilities().invulnerable)) return true;
        return Radiation.protection(e) >= 1 - 1e-9;
    }

    /** Adds one pulse of exposure at the given rate (mSv/s, before armour). */
    public static void dose(LivingEntity e, double rate) {
        if (!canTakeDose(e)) return;
        RadiationDose d = e.getData(RadiationContent.DOSE);
        d.pulseAmbient += rate;
        if (isImmune(e)) return; // a Geiger Counter still reads the field, but none of it is taken in
        d.pulseAbsorbed += rate * (1 - Radiation.protection(e));
    }

    /** End of a pulse for one entity: the pulse's dose goes in, the body recovers a little, and its stage takes effect. */
    private static void settle(LivingEntity e) {
        RadiationDose d = e.getData(RadiationContent.DOSE);
        RadiationParams p = Radiation.params();
        d.rate = d.pulseAmbient;
        d.absorbedRate = d.pulseAbsorbed;
        d.dose = d.dose * p.decay(SECONDS) + d.pulseAbsorbed * SECONDS;
        d.pulseAmbient = d.pulseAbsorbed = 0;
        if (d.dose < 1 && d.rate == 0) {
            e.removeData(RadiationContent.DOSE);
            return;
        }
        applyStage(e, p.stage(d.dose));
    }

    public static void applyStage(LivingEntity e, int stage) {
        if (stage <= 0) return;
        int t = PULSE + 20;
        e.addEffect(new MobEffectInstance(RadiationContent.RADIATION_SICKNESS, t, stage - 1, false, false, true));
        e.addEffect(new MobEffectInstance(MobEffects.HUNGER, t, stage >= 3 ? 1 : 0, false, false, false));
        if (stage >= 2) {
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, t, stage >= 3 ? 1 : 0, false, false, false));
            e.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, t, stage >= 3 ? 1 : 0, false, false, false));
        }
        if (stage >= 3) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, t, stage >= 4 ? 1 : 0, false, false, false));
    }

    // ------------------------------------------------------------------ shielding

    /**
     * Share of radiation that gets from a to b: half for every half-value layer of matter on the straight line, walked
     * block by block. The block the source sits in does not shield it.
     */
    public static double transmission(ServerLevel level, Vec3 a, Vec3 b) {
        double layers = 0;
        double dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1e-6) return 1;
        int x = (int) Math.floor(a.x), y = (int) Math.floor(a.y), z = (int) Math.floor(a.z);
        int ex = (int) Math.floor(b.x), ey = (int) Math.floor(b.y), ez = (int) Math.floor(b.z);
        int sx = (int) Math.signum(dx), sy = (int) Math.signum(dy), sz = (int) Math.signum(dz);
        double tdx = sx == 0 ? Double.MAX_VALUE : Math.abs(1 / dx), tdy = sy == 0 ? Double.MAX_VALUE : Math.abs(1 / dy), tdz = sz == 0 ? Double.MAX_VALUE : Math.abs(1 / dz);
        double tx = sx == 0 ? Double.MAX_VALUE : ((sx > 0 ? x + 1 - a.x : a.x - x) * tdx);
        double ty = sy == 0 ? Double.MAX_VALUE : ((sy > 0 ? y + 1 - a.y : a.y - y) * tdy);
        double tz = sz == 0 ? Double.MAX_VALUE : ((sz > 0 ? z + 1 - a.z : a.z - z) * tdz);
        double t = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean first = true;
        for (int steps = 0; steps < 256; steps++) {
            double next = Math.min(1, Math.min(tx, Math.min(ty, tz)));
            if (!first) {
                pos.set(x, y, z);
                if (!level.isLoaded(pos)) return 0;
                double v = Radiation.shielding(level.getBlockState(pos), level.getFluidState(pos));
                if (v > 0) {
                    layers += v * (next - t) * length;
                    if (layers > 40) return 0;
                }
            }
            first = false;
            if (next >= 1 || (x == ex && y == ey && z == ez)) break;
            t = next;
            if (tx <= ty && tx <= tz) { x += sx; tx += tdx; }
            else if (ty <= tz) { y += sy; ty += tdy; }
            else { z += sz; tz += tdz; }
        }
        return Math.pow(0.5, layers);
    }

    /** Strength of a reactor's fuel channel at the given share of rated output: power plus decay heat. */
    public static double channelStrength(double output) {
        return Radiation.params().rodStrength * output;
    }
}
