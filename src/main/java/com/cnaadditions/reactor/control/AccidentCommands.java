package com.cnaadditions.reactor.control;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.radiation.Fallout;
import com.cnaadditions.reactor.physics.Params;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Operator commands for trying accidents without a reactor:
 * <ul>
 *   <li>{@code /cnaadditions explode steam <pos> <energy> [channels]}: a core steam explosion at pos. Energy is in
 *       full-power seconds of a core with that many fuelled channels (default: the reference core, see
 *       {@link ReactorAccident#worldEnergy}). Containment around pos is recognised as for a real reactor.</li>
 *   <li>{@code /cnaadditions explode hydrogen <pos> <energy>}: a hydrogen burn at pos.</li>
 *   <li>{@code /cnaadditions fallout [pos]} and {@code /cnaadditions fallout clear}: read or remove fallout.</li>
 * </ul>
 * The server config's damage, debris and fallout switches apply as they do to a real explosion.
 */
public final class AccidentCommands {
    private AccidentCommands() {}

    public static void register(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("cnaadditions").requires(s -> s.hasPermission(2))
                .then(Commands.literal("explode")
                        .then(Commands.literal("steam").then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .then(Commands.argument("energy", DoubleArgumentType.doubleArg(0, 1.0e6)).executes(c -> explode(c, false, -1))
                                        .then(Commands.argument("channels", IntegerArgumentType.integer(1, 100000))
                                                .executes(c -> explode(c, false, IntegerArgumentType.getInteger(c, "channels")))))))
                        .then(Commands.literal("hydrogen").then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .then(Commands.argument("energy", DoubleArgumentType.doubleArg(0, 1.0e6)).executes(c -> explode(c, true, -1))))))
                .then(Commands.literal("fallout")
                        .executes(c -> fallout(c, BlockPos.containing(c.getSource().getPosition())))
                        .then(Commands.literal("clear").executes(AccidentCommands::clearFallout))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(c -> fallout(c, BlockPosArgument.getLoadedBlockPos(c, "pos"))))));
    }

    /** channels: the size of core the steam explosion stands for (-1: the reference core, so energy is used as given). */
    private static int explode(CommandContext<CommandSourceStack> c, boolean hydrogen, int channels) throws CommandSyntaxException {
        ServerLevel level = c.getSource().getLevel();
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(c, "pos");
        Params p = CnaConfig.params();
        double energy = DoubleArgumentType.getDouble(c, "energy");
        if (channels > 0) energy = ReactorAccident.worldEnergy(energy, channels, p);
        Containment containment = Containment.scan(level, pos, p);
        ReactorAccident.Outcome out = hydrogen
                ? ReactorAccident.hydrogenBurn(level, Vec3.atCenterOf(pos), containment, energy, p)
                : ReactorAccident.steamExplosion(level, List.of(pos), List.of(), containment, energy, p);
        Component kind = out.kind().equals("open") ? Component.translatable("commands.cnaadditions.explode.open")
                : Component.translatable("commands.cnaadditions.explode." + out.kind(), String.format("%.0f", containment.rating));
        String key = hydrogen ? "commands.cnaadditions.explode.hydrogen" : "commands.cnaadditions.explode.steam";
        double shown = energy;
        String radius = String.format("%.1f", out.radius()), amount = String.format("%.1f", shown);
        c.getSource().sendSuccess(() -> hydrogen
                ? Component.translatable(key, amount, pos.toShortString(), kind, radius, out.blocks())
                : Component.translatable(key, amount, p.explosionReferenceChannels, pos.toShortString(), kind, radius, out.blocks()), true);
        return Math.max(1, out.blocks());
    }

    private static int fallout(CommandContext<CommandSourceStack> c, BlockPos pos) {
        ServerLevel level = c.getSource().getLevel();
        double mSv = Fallout.get(level).level(level, pos);
        c.getSource().sendSuccess(() -> Component.translatable("commands.cnaadditions.fallout", pos.toShortString(),
                String.format("%.4f", mSv)), false);
        return (int) Math.ceil(mSv * 1000);
    }

    private static int clearFallout(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        Fallout.get(level).clear();
        c.getSource().sendSuccess(() -> Component.translatable("commands.cnaadditions.fallout.cleared"), true);
        return 1;
    }
}
