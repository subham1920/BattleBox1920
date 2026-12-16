package io.github.subham1920.battlebox1920.arena;

import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.core.ErrorLogger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * YAML persistence repository storing arenas under {@code plugins/BattleBox1920/arenas/<id>.yml}.
 */
public final class ArenaRepository {

    private final Path arenasDirectory;
    private final @Nullable Logger logger;

    public ArenaRepository(@NotNull Path arenasDirectory, @Nullable Logger logger) {
        this.arenasDirectory = Objects.requireNonNull(arenasDirectory, "arenasDirectory");
        this.logger = logger;
    }

    public @NotNull List<ArenaDefinition> loadAll() {
        if (!Files.exists(arenasDirectory)) {
            return List.of();
        }
        ErrorLogger errLog = errorLogger();
        try (Stream<Path> stream = Files.list(arenasDirectory)) {
            return stream
                    .filter(path -> Files.isRegularFile(path) && path.getFileName().toString().endsWith(".yml"))
                    .sorted()
                    .map(file -> {
                        try {
                            return loadFile(file);
                        } catch (Exception ex) {
                            errLog.log("loading arena file " + file, ex);
                            return null;
                        }
                    })
                    .filter(Objects::nonNull)
                    .toList();
        } catch (IOException ex) {
            errLog.log("listing arenas directory " + arenasDirectory, ex);
            return List.of();
        }
    }

    private @NotNull ErrorLogger errorLogger() {
        return logger != null ? new ErrorLogger(logger) : ErrorLogger.global();
    }

    public @Nullable ArenaDefinition loadFile(@NotNull Path file) {
        Objects.requireNonNull(file, "file");
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file.toFile());
        } catch (IOException | InvalidConfigurationException ex) {
            errorLogger().log("loading malformed arena YAML file " + file, ex);
            return null;
        }
        String fallbackId = stripYmlExtension(file.getFileName().toString());
        String id = sanitizeId(yaml.getString("id", fallbackId));
        if (id.isEmpty()) {
            return null;
        }
        String displayName = yaml.getString("display-name", id);
        String worldName = yaml.getString("world", "world");
        boolean wholeWorld = yaml.getBoolean("whole-world", false);
        boolean enabled = yaml.getBoolean("enabled", false);
        GameModeType gameMode = parseEnum(yaml.getString("game-mode"), GameModeType.ROUND_ROBIN_4X4);
        ArenaTeamPair teamPair = ArenaTeamPair.parse(yaml.getString("team-pair"));
        CenterMaterialType centerMaterial = parseEnum(yaml.getString("center-material"), CenterMaterialType.CONCRETE);
        int rounds = Math.max(0, yaml.getInt("rounds", 0));
        int minPlayers = Math.max(0, yaml.getInt("min-players", 0));
        int roundDuration = Math.max(10, yaml.getInt("round-duration-seconds", 60));
        int kitSelection = Math.max(5, yaml.getInt("kit-selection-seconds", 15));

        SpawnPoint lobbySpawn = readSpawn(yaml.getConfigurationSection("lobby-spawn"));
        SpawnPoint spectatorSpawn = readSpawn(yaml.getConfigurationSection("spectator-spawn"));
        CuboidRegion arenaBounds = readRegion(yaml.getConfigurationSection("arena-bounds"));
        CuboidRegion centerRegion = readRegion(yaml.getConfigurationSection("center-region"));

        Map<TeamColor, TeamArenaData> teams = new EnumMap<>(TeamColor.class);
        ConfigurationSection teamsSection = yaml.getConfigurationSection("teams");
        if (teamsSection != null) {
            for (TeamColor color : TeamColor.values()) {
                ConfigurationSection teamSec = teamsSection.getConfigurationSection(color.name().toLowerCase(Locale.ROOT));
                if (teamSec != null) {
                    SpawnPoint spawn = readSpawn(teamSec.getConfigurationSection("spawn"));
                    CuboidRegion gate = readRegion(teamSec.getConfigurationSection("gate"));
                    if (spawn != null || gate != null) {
                        teams.put(color, new TeamArenaData(spawn, gate));
                    }
                }
            }
        }

        return new ArenaDefinition(
                id,
                displayName,
                worldName,
                wholeWorld,
                enabled,
                gameMode,
                teamPair,
                centerMaterial,
                rounds,
                minPlayers,
                roundDuration,
                kitSelection,
                lobbySpawn,
                spectatorSpawn,
                arenaBounds,
                centerRegion,
                teams
        );
    }

    public void save(@NotNull ArenaDefinition arena) throws IOException {
        Objects.requireNonNull(arena, "arena");
        Files.createDirectories(arenasDirectory);
        String safeId = sanitizeId(arena.id());
        if (safeId.isEmpty()) {
            throw new IllegalArgumentException("Invalid arena id: " + arena.id());
        }

        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("id", safeId);
        yaml.set("display-name", arena.displayName());
        yaml.set("world", arena.worldName());
        yaml.set("whole-world", arena.wholeWorld());
        yaml.set("enabled", arena.enabled());
        yaml.set("game-mode", arena.gameMode().name());
        yaml.set("team-pair", arena.teamPair().name());
        yaml.set("center-material", arena.centerMaterial().name());
        if (arena.rounds() > 0) {
            yaml.set("rounds", arena.rounds());
        }
        if (arena.minPlayers() > 0) {
            yaml.set("min-players", arena.minPlayers());
        }
        yaml.set("round-duration-seconds", arena.roundDurationSeconds());
        yaml.set("kit-selection-seconds", arena.kitSelectionSeconds());

        writeSpawn(yaml, "lobby-spawn", arena.lobbySpawn());
        writeSpawn(yaml, "spectator-spawn", arena.spectatorSpawn());
        writeRegion(yaml, "arena-bounds", arena.arenaBounds());
        writeRegion(yaml, "center-region", arena.centerRegion());

        for (Map.Entry<TeamColor, TeamArenaData> entry : arena.teams().entrySet()) {
            String base = "teams." + entry.getKey().name().toLowerCase(Locale.ROOT);
            writeSpawn(yaml, base + ".spawn", entry.getValue().spawn());
            writeRegion(yaml, base + ".gate", entry.getValue().gateRegion());
        }

        Path target = arenasDirectory.resolve(safeId + ".yml");
        yaml.save(target.toFile());
    }

    public boolean delete(@NotNull String arenaId) throws IOException {
        String safeId = sanitizeId(arenaId);
        if (safeId.isEmpty()) {
            return false;
        }
        return Files.deleteIfExists(arenasDirectory.resolve(safeId + ".yml"));
    }

    public static @NotNull String sanitizeId(@Nullable String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9_-]", "");
    }

    private static @Nullable SpawnPoint readSpawn(@Nullable ConfigurationSection section) {
        if (section == null || !section.contains("x") || !section.contains("y") || !section.contains("z")) {
            return null;
        }
        return new SpawnPoint(
                section.getDouble("x"),
                section.getDouble("y"),
                section.getDouble("z"),
                (float) section.getDouble("yaw", 0.0),
                (float) section.getDouble("pitch", 0.0)
        );
    }

    private static void writeSpawn(@NotNull YamlConfiguration yaml, @NotNull String path, @Nullable SpawnPoint spawn) {
        if (spawn == null) {
            return;
        }
        yaml.set(path + ".x", spawn.x());
        yaml.set(path + ".y", spawn.y());
        yaml.set(path + ".z", spawn.z());
        yaml.set(path + ".yaw", spawn.yaw());
        yaml.set(path + ".pitch", spawn.pitch());
    }

    private static @Nullable CuboidRegion readRegion(@Nullable ConfigurationSection section) {
        if (section == null) {
            return null;
        }
        ConfigurationSection minSec = section.getConfigurationSection("min");
        ConfigurationSection maxSec = section.getConfigurationSection("max");
        if (minSec == null || maxSec == null) {
            return null;
        }
        return new CuboidRegion(
                new BlockPos(minSec.getInt("x"), minSec.getInt("y"), minSec.getInt("z")),
                new BlockPos(maxSec.getInt("x"), maxSec.getInt("y"), maxSec.getInt("z"))
        );
    }

    private static void writeRegion(@NotNull YamlConfiguration yaml, @NotNull String path, @Nullable CuboidRegion region) {
        if (region == null) {
            return;
        }
        yaml.set(path + ".min.x", region.min().x());
        yaml.set(path + ".min.y", region.min().y());
        yaml.set(path + ".min.z", region.min().z());
        yaml.set(path + ".max.x", region.max().x());
        yaml.set(path + ".max.y", region.max().y());
        yaml.set(path + ".max.z", region.max().z());
    }

    private static <E extends Enum<E>> @NotNull E parseEnum(@Nullable String raw, @NotNull E fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Enum.valueOf(fallback.getDeclaringClass(), raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    private static @NotNull String stripYmlExtension(@NotNull String name) {
        return name.endsWith(".yml") ? name.substring(0, name.length() - 4) : name;
    }
}
