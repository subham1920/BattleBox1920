package io.github.subham1920.battlebox1920.ui;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Pure, unit-testable placeholder substitution helper for {@code scoreboard.yml} and {@code tab.yml}.
 */
public final class UiPlaceholderResolver {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

    private UiPlaceholderResolver() {
    }

    public record Context(
            @NotNull String arena,
            @NotNull String state,
            int round,
            int maxRounds,
            @NotNull String time,
            @NotNull String team,
            @NotNull String teamShort,
            @NotNull String teamColor,
            int points,
            int teamPoints,
            int kills,
            int deaths,
            int players,
            int maxPlayers,
            int teammatesAlive,
            int opponentsAlive,
            @NotNull String centerProgress,
            @NotNull String leaderTeam,
            @NotNull String player
    ) {
        public Context {
            arena = safeText(arena);
            state = safeText(state);
            time = safeText(time);
            team = safeText(team);
            teamShort = safeText(teamShort);
            teamColor = safeColorTag(teamColor);
            centerProgress = safeText(centerProgress);
            leaderTeam = safeText(leaderTeam);
            player = safeText(player);
        }

        private static @NotNull String safeText(@Nullable String raw) {
            return raw == null ? "" : raw;
        }

        private static @NotNull String safeColorTag(@Nullable String raw) {
            return (raw == null || raw.isBlank()) ? "gray" : raw.trim();
        }
    }

    public static @NotNull String apply(@NotNull String template, @NotNull Context ctx) {
        Objects.requireNonNull(template, "template");
        Objects.requireNonNull(ctx, "ctx");
        if (template.isEmpty()) {
            return "";
        }

        return template
                .replace("{arena}", escapeMiniMessage(ctx.arena()))
                .replace("{state}", escapeMiniMessage(ctx.state()))
                .replace("{round}", String.valueOf(ctx.round()))
                .replace("{max_rounds}", String.valueOf(ctx.maxRounds()))
                .replace("{time}", escapeMiniMessage(ctx.time()))
                .replace("{team}", escapeMiniMessage(ctx.team()))
                .replace("{team_short}", escapeMiniMessage(ctx.teamShort()))
                .replace("{team_color}", ctx.teamColor())
                .replace("{points}", String.valueOf(ctx.points()))
                .replace("{team_points}", String.valueOf(ctx.teamPoints()))
                .replace("{kills}", String.valueOf(ctx.kills()))
                .replace("{deaths}", String.valueOf(ctx.deaths()))
                .replace("{players}", String.valueOf(ctx.players()))
                .replace("{max_players}", String.valueOf(ctx.maxPlayers()))
                .replace("{teammates_alive}", String.valueOf(ctx.teammatesAlive()))
                .replace("{opponents_alive}", String.valueOf(ctx.opponentsAlive()))
                .replace("{center_progress}", escapeMiniMessage(ctx.centerProgress()))
                .replace("{leader_team}", escapeMiniMessage(ctx.leaderTeam()))
                .replace("{player}", escapeMiniMessage(ctx.player()));
    }

    public static @NotNull String formatTime(int seconds) {
        int safe = Math.max(0, seconds);
        int mins = safe / 60;
        int secs = safe % 60;
        return String.format("%d:%02d", mins, secs);
    }

    public static @NotNull String miniMessageTeamColor(@Nullable TeamColor team) {
        if (team == null) {
            return "gray";
        }
        return switch (team) {
            case RED -> "red";
            case BLUE -> "blue";
            case LIME -> "green";
            case YELLOW -> "yellow";
        };
    }

    public static @NotNull String teamShortCode(@Nullable TeamColor team) {
        if (team == null) {
            return "-";
        }
        return switch (team) {
            case RED -> "R";
            case BLUE -> "B";
            case LIME -> "L";
            case YELLOW -> "Y";
        };
    }

    private static @NotNull String escapeMiniMessage(@NotNull String raw) {
        return MINI_MESSAGE.escapeTags(raw);
    }
}
