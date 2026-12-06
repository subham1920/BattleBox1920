package io.github.subham1920.battlebox1920.storage;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * Immutable snapshot of a player's persisted Battle Box statistics.
 */
public record PlayerStats(
        @NotNull UUID uuid,
        @NotNull String lastKnownName,
        int kills,
        int deaths,
        int roundWins,
        int roundLosses,
        int roundDraws,
        int matchWins,
        int matchesPlayed,
        int woolPlaced,
        int points,
        @Nullable String favoriteKit
) {
    public PlayerStats {
        Objects.requireNonNull(uuid, "uuid");
        Objects.requireNonNull(lastKnownName, "lastKnownName");
    }
}
