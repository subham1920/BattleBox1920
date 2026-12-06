package io.github.subham1920.battlebox1920.config;

/**
 * Operating mode for the BattleBox1920 server instance.
 */
public enum ServerMode {
    /**
     * Multiple arenas hosted concurrently alongside a server lobby.
     */
    MULTI_ARENA,

    /**
     * Single-purpose game server managing one active match lifecycle.
     */
    DEDICATED
}
