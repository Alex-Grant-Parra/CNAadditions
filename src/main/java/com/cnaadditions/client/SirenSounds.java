package com.cnaadditions.client;

import com.cnaadditions.Registration;
import com.cnaadditions.siren.SirenBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.sounds.SoundSource;

/** The Siren's looping wail. It fades in and out, and carries farther the stronger its signal: see {@link #range}. */
public final class SirenSounds {
    private SirenSounds() {}

    /** How far a siren carries, blocks: 16 at strength 1, rising evenly to 256 at 15. */
    public static int range(int power) {
        return power <= 0 ? 0 : 16 + Math.round(240f * (Math.min(power, 15) - 1) / 14);
    }

    /** Starts a siren's sound when it has a signal and none is playing. The sound stops itself. */
    public static void tick(SirenBlockEntity be) {
        Minecraft mc = Minecraft.getInstance();
        // Not for the sirens in Ponder scenes, which have a level of their own.
        if (be.getLevel() != mc.level || be.power() <= 0) return;
        float fade = 0.1f;
        if (be.sound instanceof Wail w) {
            if (!w.isStopped() && mc.getSoundManager().isActive(w)) return;
            if (w.replaced) fade = w.fade;
        }
        Wail w = new Wail(be, fade);
        be.sound = w;
        mc.getSoundManager().play(w);
    }

    /** The sound a siren would play now. */
    public static SoundInstance create(SirenBlockEntity be) {
        return new Wail(be, 1);
    }

    private static final class Wail extends AbstractTickableSoundInstance {
        private final SirenBlockEntity siren;
        private final int power;
        private float fade;
        /** Stopped only because the signal's strength changed: the next one goes on at the same loudness. */
        private boolean replaced;

        Wail(SirenBlockEntity siren, float fade) {
            super(Registration.SIREN_SOUND.get(), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
            this.siren = siren;
            this.power = siren.power();
            this.fade = fade;
            looping = true;
            delay = 0;
            x = siren.getBlockPos().getX() + 0.5;
            y = siren.getBlockPos().getY() + 0.5;
            z = siren.getBlockPos().getZ() + 0.5;
            volume = fade;
        }

        /**
         * The engine fixes a sound's range when it starts, from the sound file's entry. Setting it there, rather than
         * through a volume above 1, keeps the volume free for the fade and the player's volume slider.
         */
        @Override
        public WeighedSoundEvents resolve(SoundManager manager) {
            WeighedSoundEvents events = super.resolve(manager);
            if (events != null && sound != null && sound != SoundManager.EMPTY_SOUND)
                sound = new Sound(sound.getLocation(), sound.getVolume(), sound.getPitch(), sound.getWeight(), sound.getType(),
                        sound.shouldStream(), sound.shouldPreload(), range(power));
            return events;
        }

        @Override
        public void tick() {
            boolean here = !siren.isRemoved() && siren.getLevel() == Minecraft.getInstance().level;
            int now = here ? siren.power() : 0;
            if (now > 0 && now != power) {
                replaced = true;
                stop();
                return;
            }
            fade = Math.clamp(fade + (now > 0 ? 0.1f : -0.1f), 0f, 1f);
            volume = fade;
            if (fade <= 0) stop();
        }
    }
}
