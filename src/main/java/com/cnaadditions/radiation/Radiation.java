package com.cnaadditions.radiation;

import com.cnaadditions.CnaAdditions;
import com.cnaadditions.CnaConfig;
import com.cnaadditions.fuel.FluidContainerItem;
import com.cnaadditions.fuel.FuelAssemblyItem;
import com.mojang.serialization.Codec;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

/**
 * Radiation sources, shielding and protection.
 * <p>
 * Every source has a strength: its dose rate in mSv/s at one block with nothing in between. The rate falls with the
 * square of distance, and by half for every half-value layer of matter on the way. How radioactive items, placed
 * blocks and fluids are, and how well each block shields, are data maps so modpacks can tune them:
 * <ul>
 *   <li>{@code cnaadditions:radioactivity} on items (per item), blocks (per placed block) and fluids (per 1000 mB);</li>
 *   <li>{@code cnaadditions:radiation_shielding} on blocks: half-value layers in one full block of it. Blocks not in the
 *       map count by their shape: a full solid block {@value #DEFAULT_SOLID}, a partial one {@value #DEFAULT_PARTIAL}.
 *       A block holding a fluid shields at least as well as the fluid's own block.</li>
 * </ul>
 * Fuel channels add their own strength from the reactor's power and decay heat, and hot spent fuel adds strength in
 * proportion to the cooling it still needs.
 */
public final class Radiation {
    public static final DataMapType<Item, Float> ITEM_RADIOACTIVITY = DataMapType.builder(id("radioactivity"), Registries.ITEM, Codec.FLOAT)
            .synced(Codec.FLOAT, false).build();
    public static final DataMapType<Block, Float> BLOCK_RADIOACTIVITY = DataMapType.builder(id("radioactivity"), Registries.BLOCK, Codec.FLOAT)
            .synced(Codec.FLOAT, false).build();
    public static final DataMapType<Fluid, Float> FLUID_RADIOACTIVITY = DataMapType.builder(id("radioactivity"), Registries.FLUID, Codec.FLOAT)
            .synced(Codec.FLOAT, false).build();
    public static final DataMapType<Block, Float> SHIELDING = DataMapType.builder(id("radiation_shielding"), Registries.BLOCK, Codec.FLOAT)
            .synced(Codec.FLOAT, false).build();

    /** Armour pieces that are lead-lined: each stops its slot's share of the suit's protection. */
    public static final TagKey<Item> PROTECTIVE_ARMOUR = TagKey.create(Registries.ITEM, id("radiation_protection"));

    /** Crafted only, never from a table, trade or loot. Up to IV; see {@link #pieceProtection}. */
    public static final ResourceKey<Enchantment> RADIATION_PROTECTION = ResourceKey.create(Registries.ENCHANTMENT, id("radiation_protection"));

    public static final double DEFAULT_SOLID = 1.5, DEFAULT_PARTIAL = 0.5;
    /** Below this rate (mSv/s) a source's reach ends. */
    public static final double CUTOFF = 1.0e-3;
    /** The farthest any source reaches, in blocks. */
    public static final double MAX_RANGE = 48;

    /** Fuel channels and other block emitters registered this pulse: position to strength and expiry tick. */
    private static final Map<ServerLevel, Map<BlockPos, Emitter>> EMITTERS = new WeakHashMap<>();

    public record Emitter(double strength, long expires) {}

    private Radiation() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(CnaAdditions.MOD_ID, path);
    }

    public static void registerDataMaps(RegisterDataMapTypesEvent event) {
        event.register(ITEM_RADIOACTIVITY);
        event.register(BLOCK_RADIOACTIVITY);
        event.register(FLUID_RADIOACTIVITY);
        event.register(SHIELDING);
    }

    public static RadiationParams params() {
        return CnaConfig.radiation();
    }

    // ------------------------------------------------------------------ sources

    /** Strength of one item of this kind: its data map value, its contents' when it is a bucket or tank of fluid, or its block's when it places a radioactive block. */
    public static double itemStrength(Item item) {
        Float v = item.builtInRegistryHolder().getData(ITEM_RADIOACTIVITY);
        if (v != null) return v;
        if (item instanceof FluidContainerItem c) {
            Float perBucket = c.content.builtInRegistryHolder().getData(FLUID_RADIOACTIVITY);
            return perBucket == null ? 0 : perBucket;
        }
        return item instanceof BlockItem b ? blockStrength(b.getBlock()) : 0;
    }

    /** Strength of a stack, with the decay heat of hot spent fuel. */
    public static double stackStrength(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        double each = itemStrength(stack.getItem());
        if (FuelAssemblyItem.isAssembly(stack)) {
            int left = FuelAssemblyItem.coolingLeft(stack);
            if (left > 0) each += params().hotFuelStrength * left / Math.max(1, CnaConfig.params().spentCoolingTicks);
        }
        return each * stack.getCount() * params().strength;
    }

    public static double blockStrength(Block block) {
        Float v = block.builtInRegistryHolder().getData(BLOCK_RADIOACTIVITY);
        return v == null ? 0 : v;
    }

    public static boolean isRadioactive(BlockState state) {
        return blockStrength(state.getBlock()) > 0;
    }

    public static double fluidStrength(FluidStack fluid) {
        if (fluid.isEmpty()) return 0;
        Float v = fluid.getFluid().builtInRegistryHolder().getData(FLUID_RADIOACTIVITY);
        return v == null ? 0 : v * fluid.getAmount() / 1000.0 * params().strength;
    }

    /** Reach of a source: where its unshielded rate falls to the cutoff. */
    public static double range(double strength) {
        return Math.min(MAX_RANGE, Math.sqrt(strength / CUTOFF));
    }

    /**
     * A block that emits on its own (a fuel channel) reports its strength. It counts until it expires, so a source that
     * reports every couple of seconds is always seen, and one that stops reporting (unloaded, shut down) fades out.
     */
    public static void emit(ServerLevel level, BlockPos pos, double strength, int lifetimeTicks) {
        if (!params().enabled) return;
        Map<BlockPos, Emitter> map = EMITTERS.computeIfAbsent(level, l -> new HashMap<>());
        if (strength <= 0) map.remove(pos);
        else map.put(pos.immutable(), new Emitter(strength * params().strength, level.getGameTime() + lifetimeTicks));
    }

    /** The live emitters of a level, with expired ones dropped. */
    public static Map<BlockPos, Emitter> emitters(ServerLevel level) {
        Map<BlockPos, Emitter> map = EMITTERS.computeIfAbsent(level, l -> new HashMap<>());
        long now = level.getGameTime();
        map.values().removeIf(e -> e.expires < now);
        return map;
    }

    // ------------------------------------------------------------------ shielding

    /** Half-value layers in one full block of this state, counting a fluid in it. */
    public static double shielding(BlockState state, FluidState fluid) {
        double v = solidShielding(state);
        if (!fluid.isEmpty()) {
            BlockState fluidBlock = fluid.createLegacyBlock();
            if (fluidBlock.getBlock() != state.getBlock()) v = Math.max(v, solidShielding(fluidBlock));
        }
        return v;
    }

    private static double solidShielding(BlockState state) {
        if (state.isAir()) return 0;
        Float v = state.getBlock().builtInRegistryHolder().getData(SHIELDING);
        if (v != null) return v;
        if (state.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) return DEFAULT_SOLID;
        return state.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() ? 0 : DEFAULT_PARTIAL;
    }

    // ------------------------------------------------------------------ protection

    /** Share of the suit's protection each piece gives. */
    public static double slotShare(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> 0.2;
            case CHEST -> 0.35;
            case LEGS -> 0.3;
            case FEET -> 0.15;
            default -> 0;
        };
    }

    /**
     * Share of the dose a piece of armour stops in its own slot. A lead-lined piece stops {@link RadiationParams#suitProtection};
     * each level of Radiation Protection stops a quarter, so IV stops it all on any armour, and any level makes a
     * lead-lined piece stop it all.
     */
    public static double pieceProtection(ItemStack piece, int radiationProtection) {
        boolean lead = piece.is(PROTECTIVE_ARMOUR);
        if (lead && radiationProtection > 0) return 1;
        return Math.min(1, Math.max(lead ? params().suitProtection : 0, radiationProtection / 4.0));
    }

    /** Level of Radiation Protection on a stack, or 0. */
    public static int radiationProtection(net.minecraft.world.level.Level level, ItemStack stack) {
        if (stack.isEmpty()) return 0;
        return level.registryAccess().lookup(Registries.ENCHANTMENT).flatMap(l -> l.get(RADIATION_PROTECTION))
                .map(h -> EnchantmentHelper.getItemEnchantmentLevel(h, stack)).orElse(0);
    }

    /** Share of the dose the entity's armour stops, 0 to 1: each slot's share of the body times what its piece stops. */
    public static double protection(LivingEntity entity) {
        double share = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack piece = entity.getItemBySlot(slot);
            if (!piece.isEmpty()) share += slotShare(slot) * pieceProtection(piece, radiationProtection(entity.level(), piece));
        }
        return Math.min(1, share);
    }
}
