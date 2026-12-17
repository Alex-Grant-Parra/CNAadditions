package com.cnaadditions.selftest;

import com.cnaadditions.client.ponder.PonderLayouts;
import com.cnaadditions.coolant.CoolantPortBlockEntity;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.cnaadditions.reactor.physics.ReactorType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;

/**
 * Builds each Ponder scene's layout ({@link PonderLayouts}) in the test world and saves it as the scene schematic,
 * into the folder named by -Dcnaadditions.ponderdir (the mod's assets/cnaadditions/ponder). A file is rewritten only
 * when its content changes. Then checks that the layouts the guides teach really work: the controller scene's reactor
 * is accepted by its controller, and the graphite core is recognised as RBMK-style once it has water.
 */
final class PonderSchematics {
    private static final int SPACING = 12;
    private static final Map<String, BlockPos> origins = new LinkedHashMap<>();

    private PonderSchematics() {}

    static void tick(ServerLevel level, int tick, BlockPos origin, BiConsumer<String, Boolean> check) {
        switch (tick) {
            case 30 -> build(level, origin, check);
            case 200 -> verify(level, check);
            default -> {}
        }
    }

    private static void build(ServerLevel level, BlockPos origin, BiConsumer<String, Boolean> check) {
        String dir = System.getProperty("cnaadditions.ponderdir");
        int i = 0;
        for (String scene : PonderLayouts.PLATES.keySet()) {
            BlockPos o = origin.offset(i++ * SPACING, 0, 0);
            origins.put(scene, o);
            int size = PonderLayouts.PLATES.get(scene);
            for (int cx = -1; cx <= 1; cx++)
                for (int cz = -1; cz <= 1; cz++)
                    level.setChunkForced((o.getX() >> 4) + cx, (o.getZ() >> 4) + cz, true);
            for (BlockPos p : BlockPos.betweenClosed(o.offset(-1, 0, -1), o.offset(size, PonderLayouts.HEIGHT, size)))
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
            List<BlockPos> placed = new ArrayList<>();
            PonderLayouts.build(scene, (pos, state) -> {
                level.setBlock(o.offset(pos), state, 3);
                placed.add(o.offset(pos));
            });
            // Pipes and other connecting blocks take their shape from neighbours placed after them.
            for (BlockPos p : placed) {
                BlockState s = level.getBlockState(p);
                BlockState shaped = Block.updateFromNeighbourShapes(s, level, p);
                if (shaped != s) level.setBlock(p, shaped, 2);
            }
            StructureTemplate template = new StructureTemplate();
            template.fillFromWorld(level, o, new Vec3i(size, PonderLayouts.HEIGHT, size), false, null);
            CompoundTag tag = template.save(new CompoundTag());
            if (dir == null) {
                check.accept("ponder schematic " + scene + " built (not saved: no -Dcnaadditions.ponderdir)", true);
                continue;
            }
            Path file = Path.of(dir, scene + ".nbt");
            try {
                boolean same = Files.exists(file) && NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).equals(tag);
                if (!same) {
                    Files.createDirectories(file.getParent());
                    NbtIo.writeCompressed(tag, file);
                }
                check.accept("ponder schematic " + scene + (same ? " is up to date" : " written to " + file), true);
            } catch (IOException e) {
                check.accept("ponder schematic " + scene + " could not be saved: " + e, false);
            }
        }
        // Give the layouts what the scenes say they run with: fuel in every rod, water in the graphite core's port.
        for (String scene : List.of("reactor_controller", "graphite_core")) {
            BlockPos o = origins.get(scene);
            int size = PonderLayouts.PLATES.get(scene);
            for (BlockPos p : BlockPos.betweenClosed(o, o.offset(size, 1, size)))
                if (level.getBlockEntity(p) instanceof ReactorRodBlockEntity rod) rod.fuel = 200_000;
        }
        if (level.getBlockEntity(origins.get("graphite_core").offset(PonderLayouts.COOLANT_PORT)) instanceof CoolantPortBlockEntity port)
            port.fluidHandler().fill(new FluidStack(Fluids.WATER, 8000), FluidAction.EXECUTE);
    }

    private static void verify(ServerLevel level, BiConsumer<String, Boolean> check) {
        if (level.getBlockEntity(origins.get("reactor_controller").offset(PonderLayouts.CONTROLLER)) instanceof ReactorControllerBlockEntity c)
            check.accept(String.format("ponder controller layout: the controller runs it (%s, shutdown margin %.3f, power %.4f)",
                    c.status(), c.shutdownMargin(), c.core().power()), c.status().operating && !c.core().tripped());
        else check.accept("ponder controller layout has its controller", false);
        if (level.getBlockEntity(origins.get("graphite_core").offset(PonderLayouts.CORE_CONTROLLER)) instanceof ReactorControllerBlockEntity c)
            check.accept(String.format("ponder graphite layout is an RBMK-style core (%s, %.0f%% moderated, %s)",
                    c.reactorType(), c.moderation() * 100, c.status()), c.reactorType() == ReactorType.RBMK && c.status().operating);
        else check.accept("ponder graphite layout has its controller", false);
    }
}
