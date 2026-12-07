package de.kronwerke.core.players;

import de.kronwerke.core.config.KronwerkeConfig;

/**
 * The two player numbers of a server. The shown one is what the network is planned for: the
 * server list, {@code list} (which the bot reads for the website), the queue screen. The admitted
 * one is what the server lets in and what the join queue holds the network to. They differ on
 * purpose: a crowd beyond the planned size still gets in while there is room, so a stream that
 * brings more people than expected turns nobody away at the shown number.
 */
public final class PlayerLimits {

    private PlayerLimits() {
    }

    /** What the server admits, given server.properties' max-players. */
    public static int admitted(int maxPlayersProperty) {
        return admitted(loaded() ? KronwerkeConfig.PLAYERS_LIMIT.get() : 0, maxPlayersProperty);
    }

    /** What the server shows, given what it admits. */
    public static int shown(int admitted) {
        return shown(loaded() ? KronwerkeConfig.PLAYERS_SHOWN.get() : 0, admitted);
    }

    /** players.limit, or max-players when that is 0. */
    static int admitted(int configured, int maxPlayersProperty) {
        return configured > 0 ? configured : maxPlayersProperty;
    }

    /** players.shown, or the admitted number when that is 0. */
    static int shown(int configured, int admitted) {
        return configured > 0 ? configured : admitted;
    }

    /** The join queue's network limit: set in game, else the config's queueLimit, else what main admits. */
    public static int queueLimit(int setInGame, int configured, int admitted) {
        if (setInGame > 0) return setInGame;
        return configured > 0 ? configured : admitted;
    }

    // the server list is asked before the config is loaded on a slow start
    private static boolean loaded() {
        return KronwerkeConfig.SPEC.isLoaded();
    }
}
