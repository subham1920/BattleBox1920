package io.github.subham1920.battlebox1920.config;

import org.jetbrains.annotations.NotNull;

import java.util.Objects;

/**
 * Immutable typed configuration snapshot for BattleBox1920.
 */
public record BattleBoxConfig(
        @NotNull ServerMode serverMode,
        @NotNull GameModeType gameMode,
        @NotNull RulesConfig rules,
        @NotNull ArenaResetConfig arenaReset,
        @NotNull StorageConfig storage,
        boolean bstatsEnabled,
        @NotNull RejoinConfig rejoin,
        boolean updateCheckerEnabled
) {
    public BattleBoxConfig(
            @NotNull ServerMode serverMode,
            @NotNull GameModeType gameMode,
            @NotNull RulesConfig rules,
            @NotNull ArenaResetConfig arenaReset,
            @NotNull StorageConfig storage,
            boolean bstatsEnabled,
            @NotNull RejoinConfig rejoin
    ) {
        this(serverMode, gameMode, rules, arenaReset, storage, bstatsEnabled, rejoin, true);
    }

    public BattleBoxConfig {
        Objects.requireNonNull(serverMode, "serverMode");
        Objects.requireNonNull(gameMode, "gameMode");
        Objects.requireNonNull(rules, "rules");
        Objects.requireNonNull(arenaReset, "arenaReset");
        Objects.requireNonNull(storage, "storage");
        Objects.requireNonNull(rejoin, "rejoin");
    }

    /**
     * Round-safe disconnect/rejoin behavior.
     */
    public record RejoinConfig(
            boolean enabled,
            int graceSeconds,
            boolean autoRejoinOnConnect
    ) {
    }

    /**
     * Gameplay and scoring rule defaults.
     */
    public record RulesConfig(
            int teamSize,
            int minPlayers,
            int rounds,
            int roundDurationSeconds,
            int kitSelectionSeconds,
            int pointsPerKill,
            int pointsRoundWinSplit,
            int pointsRoundDrawSplit,
            @NotNull CenterMaterialType defaultCenterMaterial,
            boolean endRoundOnTeamWipe,
            boolean fallDamage,
            boolean naturalRegeneration
    ) {
        public RulesConfig(
                int teamSize,
                int rounds,
                int roundDurationSeconds,
                int kitSelectionSeconds,
                int pointsPerKill,
                int pointsRoundWinSplit,
                int pointsRoundDrawSplit,
                @NotNull CenterMaterialType defaultCenterMaterial
        ) {
            this(
                    teamSize,
                    2,
                    rounds,
                    roundDurationSeconds,
                    kitSelectionSeconds,
                    pointsPerKill,
                    pointsRoundWinSplit,
                    pointsRoundDrawSplit,
                    defaultCenterMaterial,
                    false,
                    false,
                    false
            );
        }

        public RulesConfig(
                int teamSize,
                int rounds,
                int roundDurationSeconds,
                int kitSelectionSeconds,
                int pointsPerKill,
                int pointsRoundWinSplit,
                int pointsRoundDrawSplit,
                @NotNull CenterMaterialType defaultCenterMaterial,
                boolean endRoundOnTeamWipe,
                boolean fallDamage
        ) {
            this(
                    teamSize,
                    2,
                    rounds,
                    roundDurationSeconds,
                    kitSelectionSeconds,
                    pointsPerKill,
                    pointsRoundWinSplit,
                    pointsRoundDrawSplit,
                    defaultCenterMaterial,
                    endRoundOnTeamWipe,
                    fallDamage,
                    false
            );
        }

        public RulesConfig {
            Objects.requireNonNull(defaultCenterMaterial, "defaultCenterMaterial");
        }
    }

    /**
     * Arena reset strategy configuration.
     */
    public record ArenaResetConfig(
            @NotNull ArenaResetStrategyType strategy
    ) {
        public ArenaResetConfig {
            Objects.requireNonNull(strategy, "strategy");
        }
    }

    /**
     * Database and connection pool configuration.
     */
    public record StorageConfig(
            @NotNull StorageType type,
            @NotNull String host,
            int port,
            @NotNull String database,
            @NotNull String username,
            @NotNull String password,
            int poolSize
    ) {
        public StorageConfig {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(host, "host");
            Objects.requireNonNull(database, "database");
            Objects.requireNonNull(username, "username");
            Objects.requireNonNull(password, "password");
        }
    }

    /**
     * Returns a {@link BattleBoxConfig} populated with hardcoded default values matching {@code config.yml}.
     */
    public static @NotNull BattleBoxConfig defaults() {
        return new BattleBoxConfig(
                ServerMode.MULTI_ARENA,
                GameModeType.ROUND_ROBIN_4X4,
                new RulesConfig(
                        4,
                        2,
                        3,
                        60,
                        15,
                        15,
                        160,
                        60,
                        CenterMaterialType.CONCRETE,
                        false,
                        false,
                        false
                ),
                new ArenaResetConfig(ArenaResetStrategyType.IN_PLACE),
                new StorageConfig(
                        StorageType.SQLITE,
                        "localhost",
                        3306,
                        "battlebox1920",
                        "root",
                        "",
                        8
                ),
                true,
                new RejoinConfig(true, 60, true),
                true
        );
    }
}
