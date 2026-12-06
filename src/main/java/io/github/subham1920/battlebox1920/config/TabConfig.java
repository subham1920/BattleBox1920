package io.github.subham1920.battlebox1920.config;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Typed configuration loaded from {@code tab.yml}.
 */
public record TabConfig(
        boolean enabled,
        boolean sortByTeam,
        boolean teamNametagPrefixes,
        @NotNull List<String> header,
        @NotNull List<String> footer,
        @NotNull String playerFormat,
        @NotNull String spectatorFormat,
        @NotNull String lobbyFormat
) {

    public TabConfig {
        Objects.requireNonNull(header, "header");
        Objects.requireNonNull(footer, "footer");
        Objects.requireNonNull(playerFormat, "playerFormat");
        Objects.requireNonNull(spectatorFormat, "spectatorFormat");
        Objects.requireNonNull(lobbyFormat, "lobbyFormat");
        header = List.copyOf(header);
        footer = List.copyOf(footer);
    }

    public static @NotNull TabConfig defaults() {
        return new TabConfig(
                true,
                true,
                true,
                List.of(
                        "<gradient:#ff5555:#ffaa00><bold>BATTLE BOX</bold></gradient>",
                        "<gray>Arena:</gray> <white>{arena}</white> <dark_gray>|</dark_gray> <gray>Round</gray> <yellow>{round}/{max_rounds}</yellow> <dark_gray>|</dark_gray> <white>{time}</white>"
                ),
                List.of(
                        "<gray>Team:</gray> <{team_color}><bold>{team}</bold></{team_color}> <dark_gray>|</dark_gray> <gray>Points:</gray> <gold>{points}</gold> <dark_gray>|</dark_gray> <gray>K/D:</gray> <green>{kills}</green><gray>/</gray><red>{deaths}</red>",
                        "<dark_gray>play.battlebox1920</dark_gray>"
                ),
                "<{team_color}>[{team_short}]</{team_color}> <white>{player}</white> <gray>({points})</gray>",
                "<gray>[SPEC] {player}</gray>",
                "<gray>[LOBBY] {player}</gray>"
        );
    }

    public static @NotNull TabConfig loadFromFile(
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
                logger.warning("Failed to load tab.yml (" + ex.getMessage() + "), using defaults.");
            }
        }
        return defaults();
    }

    public static @NotNull TabConfig loadFromConfiguration(@NotNull FileConfiguration yaml) {
        Objects.requireNonNull(yaml, "yaml");
        TabConfig defs = defaults();

        boolean enabled = yaml.getBoolean("enabled", true);
        boolean sortByTeam = yaml.getBoolean("sort-by-team", true);
        boolean teamNametagPrefixes = yaml.getBoolean("team-nametag-prefixes", true);

        List<String> header = yaml.isList("header") ? yaml.getStringList("header") : defs.header();
        List<String> footer = yaml.isList("footer") ? yaml.getStringList("footer") : defs.footer();
        String playerFormat = yaml.getString("player-format", defs.playerFormat());
        String spectatorFormat = yaml.getString("spectator-format", defs.spectatorFormat());
        String lobbyFormat = yaml.getString("lobby-format", defs.lobbyFormat());

        return new TabConfig(
                enabled,
                sortByTeam,
                teamNametagPrefixes,
                header,
                footer,
                playerFormat,
                spectatorFormat,
                lobbyFormat
        );
    }
}
