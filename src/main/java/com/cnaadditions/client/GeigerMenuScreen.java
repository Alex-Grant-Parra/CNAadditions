package com.cnaadditions.client;

import com.cnaadditions.radiation.GeigerSettings;
import com.cnaadditions.radiation.GeigerSettings.Option;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** The Geiger Counter's menu (sneak-right-click): show or hide the reading, turn the clicks on or off. */
public final class GeigerMenuScreen extends Screen {
    private static final int WIDTH = 180;
    private final boolean reading, clicks;

    private GeigerMenuScreen(boolean reading, boolean clicks) {
        super(Component.translatable("item.cnaadditions.geiger_counter"));
        this.reading = reading;
        this.clicks = clicks;
    }

    public static void open(GeigerSettings.OpenMenu settings) {
        Minecraft.getInstance().setScreen(new GeigerMenuScreen(settings.reading(), settings.clicks()));
    }

    @Override
    protected void init() {
        int x = (width - WIDTH) / 2, y = height / 2 - 34;
        addRenderableWidget(CycleButton.onOffBuilder(reading).create(x, y, WIDTH, 20,
                Component.translatable("cnaadditions.geiger.menu.reading"), (b, on) -> send(Option.READING, on)));
        addRenderableWidget(CycleButton.onOffBuilder(clicks).create(x, y + 24, WIDTH, 20,
                Component.translatable("cnaadditions.geiger.menu.clicks"), (b, on) -> send(Option.CLICKS, on)));
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(x, y + 56, WIDTH, 20).build());
    }

    private static void send(Option option, boolean on) {
        PacketDistributor.sendToServer(new GeigerSettings.SetOption(option, on));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, height / 2 - 52, 0xFFFFFF);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
