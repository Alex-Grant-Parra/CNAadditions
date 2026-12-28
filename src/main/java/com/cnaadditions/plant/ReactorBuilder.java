package com.cnaadditions.plant;

import com.cnaadditions.Registration;
import com.cnaadditions.client.ponder.PonderLayouts;
import com.cnaadditions.coolant.CalandriaBlockEntity;
import com.cnaadditions.coolant.CoolantFluids;
import com.cnaadditions.coolant.CoolantPortBlockEntity;
import com.cnaadditions.fuel.FuelChannel;
import com.cnaadditions.msr.OffGasTankBlockEntity;
import com.cnaadditions.msr.PrimaryExchangerBlockEntity;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.cnaadditions.reactor.physics.TripReason;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/**
 * Complete, running reactor plants for operators to place: the Ponder scenes' cores, each with
 * fuel, coolant, a pumped loop through an Emergency Radiator (so nothing has to take the heat away), creative motors and
 * creative Blaze Burners.
 * Positions are those of {@link PonderLayouts}; y 1 is the lowest layer of the plant.
 */
public final class ReactorBuilder {
    public enum Plant { RBMK, MAGNOX, CANDU, PWR, PEBBLE_BED, MSR }

    private static final int PUMP_RPM = 256;
    /** A molten salt plant takes this long at most to fill and be reset, in ticks. */
    private static final int MSR_PATIENCE = 20 * 60 * 10;

    /** A plant's blocks, in plant coordinates, with the speed of each creative motor. */
    public static final class Blueprint {
        public final Plant plant;
        public final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        private final Map<BlockPos, Integer> motors = new LinkedHashMap<>();
        /** The Coolant Ports or exchanger the cooling loops serve, filled when built. */
        private final List<BlockPos> coolantAt = new ArrayList<>();

        private Blueprint(Plant plant) {
            this.plant = plant;
        }

        public BoundingBox bounds() {
            return BoundingBox.encapsulatingPositions(blocks.keySet()).orElseThrow();
        }
    }

    /** A molten salt plant waiting to be fed and then started. */
    private static final class Starting {
        final ServerLevel level;
        final BlockPos origin;
        int age;
        boolean fed;

        Starting(ServerLevel level, BlockPos origin) {
            this.level = level;
            this.origin = origin;
        }
    }

    private static final List<Starting> starting = new ArrayList<>();

    private ReactorBuilder() {}

    public static Blueprint blueprint(Plant plant) {
        Blueprint b = new Blueprint(plant);
        String scene = switch (plant) {
            case RBMK, MAGNOX -> "coolant_loop";
            case CANDU -> "calandria";
            case PWR -> "pwr";
            case PEBBLE_BED -> "pebble_bed";
            case MSR -> "msr";
        };
        // y 0 is the scene's base plate: the plant stands on the ground it is placed on instead.
        PonderLayouts.build(scene, (pos, state) -> {
            if (pos.getY() > 0 && !state.isAir()) b.blocks.put(pos.immutable(), state);
        });
        // The scenes' motors turn at Create's default speed; loops get their own below.
        b.blocks.forEach((pos, state) -> {
            if (state.getBlock() == block("create", "creative_motor")) b.motors.put(pos, 128);
        });
        switch (plant) {
            case RBMK, MAGNOX -> {
                // The scene's loop goes through a Heat Exchanger that needs something to take the heat.
                remove(b, PonderLayouts.STEAM_LINE);
                remove(b, PonderLayouts.WATER_LINE);
                remove(b, PonderLayouts.LOOP_EXCHANGER, new BlockPos(1, 1, 1), new BlockPos(0, 1, 1));
                loop(b, PonderLayouts.LOOP_PORT, Direction.NORTH, Direction.WEST, Direction.UP, Direction.WEST);
            }
            case CANDU -> {
                BlockPos port = PonderLayouts.CANDU_COOLANT;
                remove(b, port.above(), port.above(2), port.east(), port.east(2));
                loop(b, port, Direction.EAST, Direction.UP, Direction.NORTH, Direction.SOUTH);
            }
            case PWR -> {
                // A port in the wall has one free face and a loop needs two: it moves to the vessel's edge.
                BlockPos old = PonderLayouts.PWR_COOLANT, port = new BlockPos(2, 3, 2);
                remove(b, old.north(), old.north(2));
                b.blocks.put(old, Registration.PRESSURE_VESSEL.get().defaultBlockState());
                b.blocks.put(port, Registration.COOLANT_PORT.get().defaultBlockState());
                loop(b, port, Direction.NORTH, Direction.WEST, Direction.UP, Direction.WEST);
            }
            case PEBBLE_BED -> {
                BlockPos port = PonderLayouts.PEBBLE_COOLANT;
                remove(b, port.north(), port.north(2));
                loop(b, port, Direction.NORTH, Direction.WEST, Direction.UP, Direction.WEST);
            }
            case MSR -> {
                BlockPos exchanger = PonderLayouts.MSR_EXCHANGER;
                remove(b, exchanger.north(), exchanger.north(2));
                loop(b, exchanger, Direction.NORTH, Direction.WEST, Direction.UP, Direction.WEST);
            }
        }
        return b;
    }

    /**
     * A cooling loop off two free faces of {@code port}: hot coolant leaves face {@code out} through a pump into an
     * Emergency Radiator two blocks away, and returns through a second pump into face {@code back}. Each pump has its own
     * cogwheel and creative motor, on the given sides.
     */
    private static void loop(Blueprint b, BlockPos port, Direction out, Direction back, Direction cog1, Direction cog2) {
        BlockPos hotPump = port.relative(out), radiator = port.relative(out, 2), coldPump = hotPump.relative(back);
        BlockState pipe = block("create", "fluid_pipe").defaultBlockState();
        BlockState pump = block("create", "mechanical_pump").defaultBlockState();
        b.blocks.put(hotPump, pump.setValue(BlockStateProperties.FACING, out));
        b.blocks.put(radiator, Registration.EMERGENCY_RADIATOR.get().defaultBlockState());
        b.blocks.put(radiator.relative(back), pipe);
        b.blocks.put(coldPump, pump.setValue(BlockStateProperties.FACING, out.getOpposite()));
        b.blocks.put(port.relative(back), pipe);
        drive(b, hotPump.relative(cog1), out.getAxis());
        drive(b, coldPump.relative(cog2), out.getAxis());
        b.coolantAt.add(port);
    }

    /** A cogwheel at pos on the pump's axis, turned by a creative motor beside it. */
    private static void drive(Blueprint b, BlockPos pos, Direction.Axis axis) {
        Direction facing = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
        b.blocks.put(pos, block("create", "cogwheel").defaultBlockState().setValue(BlockStateProperties.AXIS, axis));
        BlockPos motor = pos.relative(facing.getOpposite());
        b.blocks.put(motor, block("create", "creative_motor").defaultBlockState().setValue(BlockStateProperties.FACING, facing));
        b.motors.put(motor, PUMP_RPM);
    }

    private static void remove(Blueprint b, BlockPos... positions) {
        for (BlockPos p : positions) b.blocks.remove(p);
    }

    /** Places the plant with its plant coordinate (0, 0, 0) at origin, then fuels, fills and powers it. */
    public static void build(ServerLevel level, BlockPos origin, Blueprint b) {
        b.blocks.forEach((pos, state) -> level.setBlock(origin.offset(pos), state, Block.UPDATE_ALL));
        // Pipes and other connecting blocks take their shape from neighbours placed after them.
        for (BlockPos pos : b.blocks.keySet()) {
            BlockPos at = origin.offset(pos);
            BlockState state = level.getBlockState(at), shaped = Block.updateFromNeighbourShapes(state, level, at);
            if (shaped != state) level.setBlock(at, shaped, Block.UPDATE_CLIENTS);
        }
        for (BlockPos pos : b.blocks.keySet()) equip(level, origin.offset(pos), b.plant);
        for (BlockPos port : b.coolantAt) fillCoolant(level, origin.offset(port), b.plant);
        b.motors.forEach((pos, rpm) -> {
            if (level.getBlockEntity(origin.offset(pos)) instanceof SmartBlockEntity motor) {
                ScrollValueBehaviour speed = motor.getBehaviour(ScrollValueBehaviour.TYPE);
                if (speed != null) speed.setValue(rpm);
            }
        });
        if (b.plant == Plant.MSR) starting.add(new Starting(level, origin.immutable()));
    }

    /** Fuel, moderator, gas and burner settings for whatever stands at pos. */
    private static void equip(ServerLevel level, BlockPos pos, Plant plant) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof FuelChannel channel) {
            Item fuel = switch (plant) {
                case RBMK -> Registration.LEU2_FUEL_ASSEMBLY.get();
                case MAGNOX -> Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get();
                case CANDU -> Registration.NATURAL_URANIUM_FUEL_BUNDLE.get();
                case PWR -> Registration.LEU45_FUEL_ASSEMBLY.get();
                case PEBBLE_BED -> Registration.LEU12_FUEL_PEBBLE.get();
                case MSR -> null;
            };
            if (fuel != null) channel.cnaadditions$load(new ItemStack(fuel));
        } else if (be instanceof CalandriaBlockEntity tank) {
            tank.fluidHandler().fill(new FluidStack(CoolantFluids.HEAVY_WATER.get(), CalandriaBlockEntity.CAPACITY), FluidAction.EXECUTE);
        } else if (be instanceof OffGasTankBlockEntity tank) {
            tank.fluidHandler().fill(new FluidStack(CoolantFluids.HELIUM.get(), OffGasTankBlockEntity.CAPACITY), FluidAction.EXECUTE);
        } else if (level.getBlockState(pos).getBlock() == block("create", "blaze_burner") && be != null) {
            // A creative burner keeps the heat level it was placed with for good.
            CompoundTag tag = be.saveWithoutMetadata(level.registryAccess());
            tag.putBoolean("isCreative", true);
            be.loadWithComponents(tag, level.registryAccess());
            be.setChanged();
        }
    }

    private static void fillCoolant(ServerLevel level, BlockPos pos, Plant plant) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof PrimaryExchangerBlockEntity exchanger) {
            exchanger.fluidHandler().fill(new FluidStack(CoolantFluids.COOLANT_SALT.get(), PrimaryExchangerBlockEntity.CAPACITY), FluidAction.EXECUTE);
        } else if (be instanceof CoolantPortBlockEntity port) {
            Fluid coolant = switch (plant) {
                case RBMK, PWR -> Fluids.WATER;
                case MAGNOX -> carbonDioxide();
                case CANDU -> CoolantFluids.HEAVY_WATER.get();
                case PEBBLE_BED -> CoolantFluids.HELIUM.get();
                case MSR -> null;
            };
            if (coolant != null) port.fluidHandler().fill(new FluidStack(coolant, CoolantPortBlockEntity.CAPACITY), FluidAction.EXECUTE);
        }
    }

    /** TFMG's carbon dioxide, or an empty fluid without it. */
    public static Fluid carbonDioxide() {
        return BuiltInRegistries.FLUID.get(ResourceLocation.fromNamespaceAndPath("tfmg", "carbon_dioxide"));
    }

    /**
     * Molten salt plants: the controller has to find the plant before salt can be fed, and the reactor trips while the
     * salt is out of the core, so it is reset once the loop has filled.
     */
    public static void onServerTick(ServerTickEvent.Post event) {
        starting.removeIf(s -> s.level.getServer() == event.getServer() && step(s));
    }

    /** One tick of starting a molten salt plant; true when there is nothing left to do. */
    private static boolean step(Starting s) {
        if (++s.age > MSR_PATIENCE) return true;
        BlockPos at = s.origin.offset(PonderLayouts.MSR_CONTROLLER);
        if (s.age % 20 != 0 || !s.level.isLoaded(at)) return false;
        if (!(s.level.getBlockEntity(at) instanceof ReactorControllerBlockEntity c)) return true;
        if (c.plant() == null || !c.plant().valid()) return false;
        if (!s.fed) {
            for (int i = 0; i < 36; i++) c.msrFeed(new ItemStack(Registration.U233_FUEL_SALT.get()), false);
            for (int i = 0; i < 4; i++) c.msrFeed(new ItemStack(Registration.CARRIER_SALT.get()), false);
            // As if the heaters had had their time: salt just above its freezing point's reach.
            c.salt().setTemperatures(560, 560, 560, 560);
            s.fed = true;
            return false;
        }
        if (!c.salt().filled()) return false;
        if (!c.core().tripped()) return true;
        if (c.core().tripReason() == TripReason.SALT_DRAINED || c.core().tripReason() == TripReason.LOW_FLOW) {
            c.salt().setFlow(1);
            c.interact(false);
        }
        return !c.core().tripped();
    }

    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        starting.clear();
    }

    @Nullable
    private static Block block(String namespace, String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(namespace, id));
    }
}
