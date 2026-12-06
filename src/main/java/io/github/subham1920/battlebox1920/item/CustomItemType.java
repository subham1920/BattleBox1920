package io.github.subham1920.battlebox1920.item;

/**
 * Category of custom vanilla-visual Battle Box item.
 */
public enum CustomItemType {
    /**
     * Instant-use self-buff or left-click melee debuff consumable.
     */
    SPARK,

    /**
     * Thrown projectile triggering an immediate AoE burst on impact.
     */
    ORB,

    /**
     * Thrown projectile anchoring a timed marker that detonates after a fuse delay.
     */
    TIMED_ORB
}
