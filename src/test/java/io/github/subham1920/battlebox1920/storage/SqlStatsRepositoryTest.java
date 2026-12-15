package io.github.subham1920.battlebox1920.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.config.StorageType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqlStatsRepositoryTest {

    @TempDir
    Path tempDir;

    private SqlStatsRepository newSqliteRepository(LeaderboardCache cache) {
        BattleBoxConfig.StorageConfig storageConfig = new BattleBoxConfig.StorageConfig(
                StorageType.SQLITE,
                "localhost",
                3306,
                "battlebox1920",
                "root",
                "",
                8
        );
        HikariConfig hikari = new HikariConfig();
        SqlDialect.SQLITE.configureHikari(hikari, storageConfig, tempDir);
        HikariDataSource dataSource = new HikariDataSource(hikari);
        SqlStatsRepository repo = new SqlStatsRepository(dataSource, SqlDialect.SQLITE, 1, cache);
        repo.initialize().join();
        return repo;
    }

    @Test
    void schemaCreationAndLoadOrCreateRefreshesNameWithoutResettingStats() {
        SqlStatsRepository repo = newSqliteRepository(new LeaderboardCache());
        try {
            assertTrue(Files.exists(tempDir.resolve("battlebox1920.db")));

            UUID playerId = UUID.randomUUID();
            PlayerStats created = repo.loadOrCreate(playerId, "OldName").join();
            assertEquals(playerId, created.uuid());
            assertEquals("OldName", created.lastKnownName());
            assertEquals(0, created.kills());
            assertEquals(0, created.points());
            assertNull(created.favoriteKit());

            repo.recordRoundResult(playerId, "OldName", 2, 1, 5, 70, RoundOutcome.WIN).join();
            repo.updateFavoriteKit(playerId, "knight").join();

            PlayerStats reloaded = repo.loadOrCreate(playerId, "NewName").join();
            assertEquals("NewName", reloaded.lastKnownName());
            assertEquals(2, reloaded.kills());
            assertEquals(1, reloaded.deaths());
            assertEquals(1, reloaded.roundWins());
            assertEquals(5, reloaded.woolPlaced());
            assertEquals(70, reloaded.points());
            assertEquals("knight", reloaded.favoriteKit());
        } finally {
            repo.close();
        }
    }

    @Test
    void atomicIncrementsAccumulateAllStatsAndOutcomes() {
        SqlStatsRepository repo = newSqliteRepository(new LeaderboardCache());
        try {
            UUID playerId = UUID.randomUUID();

            repo.recordRoundResult(playerId, "PlayerOne", 3, 0, 4, 85, RoundOutcome.WIN).join();
            repo.recordRoundResult(playerId, "PlayerOne", 1, 1, 2, 30, RoundOutcome.DRAW).join();
            repo.recordRoundResult(playerId, "PlayerOne", 0, 1, 0, 0, RoundOutcome.LOSS).join();
            repo.recordMatchResult(playerId, "PlayerOne", true).join();
            repo.recordMatchResult(playerId, "PlayerOne", false).join();

            PlayerStats stats = repo.loadOrCreate(playerId, "PlayerOne").join();
            assertEquals(4, stats.kills());
            assertEquals(2, stats.deaths());
            assertEquals(1, stats.roundWins());
            assertEquals(1, stats.roundLosses());
            assertEquals(1, stats.roundDraws());
            assertEquals(1, stats.matchWins());
            assertEquals(2, stats.matchesPlayed());
            assertEquals(6, stats.woolPlaced());
            assertEquals(115, stats.points());
        } finally {
            repo.close();
        }
    }

    @Test
    void leaderboardOrderingAndPlayerRanksAcrossMultiplePlayers() {
        SqlStatsRepository repo = newSqliteRepository(new LeaderboardCache(Duration.ZERO));
        try {
            UUID alice = UUID.randomUUID();
            UUID bob = UUID.randomUUID();
            UUID charlie = UUID.randomUUID();
            UUID unranked = UUID.randomUUID();

            repo.recordRoundResult(alice, "Alice", 5, 1, 10, 200, RoundOutcome.WIN).join();
            repo.recordMatchResult(alice, "Alice", true).join();

            repo.recordRoundResult(bob, "Bob", 9, 2, 3, 150, RoundOutcome.WIN).join();
            repo.recordMatchResult(bob, "Bob", false).join();

            repo.recordRoundResult(charlie, "Charlie", 2, 3, 14, 100, RoundOutcome.LOSS).join();

            List<LeaderboardEntry> topPoints = repo.getTopPlayers(LeaderboardMetric.POINTS, 2).join();
            assertEquals(2, topPoints.size());
            assertEquals(new LeaderboardEntry(1, alice, "Alice", 200), topPoints.get(0));
            assertEquals(new LeaderboardEntry(2, bob, "Bob", 150), topPoints.get(1));

            List<LeaderboardEntry> topKills = repo.getTopPlayers(LeaderboardMetric.KILLS, 3).join();
            assertEquals(bob, topKills.get(0).uuid());
            assertEquals(alice, topKills.get(1).uuid());
            assertEquals(charlie, topKills.get(2).uuid());

            List<LeaderboardEntry> topWool = repo.getTopPlayers(LeaderboardMetric.WOOL_PLACED, 3).join();
            assertEquals(charlie, topWool.get(0).uuid());
            assertEquals(alice, topWool.get(1).uuid());
            assertEquals(bob, topWool.get(2).uuid());

            assertEquals(1, repo.getPlayerRank(alice, LeaderboardMetric.POINTS).join());
            assertEquals(2, repo.getPlayerRank(bob, LeaderboardMetric.POINTS).join());
            assertEquals(3, repo.getPlayerRank(charlie, LeaderboardMetric.POINTS).join());
            assertEquals(1, repo.getPlayerRank(bob, LeaderboardMetric.KILLS).join());
            assertEquals(-1, repo.getPlayerRank(unranked, LeaderboardMetric.POINTS).join());
        } finally {
            repo.close();
        }
    }

    @Test
    void leaderboardCacheHonorsTtlAndInvalidatesOnStatMutation() {
        AtomicLong clockNanos = new AtomicLong(1_000_000_000L);
        LeaderboardCache cache = new LeaderboardCache(Duration.ofSeconds(30), clockNanos::get);
        UUID p1 = UUID.randomUUID();

        List<LeaderboardEntry> initial = List.of(new LeaderboardEntry(1, p1, "P1", 100));
        cache.putTopPlayers(LeaderboardMetric.POINTS, 10, initial);
        cache.putPlayerRank(p1, LeaderboardMetric.POINTS, 1);

        assertEquals(initial, cache.getTopPlayers(LeaderboardMetric.POINTS, 10));
        assertEquals(1, cache.getPlayerRank(p1, LeaderboardMetric.POINTS));

        // Advance within TTL -> still cached
        clockNanos.addAndGet(Duration.ofSeconds(29).toNanos());
        assertNotNull(cache.getTopPlayers(LeaderboardMetric.POINTS, 10));
        assertEquals(1, cache.getPlayerRank(p1, LeaderboardMetric.POINTS));

        // Advance past TTL -> expired
        clockNanos.addAndGet(Duration.ofSeconds(2).toNanos());
        assertNull(cache.getTopPlayers(LeaderboardMetric.POINTS, 10));
        assertNull(cache.getPlayerRank(p1, LeaderboardMetric.POINTS));

        // Verify repository invalidates cache immediately on round/match updates
        SqlStatsRepository repo = newSqliteRepository(cache);
        try {
            repo.recordRoundResult(p1, "P1", 1, 0, 1, 50, RoundOutcome.WIN).join();
            assertEquals(50, repo.getTopPlayers(LeaderboardMetric.POINTS, 5).join().getFirst().value());
            assertNotNull(cache.getTopPlayers(LeaderboardMetric.POINTS, 5));

            repo.recordRoundResult(p1, "P1", 1, 0, 1, 50, RoundOutcome.WIN).join();
            assertNull(cache.getTopPlayers(LeaderboardMetric.POINTS, 5));
            assertEquals(100, repo.getTopPlayers(LeaderboardMetric.POINTS, 5).join().getFirst().value());

            repo.recordMatchResult(p1, "P1", true).join();
            assertNull(cache.getTopPlayers(LeaderboardMetric.POINTS, 5));
            assertEquals(1, repo.getTopPlayers(LeaderboardMetric.MATCH_WINS, 5).join().getFirst().value());
        } finally {
            repo.close();
        }
    }

    @Test
    void sqlDialectsGenerateValidJdbcUrlsAndUpsertStatements() {
        BattleBoxConfig.StorageConfig config = new BattleBoxConfig.StorageConfig(
                StorageType.MYSQL,
                "db.example.internal",
                5432,
                "battlebox_prod",
                "bb_user",
                "secret",
                12
        );

        assertEquals(
                "jdbc:sqlite:" + tempDir.resolve("battlebox1920.db").toAbsolutePath(),
                SqlDialect.SQLITE.buildJdbcUrl(config, tempDir)
        );
        assertEquals("jdbc:mysql://db.example.internal:5432/battlebox_prod", SqlDialect.MYSQL.buildJdbcUrl(config, tempDir));
        assertEquals("jdbc:mariadb://db.example.internal:5432/battlebox_prod", SqlDialect.MARIADB.buildJdbcUrl(config, tempDir));
        assertEquals("jdbc:postgresql://db.example.internal:5432/battlebox_prod", SqlDialect.POSTGRESQL.buildJdbcUrl(config, tempDir));

        assertTrue(SqlDialect.SQLITE.upsertRoundResultSql().contains("ON CONFLICT(uuid) DO UPDATE"));
        assertTrue(SqlDialect.POSTGRESQL.upsertRoundResultSql().contains("ON CONFLICT(uuid) DO UPDATE"));
        assertTrue(SqlDialect.MYSQL.upsertRoundResultSql().contains("ON DUPLICATE KEY UPDATE"));
        assertTrue(SqlDialect.MARIADB.upsertRoundResultSql().contains("ON DUPLICATE KEY UPDATE"));

        HikariConfig sqliteHikari = new HikariConfig();
        SqlDialect.SQLITE.configureHikari(sqliteHikari, config, tempDir);
        assertEquals(1, sqliteHikari.getMaximumPoolSize());
        assertTrue(sqliteHikari.getConnectionInitSql().contains("PRAGMA journal_mode=WAL"));

        HikariConfig postgresHikari = new HikariConfig();
        SqlDialect.POSTGRESQL.configureHikari(postgresHikari, config, tempDir);
        assertEquals(12, postgresHikari.getMaximumPoolSize());
        assertEquals("bb_user", postgresHikari.getUsername());
    }

    @Test
    void findByUuidDoesNotCreateRowForUnknownPlayer() {
        SqlStatsRepository repo = newSqliteRepository(new LeaderboardCache());
        try {
            UUID missingId = UUID.randomUUID();
            assertTrue(repo.findByUuid(missingId).join().isEmpty());
            assertTrue(repo.getTopPlayers(LeaderboardMetric.POINTS, 10).join().isEmpty());

            repo.loadOrCreate(missingId, "CreatedPlayer").join();
            PlayerStats found = repo.findByUuid(missingId).join().orElseThrow();
            assertEquals("CreatedPlayer", found.lastKnownName());
            assertEquals(1, repo.getTopPlayers(LeaderboardMetric.KILLS, 10).join().size());
        } finally {
            repo.close();
        }
    }

    @Test
    void multiThreadedConcurrentReadNeverPoisonsLeaderboardCacheAfterInvalidate() throws Exception {
        BattleBoxConfig.StorageConfig storageCfg = new BattleBoxConfig.StorageConfig(
                StorageType.SQLITE, "localhost", 3306, "bb_race", "root", "", 2
        );
        HikariConfig hikari = new HikariConfig();
        SqlDialect.SQLITE.configureHikari(hikari, storageCfg, tempDir.resolve("race"));
        Files.createDirectories(tempDir.resolve("race"));
        hikari.setMaximumPoolSize(2);
        HikariDataSource realDs = new HikariDataSource(hikari);

        LeaderboardCache cache = new LeaderboardCache(Duration.ofSeconds(30));
        SqlStatsRepository seedRepo = new SqlStatsRepository(realDs, SqlDialect.SQLITE, 1, cache);
        seedRepo.initialize().join();
        UUID p1 = UUID.randomUUID();
        seedRepo.recordRoundResult(p1, "Alice", 1, 0, 0, 50, RoundOutcome.WIN).join();
        cache.invalidateAll();

        CountDownLatch readerRanSelect = new CountDownLatch(1);
        CountDownLatch writerInvalidated = new CountDownLatch(1);
        AtomicBoolean pauseNextTopSelect = new AtomicBoolean(true);

        HikariDataSource racingDs = new HikariDataSource() {
            @Override
            public Connection getConnection() throws SQLException {
                Connection realConn = realDs.getConnection();
                return (Connection) Proxy.newProxyInstance(
                        Connection.class.getClassLoader(),
                        new Class<?>[]{Connection.class},
                        (cp, cm, ca) -> {
                            if (cm.getName().equals("prepareStatement") && ca[0] instanceof String sql
                                    && sql.contains("ORDER BY") && pauseNextTopSelect.compareAndSet(true, false)) {
                                PreparedStatement realStmt = (PreparedStatement) cm.invoke(realConn, ca);
                                return Proxy.newProxyInstance(
                                        PreparedStatement.class.getClassLoader(),
                                        new Class<?>[]{PreparedStatement.class},
                                        (sp, sm, sa) -> {
                                            Object res = sm.invoke(realStmt, sa);
                                            if (sm.getName().equals("executeQuery")) {
                                                ResultSet realRs = (ResultSet) res;
                                                return Proxy.newProxyInstance(
                                                        ResultSet.class.getClassLoader(),
                                                        new Class<?>[]{ResultSet.class},
                                                        (rp, rm, ra) -> {
                                                            Object rsRes = rm.invoke(realRs, ra);
                                                            if (rm.getName().equals("next") && Boolean.FALSE.equals(rsRes)) {
                                                                readerRanSelect.countDown();
                                                                writerInvalidated.await(5, TimeUnit.SECONDS);
                                                            }
                                                            return rsRes;
                                                        }
                                                );
                                            }
                                            return res;
                                        }
                                );
                            }
                            return cm.invoke(realConn, ca);
                        }
                );
            }

            @Override
            public boolean isClosed() {
                return realDs.isClosed();
            }

            @Override
            public void close() {
                realDs.close();
            }
        };

        SqlStatsRepository racingRepo = new SqlStatsRepository(racingDs, SqlDialect.POSTGRESQL, 2, cache);
        try {
            CompletableFuture<List<LeaderboardEntry>> readFuture = racingRepo.getTopPlayers(LeaderboardMetric.POINTS, 5);
            assertTrue(readerRanSelect.await(5, TimeUnit.SECONDS));

            racingRepo.recordRoundResult(p1, "Alice", 1, 0, 0, 100, RoundOutcome.WIN).join();
            writerInvalidated.countDown();

            assertEquals(50, readFuture.join().getFirst().value());
            assertEquals(150, racingRepo.getTopPlayers(LeaderboardMetric.POINTS, 5).join().getFirst().value(),
                    "Stale concurrent read must not overwrite LeaderboardCache after invalidation");
        } finally {
            racingRepo.close();
            seedRepo.close();
        }
    }
}
