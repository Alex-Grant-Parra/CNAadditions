package com.cnaadditions.selftest;

import com.cnaadditions.CnaAdditions;
import com.cnaadditions.Registration;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import net.createmod.ponder.foundation.ui.PonderUI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Dev-only: with -Dcnaadditions.pondershots=true (gradle runPonderShots, which opens a copy of the self-test world,
 * as Ponder needs a world loaded), opens each Ponder scene, saves a screenshot every few seconds of scene time into
 * run/screenshots/ponder, then closes the game.
 */
@EventBusSubscriber(modid = CnaAdditions.MOD_ID, value = Dist.CLIENT)
public final class PonderShots {
    static final boolean ENABLED = Boolean.getBoolean("cnaadditions.pondershots");
    private static final int STEP = 100;
    private static final List<ItemLike> SUBJECTS = new ArrayList<>();
    private static boolean running, started;
    private static int inWorld;
    private static int subject, time, wait;
    private static PonderUI ui;

    private PonderShots() {}

    private static void start() {
        SUBJECTS.addAll(List.of(Registration.REACTOR_CONTROLLER.get(), Registration.BORON_CARBIDE_CONTROL_ROD.get(),
                Registration.NEUTRON_DETECTOR.get(), Registration.LEGACY_FUEL_ASSEMBLY.get(), Registration.GRAPHITE_BLOCK.get(),
                Registration.HEAT_EXCHANGER.get(), Registration.ELECTROLYSIS_CELL.get(), Registration.GAS_CENTRIFUGE.get()));
        running = true;
        subject = -1;
        next();
    }

    private static void next() {
        subject++;
        if (subject >= SUBJECTS.size()) {
            running = false;
            Minecraft.getInstance().stop();
            return;
        }
        ui = PonderUI.of(new ItemStack(SUBJECTS.get(subject)));
        Minecraft.getInstance().setScreen(ui);
        time = 0;
        wait = 40; // let the screen fade in
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        if (!ENABLED) return;
        if (!started) {
            if (Minecraft.getInstance().level == null || ++inWorld < 60) return;
            started = true;
            start();
        }
        if (!running) return;
        if (--wait > 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (time > 0) {
            String name = "ponder/" + ui.getActiveScene().getId().getPath() + "_" + String.format("%04d", time) + ".png";
            new File(mc.gameDirectory, "screenshots/ponder").mkdirs();
            Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), msg -> {});
        }
        time += STEP;
        if (time > ui.getActiveScene().getTotalTime() + STEP) {
            next();
            return;
        }
        ui.seekToTime(time);
        wait = 5;
    }
}
