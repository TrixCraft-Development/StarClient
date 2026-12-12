package net.starclient.util;

import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;

public final class SoundCompat {
    private SoundCompat() {
    }

    public static SimpleSoundInstance forUI(Holder<SoundEvent> sound, float pitch) {
        //? if >=26.4 {
        /*
        return SimpleSoundInstance.forUI(sound, pitch, 0.25F);
        */
        //?} else {
        return SimpleSoundInstance.forUI(sound, pitch);
        //?}
    }

    public static SimpleSoundInstance forUI(SoundEvent sound, float pitch) {
        //? if >=26.4 {
        /*
        return SimpleSoundInstance.forUI(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), pitch, 0.25F);
        */
        //?} else {
        return SimpleSoundInstance.forUI(sound, pitch);
        //?}
    }
}
