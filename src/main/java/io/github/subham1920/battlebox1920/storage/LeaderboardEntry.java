package io.github.subham1920.battlebox1920.storage;

import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.UUID;

/**
 * Immutable leaderboard row for a ranked player.
 */
public record LeaderboardEntry(
        int rank,
        @NotNull UUID uuid,
        @NotNull String playerName,
        int value
) {
    public LeaderboardEntry {
        Objects.requireNonNull(uuid, "uuid");
        Objects.requireNonNull(playerName, "playerName");
    }
}
