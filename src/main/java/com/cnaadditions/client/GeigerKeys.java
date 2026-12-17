package com.cnaadditions.client;

import com.cnaadditions.radiation.GeigerSettings;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.util.Lazy;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** The key that hides or shows the Geiger Counter's readout (H by default, rebindable in Controls). */
public final class GeigerKeys {
    public static final Lazy<KeyMapping> TOGGLE_HUD = Lazy.of(() -> new KeyMapping(GeigerSettings.HUD_KEY, KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.cnaadditions"));

    private GeigerKeys() {}

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE_HUD.get());
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        while (TOGGLE_HUD.get().consumeClick()) {
            if (Minecraft.getInstance().getConnection() != null) PacketDistributor.sendToServer(new GeigerSettings.ToggleReading());
        }
    }
}
