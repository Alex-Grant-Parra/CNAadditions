package com.cnaadditions.selftest;

import com.cnaadditions.CnaAdditions;
import com.cnaadditions.fuel.FluidContainerItem;
import com.cnaadditions.fuel.FluidContainers;
import com.cnaadditions.fuel.ProcessFluids;
import com.cnaadditions.radiation.Radiation;
import com.simibubi.create.content.fluids.transfer.GenericItemEmptying;
import com.simibubi.create.content.fluids.transfer.GenericItemFilling;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.FluidStack;

/** Every fluid of the mod has a bucket or tank that Create fills and empties, and that cannot be poured away. */
final class FluidContainerSelfTest {
    private FluidContainerSelfTest() {}

    static void run(ServerLevel level, BlockPos pos, BiConsumer<String, Boolean> check) {
        int fluids = 0;
        for (Fluid fluid : BuiltInRegistries.FLUID) {
            ResourceLocation id = BuiltInRegistries.FLUID.getKey(fluid);
            if (!id.getNamespace().equals(CnaAdditions.MOD_ID) || !fluid.isSource(fluid.defaultFluidState())) continue;
            fluids++;
            ItemStack buckets = new ItemStack(Items.BUCKET, 2);
            FluidStack supply = new FluidStack(fluid, 1500);
            int needed = GenericItemFilling.getRequiredAmountForItem(level, buckets, supply);
            ItemStack filled = needed == 1000 ? GenericItemFilling.fillItem(level, needed, buckets, supply) : ItemStack.EMPTY;
            boolean fills = filled.getItem() instanceof FluidContainerItem c && c.content == fluid
                    && BuiltInRegistries.ITEM.getKey(c).getPath().equals(id.getPath() + "_bucket")
                    && supply.getAmount() == 500 && buckets.getCount() == 1;
            check.accept("a Spout fills a bucket with " + id + ": " + filled, fills);
            if (!fills) continue;
            check.accept(filled + " radiates like 1000 mB of its fluid",
                    Math.abs(Radiation.stackStrength(filled) - Radiation.fluidStrength(new FluidStack(fluid, 1000))) < 1e-6);
            var emptied = GenericItemEmptying.canItemBeEmptied(level, filled) ? GenericItemEmptying.emptyItem(level, filled.copy(), false) : null;
            check.accept(filled + " empties into 1000 mB and a bucket", emptied != null && emptied.getSecond().is(Items.BUCKET)
                    && emptied.getFirst().getFluid() == fluid && emptied.getFirst().getAmount() == 1000);
        }
        check.accept("all " + fluids + " fluids have a container (" + FluidContainers.ALL.size() + ")", fluids == 28 && FluidContainers.ALL.size() == 28);

        // Used on the ground, it keeps its contents and leaves the plant there alone.
        BlockState grass = Blocks.SHORT_GRASS.defaultBlockState();
        level.setBlock(pos.below(), Blocks.GRASS_BLOCK.defaultBlockState(), 3);
        level.setBlock(pos, grass, 3);
        var player = FakePlayerFactory.getMinecraft(level);
        player.moveTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 0, 90);
        ItemStack waste = new ItemStack(ProcessFluids.FISSION_PRODUCT_WASTE.bucket.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, waste);
        ItemStack after = waste.use(level, player, InteractionHand.MAIN_HAND).getObject();
        boolean poured = ((FluidContainerItem) waste.getItem()).emptyContents(player, level, pos, null, waste);
        check.accept("a waste bucket cannot be poured out: " + after + " over " + level.getBlockState(pos),
                after.is(waste.getItem()) && !poured && level.getBlockState(pos) == grass);

        // A player's click empties it into a basin and takes it out again.
        level.setBlock(pos, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:basin")).defaultBlockState(), 3);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        level.getBlockState(pos).useItemOn(player.getMainHandItem(), level, player, InteractionHand.MAIN_HAND, hit);
        FluidStack inTank = contents(level, pos);
        ItemStack empty = player.getMainHandItem().copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
        level.getBlockState(pos).useItemOn(player.getMainHandItem(), level, player, InteractionHand.MAIN_HAND, hit);
        boolean back = player.getMainHandItem().is(waste.getItem()) || player.getInventory().contains(new ItemStack(waste.getItem()));
        check.accept("clicking a basin empties the waste bucket (" + inTank + ", " + empty + ") and refills it " + back,
                inTank.getAmount() == 1000 && inTank.getFluid() == ProcessFluids.FISSION_PRODUCT_WASTE.get() && empty.is(Items.BUCKET) && back
                        && contents(level, pos).isEmpty());
        player.getInventory().clearContent();
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
    }

    private static FluidStack contents(ServerLevel level, BlockPos pos) {
        var tanks = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, null);
        for (int i = 0; i < tanks.getTanks(); i++)
            if (!tanks.getFluidInTank(i).isEmpty()) return tanks.getFluidInTank(i).copy();
        return FluidStack.EMPTY;
    }
}
