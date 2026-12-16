package io.github.subham1920.battlebox1920.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import java.util.logging.Logger;

/**
 * Loads and validates {@link BattleBoxConfig} from Bukkit/Paper YAML configurations.
 */
public final class ConfigLoader {

    private final @Nullable Logger logger;

    public ConfigLoader() {
        this(null);
    }

    public ConfigLoader(@Nullable Logger logger) {
        this.logger = logger;
    }

    /**
     * Parses a {@link BattleBoxConfig} from a YAML {@link InputStream}.
     */
    public @NotNull BattleBoxConfig load(@NotNull InputStream inputStream) {
        Objects.requireNonNull(inputStream, "inputStream");
        try (Reader reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return load(yaml);
        } catch (Exception ex) {
            if (logger != null) {
                logger.warning("Failed to read configuration stream; falling back to defaults: " + ex.getMessage());
            }
            return BattleBoxConfig.defaults();
        }
    }

    /**
     * Parses a {@link BattleBoxConfig} from an already-loaded {@link ConfigurationSection}.
     */
    public @NotNull BattleBoxConfig load(@NotNull ConfigurationSection root) {
        Objects.requireNonNull(root, "root");
        BattleBoxConfig defaults = BattleBoxConfig.defaults();

        ServerMode serverMode = parseEnum(
                root.getString("server-mode"),
                ServerMode.class,
                defaults.serverMode(),
                "server-mode"
        );
        GameModeType gameMode = parseEnum(
                root.getString("game-mode"),
                GameModeType.class,
                defaults.gameMode(),
                "game-mode"
        );

        BattleBoxConfig.RulesConfig rules = loadRules(root.getConfigurationSection("rules"), defaults.rules());
        BattleBoxConfig.ArenaResetConfig arenaReset = loadArenaReset(
                root.getConfigurationSection("arena-reset"),
                defaults.arenaReset()
        );
        BattleBoxConfig.StorageConfig storage = loadStorage(
                root.getConfigurationSection("storage"),
                defaults.storage()
        );
        boolean bstatsEnabled = root.getBoolean("bstats-enabled", defaults.bstatsEnabled());
        BattleBoxConfig.RejoinConfig rejoin = loadRejoin(
                root.getConfigurationSection("rejoin"),
                defaults.rejoin()
        );
        ConfigurationSection updateSec = root.getConfigurationSection("update-checker");
        boolean updateCheckerEnabled = updateSec != null
                ? updateSec.getBoolean("enabled", defaults.updateCheckerEnabled())
                : defaults.updateCheckerEnabled();

        return new BattleBoxConfig(serverMode, gameMode, rules, arenaReset, storage, bstatsEnabled, rejoin, updateCheckerEnabled);
    }

    private @NotNull BattleBoxConfig.RejoinConfig loadRejoin(
            @Nullable ConfigurationSection section,
            @NotNull BattleBoxConfig.RejoinConfig defaults
    ) {
        if (section == null) {
            return defaults;
        }
        return new BattleBoxConfig.RejoinConfig(
                section.getBoolean("enabled", defaults.enabled()),
                positiveInt(section, "grace-seconds", defaults.graceSeconds()),
                section.getBoolean("auto-rejoin-on-connect", defaults.autoRejoinOnConnect())
        );
    }

    private @NotNull BattleBoxConfig.RulesConfig loadRules(
            @Nullable ConfigurationSection section,
            @NotNull BattleBoxConfig.RulesConfig defaults
    ) {
        if (section == null) {
            return defaults;
        }
        return new BattleBoxConfig.RulesConfig(
                positiveInt(section, "team-size", defaults.teamSize()),
                positiveInt(section, "min-players", defaults.minPlayers()),
                positiveInt(section, "rounds", defaults.rounds()),
                positiveInt(section, "round-duration-seconds", defaults.roundDurationSeconds()),
                nonNegativeInt(section, "kit-selection-seconds", defaults.kitSelectionSeconds()),
                nonNegativeInt(section, "points-per-kill", defaults.pointsPerKill()),
                nonNegativeInt(section, "points-round-win-split", defaults.pointsRoundWinSplit()),
                nonNegativeInt(section, "points-round-draw-split", defaults.pointsRoundDrawSplit()),
                parseEnum(
                        section.getString("default-center-material"),
                        CenterMaterialType.class,
                        defaults.defaultCenterMaterial(),
                        "rules.default-center-material"
                ),
                section.getBoolean("end-round-on-team-wipe", defaults.endRoundOnTeamWipe()),
                section.getBoolean("fall-damage", defaults.fallDamage()),
                section.getBoolean("natural-regeneration", defaults.naturalRegeneration())
        );
    }

    private @NotNull BattleBoxConfig.ArenaResetConfig loadArenaReset(
            @Nullable ConfigurationSection section,
            @NotNull BattleBoxConfig.ArenaResetConfig defaults
    ) {
        if (section == null) {
            return defaults;
        }
        return new BattleBoxConfig.ArenaResetConfig(
                parseEnum(
                        section.getString("strategy"),
                        ArenaResetStrategyType.class,
                        defaults.strategy(),
                        "arena-reset.strategy"
                )
        );
    }

    private @NotNull BattleBoxConfig.StorageConfig loadStorage(
            @Nullable ConfigurationSection section,
            @NotNull BattleBoxConfig.StorageConfig defaults
    ) {
        if (section == null) {
            return defaults;
        }
        return new BattleBoxConfig.StorageConfig(
                parseEnum(
                        section.getString("type"),
                        StorageType.class,
                        defaults.type(),
                        "storage.type"
                ),
                nonBlankString(section.getString("host"), defaults.host()),
                portInt(section, "port", defaults.port()),
                nonBlankString(section.getString("database"), defaults.database()),
                section.getString("username", defaults.username()),
                section.getString("password", defaults.password()),
                positiveInt(section, "pool-size", defaults.poolSize())
        );
    }

    private int positiveInt(@NotNull ConfigurationSection section, @NotNull String path, int fallback) {
        int value = section.getInt(path, fallback);
        if (value <= 0) {
            warnInvalid(path, String.valueOf(value), String.valueOf(fallback));
            return fallback;
        }
        return value;
    }

    private int nonNegativeInt(@NotNull ConfigurationSection section, @NotNull String path, int fallback) {
        int value = section.getInt(path, fallback);
        if (value < 0) {
            warnInvalid(path, String.valueOf(value), String.valueOf(fallback));
            return fallback;
        }
        return value;
    }

    private int portInt(@NotNull ConfigurationSection section, @NotNull String path, int fallback) {
        int value = section.getInt(path, fallback);
        if (value < 1 || value > 65535) {
            warnInvalid(path, String.valueOf(value), String.valueOf(fallback));
            return fallback;
        }
        return value;
    }

    private @NotNull String nonBlankString(@Nullable String value, @NotNull String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return value.trim();
    }

    private <E extends Enum<E>> @NotNull E parseEnum(
            @Nullable String raw,
            @NotNull Class<E> enumClass,
            @NotNull E fallback,
            @NotNull String path
    ) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        try {
            return Enum.valueOf(enumClass, normalized);
        } catch (IllegalArgumentException ex) {
            warnInvalid(path, raw, fallback.name());
            return fallback;
        }
    }

    private void warnInvalid(@NotNull String path, @NotNull String value, @NotNull String fallback) {
        if (logger != null) {
            logger.warning("Invalid configuration value '" + value + "' for '" + path + "'; using default '" + fallback + "'.");
        }
    }
}
