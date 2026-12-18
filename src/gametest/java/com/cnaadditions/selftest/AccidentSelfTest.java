package com.cnaadditions.selftest;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.radiation.Fallout;
import com.cnaadditions.reactor.control.Blast;
import com.cnaadditions.reactor.control.Containment;
import com.cnaadditions.reactor.control.OverridePanelBlockEntity;
import com.cnaadditions.reactor.control.ReactorAccident;
import com.cnaadditions.reactor.physics.OverrideMode;
import com.cnaadditions.reactor.physics.Params;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * In-world checks of phase 9's world side, run from {@link SelfTest}: the Operator Override Panel, containment
 * recognition, a steam explosion inside and outside containment, and fallout.
 */
final class AccidentSelfTest {
    private static BlockPos panel, box, open;
    private static double heldRating;

    private AccidentSelfTest() {}

    static void tick(ServerLevel level, int tick, BlockPos origin, BiConsumer<String, Boolean> check) {
        Params p = CnaConfig.params();
        switch (tick) {
            case 30 -> {
                for (int cx = (origin.getX() - 40) >> 4; cx <= (origin.getX() + 100) >> 4; cx++)
                    for (int cz = (origin.getZ() - 40) >> 4; cz <= (origin.getZ() + 60) >> 4; cz++) level.setChunkForced(cx, cz, true);
                clear(level, origin.offset(-2, -1, -2), origin.offset(60, 12, 30));
                panel = origin;
                Fallout.get(level).clear(); // the test world is kept between runs
                level.setBlock(panel, Registration.OPERATOR_OVERRIDE_PANEL.get().defaultBlockState(), 3);
                box = origin.offset(10, 0, 0);
                shell(level, box, 7, Registration.DEPLETED_URANIUM_BLOCK.get());
                level.setBlock(box.offset(3, 1, 3), Registration.HYDROGEN_RECOMBINER.get().defaultBlockState(), 3);
                open = origin.offset(40, 0, 10);
                // Solid ground for the open blast to dig into (refilled each run: the world is kept).
                for (BlockPos pos : BlockPos.betweenClosed(open.offset(-10, -8, -10), open.offset(10, -1, 10)))
                    level.setBlock(pos, Blocks.DIRT.defaultBlockState(), 2);
            }
            case 40 -> {
                var be = (OverridePanelBlockEntity) level.getBlockEntity(panel);
                boolean before = be.active();
                level.setBlock(panel.above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
                check.accept(String.format("Operator Override Panel: off without redstone (%s), on with it (%s), default mode %s", before, be.active(), be.override()),
                        !before && be.active() && be.override() == OverrideMode.OVERPOWER);
                check.accept("... and it does not pass the redstone on (a controller beside it sees no SCRAM signal)",
                        level.getSignal(panel, net.minecraft.core.Direction.EAST) == 0);

                double small = ReactorAccident.worldEnergy(20, 16, p), big = ReactorAccident.worldEnergy(20, 64, p);
                check.accept(String.format("explosion energy grows with the core: 20 core full-power s is %.0f for 16 channels (radius %.1f), %.0f for 64 (radius %.1f)",
                        small, ReactorAccident.radius(small, p), big, ReactorAccident.radius(big, p)),
                        small == 20 && big == 80 && Math.abs(ReactorAccident.radius(big, p) - 2 * ReactorAccident.radius(small, p)) < 1e-9);

                // A port saved by 2.9.0 with water in its return tank: the water goes back into the cold tank.
                BlockPos portPos = origin.offset(0, 0, 4);
                level.setBlock(portPos, Registration.COOLANT_PORT.get().defaultBlockState(), 3);
                var port = (com.cnaadditions.coolant.CoolantPortBlockEntity) level.getBlockEntity(portPos);
                port.fluidHandler().fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1000),
                        net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
                var saved = port.saveWithoutMetadata(level.registryAccess());
                var oldReturn = new net.minecraft.nbt.CompoundTag();
                oldReturn.put("Fluid", new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 500).save(level.registryAccess()));
                saved.put("Return", oldReturn);
                port.loadWithComponents(saved, level.registryAccess());
                check.accept("a 2.9.0 port's return water moves into its cold tank on load: " + port.coldAmount() + " mB (1000 + 500)", port.coldAmount() == 1500);

                Containment c = Containment.scan(level, box.offset(3, 2, 3), p);
                check.accept(String.format("a closed Depleted Uranium shell is a containment: %s, %d blocks, rated %.0f, %d recombiner",
                        c.contained, c.volume(), c.rating, c.recombiners), c.contained && c.volume() == 125 && c.rating == p.ratingDepletedUranium && c.recombiners == 1);
                level.setBlock(box.offset(0, 2, 3), Blocks.AIR.defaultBlockState(), 3);
                Containment holed = Containment.scan(level, box.offset(3, 2, 3), p);
                check.accept("... with a hole in it, it is not: " + holed.contained, !holed.contained);
                level.setBlock(box.offset(0, 2, 3), BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", "shaft")).defaultBlockState(), 3);
                Containment shaft = Containment.scan(level, box.offset(3, 2, 3), p);
                check.accept(String.format("... a Create shaft through the hole seals it, as strong as the Depleted Uranium wall around it: %s, rated %.0f",
                        shaft.contained, shaft.rating), shaft.contained && shaft.rating == p.ratingDepletedUranium);
                // A second layer of Depleted Uranium outside that face: the wall and the shaft through it both double.
                for (int y = 0; y < 7; y++) for (int z = 0; z < 7; z++)
                    level.setBlock(box.offset(-1, y, z), Registration.DEPLETED_URANIUM_BLOCK.get().defaultBlockState(), 3);
                level.setBlock(box.offset(-1, 2, 3), BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", "shaft")).defaultBlockState(), 3);
                Containment thick = Containment.scan(level, box.offset(3, 2, 3), p);
                check.accept(String.format("... with that face two blocks thick and the shaft through both, the rest of the shell is weakest: rated %.0f", thick.rating),
                        thick.contained && thick.rating == p.ratingDepletedUranium && !thick.weakest.equals(box.offset(0, 2, 3)));
            }
            case 50 -> {
                // A small steam explosion inside the rated shell: the shell holds, nothing escapes.
                heldRating = Containment.scan(level, box.offset(3, 2, 3), p).rating;
                ReactorAccident.Outcome held = ReactorAccident.steamExplosion(level, List.of(box.offset(2, 1, 2)), List.of(),
                        Containment.scan(level, box.offset(3, 2, 3), p), 20, p);
                check.accept("a 20 full-power s explosion inside it is held: " + held.kind(), held.kind().equals("held"));

                // A much bigger one in the open, set off by the operator command: a crater, debris and fallout.
                int queued;
                try {
                    var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
                    queued = level.getServer().getCommands().getDispatcher().execute(
                            String.format("cnaadditions explode steam %d %d %d 400", open.getX(), open.getY(), open.getZ()), source);
                } catch (CommandSyntaxException e) {
                    check.accept("/cnaadditions explode steam runs: " + e.getMessage(), false);
                    return;
                }
                int pending = Blast.pending(level);
                check.accept(String.format("/cnaadditions explode steam 400 queues %d blocks, %d waiting as it goes off (%d removed a tick)",
                        queued, pending, p.blastBlocksPerTick), queued > p.blastBlocksPerTick && pending > 0);
                double here = Fallout.get(level).level(level, open), far = Fallout.get(level).level(level, open.offset(48, 0, 0));
                check.accept(String.format("... it spreads fallout: %.3f mSv/s at the site, %.3f 3 chunks away", here, far), here > 0 && far < here);
                Fallout.get(level).clear(); // the radiation tests nearby must not see it
            }
            case 52 -> check.accept("... the blast removes its blocks over several ticks: " + Blast.pending(level) + " still waiting", Blast.pending(level) > 0);
            case 110 -> {
                check.accept("... and has finished by 3 s: " + Blast.pending(level) + " waiting", Blast.pending(level) == 0);
                int intact = 0, total = 0;
                for (int x = 0; x < 7; x++) for (int y = 0; y < 7; y++) for (int z = 0; z < 7; z++) {
                    boolean edge = x == 0 || y == 0 || z == 0 || x == 6 || y == 6 || z == 6;
                    if (!edge) continue;
                    total++;
                    if (!level.getBlockState(box.offset(x, y, z)).isAir()) intact++;
                }
                BlockPos core = box.offset(2, 1, 2);
                check.accept(String.format("the held explosion (containment rated %.0f): shell %d/%d intact, fuel debris left inside", heldRating, intact, total),
                        intact == total && level.getBlockState(core).is(Registration.FUEL_DEBRIS.get()));
                int debris = 0;
                for (BlockPos pos : BlockPos.betweenClosed(open.offset(-30, -16, -30), open.offset(30, 8, 30))) {
                    var state = level.getBlockState(pos);
                    if (state.is(Registration.FUEL_DEBRIS.get()) || state.is(Registration.RADIOACTIVE_GRAPHITE_DEBRIS.get())) debris++;
                }
                check.accept(String.format("the open explosion: %d debris blocks landed once the crater was done, fuel debris at the core", debris),
                        debris > 5 && level.getBlockState(open).is(Registration.FUEL_DEBRIS.get()));
                // Leave nothing behind for the radiation tests nearby.
                for (BlockPos pos : BlockPos.betweenClosed(open.offset(-56, -16, -56), open.offset(56, 24, 56))) {
                    var state = level.getBlockState(pos);
                    if (state.is(Registration.FUEL_DEBRIS.get()) || state.is(Registration.RADIOACTIVE_GRAPHITE_DEBRIS.get()))
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                }
            }
            default -> {}
        }
    }

    private static void shell(ServerLevel level, BlockPos at, int size, Block block) {
        for (int x = 0; x < size; x++) for (int y = 0; y < size; y++) for (int z = 0; z < size; z++) {
            boolean edge = x == 0 || y == 0 || z == 0 || x == size - 1 || y == size - 1 || z == size - 1;
            level.setBlock(at.offset(x, y, z), edge ? block.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
        }
    }

    private static void clear(ServerLevel level, BlockPos from, BlockPos to) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
    }
}
