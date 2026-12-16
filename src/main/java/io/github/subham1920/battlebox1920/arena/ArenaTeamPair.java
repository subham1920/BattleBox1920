package io.github.subham1920.battlebox1920.arena;

import io.github.subham1920.battlebox1920.config.GameModeType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Team pairing preset for {@link GameModeType#STANDALONE_4V4} arenas, enabling multiple
 * independent arenas (e.g. Red vs Blue and Green/Lime vs Yellow) inside a single world.
 */
public enum ArenaTeamPair {
    RED_VS_BLUE("Red vs Blue", List.of(TeamColor.RED, TeamColor.BLUE)),
    LIME_VS_YELLOW("Lime (Green) vs Yellow", List.of(TeamColor.LIME, TeamColor.YELLOW));

    private final String displayName;
    private final List<TeamColor> teams;

    ArenaTeamPair(@NotNull String displayName, @NotNull List<TeamColor> teams) {
        this.displayName = Objects.requireNonNull(displayName, "displayName");
        this.teams = List.copyOf(Objects.requireNonNull(teams, "teams"));
    }

    public @NotNull String displayName() {
        return displayName;
    }

    public @NotNull List<TeamColor> teams() {
        return teams;
    }

    public @NotNull List<TeamColor> teamsFor(@NotNull GameModeType gameMode) {
        Objects.requireNonNull(gameMode, "gameMode");
        return gameMode == GameModeType.ROUND_ROBIN_4X4
                ? TeamColor.requiredTeams(gameMode)
                : teams;
    }

    public @NotNull ArenaTeamPair next() {
        ArenaTeamPair[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    public static @NotNull ArenaTeamPair parse(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return RED_VS_BLUE;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT)
                .replace('-', '_')
                .replace(' ', '_');
        return switch (normalized) {
            case "LIME_VS_YELLOW", "GREEN_VS_YELLOW", "LIME_YELLOW", "GREEN_YELLOW" -> LIME_VS_YELLOW;
            default -> RED_VS_BLUE;
        };
    }
}
