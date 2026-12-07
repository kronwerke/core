package de.kronwerke.core.perf;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.config.KronwerkeConfig;
import de.kronwerke.core.link.Role;

/**
 * WorldEdit builds a table for every block state of the pack when the server has started,
 * close to 3 GB of heap with this pack, on every server that has the mod. Only some servers
 * need it. On a server whose launcher role is not listed, WorldEdit is not started: no tables,
 * no commands, the wand does nothing. The jar stays, so the pack stays the same everywhere.
 */
public final class WorldEditGate {
    private static Boolean off;

    private WorldEditGate() {
    }

    public static boolean off() {
        if (off == null) {
            try {
                var roles = KronwerkeConfig.WORLDEDIT_ROLES.get();
                off = !roles.isEmpty() && !roles.contains(Role.role());
            } catch (IllegalStateException e) {
                return false;
            }
            if (off) KronwerkeCore.LOGGER.info("WorldEdit is not started on this server (role {}, setting worldEditRoles)", Role.role());
        }
        return off;
    }
}
