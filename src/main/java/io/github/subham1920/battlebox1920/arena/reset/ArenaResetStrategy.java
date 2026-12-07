package io.github.subham1920.battlebox1920.arena.reset;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.CompletableFuture;

/**
 * Pluggable contract for capturing and restoring an arena's mutable state between rounds and matches.
 */
public interface ArenaResetStrategy {

    /**
     * Strategy identifier (e.g. {@code IN_PLACE}, {@code SLIME}).
     */
    @NotNull String id();

    /**
     * Captures the baseline block state for the arena's mutable regions (center capture zone and team gates).
     */
    @NotNull CompletableFuture<Void> captureBaseline(@NotNull ArenaDefinition arena);

    /**
     * Records an individual block modification so it can be reverted during {@link #resetArena(ArenaDefinition)}.
     */
    void recordBlockChange(@NotNull Location location, @NotNull BlockData originalData);

    /**
     * Restores the arena to its baseline state and clears round entities (dropped items, projectiles) inside bounds.
     */
    @NotNull CompletableFuture<Void> resetArena(@NotNull ArenaDefinition arena);

    /**
     * Fills the 3x3 capture center with the neutral breakable block corresponding to {@code centerMaterial}.
     */
    default @NotNull CompletableFuture<Void> fillCenterNeutral(
            @NotNull ArenaDefinition arena,
            @NotNull CenterMaterialType centerMaterial
    ) {
        return CompletableFuture.completedFuture(null);
    }
}
