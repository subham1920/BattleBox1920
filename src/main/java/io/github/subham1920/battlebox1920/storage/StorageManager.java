package io.github.subham1920.battlebox1920.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.core.ErrorLogger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Manages the lifecycle of the configured {@link StatsRepository} and HikariCP pool.
 */
public final class StorageManager {

    private final BattleBoxConfig.StorageConfig config;
    private final Path dataFolder;
    private final @Nullable Logger logger;
    private final Duration leaderboardCacheTtl;

    private @Nullable SqlStatsRepository repository;

    public StorageManager(
            @NotNull BattleBoxConfig.StorageConfig config,
            @NotNull Path dataFolder,
            @Nullable Logger logger
    ) {
        this(config, dataFolder, logger, LeaderboardCache.DEFAULT_TTL);
    }

    public StorageManager(
            @NotNull BattleBoxConfig.StorageConfig config,
            @NotNull Path dataFolder,
            @Nullable Logger logger,
            @NotNull Duration leaderboardCacheTtl
    ) {
        this.config = Objects.requireNonNull(config, "config");
        this.dataFolder = Objects.requireNonNull(dataFolder, "dataFolder");
        this.logger = logger;
        this.leaderboardCacheTtl = Objects.requireNonNull(leaderboardCacheTtl, "leaderboardCacheTtl");
    }

    /**
     * Builds the HikariCP pool and asynchronously initializes schema tables and indexes.
     */
    public @NotNull CompletableFuture<Void> start() {
        SqlDialect dialect = SqlDialect.fromStorageType(config.type());
        HikariConfig hikari = new HikariConfig();
        dialect.configureHikari(hikari, config, dataFolder);

        HikariDataSource dataSource = new HikariDataSource(hikari);
        int executorThreads = dialect == SqlDialect.SQLITE ? 1 : config.poolSize();
        LeaderboardCache cache = new LeaderboardCache(leaderboardCacheTtl);
        SqlStatsRepository repo = new SqlStatsRepository(dataSource, dialect, executorThreads, cache);
        this.repository = repo;

        return repo.initialize().whenComplete((ignored, error) -> {
            if (error != null) {
                ErrorLogger errLog = logger != null ? new ErrorLogger(logger) : ErrorLogger.global();
                errLog.log("initializing " + dialect + " storage schema", error);
            } else if (logger != null) {
                logger.info("Initialized " + dialect + " stats repository.");
            }
        });
    }

    public @NotNull StatsRepository getRepository() {
        if (repository == null) {
            throw new IllegalStateException("StorageManager has not been started yet.");
        }
        return repository;
    }

    public @NotNull LeaderboardCache getLeaderboardCache() {
        if (repository == null) {
            throw new IllegalStateException("StorageManager has not been started yet.");
        }
        return repository.getLeaderboardCache();
    }

    /**
     * Closes the repository executor and HikariCP data source cleanly.
     */
    public void stop() {
        if (repository != null) {
            repository.close();
            repository = null;
        }
    }
}
