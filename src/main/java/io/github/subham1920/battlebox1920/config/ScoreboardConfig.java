package io.github.subham1920.battlebox1920.config;

import io.github.subham1920.battlebox1920.game.MatchState;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Typed configuration loaded from {@code scoreboard.yml}.
 */
public record ScoreboardConfig(
        boolean enabled,
        @NotNull String title,
        @NotNull String foliaActionBar,
        @NotNull Map<MatchState, List<String>> phaseLines
) {

    private static final String DEFAULT_TITLE = "<gradient:#ff5555:#ffaa00><bold>BATTLE BOX</bold></gradient>";
    private static final String DEFAULT_ACTION_BAR =
            "<{team_color}><bold>{team}</bold></{team_color}> <dark_gray>|</dark_gray> "
                    + "<gray>R</gray><white>{round}/{max_rounds}</white> <dark_gray>|</dark_gray> "
                    + "<yellow>{time}</yellow> <dark_gray>|</dark_gray> <gray>Pts:</gray> <gold>{points}</gold> "
                    + "<dark_gray>|</dark_gray> <gray>K:</gray> <red>{kills}</red> <dark_gray>|</dark_gray> "
                    + "<gray>Center:</gray> <aqua>{center_progress}</aqua>";

    public ScoreboardConfig {
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(foliaActionBar, "foliaActionBar");
        Objects.requireNonNull(phaseLines, "phaseLines");
        EnumMap<MatchState, List<String>> copy = new EnumMap<>(MatchState.class);
        for (Map.Entry<MatchState, List<String>> entry : phaseLines.entrySet()) {
            copy.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        phaseLines = Map.copyOf(copy);
    }

    public @NotNull List<String> linesFor(@NotNull MatchState state) {
        List<String> direct = phaseLines.get(state);
        if (direct != null) {
            return direct;
        }
        return switch (state) {
            case STARTING -> phaseLines.getOrDefault(MatchState.WAITING, List.of());
            case RESETTING -> phaseLines.getOrDefault(MatchState.ROUND_END, List.of());
            default -> phaseLines.getOrDefault(MatchState.ACTIVE, List.of());
        };
    }

    public static @NotNull ScoreboardConfig defaults() {
        EnumMap<MatchState, List<String>> map = new EnumMap<>(MatchState.class);
        List<String> waiting = List.of(
                "<gray>Arena:</gray> <white>{arena}</white>",
                "<gray>Status:</gray> <yellow>{state}</yellow>",
                "<gray>Players:</gray> <green>{players}</green><gray>/</gray><white>{max_players}</white>",
                "",
                "<gray>Team:</gray> <{team_color}><bold>{team}</bold></{team_color}>"
        );
        List<String> active = List.of(
                "<gray>Arena:</gray> <white>{arena}</white>",
                "<gray>Phase:</gray> <aqua>{state}</aqua>",
                "<gray>Round:</gray> <yellow>{round}/{max_rounds}</yellow> <dark_gray>(</dark_gray><white>{time}</white><dark_gray>)</dark_gray>",
                "",
                "<gray>Team:</gray> <{team_color}><bold>{team}</bold></{team_color}>",
                "<gray>Team Score:</gray> <gold>{team_points}</gold>",
                "<gray>Your Points:</gray> <yellow>{points}</yellow>",
                "<gray>Kills / Deaths:</gray> <green>{kills}</green><gray>/</gray><red>{deaths}</red>",
                "<gray>Alive:</gray> <green>{teammates_alive}</green> <dark_gray>vs</dark_gray> <red>{opponents_alive}</red>",
                "",
                "<gray>Center 3x3:</gray> <aqua>{center_progress}</aqua>"
        );
        map.put(MatchState.WAITING, waiting);
        map.put(MatchState.STARTING, waiting);
        map.put(MatchState.KIT_SELECTION, active);
        map.put(MatchState.ACTIVE, active);
        map.put(MatchState.ROUND_END, active);
        map.put(MatchState.MATCH_END, active);
        map.put(MatchState.RESETTING, active);
        return new ScoreboardConfig(true, DEFAULT_TITLE, DEFAULT_ACTION_BAR, map);
    }

    public static @NotNull ScoreboardConfig loadFromFile(
            @NotNull Path file,
            @NotNull Supplier<@Nullable InputStream> defaultStreamSupplier,
            @Nullable Logger logger
    ) {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(defaultStreamSupplier, "defaultStreamSupplier");

        try {
            if (Files.notExists(file)) {
                Path parent = file.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                try (InputStream defaultStream = defaultStreamSupplier.get()) {
                    if (defaultStream != null) {
                        Files.copy(defaultStream, file);
                    }
                }
            }
            if (Files.exists(file)) {
                YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file.toFile());
                return loadFromConfiguration(yaml);
            }
        } catch (IOException ex) {
            if (logger != null) {
                logger.warning("Failed to load scoreboard.yml (" + ex.getMessage() + "), using defaults.");
            }
        }
        return defaults();
    }

    public static @NotNull ScoreboardConfig loadFromConfiguration(@NotNull FileConfiguration yaml) {
        Objects.requireNonNull(yaml, "yaml");
        ScoreboardConfig defs = defaults();

        boolean enabled = yaml.getBoolean("enabled", true);
        String title = yaml.getString("title", defs.title());
        String actionBar = yaml.getString("folia-actionbar", defs.foliaActionBar());

        EnumMap<MatchState, List<String>> phases = new EnumMap<>(MatchState.class);
        ConfigurationSection section = yaml.getConfigurationSection("phases");

        List<String> waiting = readLines(section, "waiting", defs.linesFor(MatchState.WAITING));
        List<String> kitSelection = readLines(section, "kit_selection", defs.linesFor(MatchState.KIT_SELECTION));
        List<String> active = readLines(section, "active", defs.linesFor(MatchState.ACTIVE));
        List<String> roundEnd = readLines(section, "round_end", defs.linesFor(MatchState.ROUND_END));
        List<String> matchEnd = readLines(section, "match_end", defs.linesFor(MatchState.MATCH_END));

        phases.put(MatchState.WAITING, waiting);
        phases.put(MatchState.STARTING, readLines(section, "starting", waiting));
        phases.put(MatchState.KIT_SELECTION, kitSelection);
        phases.put(MatchState.ACTIVE, active);
        phases.put(MatchState.ROUND_END, roundEnd);
        phases.put(MatchState.MATCH_END, matchEnd);
        phases.put(MatchState.RESETTING, readLines(section, "resetting", roundEnd));

        return new ScoreboardConfig(enabled, title, actionBar, phases);
    }

    private static @NotNull List<String> readLines(
            @Nullable ConfigurationSection section,
            @NotNull String key,
            @NotNull List<String> fallback
    ) {
        if (section == null || !section.isList(key)) {
            return fallback;
        }
        return section.getStringList(key);
    }
}
