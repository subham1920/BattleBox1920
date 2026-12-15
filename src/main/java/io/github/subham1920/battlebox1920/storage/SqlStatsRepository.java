package io.github.subham1920.battlebox1920.storage;

import com.zaxxer.hikari.HikariDataSource;
import io.github.subham1920.battlebox1920.core.ErrorLogger;
import org.jetbrains.annotations.NotNull;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * JDBC + HikariCP implementation of {@link StatsRepository} backed by a bounded async executor
 * and an in-memory {@link LeaderboardCache}.
 */
public final class SqlStatsRepository implements StatsRepository {

    private static final String UNKNOWN_PLAYER_NAME = "Unknown";

    private final HikariDataSource dataSource;
    private final SqlDialect dialect;
    private final LeaderboardCache leaderboardCache;
    private final ExecutorService executor;

    public SqlStatsRepository(
            @NotNull HikariDataSource dataSource,
            @NotNull SqlDialect dialect,
            int maxPoolSize
    ) {
        this(dataSource, dialect, maxPoolSize, new LeaderboardCache());
    }

    public SqlStatsRepository(
            @NotNull HikariDataSource dataSource,
            @NotNull SqlDialect dialect,
            int maxPoolSize,
            @NotNull LeaderboardCache leaderboardCache
    ) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
        this.dialect = Objects.requireNonNull(dialect, "dialect");
        this.leaderboardCache = Objects.requireNonNull(leaderboardCache, "leaderboardCache");
        this.executor = createBoundedExecutor(dialect, maxPoolSize);
    }

    @Override
    public @NotNull CompletableFuture<Void> initialize() {
        return runAsync(() -> {
            try (Connection conn = dataSource.getConnection();
                 Statement stmt = conn.createStatement()) {
                for (String sql : dialect.schemaStatements()) {
                    stmt.execute(sql);
                }
            } catch (SQLException ex) {
                throw new CompletionException("Failed to initialize database schema", ex);
            }
        });
    }

    @Override
    public @NotNull CompletableFuture<Optional<PlayerStats>> findByUuid(@NotNull UUID uuid) {
        Objects.requireNonNull(uuid, "uuid");
        return supplyAsync(() -> {
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement select = conn.prepareStatement(dialect.selectPlayerSql())) {
                select.setString(1, uuid.toString());
                try (ResultSet rs = select.executeQuery()) {
                    if (!rs.next()) {
                        return Optional.empty();
                    }
                    return Optional.of(mapPlayerStats(rs));
                }
            } catch (SQLException ex) {
                throw new CompletionException("Failed to find player stats for " + uuid, ex);
            }
        });
    }

    @Override
    public @NotNull CompletableFuture<PlayerStats> loadOrCreate(@NotNull UUID uuid, @NotNull String playerName) {
        Objects.requireNonNull(uuid, "uuid");
        String safeName = sanitizePlayerName(playerName);
        return supplyAsync(() -> {
            try (Connection conn = dataSource.getConnection()) {
                try (PreparedStatement upsert = conn.prepareStatement(dialect.upsertPlayerNameSql())) {
                    upsert.setString(1, uuid.toString());
                    upsert.setString(2, safeName);
                    upsert.executeUpdate();
                }
                try (PreparedStatement select = conn.prepareStatement(dialect.selectPlayerSql())) {
                    select.setString(1, uuid.toString());
                    try (ResultSet rs = select.executeQuery()) {
                        if (!rs.next()) {
                            throw new IllegalStateException("Player row missing after loadOrCreate for " + uuid);
                        }
                        return mapPlayerStats(rs);
                    }
                }
            } catch (SQLException ex) {
                throw new CompletionException("Failed to load or create player stats for " + uuid, ex);
            }
        });
    }

    @Override
    public @NotNull CompletableFuture<Void> recordRoundResult(
            @NotNull UUID uuid,
            @NotNull String playerName,
            int killsDelta,
            int deathsDelta,
            int woolPlacedDelta,
            int pointsDelta,
            @NotNull RoundOutcome outcome
    ) {
        Objects.requireNonNull(uuid, "uuid");
        Objects.requireNonNull(outcome, "outcome");
        String safeName = sanitizePlayerName(playerName);
        int winDelta = outcome == RoundOutcome.WIN ? 1 : 0;
        int lossDelta = outcome == RoundOutcome.LOSS ? 1 : 0;
        int drawDelta = outcome == RoundOutcome.DRAW ? 1 : 0;

        return runAsync(() -> {
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement stmt = conn.prepareStatement(dialect.upsertRoundResultSql())) {
                stmt.setString(1, uuid.toString());
                stmt.setString(2, safeName);
                stmt.setInt(3, killsDelta);
                stmt.setInt(4, deathsDelta);
                stmt.setInt(5, winDelta);
                stmt.setInt(6, lossDelta);
                stmt.setInt(7, drawDelta);
                stmt.setInt(8, woolPlacedDelta);
                stmt.setInt(9, pointsDelta);
                stmt.executeUpdate();
                leaderboardCache.invalidateAll();
            } catch (SQLException ex) {
                throw new CompletionException("Failed to record round result for " + uuid, ex);
            }
        });
    }

    @Override
    public @NotNull CompletableFuture<Void> recordMatchResult(
            @NotNull UUID uuid,
            @NotNull String playerName,
            boolean won
    ) {
        Objects.requireNonNull(uuid, "uuid");
        String safeName = sanitizePlayerName(playerName);
        int matchWinsDelta = won ? 1 : 0;

        return runAsync(() -> {
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement stmt = conn.prepareStatement(dialect.upsertMatchResultSql())) {
                stmt.setString(1, uuid.toString());
                stmt.setString(2, safeName);
                stmt.setInt(3, matchWinsDelta);
                stmt.setInt(4, 1);
                stmt.executeUpdate();
                leaderboardCache.invalidateAll();
            } catch (SQLException ex) {
                throw new CompletionException("Failed to record match result for " + uuid, ex);
            }
        });
    }

    @Override
    public @NotNull CompletableFuture<Void> updateFavoriteKit(@NotNull UUID uuid, @NotNull String kitId) {
        Objects.requireNonNull(uuid, "uuid");
        Objects.requireNonNull(kitId, "kitId");
        String safeKit = kitId.length() > 64 ? kitId.substring(0, 64) : kitId;

        return runAsync(() -> {
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement stmt = conn.prepareStatement(dialect.upsertFavoriteKitSql())) {
                stmt.setString(1, uuid.toString());
                stmt.setString(2, UNKNOWN_PLAYER_NAME);
                stmt.setString(3, safeKit);
                stmt.executeUpdate();
            } catch (SQLException ex) {
                throw new CompletionException("Failed to update favorite kit for " + uuid, ex);
            }
        });
    }

    @Override
    public @NotNull CompletableFuture<List<LeaderboardEntry>> getTopPlayers(
            @NotNull LeaderboardMetric metric,
            int limit
    ) {
        Objects.requireNonNull(metric, "metric");
        int safeLimit = Math.max(1, limit);

        List<LeaderboardEntry> cached = leaderboardCache.getTopPlayers(metric, safeLimit);
        if (cached != null) {
            return CompletableFuture.completedFuture(cached);
        }

        return supplyAsync(() -> {
            List<LeaderboardEntry> rechecked = leaderboardCache.getTopPlayers(metric, safeLimit);
            if (rechecked != null) {
                return rechecked;
            }
            long readGen = leaderboardCache.currentGeneration();
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement stmt = conn.prepareStatement(dialect.topPlayersSql(metric))) {
                stmt.setInt(1, safeLimit);
                try (ResultSet rs = stmt.executeQuery()) {
                    List<LeaderboardEntry> entries = new ArrayList<>();
                    int rank = 1;
                    while (rs.next()) {
                        entries.add(new LeaderboardEntry(
                                rank++,
                                UUID.fromString(rs.getString("uuid")),
                                rs.getString("last_known_name"),
                                rs.getInt("metric_value")
                        ));
                    }
                    List<LeaderboardEntry> immutable = List.copyOf(entries);
                    leaderboardCache.putTopPlayers(metric, safeLimit, immutable, readGen);
                    return immutable;
                }
            } catch (SQLException ex) {
                throw new CompletionException("Failed to fetch top players for " + metric, ex);
            }
        });
    }

    @Override
    public @NotNull CompletableFuture<Integer> getPlayerRank(
            @NotNull UUID uuid,
            @NotNull LeaderboardMetric metric
    ) {
        Objects.requireNonNull(uuid, "uuid");
        Objects.requireNonNull(metric, "metric");

        Integer cached = leaderboardCache.getPlayerRank(uuid, metric);
        if (cached != null) {
            return CompletableFuture.completedFuture(cached);
        }

        return supplyAsync(() -> {
            Integer rechecked = leaderboardCache.getPlayerRank(uuid, metric);
            if (rechecked != null) {
                return rechecked;
            }
            long readGen = leaderboardCache.currentGeneration();
            try (Connection conn = dataSource.getConnection()) {
                int playerValue;
                try (PreparedStatement valueStmt = conn.prepareStatement(dialect.selectMetricValueSql(metric))) {
                    valueStmt.setString(1, uuid.toString());
                    try (ResultSet rs = valueStmt.executeQuery()) {
                        if (!rs.next()) {
                            leaderboardCache.putPlayerRank(uuid, metric, -1, readGen);
                            return -1;
                        }
                        playerValue = rs.getInt("metric_value");
                    }
                }
                try (PreparedStatement rankStmt = conn.prepareStatement(dialect.countPlayersAheadSql(metric))) {
                    rankStmt.setInt(1, playerValue);
                    rankStmt.setInt(2, playerValue);
                    rankStmt.setString(3, uuid.toString());
                    try (ResultSet rs = rankStmt.executeQuery()) {
                        int rank = rs.next() ? rs.getInt("player_rank") : -1;
                        leaderboardCache.putPlayerRank(uuid, metric, rank, readGen);
                        return rank;
                    }
                }
            } catch (SQLException ex) {
                throw new CompletionException("Failed to compute rank for " + uuid + " on " + metric, ex);
            }
        });
    }

    @Override
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            ErrorLogger.global().log("shutting down SQL stats executor", ex);
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        } finally {
            if (!dataSource.isClosed()) {
                dataSource.close();
            }
        }
    }

    public @NotNull LeaderboardCache getLeaderboardCache() {
        return leaderboardCache;
    }

    private @NotNull CompletableFuture<Void> runAsync(@NotNull Runnable action) {
        return ErrorLogger.global().handleFuture(
                CompletableFuture.runAsync(action, executor),
                "SqlStatsRepository async write"
        );
    }

    private <T> @NotNull CompletableFuture<T> supplyAsync(@NotNull java.util.function.Supplier<T> supplier) {
        return ErrorLogger.global().handleFuture(
                CompletableFuture.supplyAsync(supplier, executor),
                "SqlStatsRepository async query"
        );
    }

    private static @NotNull PlayerStats mapPlayerStats(@NotNull ResultSet rs) throws SQLException {
        return new PlayerStats(
                UUID.fromString(rs.getString("uuid")),
                rs.getString("last_known_name"),
                rs.getInt("kills"),
                rs.getInt("deaths"),
                rs.getInt("round_wins"),
                rs.getInt("round_losses"),
                rs.getInt("round_draws"),
                rs.getInt("match_wins"),
                rs.getInt("matches_played"),
                rs.getInt("wool_placed"),
                rs.getInt("points"),
                rs.getString("favorite_kit")
        );
    }

    private static @NotNull String sanitizePlayerName(@NotNull String playerName) {
        Objects.requireNonNull(playerName, "playerName");
        String trimmed = playerName.trim();
        if (trimmed.isEmpty()) {
            return UNKNOWN_PLAYER_NAME;
        }
        return trimmed.length() > 16 ? trimmed.substring(0, 16) : trimmed;
    }

    private static @NotNull ExecutorService createBoundedExecutor(@NotNull SqlDialect dialect, int maxPoolSize) {
        int threads = dialect == SqlDialect.SQLITE ? 1 : Math.clamp(maxPoolSize, 1, 8);
        AtomicInteger threadIndex = new AtomicInteger(1);
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable, "BattleBox1920-Storage-" + threadIndex.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        };
        return new ThreadPoolExecutor(
                threads,
                threads,
                0L,
                TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(4096),
                factory
        );
    }
}
