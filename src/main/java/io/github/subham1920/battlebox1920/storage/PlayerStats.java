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

    /**
     * Returns K/D ratio, returning {@code 0.0} when {@code deaths == 0} to avoid division by zero.
     */
    public double kdRatio() {
        return deaths > 0 ? (double) kills / deaths : 0.0;
    }

    /**
     * Returns match win percentage ({@code 0.0} to {@code 100.0}), or {@code 0.0} when {@code matchesPlayed == 0}.
     */
    public double winRatePercent() {
        return matchesPlayed > 0 ? (matchWins * 100.0) / matchesPlayed : 0.0;
    }
}
