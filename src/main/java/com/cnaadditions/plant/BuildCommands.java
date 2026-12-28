package com.cnaadditions.plant;

import com.cnaadditions.plant.ReactorBuilder.Blueprint;
import com.cnaadditions.plant.ReactorBuilder.Plant;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec2;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /cnaadditions build <type> [replace]} (operators): places a complete, running reactor just ahead of you, on the
 * level you stand on. It refuses if anything is in the way unless {@code replace} is given.
 */
public final class BuildCommands {
    /** Blocks left between the player and the plant. */
    private static final int GAP = 2;

    private BuildCommands() {}

    public static void register(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> build = Commands.literal("build");
        for (Plant plant : Plant.values()) {
            build.then(Commands.literal(plant.name().toLowerCase(Locale.ROOT))
                    .executes(c -> run(c, plant, false))
                    .then(Commands.literal("replace").executes(c -> run(c, plant, true))));
        }
        event.getDispatcher().register(Commands.literal("cnaadditions").requires(s -> s.hasPermission(2)).then(build));
    }

    private static int run(CommandContext<CommandSourceStack> c, Plant plant, boolean replace) {
        CommandSourceStack source = c.getSource();
        ServerLevel level = source.getLevel();
        if (plant == Plant.MAGNOX && ReactorBuilder.carbonDioxide() == Fluids.EMPTY) {
            source.sendFailure(Component.translatable("commands.cnaadditions.build.no_co2"));
            return 0;
        }
        Blueprint blueprint = ReactorBuilder.blueprint(plant);
        BlockPos origin = origin(BlockPos.containing(source.getPosition()), source.getRotation(), blueprint.bounds());
        BoundingBox box = blueprint.bounds().moved(origin.getX(), origin.getY(), origin.getZ());
        if (box.minY() < level.getMinBuildHeight() || box.maxY() >= level.getMaxBuildHeight()) {
            source.sendFailure(Component.translatable("commands.cnaadditions.build.height"));
            return 0;
        }
        String from = box.minX() + " " + box.minY() + " " + box.minZ(), to = box.maxX() + " " + box.maxY() + " " + box.maxZ();
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (!level.isLoaded(pos)) {
                source.sendFailure(Component.translatable("commands.cnaadditions.build.unloaded"));
                return 0;
            }
            if (!replace && !level.getBlockState(pos).canBeReplaced()) {
                String at = pos.toShortString();
                source.sendFailure(Component.translatable("commands.cnaadditions.build.blocked", at, from, to));
                return 0;
            }
        }
        ReactorBuilder.build(level, origin, blueprint);
        source.sendSuccess(() -> Component.translatable("commands.cnaadditions.build." + plant.name().toLowerCase(Locale.ROOT), from, to), true);
        return blueprint.blocks.size();
    }

    /** Where plant coordinate (0, 0, 0) goes: the plant centred ahead of the player, its lowest layer at their feet. */
    private static BlockPos origin(BlockPos feet, Vec2 rotation, BoundingBox b) {
        Direction ahead = Direction.fromYRot(rotation.y);
        int x = feet.getX() - (b.minX() + b.maxX()) / 2, z = feet.getZ() - (b.minZ() + b.maxZ()) / 2;
        switch (ahead) {
            case NORTH -> z = feet.getZ() - GAP - b.maxZ();
            case SOUTH -> z = feet.getZ() + GAP - b.minZ();
            case WEST -> x = feet.getX() - GAP - b.maxX();
            default -> x = feet.getX() + GAP - b.minX();
        }
        return new BlockPos(x, feet.getY() - b.minY(), z);
    }
}
