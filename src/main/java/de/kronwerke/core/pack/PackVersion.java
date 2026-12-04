package de.kronwerke.core.pack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.kronwerke.core.KronwerkeCore;
import net.neoforged.fml.loading.FMLPaths;

/**
 * Which version of the pack this game or server runs: kronwerke/pack.json in the game folder,
 * a file of the pack that its build writes. Empty where the file is missing (a development
 * setup, a pack from before 1.0.0).
 */
public final class PackVersion {
    private static final Pattern VERSION = Pattern.compile("\"version\"\\s*:\\s*\"([^\"]+)\"");
    private static String version;

    private PackVersion() {
    }

    /** After the pack changed in the running game: the file is read again. */
    public static synchronized void reload() {
        version = null;
        get();
    }

    public static synchronized String get() {
        if (version == null) {
            version = "";
            Path file = FMLPaths.GAMEDIR.get().resolve("kronwerke").resolve("pack.json");
            try {
                if (Files.isRegularFile(file)) {
                    Matcher m = VERSION.matcher(Files.readString(file));
                    if (m.find()) version = m.group(1).strip();
                }
            } catch (Exception e) {
                KronwerkeCore.LOGGER.warn("Pack version: cannot read {}", file, e);
            }
            KronwerkeCore.LOGGER.info("Pack version: {}", version.isEmpty() ? "unknown (no kronwerke/pack.json)" : version);
        }
        return version;
    }
}
