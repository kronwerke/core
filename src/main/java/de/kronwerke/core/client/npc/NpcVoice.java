package de.kronwerke.core.client.npc;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import de.kronwerke.core.KronwerkeCore;
import net.minecraft.Util;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.world.entity.Entity;

/**
 * A villager's voice out of a file the server sent (NpcFiles), heard from where the figure
 * stands. The game knows no sound of this name: this instance says itself what it is (a
 * streamed sound) and hands the game the file as that stream.
 */
final class NpcVoice extends EntityBoundSoundInstance {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "npc_voice");
    private final Path file;

    NpcVoice(Entity speaker, Path file) {
        super(SoundEvent.createVariableRangeEvent(ID), SoundSource.VOICE, 1f, 1f, speaker, speaker.getId());
        this.file = file;
    }

    @Override
    public WeighedSoundEvents resolve(SoundManager manager) {
        this.sound = new Sound(ID, ConstantFloat.of(1f), ConstantFloat.of(1f), 1, Sound.Type.FILE, true, false, 16);
        return new WeighedSoundEvents(ID, null);
    }

    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary sounds, Sound sound, boolean looping) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return new JOrbisAudioStream(new BufferedInputStream(Files.newInputStream(file)));
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }, Util.nonCriticalIoPool());
    }
}
