package io.github.subham1920.battlebox1920.config;

/**
 * Arena restoration mechanism used between rounds and matches.
 */
public enum ArenaResetStrategyType {
    /**
     * Default region-thread-safe block restoration directly in the loaded world.
     */
    IN_PLACE,

    /**
     * Optional AdvancedSlimePaper/Purpur template-world reset adapter.
     */
    SLIME
}
