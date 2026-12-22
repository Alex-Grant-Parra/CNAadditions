package com.cnaadditions.selftest;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import com.cnaadditions.CnaAdditions;
import com.cnaadditions.Registration;
import com.cnaadditions.fuel.FuelAssemblyItem;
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
            "create:display_link", "cnaadditions:reactor_controller", "cnaadditions:graphite_tipped_control_rod",
            "cnaadditions:boron_carbide_control_rod", "cnaadditions:neutron_detector", "cnaadditions:graphite_block",
            "cnaadditions:coolant_port", "cnaadditions:heat_exchanger", "cnaadditions:emergency_radiator",
            "cnaadditions:pressure_vessel", "cnaadditions:pressuriser", "cnaadditions:relief_valve", "cnaadditions:steam_generator",
            "cnaadditions:siren");
    private static boolean done;

    private static boolean hasMissingTexture(BakedModel model, BlockState state) {
        RandomSource random = RandomSource.create(0);
        List<BakedQuad> quads = new ArrayList<>(model.getQuads(state, null, random));
        for (Direction d : Direction.values()) quads.addAll(model.getQuads(state, d, random));
        for (BakedQuad q : quads)
            if (q.getSprite().contents().name().equals(MissingTextureAtlasSprite.getLocation())) return true;
        return quads.isEmpty();
    }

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
                BakedModel model = mc.getBlockRenderer().getBlockModelShaper().getBlockModel(state);
                if (model == missing) {
                    bad++;
                    lines.add("FAIL  missing model: " + state);
                } else if (id.startsWith("cnaadditions:") && hasMissingTexture(model, state)) {
                    bad++;
                    lines.add("FAIL  missing texture: " + state);
                }
            }
            if (id.startsWith("cnaadditions:")) {
                boolean itemOk = mc.getItemRenderer().getModel(new ItemStack(block), null, null, 0) != mc.getModelManager().getMissingModel();
                boolean named = I18n.exists(block.getDescriptionId());
                if (!itemOk || !named) bad++;
                lines.add((itemOk && named ? "PASS  " : "FAIL  ") + id + " item model " + itemOk + ", name '" + I18n.get(block.getDescriptionId()) + "'");
            }
            failures += bad;
            lines.add((bad == 0 ? "PASS  " : "FAIL  ") + id + ": " + (states.size() - bad) + "/" + states.size() + " states have a real model");
        }
        // The Siren's sound: its file is there, and its range follows the signal.
        StringBuilder ranges = new StringBuilder();
        boolean rangesOk = true;
        for (int power : new int[] {1, 8, 15}) {
            var siren = new com.cnaadditions.siren.SirenBlockEntity(Registration.SIREN_BE.get(), net.minecraft.core.BlockPos.ZERO,
                    Registration.SIREN.get().defaultBlockState().setValue(com.cnaadditions.siren.SirenBlock.POWER, power));
            var sound = com.cnaadditions.client.SirenSounds.create(siren);
            boolean found = sound.resolve(mc.getSoundManager()) != null && sound.getSound() != net.minecraft.client.sounds.SoundManager.EMPTY_SOUND;
            int range = found ? sound.getSound().getAttenuationDistance() : -1;
            ranges.append(power).append(": ").append(range).append(" blocks at volume ").append(sound.getVolume()).append("; ");
            rangesOk &= range == (power == 1 ? 16 : power == 8 ? 136 : 256) && sound.getVolume() == 1;
        }
        if (!rangesOk) failures++;
        lines.add((rangesOk ? "PASS  " : "FAIL  ") + "siren sound range by signal strength: " + ranges);
        // Items: a real model with no missing texture, and English names (fresh and spent).
        ItemStack assembly = new ItemStack(Registration.LEGACY_FUEL_ASSEMBLY.get());
        BakedModel itemModel = mc.getItemRenderer().getModel(assembly, null, null, 0);
        boolean modelOk = itemModel != missing && !itemModel.getQuads(null, null, RandomSource.create(0)).isEmpty()
                && !itemModel.getParticleIcon().contents().name().equals(MissingTextureAtlasSprite.getLocation());
        String fresh = assembly.getHoverName().getString();
        String spent = FuelAssemblyItem.withRemaining(assembly.copy(), 0).getHoverName().getString();
        boolean namesOk = fresh.equals("Legacy Fuel Assembly") && spent.equals("Spent Legacy Fuel Assembly");
        if (!modelOk || !namesOk) failures++;
        lines.add((modelOk && namesOk ? "PASS  " : "FAIL  ") + "legacy_fuel_assembly item model " + modelOk + ", names '" + fresh + "' / '" + spent + "'");
        ItemStack graphite = new ItemStack(Registration.GRAPHITE.get());
        BakedModel graphiteModel = mc.getItemRenderer().getModel(graphite, null, null, 0);
        boolean graphiteOk = graphiteModel != missing && !graphiteModel.getParticleIcon().contents().name().equals(MissingTextureAtlasSprite.getLocation())
                && graphite.getHoverName().getString().equals("Nuclear Graphite");
        if (!graphiteOk) failures++;
        lines.add((graphiteOk ? "PASS  " : "FAIL  ") + "graphite item model and name '" + graphite.getHoverName().getString() + "'");
        for (var fluid : List.of(com.cnaadditions.coolant.CoolantFluids.STEAM.get(), com.cnaadditions.coolant.CoolantFluids.HOT_CO2.get())) {
            String name = new net.neoforged.neoforge.fluids.FluidStack(fluid, 1).getHoverName().getString();
            var ext = net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions.of(fluid);
            boolean ok = !name.startsWith("fluid.") && ext.getStillTexture() != null;
            if (!ok) failures++;
            lines.add((ok ? "PASS  " : "FAIL  ") + "fluid '" + name + "' has a name and a texture: " + ext.getStillTexture());
        }
        // Buckets and gas tanks: a name, both texture layers, and the fluid's own colour on the second.
        for (var holder : com.cnaadditions.fuel.FluidContainers.ALL) {
            ItemStack stack = new ItemStack(holder.get());
            String name = stack.getHoverName().getString();
            BakedModel model = mc.getItemRenderer().getModel(stack, null, null, 0);
            var quads = model.getQuads(null, null, RandomSource.create(0));
            boolean gas = holder.get().content.getFluidType().getDensity() < 0;
            int tint = net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions.of(holder.get().content).getTintColor();
            boolean ok = model != missing && quads.stream().anyMatch(q -> q.getTintIndex() == 1)
                    && quads.stream().noneMatch(q -> q.getSprite().contents().name().equals(MissingTextureAtlasSprite.getLocation()))
                    && mc.getItemColors().getColor(stack, 1) == tint && mc.getItemColors().getColor(stack, 0) == -1
                    && !name.startsWith("item.") && name.contains(gas ? "Tank" : "Bucket");
            if (!ok) failures++;
            lines.add((ok ? "PASS  " : "FAIL  ") + "container '" + name + "' has a name, textures and tint " + Integer.toHexString(tint));
        }
        String portName = I18n.get("block.create_new_age.reactor_fuel_acceptor");
        if (!portName.equals("Refuelling Port")) failures++;
        lines.add((portName.equals("Refuelling Port") ? "PASS  " : "FAIL  ") + "CNA fuel acceptor shows as '" + portName + "'");
        // Glyph advances in font units, for sizing the reactor heat-map cells (a board line is 16 units tall).
        for (String glyph : List.of("█", "▉", "▊", "■", "▮", "▒", "·", " ", "↑", "▲", "N", "0"))
            lines.add("INFO  width of '" + glyph + "' = " + mc.font.width(glyph));
        failures += checkDisplayLinkInput(lines);
        failures += checkPonderLang(lines);
        lines.add(failures == 0 ? "ALL PASSED" : failures + " FAILED");
        try {
            Files.write(Path.of("cnaadditions-clienttest.txt"), lines);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        lines.forEach(l -> System.out.println("[cnaadditions-clienttest] " + l));
        if (!PonderShots.ENABLED) mc.stop();
    }

    /**
     * The Display Link screen mixins apply, and a filtered input saves and loads each option's number in the full list.
     */
    private static int checkDisplayLinkInput(List<String> lines) {
        boolean ok;
        try {
            Class.forName("com.simibubi.create.content.redstone.displayLink.DisplayLinkScreen");
            var line = new com.simibubi.create.foundation.gui.ModularGuiLine();
            var builder = new com.simibubi.create.foundation.gui.ModularGuiLineBuilder(Minecraft.getInstance().font, line, 10, 20);
            var options = List.<net.minecraft.network.chat.Component>of(net.minecraft.network.chat.Component.literal("a"),
                    net.minecraft.network.chat.Component.literal("b"), net.minecraft.network.chat.Component.literal("c"));
            com.cnaadditions.client.FilteredScrollInput.add(builder, 120, new int[] {0, 2}, options,
                    net.minecraft.network.chat.Component.literal("t"), "Mode");
            var saved = new net.minecraft.nbt.CompoundTag();
            line.saveValues(saved);
            int first = saved.getInt("Mode");
            var chosen = new net.minecraft.nbt.CompoundTag();
            chosen.putInt("Mode", 2);
            line.loadValues(chosen, widget -> {}, widget -> {});
            line.saveValues(saved);
            ok = first == 0 && saved.getInt("Mode") == 2;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            lines.add("FAIL  Display Link input: " + e);
            return 1;
        }
        lines.add((ok ? "PASS  " : "FAIL  ") + "filtered Display Link input keeps the full list's numbering");
        return ok ? 0 : 1;
    }

    /**
     * Every Ponder scene line and tag must be in the language file with the text the scene code gives it. The full
     * set is written to cnaadditions-ponder-lang.json in the run folder, ready to merge into en_us.json.
     */
    private static int checkPonderLang(List<String> lines) {
        java.util.Map<String, String> lang = new java.util.TreeMap<>();
        try {
            net.createmod.ponder.foundation.PonderIndex.getLangAccess().provideLang(CnaAdditions.MOD_ID, lang::put);
        } catch (RuntimeException e) {
            lines.add("FAIL  could not collect the Ponder text: " + e);
            return 1;
        }
        int bad = 0;
        for (var e : lang.entrySet()) {
            if (!I18n.exists(e.getKey()) || !I18n.get(e.getKey()).equals(e.getValue())) {
                bad++;
                lines.add("FAIL  ponder text missing or out of date in en_us.json: " + e.getKey());
            }
        }
        lines.add((bad == 0 && !lang.isEmpty() ? "PASS  " : "FAIL  ") + "ponder text: " + lang.size() + " lines in the language file");
        try {
            com.google.gson.JsonObject json = new com.google.gson.JsonObject();
            lang.forEach(json::addProperty);
            Files.writeString(Path.of("cnaadditions-ponder-lang.json"), new com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(json));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        return bad == 0 && !lang.isEmpty() ? 0 : Math.max(bad, 1);
    }
}
