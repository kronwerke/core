package de.kronwerke.core.compat;

import java.util.function.IntSupplier;

import de.kronwerke.core.KronwerkeCore;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * The cooldown of Deeper and Darker's Soul Elytra, for Elytra Slot.
 *
 * Elytra Slot 9.0.2 (the last one for 1.21.1) reads it as a plain number on Deeper and
 * Darker's config class. Deeper and Darker 1.4.1 keeps it as a config value on the config's
 * one instance, so every boost with a Soul Elytra worn in the slot threw a NoSuchFieldError on
 * the server and wrote its whole trace into the log (seen on main on 03.12.2026).
 * {@code SoulElytraCooldownMixin} sends Elytra Slot's reads here.
 */
public final class SoulElytra {
    private static final int DEFAULT = 600;        // Deeper and Darker's own default, in ticks
    private static IntSupplier value;

    private SoulElytra() {
    }

    public static int cooldown() {
        if (value == null) {
            IntSupplier found = () -> DEFAULT;
            try {
                Object config = Class.forName("com.kyanite.deeperdarker.DeeperDarker").getField("CONFIG").get(null);
                Object v = config.getClass().getField("soulElytraCooldown").get(config);
                if (v instanceof ModConfigSpec.IntValue number) found = number::get;
                else if (v instanceof Integer number) found = () -> number;
            } catch (ReflectiveOperationException | RuntimeException e) {
                KronwerkeCore.LOGGER.warn("Soul Elytra: Deeper and Darker's cooldown is not where it was, taking {} ticks", DEFAULT, e);
            }
            value = found;
        }
        try {
            return value.getAsInt();
        } catch (RuntimeException e) {                 // a config that is not loaded yet
            return DEFAULT;
        }
    }
}
