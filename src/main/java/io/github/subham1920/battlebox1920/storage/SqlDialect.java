package io.github.subham1920.battlebox1920.storage;

import com.zaxxer.hikari.HikariConfig;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.config.StorageType;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * SQL dialect strategy handling JDBC URL generation, HikariCP tuning,
 * portable schema DDL, and dialect-specific atomic upserts.
 */
public enum SqlDialect {
    SQLITE {
        @Override
        public @NotNull String buildJdbcUrl(
                @NotNull BattleBoxConfig.StorageConfig config,
                @NotNull Path dataFolder
        ) {
            Objects.requireNonNull(config, "config");
            Objects.requireNonNull(dataFolder, "dataFolder");
            Path dbPath = dataFolder.resolve("battlebox1920.db").toAbsolutePath();
            return "jdbc:sqlite:" + dbPath;
        }

        @Override
        public void configureHikari(
                @NotNull HikariConfig hikari,
                @NotNull BattleBoxConfig.StorageConfig config,
                @NotNull Path dataFolder
        ) {
            try {
                Files.createDirectories(dataFolder);
            } catch (IOException ex) {
                throw new UncheckedIOException("Failed to create SQLite data directory: " + dataFolder, ex);
            }
            hikari.setPoolName("BattleBox1920-SQLite");
            setDriverIfPresent(hikari, "org.sqlite.JDBC");
            hikari.setJdbcUrl(buildJdbcUrl(config, dataFolder));
            hikari.setMaximumPoolSize(1);
            hikari.setMinimumIdle(1);
            hikari.setConnectionInitSql("PRAGMA journal_mode=WAL; PRAGMA busy_timeout=5000; PRAGMA foreign_keys=ON;");
        }

        @Override
        public @NotNull List<String> schemaStatements() {
            return List.of(
                    """
                    CREATE TABLE IF NOT EXISTS bb_player_stats (
                        uuid VARCHAR(36) NOT NULL PRIMARY KEY,
                        last_known_name VARCHAR(16) NOT NULL,
                        kills INT NOT NULL DEFAULT 0,
                        deaths INT NOT NULL DEFAULT 0,
                        round_wins INT NOT NULL DEFAULT 0,
                        round_losses INT NOT NULL DEFAULT 0,
                        round_draws INT NOT NULL DEFAULT 0,
                        match_wins INT NOT NULL DEFAULT 0,
                        matches_played INT NOT NULL DEFAULT 0,
                        wool_placed INT NOT NULL DEFAULT 0,
                        points INT NOT NULL DEFAULT 0,
                        favorite_kit VARCHAR(64)
                    )
                    """,
                    "CREATE INDEX IF NOT EXISTS idx_bb_stats_points ON bb_player_stats (points DESC)",
                    "CREATE INDEX IF NOT EXISTS idx_bb_stats_kills ON bb_player_stats (kills DESC)",
                    "CREATE INDEX IF NOT EXISTS idx_bb_stats_match_wins ON bb_player_stats (match_wins DESC)",
                    "CREATE INDEX IF NOT EXISTS idx_bb_stats_round_wins ON bb_player_stats (round_wins DESC)",
                    "CREATE INDEX IF NOT EXISTS idx_bb_stats_wool_placed ON bb_player_stats (wool_placed DESC)"
            );
        }

        @Override
        public @NotNull String upsertPlayerNameSql() {
            return """
                    INSERT INTO bb_player_stats (uuid, last_known_name)
                    VALUES (?, ?)
                    ON CONFLICT(uuid) DO UPDATE SET
                        last_known_name = CASE
                            WHEN excluded.last_known_name = 'Unknown' THEN bb_player_stats.last_known_name
                            ELSE excluded.last_known_name
                        END
                    """;
        }

        @Override
        public @NotNull String upsertRoundResultSql() {
            return """
                    INSERT INTO bb_player_stats (
                        uuid, last_known_name, kills, deaths, round_wins, round_losses, round_draws, wool_placed, points
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT(uuid) DO UPDATE SET
                        last_known_name = excluded.last_known_name,
                        kills = bb_player_stats.kills + excluded.kills,
                        deaths = bb_player_stats.deaths + excluded.deaths,
                        round_wins = bb_player_stats.round_wins + excluded.round_wins,
                        round_losses = bb_player_stats.round_losses + excluded.round_losses,
                        round_draws = bb_player_stats.round_draws + excluded.round_draws,
                        wool_placed = bb_player_stats.wool_placed + excluded.wool_placed,
                        points = bb_player_stats.points + excluded.points
                    """;
        }

        @Override
        public @NotNull String upsertMatchResultSql() {
            return """
                    INSERT INTO bb_player_stats (uuid, last_known_name, match_wins, matches_played)
                    VALUES (?, ?, ?, ?)
                    ON CONFLICT(uuid) DO UPDATE SET
                        last_known_name = excluded.last_known_name,
                        match_wins = bb_player_stats.match_wins + excluded.match_wins,
                        matches_played = bb_player_stats.matches_played + excluded.matches_played
                    """;
        }

        @Override
        public @NotNull String upsertFavoriteKitSql() {
            return """
                    INSERT INTO bb_player_stats (uuid, last_known_name, favorite_kit)
                    VALUES (?, ?, ?)
                    ON CONFLICT(uuid) DO UPDATE SET
                        favorite_kit = excluded.favorite_kit
                    """;
        }
    },

    MYSQL {
        @Override
        public @NotNull String buildJdbcUrl(
                @NotNull BattleBoxConfig.StorageConfig config,
                @NotNull Path dataFolder
        ) {
            Objects.requireNonNull(config, "config");
            return "jdbc:mysql://" + config.host() + ":" + config.port() + "/" + config.database();
        }

        @Override
        public void configureHikari(
                @NotNull HikariConfig hikari,
                @NotNull BattleBoxConfig.StorageConfig config,
                @NotNull Path dataFolder
        ) {
            configureRemotePool(hikari, config, "BattleBox1920-MySQL", "com.mysql.cj.jdbc.Driver", dataFolder);
            hikari.addDataSourceProperty("cachePrepStmts", "true");
            hikari.addDataSourceProperty("prepStmtCacheSize", "250");
            hikari.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
            hikari.addDataSourceProperty("useServerPrepStmts", "true");
        }

        @Override
        public @NotNull List<String> schemaStatements() {
            return mysqlStyleSchema();
        }

        @Override
        public @NotNull String upsertPlayerNameSql() {
            return mysqlUpsertPlayerNameSql();
        }

        @Override
        public @NotNull String upsertRoundResultSql() {
            return mysqlUpsertRoundResultSql();
        }

        @Override
        public @NotNull String upsertMatchResultSql() {
            return mysqlUpsertMatchResultSql();
        }

        @Override
        public @NotNull String upsertFavoriteKitSql() {
            return mysqlUpsertFavoriteKitSql();
        }
    },

    MARIADB {
        @Override
        public @NotNull String buildJdbcUrl(
                @NotNull BattleBoxConfig.StorageConfig config,
                @NotNull Path dataFolder
        ) {
            Objects.requireNonNull(config, "config");
            return "jdbc:mariadb://" + config.host() + ":" + config.port() + "/" + config.database();
        }

        @Override
        public void configureHikari(
                @NotNull HikariConfig hikari,
                @NotNull BattleBoxConfig.StorageConfig config,
                @NotNull Path dataFolder
        ) {
            configureRemotePool(hikari, config, "BattleBox1920-MariaDB", "org.mariadb.jdbc.Driver", dataFolder);
        }

        @Override
        public @NotNull List<String> schemaStatements() {
            return mysqlStyleSchema();
        }

        @Override
        public @NotNull String upsertPlayerNameSql() {
            return mysqlUpsertPlayerNameSql();
        }

        @Override
        public @NotNull String upsertRoundResultSql() {
            return mysqlUpsertRoundResultSql();
        }

        @Override
        public @NotNull String upsertMatchResultSql() {
            return mysqlUpsertMatchResultSql();
        }

        @Override
        public @NotNull String upsertFavoriteKitSql() {
            return mysqlUpsertFavoriteKitSql();
        }
    },

    POSTGRESQL {
        @Override
        public @NotNull String buildJdbcUrl(
                @NotNull BattleBoxConfig.StorageConfig config,
                @NotNull Path dataFolder
        ) {
            Objects.requireNonNull(config, "config");
            return "jdbc:postgresql://" + config.host() + ":" + config.port() + "/" + config.database();
        }

        @Override
        public void configureHikari(
                @NotNull HikariConfig hikari,
                @NotNull BattleBoxConfig.StorageConfig config,
                @NotNull Path dataFolder
        ) {
            configureRemotePool(hikari, config, "BattleBox1920-PostgreSQL", "org.postgresql.Driver", dataFolder);
        }

        @Override
        public @NotNull List<String> schemaStatements() {
            return SQLITE.schemaStatements();
        }

        @Override
        public @NotNull String upsertPlayerNameSql() {
            return SQLITE.upsertPlayerNameSql();
        }

        @Override
        public @NotNull String upsertRoundResultSql() {
            return SQLITE.upsertRoundResultSql();
        }

        @Override
        public @NotNull String upsertMatchResultSql() {
            return SQLITE.upsertMatchResultSql();
        }

        @Override
        public @NotNull String upsertFavoriteKitSql() {
            return SQLITE.upsertFavoriteKitSql();
        }
    };

    public static @NotNull SqlDialect fromStorageType(@NotNull StorageType type) {
        Objects.requireNonNull(type, "type");
        return switch (type) {
            case SQLITE -> SQLITE;
            case MYSQL -> MYSQL;
            case MARIADB -> MARIADB;
            case POSTGRESQL -> POSTGRESQL;
        };
    }

    public abstract @NotNull String buildJdbcUrl(
            @NotNull BattleBoxConfig.StorageConfig config,
            @NotNull Path dataFolder
    );

    public abstract void configureHikari(
            @NotNull HikariConfig hikari,
            @NotNull BattleBoxConfig.StorageConfig config,
            @NotNull Path dataFolder
    );

    public abstract @NotNull List<String> schemaStatements();

    public abstract @NotNull String upsertPlayerNameSql();

    public abstract @NotNull String upsertRoundResultSql();

    public abstract @NotNull String upsertMatchResultSql();

    public abstract @NotNull String upsertFavoriteKitSql();

    public @NotNull String selectPlayerSql() {
        return """
                SELECT uuid, last_known_name, kills, deaths, round_wins, round_losses, round_draws,
                       match_wins, matches_played, wool_placed, points, favorite_kit
                FROM bb_player_stats
                WHERE uuid = ?
                """;
    }

    public @NotNull String topPlayersSql(@NotNull LeaderboardMetric metric) {
        String col = Objects.requireNonNull(metric, "metric").columnName();
        return "SELECT uuid, last_known_name, " + col + " AS metric_value "
                + "FROM bb_player_stats "
                + "ORDER BY " + col + " DESC, uuid ASC "
                + "LIMIT ?";
    }

    public @NotNull String selectMetricValueSql(@NotNull LeaderboardMetric metric) {
        String col = Objects.requireNonNull(metric, "metric").columnName();
        return "SELECT " + col + " AS metric_value FROM bb_player_stats WHERE uuid = ?";
    }

    public @NotNull String countPlayersAheadSql(@NotNull LeaderboardMetric metric) {
        String col = Objects.requireNonNull(metric, "metric").columnName();
        return "SELECT 1 + COUNT(*) AS player_rank FROM bb_player_stats "
                + "WHERE " + col + " > ? OR (" + col + " = ? AND uuid < ?)";
    }

    protected void configureRemotePool(
            @NotNull HikariConfig hikari,
            @NotNull BattleBoxConfig.StorageConfig config,
            @NotNull String poolName,
            @NotNull String driverClassName,
            @NotNull Path dataFolder
    ) {
        int poolSize = Math.max(1, config.poolSize());
        hikari.setPoolName(poolName);
        setDriverIfPresent(hikari, driverClassName);
        hikari.setJdbcUrl(buildJdbcUrl(config, dataFolder));
        hikari.setUsername(config.username());
        hikari.setPassword(config.password());
        hikari.setMaximumPoolSize(poolSize);
        hikari.setMinimumIdle(Math.min(2, poolSize));
    }

    private static void setDriverIfPresent(@NotNull HikariConfig hikari, @NotNull String driverClassName) {
        try {
            Class.forName(driverClassName, false, SqlDialect.class.getClassLoader());
            hikari.setDriverClassName(driverClassName);
        } catch (ClassNotFoundException ignored) {
            // Driver is runtime-loaded on Paper via BattleBox1920Loader; unit tests may only include SQLite.
        }
    }

    private static @NotNull List<String> mysqlStyleSchema() {
        return List.of(
                """
                CREATE TABLE IF NOT EXISTS bb_player_stats (
                    uuid VARCHAR(36) NOT NULL PRIMARY KEY,
                    last_known_name VARCHAR(16) NOT NULL,
                    kills INT NOT NULL DEFAULT 0,
                    deaths INT NOT NULL DEFAULT 0,
                    round_wins INT NOT NULL DEFAULT 0,
                    round_losses INT NOT NULL DEFAULT 0,
                    round_draws INT NOT NULL DEFAULT 0,
                    match_wins INT NOT NULL DEFAULT 0,
                    matches_played INT NOT NULL DEFAULT 0,
                    wool_placed INT NOT NULL DEFAULT 0,
                    points INT NOT NULL DEFAULT 0,
                    favorite_kit VARCHAR(64),
                    INDEX idx_bb_stats_points (points DESC),
                    INDEX idx_bb_stats_kills (kills DESC),
                    INDEX idx_bb_stats_match_wins (match_wins DESC),
                    INDEX idx_bb_stats_round_wins (round_wins DESC),
                    INDEX idx_bb_stats_wool_placed (wool_placed DESC)
                )
                """
        );
    }

    private static @NotNull String mysqlUpsertPlayerNameSql() {
        return """
                INSERT INTO bb_player_stats (uuid, last_known_name)
                VALUES (?, ?)
                ON DUPLICATE KEY UPDATE
                    last_known_name = IF(VALUES(last_known_name) = 'Unknown', last_known_name, VALUES(last_known_name))
                """;
    }

    private static @NotNull String mysqlUpsertRoundResultSql() {
        return """
                INSERT INTO bb_player_stats (
                    uuid, last_known_name, kills, deaths, round_wins, round_losses, round_draws, wool_placed, points
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    last_known_name = VALUES(last_known_name),
                    kills = kills + VALUES(kills),
                    deaths = deaths + VALUES(deaths),
                    round_wins = round_wins + VALUES(round_wins),
                    round_losses = round_losses + VALUES(round_losses),
                    round_draws = round_draws + VALUES(round_draws),
                    wool_placed = wool_placed + VALUES(wool_placed),
                    points = points + VALUES(points)
                """;
    }

    private static @NotNull String mysqlUpsertMatchResultSql() {
        return """
                INSERT INTO bb_player_stats (uuid, last_known_name, match_wins, matches_played)
                VALUES (?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    last_known_name = VALUES(last_known_name),
                    match_wins = match_wins + VALUES(match_wins),
                    matches_played = matches_played + VALUES(matches_played)
                """;
    }

    private static @NotNull String mysqlUpsertFavoriteKitSql() {
        return """
                INSERT INTO bb_player_stats (uuid, last_known_name, favorite_kit)
                VALUES (?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    favorite_kit = VALUES(favorite_kit)
                """;
    }
}
