package de.kronwerke.core.compat;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;

/**
 * Born in Chaos tells every player now and then that something is chasing them, in red in the
 * chat and with a roar from far away. Samuel asked for both to go (03.12.2026; the mod that
 * does it, "I Do Not Feel Like Something Is Chasing Me", exists for Forge 1.20.1 only).
 * {@code StalkerQuietMixin} asks here what to leave out. The stalker itself still comes.
 */
public final class StalkerQuiet {
    private StalkerQuiet() {
    }

    /** Born in Chaos sends the line as plain text it has translated on the server. */
    public static boolean warning(Component message) {
        return message != null && message.getString().equals(Component.translatable("entity.born_in_chaos_v1.stalkerwarning").getString());
    }

    public static boolean roar(SoundEvent sound) {
        return sound != null && sound.getLocation().toString().equals("born_in_chaos_v1:stalker_roar_distant");
    }
}
