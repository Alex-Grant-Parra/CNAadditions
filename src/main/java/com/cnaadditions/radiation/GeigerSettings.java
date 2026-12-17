package com.cnaadditions.radiation;

import com.cnaadditions.CnaAdditions;
import io.netty.buffer.ByteBuf;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * A player's Geiger Counter settings, kept per player and through death: whether the reading shows above the hotbar,
 * and whether the counter clicks. Changed in the counter's menu (sneak-right-click), and the reading also by a key.
 */
public final class GeigerSettings {
    public static final String HUD_KEY = "key.cnaadditions.geiger_hud";

    public enum Option {
        READING(() -> RadiationContent.GEIGER_HUD.get()),
        CLICKS(() -> RadiationContent.GEIGER_CLICKS.get());

        private final Supplier<AttachmentType<Boolean>> attachment;

        Option(Supplier<AttachmentType<Boolean>> attachment) {
            this.attachment = attachment;
        }
    }

    private GeigerSettings() {}

    public static boolean get(ServerPlayer player, Option option) {
        return player.getData(option.attachment.get());
    }

    public static void set(ServerPlayer player, Option option, boolean on) {
        player.setData(option.attachment.get(), on);
    }

    /** The key: flips the reading and says so (when hidden, nothing else on screen would). */
    public static void toggleReading(ServerPlayer player) {
        boolean on = !get(player, Option.READING);
        set(player, Option.READING, on);
        player.displayClientMessage(on ? Component.translatable("cnaadditions.geiger.hud_on")
                : Component.translatable("cnaadditions.geiger.hud_off", Component.keybind(HUD_KEY)), true);
    }

    public static void openMenu(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new OpenMenu(get(player, Option.READING), get(player, Option.CLICKS)));
    }

    // ------------------------------------------------------------------ network

    /** Client to server: the toggle key was pressed. */
    public record ToggleReading() implements CustomPacketPayload {
        public static final Type<ToggleReading> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CnaAdditions.MOD_ID, "toggle_geiger_hud"));
        public static final StreamCodec<ByteBuf, ToggleReading> CODEC = StreamCodec.unit(new ToggleReading());

        @Override
        public Type<ToggleReading> type() {
            return TYPE;
        }
    }

    /** Server to client: open the counter's menu with the player's current settings. */
    public record OpenMenu(boolean reading, boolean clicks) implements CustomPacketPayload {
        public static final Type<OpenMenu> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CnaAdditions.MOD_ID, "open_geiger_menu"));
        public static final StreamCodec<ByteBuf, OpenMenu> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, OpenMenu::reading, ByteBufCodecs.BOOL, OpenMenu::clicks, OpenMenu::new);

        @Override
        public Type<OpenMenu> type() {
            return TYPE;
        }
    }

    /** Client to server: a menu button changed one setting. */
    public record SetOption(Option option, boolean on) implements CustomPacketPayload {
        public static final Type<SetOption> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CnaAdditions.MOD_ID, "set_geiger_option"));
        public static final StreamCodec<ByteBuf, SetOption> CODEC = StreamCodec.composite(
                ByteBufCodecs.idMapper(i -> Option.values()[Math.floorMod(i, Option.values().length)], Option::ordinal), SetOption::option,
                ByteBufCodecs.BOOL, SetOption::on, SetOption::new);

        @Override
        public Type<SetOption> type() {
            return TYPE;
        }
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(ToggleReading.TYPE, ToggleReading.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) toggleReading(player);
        }));
        registrar.playToServer(SetOption.TYPE, SetOption.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) set(player, payload.option(), payload.on());
        }));
        // The screen class is client-only: it is reached only through this call, made on the client.
        registrar.playToClient(OpenMenu.TYPE, OpenMenu.CODEC, (payload, context) -> context.enqueueWork(
                () -> com.cnaadditions.client.GeigerMenuScreen.open(payload)));
    }
}
