package de.kronwerke.core.perf;

import de.kronwerke.core.config.KronwerkeConfig;

/** Switches for work world generation can leave out in Kronwerke's worlds. */
public final class WorldgenSkips {

    private WorldgenSkips() {
    }

    public static boolean skipBlendingScan() {
        try {
            return KronwerkeConfig.SKIP_BLENDING_SCAN.get();
        } catch (IllegalStateException e) {
            return false; // config not loaded yet: vanilla
        }
    }

    public static boolean veinIndex() {
        try {
            return KronwerkeConfig.VEIN_INDEX.get();
        } catch (IllegalStateException e) {
            return false;
        }
    }
}
