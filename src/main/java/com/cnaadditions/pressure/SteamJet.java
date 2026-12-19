package com.cnaadditions.pressure;

import com.cnaadditions.CnaAdditions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** Scalding steam: the plume of an open Relief Valve, and the jet from a hole in something under pressure. */
public final class SteamJet {
    public static final ResourceKey<DamageType> STEAM = key("scalding_steam"), PRESSURE = key("crushing_pressure");
    /** Blocks a Relief Valve's plume reaches. */
    public static final int PLUME = 5;
    private static final Map<ResourceKey<Level>, List<SteamJet>> JETS = new HashMap<>();

    private final BlockPos from;
    private final Direction dir;
    private final int length;
    private final double damage;
    private int ticksLeft;

    private SteamJet(BlockPos from, Direction dir, int length, double damage, int ticks) {
        this.from = from;
        this.dir = dir;
        this.length = length;
        this.damage = damage;
        this.ticksLeft = ticks;
    }

    private static ResourceKey<DamageType> key(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(CnaAdditions.MOD_ID, name));
    }

    public static DamageSource source(ServerLevel level, ResourceKey<DamageType> type) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type));
    }

    /**
     * A hole in something under pressure: scalds and throws back everyone near it at once, then blows for five seconds.
     *
     * @param strength the pressure let out, relative to a PWR's nominal
     */
    public static void blowdown(ServerLevel level, BlockPos hole, Direction dir, double strength, double damage) {
        level.playSound(null, hole, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2f, 1.4f);
        Vec3 at = Vec3.atCenterOf(hole);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(hole).inflate(2 + 2 * strength))) {
            e.hurt(source(level, STEAM), (float) (2 * damage * strength));
            Vec3 push = e.position().subtract(at).normalize().scale(strength);
            e.push(push.x, 0.3 * strength, push.z);
            e.hurtMarked = true;
        }
        JETS.computeIfAbsent(level.dimension(), k -> new ArrayList<>())
                .add(new SteamJet(hole.immutable(), dir, (int) Math.round(3 + 5 * strength), damage, 100));
    }

    /** One puff of steam from a face. Call every tick while it blows; it scalds twice a second. */
    public static void blow(ServerLevel level, BlockPos from, Direction dir, int length, double damage) {
        int reach = reach(level, from, dir, length);
        long time = level.getGameTime();
        if (time % 2 == 0) {
            Vec3 at = Vec3.atCenterOf(from).add(Vec3.atLowerCornerOf(dir.getNormal()).scale(0.6));
            for (int i = 0; i < 3; i++)
                level.sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 0, dir.getStepX() + level.random.nextGaussian() * 0.08,
                        dir.getStepY() + level.random.nextGaussian() * 0.08, dir.getStepZ() + level.random.nextGaussian() * 0.08, 0.1 * reach);
        }
        if (time % 8 == 0) level.playSound(null, from, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1f, 0.6f);
        if (time % 10 != 0 || reach <= 0) return;
        AABB plume = new AABB(from.relative(dir)).minmax(new AABB(from.relative(dir, reach))).inflate(0.4);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, plume)) e.hurt(source(level, STEAM), (float) damage);
    }

    /** Blocks the steam gets before something solid stops it. */
    private static int reach(ServerLevel level, BlockPos from, Direction dir, int length) {
        for (int i = 1; i <= length; i++) if (blocked(level, from.relative(dir, i))) return i - 1;
        return length;
    }

    /** True when the block at pos would stop steam. */
    public static boolean blocked(Level level, BlockPos pos) {
        return level.getBlockState(pos).isCollisionShapeFullBlock(level, pos);
    }

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        List<SteamJet> jets = JETS.get(level.dimension());
        if (jets == null || jets.isEmpty()) return;
        for (Iterator<SteamJet> it = jets.iterator(); it.hasNext(); ) {
            SteamJet j = it.next();
            if (--j.ticksLeft <= 0) it.remove();
            else if (level.isLoaded(j.from)) blow(level, j.from, j.dir, j.length, j.damage);
        }
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        JETS.clear();
    }
}
