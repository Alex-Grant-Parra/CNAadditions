package com.cnaadditions.pressure;

import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.cnaadditions.reactor.control.ReactorStructure;
import com.cnaadditions.reactor.physics.PrimaryLoop;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.BlockEvent;

/** A part under pressure breaks only for a player who is sneaking, so a misclick never opens a reactor. */
public final class PressureEvents {
    private PressureEvents() {}

    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getPlayer().isShiftKeyDown() || !(event.getLevel() instanceof Level level) || level.isClientSide) return;
        double bar = pressureBehind(level, event.getPos(), event.getState());
        if (bar <= PrimaryLoop.SAFE) return;
        event.setCanceled(true);
        event.getPlayer().displayClientMessage(Component.translatable("cnaadditions.pressure.sneak_to_break",
                PressuriserBlockEntity.bar(bar)).withStyle(ChatFormatting.RED), true);
    }

    /** Pressure that breaking this block would let out, bar; atmospheric when it holds none. */
    public static double pressureBehind(Level level, BlockPos pos, BlockState state) {
        if (level.getBlockEntity(pos) instanceof SteamGeneratorBlockEntity sg) return sg.pressure();
        if (!PressureVessel.isShell(state)) return PrimaryLoop.ATMOSPHERIC;
        ReactorControllerBlockEntity c = ReactorStructure.findController(level, pos);
        return c != null && c.holdsPressure(pos) ? c.pressure() : PrimaryLoop.ATMOSPHERIC;
    }
}
