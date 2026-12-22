package com.cnaadditions.selftest;

import com.cnaadditions.CnaAdditions;
import com.cnaadditions.Registration;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import net.createmod.ponder.foundation.ui.PonderUI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.level.storage.WorldData;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Dev-only: with -Dcnaadditions.pondershots=true (gradle runPonderShots, which opens a copy of the self-test world,
 * as Ponder needs a world loaded), opens each Ponder scene, saves a screenshot every few seconds of scene time into
 * run/screenshots/ponder, then closes the game. First it checks JEI (see {@link JeiSelfTest}) and screenshots this mod's
 * own JEI pages into run/screenshots/jei.
 */
@EventBusSubscriber(modid = CnaAdditions.MOD_ID, value = Dist.CLIENT)
public final class PonderShots {
    static final boolean ENABLED = Boolean.getBoolean("cnaadditions.pondershots");
    private static final int STEP = 100;
    private static final List<ItemLike> SUBJECTS = new ArrayList<>();
    /**
     * Scene ids from the environment variable CNA_PONDERSHOTS_ONLY (comma-separated): when set, only those scenes are
     * screenshot, the JEI pages are skipped, and every scene of each subject is visited (Ponder's next-scene key).
     */
    private static final java.util.Set<String> ONLY = new java.util.HashSet<>();
    private static String lastScene;
    private static boolean running, started;
    private static int inWorld;
    private static int subject, time, wait;
    private static PonderUI ui;
    /** JEI pages to screenshot before the Ponder scenes: the fluid or item each page makes, and the file name. */
    private static final List<Object[]> JEI_PAGES = new ArrayList<>();
    private static int jeiPage = -1, jeiWait;

    private PonderShots() {}

    /** Every run opens a fresh copy of the self-test world: turns cheats on and puts the player in creative. */
    private static void allowCheats() {
        Minecraft mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        var id = mc.player.getUUID();
        server.execute(() -> {
            server.getPlayerList().setAllowCommandsForAllPlayers(true);
            saveCheatsOn(server.getWorldData());
            var player = server.getPlayerList().getPlayer(id);
            if (player != null) player.setGameMode(GameType.CREATIVE);
        });
    }

    /** Also writes it into the world, so it still has cheats when opened from the menu. There is no setter. */
    private static void saveCheatsOn(WorldData data) {
        if (data.isAllowCommands() || !(data instanceof PrimaryLevelData level)) return;
        try {
            var field = PrimaryLevelData.class.getDeclaredField("settings");
            field.setAccessible(true);
            LevelSettings old = (LevelSettings) field.get(level);
            field.set(level, new LevelSettings(old.levelName(), GameType.CREATIVE, old.hardcore(), old.difficulty(), true, old.gameRules(),
                    old.getDataConfiguration()));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("could not turn cheats on", e);
        }
    }

    /** Prints an item's tooltip as the game builds it, to show Create added the "Hold Shift" line. */
    private static void logDescription() {
        Minecraft mc = Minecraft.getInstance();
        for (ItemLike item : new ItemLike[] {Registration.SIREN.get(), Registration.LEU45_FUEL_ASSEMBLY.get()}) {
            var lines = new ItemStack(item).getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL);
            System.out.println("[cnaadditions-tooltip] " + lines.stream().map(Component::getString).toList());
        }
    }

    private static void start() {
        String only = System.getenv("CNA_PONDERSHOTS_ONLY");
        if (only != null && !only.isBlank()) {
            for (String id : only.split(",")) ONLY.add(id.trim());
            SUBJECTS.add(Registration.CALANDRIA_TANK.get());
            SUBJECTS.add(Registration.PRESSURE_VESSEL.get());
            SUBJECTS.add(Registration.PRESSURISER.get());
            SUBJECTS.add(Registration.STEAM_GENERATOR.get());
            SUBJECTS.add(Registration.PEBBLE_HOPPER.get());
            SUBJECTS.add(Registration.LEU12_COATED_PARTICLES.get());
            SUBJECTS.add(Registration.GAS_CENTRIFUGE.get());
            for (ItemLike msr : new ItemLike[] {Registration.SALT_PIPE.get(), Registration.FREEZE_PLUG.get(), Registration.FEED_PORT.get(),
                    Registration.CALUTRON.get(), Registration.BERYL_POWDER.get(), Registration.DECAY_TANK.get()}) SUBJECTS.add(msr);
            running = true;
            subject = -1;
            next();
            return;
        }
        JeiSelfTest.run();
        JEI_PAGES.add(new Object[] {com.cnaadditions.fuel.ProcessFluids.FLUORINE.get(), "electrolysis"});
        JEI_PAGES.add(new Object[] {com.cnaadditions.fuel.ProcessFluids.LEU2_UF6.get(), "gas_centrifuge"});
        JEI_PAGES.add(new Object[] {Registration.COOLED_THORIUM_BLANKET_ASSEMBLY.get(), "spent_cooling"});
        JEI_PAGES.add(new Object[] {Registration.URANIUM_233_OXIDE.get(), "uranium_233"});
        nextJeiPage();
    }

    /** Opens the next JEI page, or starts the Ponder scenes when there are none left. */
    private static void nextJeiPage() {
        jeiPage++;
        if (jeiPage < JEI_PAGES.size()
                && JeiSelfTest.showMaking(JEI_PAGES.get(jeiPage)[0])) {
            jeiWait = 40;
            return;
        }
        jeiPage = JEI_PAGES.size();
        startPonder();
    }

    private static void startPonder() {
        SUBJECTS.addAll(List.of(Registration.REACTOR_CONTROLLER.get(), Registration.BORON_CARBIDE_CONTROL_ROD.get(),
                Registration.LEGACY_FUEL_ASSEMBLY.get(), Registration.GRAPHITE_BLOCK.get(),
                Registration.HEAT_EXCHANGER.get(), Registration.ELECTROLYSIS_CELL.get(), Registration.GAS_CENTRIFUGE.get(),
                Registration.SPENT_FUEL_RACK.get(), Registration.YELLOWCAKE.get(), Registration.CLADDING_TUBE.get(),
                Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get(), Registration.THORIUM_BLANKET_ASSEMBLY.get(),
                Registration.COOLED_LEU2_FUEL_ASSEMBLY.get(), Registration.VITRIFIED_WASTE.get(), Registration.PEBBLE_HOPPER.get(), Registration.PRESSURISER.get(),
                Registration.LEU12_COATED_PARTICLES.get(), Registration.SALT_PIPE.get(), Registration.FREEZE_PLUG.get(), Registration.FEED_PORT.get(),
                Registration.CALUTRON.get(), Registration.BERYL_POWDER.get()));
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
            allowCheats();
            logDescription();
            start();
        }
        Minecraft mc = Minecraft.getInstance();
        if (jeiPage >= 0 && jeiPage < JEI_PAGES.size()) {
            if (--jeiWait > 0) return;
            new File(mc.gameDirectory, "screenshots/jei").mkdirs();
            Screenshot.grab(mc.gameDirectory, "jei/" + JEI_PAGES.get(jeiPage)[1] + ".png", mc.getMainRenderTarget(), msg -> {});
            nextJeiPage();
            return;
        }
        if (!running) return;
        if (--wait > 0) return;
        if (time > 0 && (ONLY.isEmpty() || ONLY.contains(ui.getActiveScene().getId().getPath()))) {
            String name = "ponder/" + ui.getActiveScene().getId().getPath() + "_" + String.format("%04d", time) + ".png";
            new File(mc.gameDirectory, "screenshots/ponder").mkdirs();
            Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), msg -> {});
        }
        time += STEP;
        if (time == 0 && lastScene != null) {
            boolean moved = !ui.getActiveScene().getId().getPath().equals(lastScene);
            lastScene = null;
            if (!moved) {
                next();
                return;
            }
        }
        if (time > ui.getActiveScene().getTotalTime() + STEP
                || !ONLY.isEmpty() && !ONLY.contains(ui.getActiveScene().getId().getPath())) {
            if (!ONLY.isEmpty()) {
                // Try the subject's next scene; move on when there is none.
                lastScene = ui.getActiveScene().getId().getPath();
                ui.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_D, 0, 0);
                time = -STEP;
                wait = 30;
                return;
            }
            next();
            return;
        }
        ui.seekToTime(time);
        wait = 5;
    }
}
