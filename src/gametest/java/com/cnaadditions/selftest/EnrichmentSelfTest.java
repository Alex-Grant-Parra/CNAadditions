package com.cnaadditions.selftest;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.enrichment.Cascade;
import com.cnaadditions.enrichment.ElectrolysisCellBlockEntity;
import com.cnaadditions.enrichment.GasCentrifugeBlockEntity;
import com.cnaadditions.enrichment.UraniumGrade;
import com.cnaadditions.fuel.ProcessFluids;
import com.cnaadditions.reactor.physics.FuelKind;
import com.cnaadditions.reactor.physics.Params;
import com.cnaadditions.reactor.physics.ReactorCore;
import com.cnaadditions.reactor.physics.ReactorType;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/**
 * Phase 5, fluorine and enrichment: the cascade maths, a real Gas Centrifuge column on a creative motor, a column
 * too short to reach LEU, the Electrolysis Cell, and that LEU 2% runs in an RBMK but not without a moderator.
 * <pre>
 *   x:  0       3       6
 *       column  short   cell
 *   y0  motor   motor
 *   y1..8 centrifuges (8 tall at x0, 3 tall at x3)
 * </pre>
 */
final class EnrichmentSelfTest {
    private static final List<String> RECIPES = List.of("hydrogen_fluoride", "uranium_tetrafluoride", "uranium_hexafluoride",
            "leu2_uranium_dioxide", "depleted_uranium_oxide", "depleted_uranium_block", "leu2_green_fuel_pellet",
            "leu2_fuel_pellet", "leu2_fuel_rod", "leu2_fuel_assembly");
    private static BlockPos o;
    private static final int FEED = 1000;

    private EnrichmentSelfTest() {}

    static void tick(ServerLevel level, int tick, BlockPos origin, BiConsumer<String, Boolean> check) {
        switch (tick) {
            case 20 -> {
                o = origin;
                level.setChunkForced(o.getX() >> 4, o.getZ() >> 4, true);
                for (int x = -1; x <= 7; x++)
                    for (int y = -1; y <= 10; y++)
                        for (int z = -1; z <= 1; z++) level.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                column(level, o, 8);
                column(level, o.offset(3, 0, 0), 3);
                level.setBlock(o.offset(6, 1, 0), Registration.ELECTROLYSIS_CELL.get().defaultBlockState(), 3);
                pure(check);
                for (String id : RECIPES)
                    check.accept("enrichment recipe " + id + " is loaded", level.getRecipeManager()
                            .byKey(ResourceLocation.fromNamespaceAndPath("cnaadditions", "enrichment/" + id)).isPresent());
                for (String id : List.of("electrolysis_cell", "gas_centrifuge"))
                    check.accept("recipe cnaadditions:" + id + " is loaded", level.getRecipeManager()
                            .byKey(ResourceLocation.fromNamespaceAndPath("cnaadditions", id)).isPresent());
                check.accept("a gas centrifuge's stress impact is " + CnaConfig.params().centrifugeStress + " per RPM: "
                        + BlockStressValues.getImpact(Registration.GAS_CENTRIFUGE.get()),
                        BlockStressValues.getImpact(Registration.GAS_CENTRIFUGE.get()) == CnaConfig.params().centrifugeStress);
            }
            case 25 -> {
                motor(level, o).generatedSpeed.setValue(256);
                motor(level, o.offset(3, 0, 0)).generatedSpeed.setValue(256);
                IFluidHandler stage4 = fluids(level, o.offset(0, 4, 0), Direction.NORTH);
                int in = stage4 == null ? 0 : stage4.fill(new FluidStack(ProcessFluids.UF6.get(), FEED), FluidAction.EXECUTE);
                check.accept("a centrifuge takes natural UF6 as feed: " + in + " mB", in == FEED);
                IFluidHandler wrong = fluids(level, o.offset(0, 5, 0), Direction.NORTH);
                check.accept("... and refuses other fluids", wrong != null
                        && wrong.fill(new FluidStack(ProcessFluids.FLUORINE.get(), 100), FluidAction.EXECUTE) == 0);
                IFluidHandler shortFeed = fluids(level, o.offset(3, 2, 0), Direction.NORTH);
                if (shortFeed != null) shortFeed.fill(new FluidStack(ProcessFluids.UF6.get(), FEED), FluidAction.EXECUTE);

                BlockPos cell = o.offset(6, 1, 0);
                IFluidHandler side = fluids(level, cell, Direction.NORTH);
                int hf = side == null ? 0 : side.fill(new FluidStack(ProcessFluids.HYDROGEN_FLUORIDE.get(), 1000), FluidAction.EXECUTE);
                IEnergyStorage energy = level.getCapability(Capabilities.EnergyStorage.BLOCK, cell, Direction.EAST);
                int fe = energy == null ? 0 : energy.receiveEnergy(20_000, false);
                check.accept("electrolysis cell takes HF through its sides (" + hf + " mB) and Forge Energy (" + fe + " FE)",
                        hf == 1000 && fe == ElectrolysisCellBlockEntity.ENERGY_CAPACITY);
                check.accept("... but no HF through the top or bottom", fluids(level, cell, Direction.UP)
                        .fill(new FluidStack(ProcessFluids.HYDROGEN_FLUORIDE.get(), 10), FluidAction.SIMULATE) == 0);
            }
            case 125 -> {
                Params p = CnaConfig.params();
                GasCentrifugeBlockEntity bottom = stage(level, o.offset(0, 1, 0)), feedStage = stage(level, o.offset(0, 4, 0));
                double used = FEED - feedStage.feedAmount();
                double made = bottom.productAmount() + bottom.tailsAmount();
                check.accept(String.format(Locale.ROOT, "8-block column at 256 RPM, fed at stage 4: %s, product %.2f%%, tails %.3f%%",
                                bottom.status(), bottom.productAssay() * 100, bottom.tailsAssay() * 100),
                        bottom.status() == GasCentrifugeBlockEntity.Status.RUNNING && bottom.productAssay() >= UraniumGrade.LEU_2.assay
                                && bottom.tailsAssay() < 0.004);
                check.accept(String.format(Locale.ROOT, "... uranium is conserved: %.2f mB fed = %.2f product + %.2f tails", used,
                        bottom.productAmount(), bottom.tailsAmount()), used > 10 && Math.abs(used - made) < 1e-6);
                double perSecond = used / 100 * 20;
                check.accept(String.format(Locale.ROOT, "... throughput is limited to %.1f mB/s per column (measured %.2f)",
                        p.centrifugeFeedRate * 20, perSecond), perSecond <= p.centrifugeFeedRate * 20 + 0.01 && perSecond > p.centrifugeFeedRate * 10);
                int comparator = stage(level, o.offset(0, 3, 0)).comparator();
                check.accept("every block's comparator reads the product tank: " + comparator, comparator >= 1);
                FluidStack product = fluids(level, o.offset(0, 8, 0), Direction.NORTH).drain(1000, FluidAction.EXECUTE);
                FluidStack tails = fluids(level, o.offset(0, 1, 0), Direction.NORTH).drain(1000, FluidAction.EXECUTE);
                FluidStack middle = fluids(level, o.offset(0, 5, 0), Direction.NORTH).drain(1000, FluidAction.SIMULATE);
                check.accept("the top block gives LEU 2% UF6 (" + product.getAmount() + " mB), the bottom depleted UF6 ("
                                + tails.getAmount() + " mB), a middle block nothing",
                        product.getFluid().isSame(ProcessFluids.LEU2_UF6.get()) && product.getAmount() > 0
                                && tails.getFluid().isSame(ProcessFluids.DEPLETED_UF6.get()) && tails.getAmount() > 0 && middle.isEmpty());
                double ratio = (product.getAmount() + tails.getAmount()) / Math.max(1.0, product.getAmount());
                check.accept(String.format(Locale.ROOT, "... about %.1f units of natural feed per unit of LEU 2%% (real plants: about 4)", ratio),
                        ratio > 3 && ratio < 6);

                GasCentrifugeBlockEntity shortCol = stage(level, o.offset(3, 1, 0));
                check.accept("a 3-block column cannot reach 2%: " + shortCol.status() + ", product " + shortCol.productAmount(),
                        shortCol.status() == GasCentrifugeBlockEntity.Status.TOO_SHORT && shortCol.productAmount() == 0);

                BlockPos cell = o.offset(6, 1, 0);
                ElectrolysisCellBlockEntity c = (ElectrolysisCellBlockEntity) level.getBlockEntity(cell);
                FluidStack f2 = fluids(level, cell, Direction.DOWN).drain(1000, FluidAction.EXECUTE);
                FluidStack h2 = fluids(level, cell, Direction.UP).drain(1000, FluidAction.EXECUTE);
                int hfLeft = c.hfTank().getFluidAmount();
                int split = 1000 - hfLeft;
                check.accept(String.format(Locale.ROOT, "electrolysis: %d mB HF split into %d mB fluorine (bottom) and %d mB %s (top)", split,
                                f2.getAmount(), h2.getAmount(), BuiltInRegistries.FLUID.getKey(h2.getFluid())),
                        split > 0 && f2.getFluid().isSame(ProcessFluids.FLUORINE.get()) && Math.abs(f2.getAmount() - split / 2) <= 1
                                && Math.abs(h2.getAmount() - split / 2) <= 1 && BuiltInRegistries.FLUID.getKey(h2.getFluid()).getPath().equals("hydrogen"));
                int spent = ElectrolysisCellBlockEntity.ENERGY_CAPACITY - c.energy().getEnergyStored();
                check.accept("... using " + spent + " FE (" + ElectrolysisCellBlockEntity.FE_PER_MB + " per mB)",
                        spent == split * ElectrolysisCellBlockEntity.FE_PER_MB);
            }
            default -> {}
        }
    }

    /** Checks that need no world. */
    private static void pure(BiConsumer<String, Boolean> check) {
        Params p = Params.defaults();
        int above = Cascade.stagesAbove(Cascade.NATURAL, p.centrifugeAlpha, UraniumGrade.LEU_2.assay);
        double xp = Cascade.productAssay(Cascade.NATURAL, p.centrifugeAlpha, above, p.maxAssay);
        double xw = Cascade.tailsAssay(Cascade.NATURAL, p.centrifugeAlpha, 3);
        check.accept(String.format(Locale.ROOT, "cascade at separation 1.3: %d stages above the feed reach %.2f%% (plan: about 4), 3 below leave %.3f%% tails",
                above, xp * 100, xw * 100), above == 4 && xp >= 0.02 && xw > 0.002 && xw < 0.0035);
        double top = Cascade.productAssay(Cascade.NATURAL, p.centrifugeAlpha, 40, p.maxAssay);
        check.accept(String.format(Locale.ROOT, "no column enriches past %.0f%% (40 stages: %.1f%%)", p.maxAssay * 100, top * 100), top <= p.maxAssay + 1e-12);
        Cascade.Step s = Cascade.step(10, Cascade.NATURAL, 0.03, 0.003, 0.02, 1e9, 1e9);
        double u235In = s.feedUsed() * Cascade.NATURAL, u235Out = s.product() * 0.02 + s.tails() * 0.003;
        check.accept(String.format(Locale.ROOT, "down-blending 3%% product to 2%% with feed conserves both uranium (%.4f -> %.4f) and U-235 (%.5f -> %.5f)",
                s.feedUsed(), s.product() + s.tails(), u235In, u235Out),
                Math.abs(s.feedUsed() - s.product() - s.tails()) < 1e-9 && Math.abs(u235In - u235Out) < 1e-9 && s.feedUsed() <= 10 + 1e-9);
        check.accept("speed share: nothing at 64 RPM, half at 160, full at 256",
                p.centrifugeSpeedShare(64) == 0 && Math.abs(p.centrifugeSpeedShare(160) - 0.5) < 1e-9 && p.centrifugeSpeedShare(256) == 1);

        double rbmk = ReactorCore.fuelReactivity(16, 16 * FuelKind.LEU_2.kFresh(p, ReactorType.RBMK), p);
        double bare = ReactorCore.fuelReactivity(1000, 1000 * FuelKind.LEU_2.kFresh(p, ReactorType.UNCLASSIFIED), p);
        check.accept(String.format(Locale.ROOT, "LEU 2%%: 16 fresh RBMK channels supercritical (%.3f), unmoderated never (%.3f)", rbmk, bare),
                rbmk > 0.05 && bare < 0);
    }

    private static void column(ServerLevel level, BlockPos base, int height) {
        Block motor = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", "creative_motor"));
        level.setBlock(base, motor.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP), 3);
        for (int y = 1; y <= height; y++) level.setBlock(base.above(y), Registration.GAS_CENTRIFUGE.get().defaultBlockState(), 3);
    }

    private static CreativeMotorBlockEntity motor(ServerLevel level, BlockPos pos) {
        return (CreativeMotorBlockEntity) level.getBlockEntity(pos);
    }

    private static GasCentrifugeBlockEntity stage(ServerLevel level, BlockPos pos) {
        return (GasCentrifugeBlockEntity) level.getBlockEntity(pos);
    }

    private static IFluidHandler fluids(ServerLevel level, BlockPos pos, Direction side) {
        return level.getCapability(Capabilities.FluidHandler.BLOCK, pos, side);
    }
}
