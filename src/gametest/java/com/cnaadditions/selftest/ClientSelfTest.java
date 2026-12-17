package com.cnaadditions.selftest;

import com.cnaadditions.CnaAdditions;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * Dev-only client check, enabled with -Dcnaadditions.clientselftest=true (gradle runClientSelfTest).
 * Once models are loaded (title screen), verifies every state of each patched block, waterlogged or not,
 * resolves to a real model instead of the missing model, writes cnaadditions-clienttest.txt and closes the game.
 */
@EventBusSubscriber(modid = CnaAdditions.MOD_ID, value = Dist.CLIENT)
public final class ClientSelfTest {
    private static final boolean ENABLED = Boolean.getBoolean("cnaadditions.clientselftest");
    private static final List<String> IDS = List.of("heat_pipe", "heat_pump", "reactor_casing", "reactor_rod", "reactor_fuel_acceptor", "reactor_heat_vent",
            "create:display_link");
    private static boolean done;

    @SubscribeEvent
    static void onScreenOpening(ScreenEvent.Opening event) {
        if (!ENABLED || done || !(event.getNewScreen() instanceof TitleScreen)) return;
        done = true;
        Minecraft mc = Minecraft.getInstance();
        BakedModel missing = mc.getModelManager().getMissingModel();
        List<String> lines = new ArrayList<>();
        int failures = 0;
        for (String id : IDS) {
            Block block = BuiltInRegistries.BLOCK.get(id.contains(":") ? ResourceLocation.parse(id) : ResourceLocation.fromNamespaceAndPath("create_new_age", id));
            int bad = 0;
            List<BlockState> states = block.getStateDefinition().getPossibleStates();
            for (BlockState state : states) {
                if (mc.getBlockRenderer().getBlockModelShaper().getBlockModel(state) == missing) {
                    bad++;
                    lines.add("FAIL  missing model: " + state);
                }
            }
            failures += bad;
            lines.add((bad == 0 ? "PASS  " : "FAIL  ") + id + ": " + (states.size() - bad) + "/" + states.size() + " states have a real model");
        }
        // Glyph advances in font units, for sizing the reactor heat-map cells (a board line is 16 units tall).
        for (String glyph : List.of("█", "▉", "▊", "■", "▮", "▒", "·", " ", "↑", "▲", "N", "0"))
            lines.add("INFO  width of '" + glyph + "' = " + mc.font.width(glyph));
        lines.add(failures == 0 ? "ALL PASSED" : failures + " FAILED");
        try {
            Files.write(Path.of("cnaadditions-clienttest.txt"), lines);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        lines.forEach(l -> System.out.println("[cnaadditions-clienttest] " + l));
        mc.stop();
    }
}
