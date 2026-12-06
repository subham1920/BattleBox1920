package io.github.subham1920.battlebox1920.storage;

import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Asynchronous persistence contract for Battle Box player statistics and leaderboards.
 *
 * <p>All database I/O methods return {@link CompletableFuture} and execute off main/region tick threads.
 */
public interface StatsRepository {

    /**
     * Initializes the underlying schema, indexes, and connection pool readiness.
     */
    @NotNull CompletableFuture<Void> initialize();

    /**
     * Reads a player's statistics without creating a row if absent.
     */
    @NotNull CompletableFuture<Optional<PlayerStats>> findByUuid(@NotNull UUID uuid);

    /**
     * Loads the player's statistics, inserting a new default row if absent and refreshing {@code lastKnownName}.
     */
    @NotNull CompletableFuture<PlayerStats> loadOrCreate(@NotNull UUID uuid, @NotNull String playerName);

    /**
     * Atomically records the deltas and outcome of a completed round for a player.
     */
    @NotNull CompletableFuture<Void> recordRoundResult(
            @NotNull UUID uuid,
            @NotNull String playerName,
            int killsDelta,
            int deathsDelta,
            int woolPlacedDelta,
            int pointsDelta,
            @NotNull RoundOutcome outcome
    );

    /**
     * Atomically increments {@code matches_played} (and {@code match_wins} if {@code won} is {@code true}).
     */
    @NotNull CompletableFuture<Void> recordMatchResult(
            @NotNull UUID uuid,
            @NotNull String playerName,
            boolean won
    );

    /**
     * Updates the player's preferred kit identifier.
     */
    @NotNull CompletableFuture<Void> updateFavoriteKit(@NotNull UUID uuid, @NotNull String kitId);

    /**
     * Retrieves the top {@code limit} players ordered by {@code metric} descending.
     */
    @NotNull CompletableFuture<List<LeaderboardEntry>> getTopPlayers(@NotNull LeaderboardMetric metric, int limit);

    /**
     * Retrieves the 1-based rank of {@code uuid} for {@code metric}, or {@code -1} if the player has no stats row.
     */
    @NotNull CompletableFuture<Integer> getPlayerRank(@NotNull UUID uuid, @NotNull LeaderboardMetric metric);

    /**
     * Shuts down any executor pools and database connections owned by this repository.
     */
    void close();
}
