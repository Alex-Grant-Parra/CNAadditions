package com.cnaadditions.selftest;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.fuel.FuelAssemblyItem;
import com.cnaadditions.fuel.FuelChannel;
import com.cnaadditions.fuel.PortMode;
import com.cnaadditions.fuel.RefuellingPort;
import com.cnaadditions.fuel.RefuellingPortAccess;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlock;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlockEntity;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;

/**
 * In-world checks of fuel assemblies and refuelling ports, run from {@link SelfTest}. No controller: these rods run
 * as plain CNA rods, which burn their assembly one tick of life per tick.
 * <pre>
 *   auto line (x=0):  port at y=3 facing up, channels y=2 (spent), y=1 (empty), y=0 (part burnt)
 *   old fuel (x=5):   a rod with CNA fuel and no assembly, as in a world from before this version
 *   push line (y=0):  port x=10 facing west, channels x=11 (fresh-ish), x=12 (empty), x=13 (nearly spent), port x=14
 * </pre>
 */
final class FuelSelfTest {
    private static BlockPos o;
    private static double savedInterval;

    private FuelSelfTest() {}

    static void tick(ServerLevel level, int tick, BlockPos origin, BiConsumer<String, Boolean> check) {
        switch (tick) {
            case 20 -> build(level, origin, check);
            case 23 -> checkMigration(level, check);
            case 30 -> level.setBlock(o.offset(10, 1, 0), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            case 32 -> checkPush(level, check);
            case 33 -> level.setBlock(o.offset(10, 1, 0), Blocks.AIR.defaultBlockState(), 3);
            case 36 -> level.setBlock(o.offset(10, 1, 0), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            case 38 -> check.accept("push-through with no fresh fuel does nothing: " + status(level, o.offset(10, 0, 0)),
                    channel(level, o.offset(11, 0, 0)).cnaadditions$hasAssembly()
                            && !channel(level, o.offset(13, 0, 0)).cnaadditions$hasAssembly()
                            && status(level, o.offset(10, 0, 0)).equals("cnaadditions.port.status.no_fuel"));
            case 110 -> checkAutoSwap(level, check);
            case 111 -> level.destroyBlock(o.offset(0, 0, 0), false);
            case 113 -> checkBreakDrop(level, check);
            default -> {}
        }
    }

    private static void build(ServerLevel level, BlockPos origin, BiConsumer<String, Boolean> check) {
        o = origin;
        for (int cx = -1; cx <= 2; cx++)
            for (int cz = -1; cz <= 1; cz++)
                level.setChunkForced((o.getX() >> 4) + cx, (o.getZ() >> 4) + cz, true);
        savedInterval = CnaConfig.params().portSwapInterval;
        CnaConfig.params().portSwapInterval = 0.5; // swap every half second instead of every 10 s, for the test
        for (int x = -2; x <= 16; x++)
            for (int y = -1; y <= 5; y++)
                for (int z = -2; z <= 2; z++)
                    level.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
        Block rod = cna("reactor_rod"), port = cna("reactor_fuel_acceptor");
        int life = FuelAssemblyItem.life(new ItemStack(Registration.LEGACY_FUEL_ASSEMBLY.get()));

        // Auto-swap line.
        for (int y = 0; y <= 2; y++) level.setBlock(o.offset(0, y, 0), rod.defaultBlockState(), 3);
        level.setBlock(o.offset(0, 3, 0), port.defaultBlockState().setValue(ReactorFuelAcceptorBlock.FACING, Direction.UP), 3);
        channel(level, o.offset(0, 2, 0)).cnaadditions$load(assembly(0));
        channel(level, o.offset(0, 0, 0)).cnaadditions$load(assembly(life / 2));
        check.accept("a channel loaded with a spent assembly holds it at zero life",
                channel(level, o.offset(0, 2, 0)).cnaadditions$hasAssembly() && channel(level, o.offset(0, 2, 0)).cnaadditions$remaining() == 0);
        check.accept("rod comparator: half-burnt assembly reads 8, empty channel 0: "
                        + analog(level, o.offset(0, 0, 0)) + ", " + analog(level, o.offset(0, 1, 0)),
                analog(level, o.offset(0, 0, 0)) == 8 && analog(level, o.offset(0, 1, 0)) == 0);

        IItemHandler items = level.getCapability(Capabilities.ItemHandler.BLOCK, o.offset(0, 3, 0), Direction.UP);
        check.accept("the port offers 6 slots to automation: " + (items == null ? "none" : items.getSlots()), items != null && items.getSlots() == 6);
        if (items == null) return;
        ItemStack fuel = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("create_new_age", "nuclear_fuel")), 24);
        ItemStack left = insert(items, fuel);
        check.accept("the port takes CNA Nuclear Fuel: " + left.getCount() + " left over", left.isEmpty());
        check.accept("the port refuses other items", insert(items, new ItemStack(Items.DIRT, 4)).getCount() == 4);
        check.accept("the port refuses spent assemblies as fuel", insert(items, assembly(0)).getCount() == 1);
        check.accept("automation cannot pull fresh fuel back out", items.extractItem(0, 64, true).isEmpty());

        // An old rod: CNA fuel and no assembly.
        level.setBlock(o.offset(5, 0, 0), rod.defaultBlockState(), 3);
        ((ReactorRodBlockEntity) level.getBlockEntity(o.offset(5, 0, 0))).fuel = 777;

        // Push-through line: port at x=10 facing west pushes east; port at x=14 catches what comes out.
        for (int x = 11; x <= 13; x++) level.setBlock(o.offset(x, 0, 0), rod.defaultBlockState(), 3);
        level.setBlock(o.offset(10, 0, 0), port.defaultBlockState().setValue(ReactorFuelAcceptorBlock.FACING, Direction.WEST), 3);
        level.setBlock(o.offset(14, 0, 0), port.defaultBlockState().setValue(ReactorFuelAcceptorBlock.FACING, Direction.EAST), 3);
        ReactorFuelAcceptorBlockEntity pusher = port(level, o.offset(10, 0, 0));
        RefuellingPort.setMode(pusher, PortMode.PUSH_THROUGH);
        check.accept("a port at the other end of the line takes the same mode",
                RefuellingPort.mode(port(level, o.offset(14, 0, 0))) == PortMode.PUSH_THROUGH);
        channel(level, o.offset(11, 0, 0)).cnaadditions$load(assembly(life - 1000));
        channel(level, o.offset(13, 0, 0)).cnaadditions$load(assembly(500));
        pusher.container.setItem(0, new ItemStack(Registration.LEGACY_FUEL_ASSEMBLY.get()));
    }

    private static void checkMigration(ServerLevel level, BiConsumer<String, Boolean> check) {
        FuelChannel old = channel(level, o.offset(5, 0, 0));
        ItemStack a = old.cnaadditions$assembly();
        check.accept("CNA fuel in an old rod becomes a legacy assembly with that life: " + a + ", " + old.cnaadditions$remaining() + " ticks",
                a.is(Registration.LEGACY_FUEL_ASSEMBLY.get()) && old.cnaadditions$remaining() > 700 && old.cnaadditions$remaining() <= 777);
    }

    private static void checkPush(ServerLevel level, BiConsumer<String, Boolean> check) {
        FuelChannel first = channel(level, o.offset(11, 0, 0)), middle = channel(level, o.offset(12, 0, 0)), far = channel(level, o.offset(13, 0, 0));
        int life = FuelAssemblyItem.life(new ItemStack(Registration.LEGACY_FUEL_ASSEMBLY.get()));
        check.accept("push-through: a fresh assembly enters the first channel: " + first.cnaadditions$remaining(),
                first.cnaadditions$remaining() > life - 100);
        check.accept("... the line moves one channel along: " + middle.cnaadditions$remaining() + " in the middle, far end "
                        + (far.cnaadditions$hasAssembly() ? "full" : "empty"),
                middle.cnaadditions$remaining() > life - 1100 && middle.cnaadditions$remaining() < life - 900 && !far.cnaadditions$hasAssembly());
        ItemStack out = port(level, o.offset(14, 0, 0)).container.getItem(RefuellingPort.INPUT_SLOTS);
        check.accept("... and the far-end assembly leaves into the port beyond: " + out + " with " + FuelAssemblyItem.remaining(out) + " ticks",
                FuelAssemblyItem.isAssembly(out) && FuelAssemblyItem.remaining(out) > 0 && FuelAssemblyItem.remaining(out) <= 500);
        int signal = analog(level, o.offset(10, 0, 0));
        check.accept("push-through port comparator reads the far-end channel (empty now): " + signal, signal == 0);
    }

    private static void checkAutoSwap(ServerLevel level, BiConsumer<String, Boolean> check) {
        ReactorFuelAcceptorBlockEntity p = port(level, o.offset(0, 3, 0));
        boolean allLoaded = true;
        for (int y = 0; y <= 2; y++) allLoaded &= channel(level, o.offset(0, y, 0)).cnaadditions$remaining() > 0;
        check.accept("auto-swap: the empty channel is filled and the spent assembly replaced, from Nuclear Fuel packed 12 to an assembly",
                allLoaded && RefuellingPort.freshCount(p.container) == 0);
        IItemHandler items = level.getCapability(Capabilities.ItemHandler.BLOCK, o.offset(0, 3, 0), Direction.UP);
        ItemStack spent = items == null ? ItemStack.EMPTY : items.extractItem(RefuellingPort.INPUT_SLOTS, 1, false);
        check.accept("automation pulls the spent assembly out: " + spent.getHoverName().getString(),
                FuelAssemblyItem.isAssembly(spent) && FuelAssemblyItem.remaining(spent) == 0
                        && spent.getHoverName().getString().contains("Spent"));
        check.accept("auto-swap status once every channel has fuel: " + status(level, o.offset(0, 3, 0)),
                status(level, o.offset(0, 3, 0)).equals("cnaadditions.port.status.idle"));
        int signal = analog(level, o.offset(0, 3, 0));
        check.accept("auto-swap port comparator reads the most burnt channel: " + signal, signal == 8);
        CnaConfig.params().portSwapInterval = savedInterval;
    }

    private static void checkBreakDrop(ServerLevel level, BiConsumer<String, Boolean> check) {
        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(o.offset(0, 0, 0)).inflate(2),
                e -> e.getItem().is(Registration.LEGACY_FUEL_ASSEMBLY.get()));
        int remaining = drops.isEmpty() ? -1 : FuelAssemblyItem.remaining(drops.getFirst().getItem());
        check.accept("breaking a channel drops its assembly with its life kept: " + remaining + " ticks",
                remaining > 0 && remaining < FuelAssemblyItem.life(drops.getFirst().getItem()) / 2);
        drops.forEach(ItemEntity::discard);
    }

    // ------------------------------------------------------------------ helpers

    private static ItemStack insert(IItemHandler items, ItemStack stack) {
        ItemStack left = stack;
        for (int i = 0; i < items.getSlots() && !left.isEmpty(); i++) left = items.insertItem(i, left, false);
        return left;
    }

    private static ItemStack assembly(int remaining) {
        return FuelAssemblyItem.withRemaining(new ItemStack(Registration.LEGACY_FUEL_ASSEMBLY.get()), remaining);
    }

    private static FuelChannel channel(ServerLevel level, BlockPos pos) {
        return (FuelChannel) level.getBlockEntity(pos);
    }

    private static ReactorFuelAcceptorBlockEntity port(ServerLevel level, BlockPos pos) {
        return (ReactorFuelAcceptorBlockEntity) level.getBlockEntity(pos);
    }

    private static String status(ServerLevel level, BlockPos pos) {
        return ((RefuellingPortAccess) port(level, pos)).cnaadditions$port().status;
    }

    private static int analog(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getAnalogOutputSignal(level, pos);
    }

    private static Block cna(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create_new_age", id));
    }
}
