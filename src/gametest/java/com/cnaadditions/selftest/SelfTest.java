package com.cnaadditions.selftest;

import com.cnaadditions.CnaAdditions;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.antarcticgardens.cna.content.heat.HeatBlockEntity;

/**
 * Dev-only in-world test, enabled with -Dcnaadditions.selftest=true (gradle runSelfTest).
 * Builds each scenario in its own walled 1-wide channel next to spawn, checks it after a few seconds,
 * writes cnaadditions-selftest.txt in the run folder and stops the server.
 */
@EventBusSubscriber(modid = CnaAdditions.MOD_ID)
public final class SelfTest {
    private static final boolean ENABLED = Boolean.getBoolean("cnaadditions.selftest");
    private static final float START_HEAT = 400f;

    private static final List<String> lines = new ArrayList<>();
    private static int failures;
    private static int tick;
    private static CompletableFuture<List<Map.Entry<String, Boolean>>> physics;
    private static Block pipe;
    private static Block pump;
    private static List<Block> inWater; // rows 0..6: each placed into a water source
    private static BlockPos origin;

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (!ENABLED) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        tick++;
        if (tick == 20) setUp(level);
        if (tick == 140) checkAfterSettling(level);
        if (tick == 141) inWater.forEach(b -> level.destroyBlock(row(inWater.indexOf(b), 0), true));
        if (tick == 150) checkAfterBreaking(level);
        if (origin != null) ControllerSelfTest.tick(level, tick, origin.offset(0, 0, 70), SelfTest::check);
        if (origin != null) FuelSelfTest.tick(level, tick, origin.offset(0, 0, 100), SelfTest::check);
        if (origin != null) TypesSelfTest.tick(level, tick, origin.offset(0, 0, 130), SelfTest::check);
        if (origin != null) VentSelfTest.tick(level, tick, origin.offset(0, 0, 160), SelfTest::check);
        if (origin != null) PonderSchematics.tick(level, tick, origin.offset(0, 0, 190), SelfTest::check);
        if (origin != null) UraniumSelfTest.tick(level, tick, origin.offset(0, 0, 260), SelfTest::check);
        if (origin != null) EnrichmentSelfTest.tick(level, tick, origin.offset(20, 0, 260), SelfTest::check);
        if (origin != null) ExchangerFeedSelfTest.tick(level, tick, origin.offset(60, 0, 260), SelfTest::check);
        if (origin != null) SpentFuelSelfTest.tick(level, tick, origin.offset(0, 0, 290), SelfTest::check);
        if (origin != null) RadiationSelfTest.tick(level, tick, origin.offset(0, 0, 420), SelfTest::check);
        if (origin != null) AccidentSelfTest.tick(level, tick, origin.offset(0, 0, 480), SelfTest::check);
        if (origin != null) CanduSelfTest.tick(level, tick, origin.offset(0, 0, 540), SelfTest::check);
        if (origin != null) PwrSelfTest.tick(level, tick, origin.offset(0, 0, 620), SelfTest::check);
        if (origin != null) PebbleSelfTest.tick(level, tick, origin.offset(0, 0, 700), SelfTest::check);
        if (origin != null) MsrSelfTest.tick(level, tick, origin.offset(0, 0, 780), SelfTest::check);
        if (origin != null) WasteSelfTest.tick(level, tick, origin.offset(80, 0, 260), SelfTest::check);
        if (origin != null) BuildSelfTest.tick(level, tick, origin.offset(0, 0, 900), SelfTest::check);
        if (tick == BuildSelfTest.END) finish(server);
    }

    // Channel rows, one per scenario, spaced along z.
    private static BlockPos row(int index, int x) {
        return origin.offset(x, 0, index * 3);
    }

    private static void setUp(ServerLevel level) {
        pipe = cna("heat_pipe");
        pump = cna("heat_pump");
        inWater = List.of(pipe, pump, cna("reactor_casing"), cna("reactor_rod"), cna("reactor_fuel_acceptor"), cna("reactor_heat_vent"),
                block("create", "display_link"));
        origin = level.getSharedSpawnPos().offset(-3, 6, -10);
        for (int cx = -2; cx <= 2; cx++)
            for (int cz = -2; cz <= 2; cz++)
                level.setChunkForced((origin.getX() >> 4) + cx, (origin.getZ() >> 4) + cz, true);

        checkStaticState(level);

        // Rows 0-6: each patched block placed into a water source, open channel after it.
        for (int r = 0; r < inWater.size(); r++) {
            channel(level, r, 5);
            level.setBlock(row(r, 0), Blocks.WATER.defaultBlockState(), 3);
            place(level, inWater.get(r), row(r, 0), Direction.UP);
        }
        // Rows 7/8: dry pipe and pump with a water source right upstream.
        for (int r = 7; r <= 8; r++) {
            channel(level, r, 5);
            place(level, r == 7 ? pipe : pump, row(r, 1), Direction.UP);
            level.setBlock(row(r, 0), Blocks.WATER.defaultBlockState(), 3);
        }
        // Row 9: control, a torch in the same setup must be washed away (proves the channel works).
        channel(level, 9, 5);
        level.setBlock(row(9, 1), Blocks.TORCH.defaultBlockState(), 3);
        level.setBlock(row(9, 0), Blocks.WATER.defaultBlockState(), 3);
        // Row 10: waterlogged pump facing east into waterlogged pipe. Row 11: same, dry.
        for (int r = 10; r <= 11; r++) {
            channel(level, r, 2);
            if (r == 10) {
                level.setBlock(row(r, 0), Blocks.WATER.defaultBlockState(), 3);
                level.setBlock(row(r, 1), Blocks.WATER.defaultBlockState(), 3);
            }
            place(level, pump, row(r, 0), Direction.WEST); // clicked face WEST -> FACING EAST
            place(level, pipe, row(r, 1), Direction.UP);
            heat(level, row(r, 0)).setHeat(START_HEAT);
        }
        // Reactor physics scenarios (pure model, hours of reactor time in a moment).
        // They need no world, so they run beside the in-world checks; finish() adds their results.
        physics = CompletableFuture.supplyAsync(() -> {
            List<Map.Entry<String, Boolean>> results = new ArrayList<>();
            PhysicsSelfTest.run((what, ok) -> results.add(Map.entry(what, ok)));
            MsrPhysicsSelfTest.run((what, ok) -> results.add(Map.entry(what, ok)));
            return results;
        });
        // Reactor display sources, on a small reactor built clear of the channels.
        ReactorSelfTest.run(level, origin.offset(0, 0, 40), SelfTest::check);
        FluidContainerSelfTest.run(level, origin.offset(0, 0, 34), SelfTest::check);
        lines.add("setup done at " + origin);
    }

    private static void checkStaticState(ServerLevel level) {
        for (Block b : inWater) {
            check(name(b) + " default state is dry", !b.defaultBlockState().getValue(BlockStateProperties.WATERLOGGED));
        }
        // Unlisted subclasses of ReactorBlock (glass) must stay untouched, and a water bucket on them must not crash.
        for (String id : List.of("reactor_glass")) {
            BlockState s = cna(id).defaultBlockState();
            check(id + " has no waterlogged property: " + s, !s.hasProperty(BlockStateProperties.WATERLOGGED));
            boolean bucketAccepted = ((SimpleWaterloggedBlock) s.getBlock()).canPlaceLiquid(null, level, BlockPos.ZERO, s, Fluids.WATER);
            check(id + " refuses a water bucket", !bucketAccepted);
        }
        CompoundTag oldRod = new CompoundTag();
        oldRod.putString("Name", "create_new_age:reactor_rod");
        CompoundTag rodProps = new CompoundTag();
        rodProps.putString("axis", "x");
        rodProps.putString("lit", "true");
        oldRod.put("Properties", rodProps);
        BlockState rod = BlockState.CODEC.parse(NbtOps.INSTANCE, oldRod).getOrThrow();
        check("old save loads as " + rod, rod.is(inWater.get(3)) && !rod.getValue(BlockStateProperties.WATERLOGGED)
                && rod.getValue(BlockStateProperties.AXIS) == Direction.Axis.X && rod.getValue(BlockStateProperties.LIT));
        // A state saved before the patch has no "waterlogged" key; both the chunk codec and NbtUtils must load it dry.
        CompoundTag old = new CompoundTag();
        old.putString("Name", "create_new_age:heat_pump");
        CompoundTag props = new CompoundTag();
        props.putString("facing", "east");
        props.putString("up", "true");
        old.put("Properties", props);
        BlockState viaCodec = BlockState.CODEC.parse(NbtOps.INSTANCE, old).getOrThrow();
        BlockState viaNbt = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), old);
        for (BlockState s : List.of(viaCodec, viaNbt)) {
            check("old save loads as " + s, s.is(pump) && !s.getValue(BlockStateProperties.WATERLOGGED)
                    && s.getValue(BlockStateProperties.FACING) == Direction.EAST && s.getValue(BlockStateProperties.UP));
        }
    }

    private static void checkAfterSettling(ServerLevel level) {
        for (int r = 0; r < inWater.size(); r++) {
            Block expected = inWater.get(r);
            BlockState s = level.getBlockState(row(r, 0));
            check(name(expected) + " placed in water source stays and is waterlogged: " + s,
                    s.is(expected) && s.getValue(BlockStateProperties.WATERLOGGED));
            check(name(expected) + " keeps a still water source", level.getFluidState(row(r, 0)).isSourceOfType(Fluids.WATER));
            // Vanilla rule: water cannot pass a full collision face, so full cubes keep their water inside.
            boolean fullFace = Block.isFaceFull(s.getCollisionShape(level, row(r, 0)), Direction.EAST);
            check(name(expected) + (fullFace ? " (full cube) keeps water inside: " : " water flows out into the open channel: ")
                            + level.getFluidState(row(r, 1)),
                    level.getFluidState(row(r, 1)).is(Fluids.FLOWING_WATER) != fullFace);
        }
        for (int r = 7; r <= 8; r++) {
            Block expected = r == 7 ? pipe : pump;
            BlockState s = level.getBlockState(row(r, 1));
            check(name(expected) + " next to flowing water is not washed away: " + s, s.is(expected));
            check(name(expected) + " next to flowing water stays dry", s.is(expected) && !s.getValue(BlockStateProperties.WATERLOGGED));
        }
        check("control torch was washed away: " + level.getBlockState(row(9, 1)), !level.getBlockState(row(9, 1)).is(Blocks.TORCH));
        check("control channel has flowing water behind the torch spot", level.getFluidState(row(9, 2)).is(Fluids.FLOWING_WATER));

        for (int r = 10; r <= 11; r++) {
            String label = r == 10 ? "waterlogged" : "dry";
            BlockState pumpState = level.getBlockState(row(r, 0));
            BlockState pipeState = level.getBlockState(row(r, 1));
            check(label + " heat setup states: " + pumpState + " / " + pipeState,
                    pumpState.is(pump) && pipeState.is(pipe)
                            && pumpState.getValue(BlockStateProperties.FACING) == Direction.EAST
                            && pumpState.getValue(BlockStateProperties.WATERLOGGED) == (r == 10)
                            && pipeState.getValue(BlockStateProperties.WATERLOGGED) == (r == 10));
            float pumpHeat = heat(level, row(r, 0)).getHeat();
            float pipeHeat = heat(level, row(r, 1)).getHeat();
            check(String.format("%s: pump heat %.1f -> %.1f, pipe heat 0 -> %.1f", label, START_HEAT, pumpHeat, pipeHeat),
                    pumpHeat < START_HEAT && pipeHeat > 0);
        }
    }

    private static void checkAfterBreaking(ServerLevel level) {
        for (int r = 0; r < inWater.size(); r++) {
            BlockState s = level.getBlockState(row(r, 0));
            check("breaking waterlogged " + name(inWater.get(r)) + " leaves a water source: " + s,
                    s.is(Blocks.WATER) && level.getFluidState(row(r, 0)).isSourceOfType(Fluids.WATER));
        }
    }

    private static void finish(MinecraftServer server) {
        try {
            physics.join().forEach(r -> check(r.getKey(), r.getValue()));
        } catch (RuntimeException e) {
            check("the physics scenarios ran to the end: " + e.getCause(), false);
        }
        lines.add(failures == 0 ? "ALL PASSED" : failures + " FAILED");
        Path out = server.getServerDirectory().resolve("cnaadditions-selftest.txt");
        try {
            Files.write(out, lines);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        lines.forEach(l -> System.out.println("[cnaadditions-selftest] " + l));
        server.halt(false);
    }

    // Stone floor, side walls and end caps around a 1-wide channel of the given length along +x.
    private static void channel(ServerLevel level, int r, int length) {
        BlockState stone = Blocks.STONE.defaultBlockState();
        for (int x = -1; x <= length; x++) {
            level.setBlock(row(r, x).below(), stone, 3);
            level.setBlock(row(r, x).north(), stone, 3);
            level.setBlock(row(r, x).south(), stone, 3);
            level.setBlock(row(r, x), x == -1 || x == length ? stone : Blocks.AIR.defaultBlockState(), 3);
        }
    }

    // Places a block the way a player does, through BlockItem.place, clicking the given face of pos.
    private static void place(ServerLevel level, Block block, BlockPos pos, Direction face) {
        BlockItem item = (BlockItem) block.asItem();
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), face, pos, true);
        BlockPlaceContext context = new BlockPlaceContext(level, FakePlayerFactory.getMinecraft(level), InteractionHand.MAIN_HAND, new ItemStack(item), hit);
        check("place " + name(block) + " at " + pos.subtract(origin), item.place(context).consumesAction());
    }

    private static HeatBlockEntity heat(ServerLevel level, BlockPos pos) {
        return (HeatBlockEntity) level.getBlockEntity(pos);
    }

    private static Block cna(String id) {
        return block("create_new_age", id);
    }

    private static Block block(String namespace, String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(namespace, id));
    }

    private static String name(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).getPath();
    }

    private static void check(String what, boolean ok) {
        if (!ok) failures++;
        lines.add((ok ? "PASS  " : "FAIL  ") + what);
    }
}
