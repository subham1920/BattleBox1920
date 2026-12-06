package io.github.subham1920.battlebox1920.ui;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.core.PlatformSupport;
import io.github.subham1920.battlebox1920.game.MatchPlayerState;
import io.github.subham1920.battlebox1920.game.MatchState;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;
import org.bukkit.scoreboard.Team;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Folia-safe live HUD renderer:
 * <ul>
 *   <li>On Paper/Purpur: renders a flicker-free per-player sidebar using {@link Score#customName(Component)}
 *       and {@link NumberFormat#blank()}.</li>
 *   <li>On Folia: avoids unsupported {@code Bukkit.getScoreboardManager()} and renders a compact
 *       Adventure {@code ActionBar} summary.</li>
 * </ul>
 */
public final class MatchSidebarRenderer {

    private static final int MAX_LINES = 11;
    private static final String OBJECTIVE_NAME = "bb1920_hud";

    private record PlayerBoard(
            @NotNull Scoreboard scoreboard,
            @NotNull Objective objective
    ) {
    }

    private final ConcurrentHashMap<UUID, PlayerBoard> boards = new ConcurrentHashMap<>();

    public void render(
            @NotNull Player player,
            @NotNull String arenaDisplayName,
            @NotNull MatchState state,
            int currentRound,
            int totalRounds,
            int secondsLeft,
            @NotNull MatchPlayerState playerState,
            @NotNull Map<TeamColor, Integer> teamScores,
            @NotNull Map<TeamColor, Integer> centerCounts,
            int centerTotal,
            @NotNull Map<String, TeamColor> playerTeamNames
    ) {
        if (PlatformSupport.isFolia()) {
            renderFoliaActionBar(
                    player,
                    state,
                    currentRound,
                    totalRounds,
                    secondsLeft,
                    playerState,
                    teamScores,
                    centerCounts,
                    centerTotal
            );
            return;
        }

        ScoreboardManager manager = Bukkit.getScoreboardManager();
        if (manager == null) {
            return;
        }

        PlayerBoard board = boards.computeIfAbsent(player.getUniqueId(), ignored -> {
            Scoreboard sb = manager.getNewScoreboard();
            Objective obj = sb.registerNewObjective(
                    OBJECTIVE_NAME,
                    Criteria.DUMMY,
                    SetupMessages.parse("<gradient:#ff5555:#ffaa00><bold>BATTLE BOX</bold></gradient>")
            );
            obj.setDisplaySlot(DisplaySlot.SIDEBAR);
            obj.numberFormat(NumberFormat.blank());
            return new PlayerBoard(sb, obj);
        });

        syncTeamColors(board.scoreboard(), playerTeamNames);

        List<Component> lines = buildSidebarLines(
                arenaDisplayName,
                state,
                currentRound,
                totalRounds,
                secondsLeft,
                playerState,
                teamScores,
                centerCounts,
                centerTotal
        );

        int lineCount = Math.min(lines.size(), MAX_LINES);
        for (int i = 0; i < MAX_LINES; i++) {
            String entry = "bb_line_" + i;
            if (i < lineCount) {
                Score score = board.objective().getScore(entry);
                score.numberFormat(NumberFormat.blank());
                score.customName(lines.get(i));
                score.setScore(MAX_LINES - i);
            } else {
                board.scoreboard().resetScores(entry);
            }
        }

        if (player.getScoreboard() != board.scoreboard()) {
            player.setScoreboard(board.scoreboard());
        }
    }

    public void clear(@NotNull Player player) {
        boards.remove(player.getUniqueId());
        if (PlatformSupport.isFolia()) {
            player.sendActionBar(Component.empty());
            return;
        }
        ScoreboardManager manager = Bukkit.getScoreboardManager();
        if (manager != null) {
            player.setScoreboard(manager.getMainScoreboard());
        }
    }

    private static void renderFoliaActionBar(
            @NotNull Player player,
            @NotNull MatchState state,
            int currentRound,
            int totalRounds,
            int secondsLeft,
            @NotNull MatchPlayerState playerState,
            @NotNull Map<TeamColor, Integer> teamScores,
            @NotNull Map<TeamColor, Integer> centerCounts,
            int centerTotal
    ) {
        TeamColor team = playerState.team();
        int teamPts = teamScores.getOrDefault(team, 0);
        int centerOwned = centerCounts.getOrDefault(team, 0);
        String hex = team.textColor().asHexString();

        Component actionBar = SetupMessages.parse(
                "<color:" + hex + "><bold>" + team.displayName() + "</bold></color> "
                        + "<dark_gray>|</dark_gray> <gray>R</gray><white>" + currentRound + "/" + totalRounds + "</white> "
                        + "<dark_gray>|</dark_gray> <yellow>" + formatTime(secondsLeft) + "</yellow> "
                        + "<dark_gray>|</dark_gray> <gray>Team:</gray> <gold>" + teamPts + "</gold> "
                        + "<dark_gray>|</dark_gray> <gray>Kills:</gray> <red>" + playerState.matchKills() + "</red> "
                        + "<dark_gray>|</dark_gray> <gray>Center:</gray> <aqua>" + centerOwned + "/" + centerTotal + "</aqua>"
        );
        player.sendActionBar(actionBar);
    }

    private static @NotNull List<Component> buildSidebarLines(
            @NotNull String arenaDisplayName,
            @NotNull MatchState state,
            int currentRound,
            int totalRounds,
            int secondsLeft,
            @NotNull MatchPlayerState playerState,
            @NotNull Map<TeamColor, Integer> teamScores,
            @NotNull Map<TeamColor, Integer> centerCounts,
            int centerTotal
    ) {
        List<Component> lines = new ArrayList<>();
        TeamColor team = playerState.team();
        String hex = team.textColor().asHexString();

        lines.add(SetupMessages.parse("<gray>Arena:</gray> <white><arena></white>",
                Placeholder.unparsed("arena", arenaDisplayName)));
        lines.add(SetupMessages.parse("<gray>Phase:</gray> <aqua>" + formatPhase(state) + "</aqua>"));
        lines.add(SetupMessages.parse("<gray>Round:</gray> <yellow>" + currentRound + "/" + totalRounds
                + "</yellow> <dark_gray>(</dark_gray><white>" + formatTime(secondsLeft) + "</white><dark_gray>)</dark_gray>"));
        lines.add(Component.empty());
        lines.add(SetupMessages.parse("<gray>Team:</gray> <color:" + hex + "><bold>" + team.displayName() + "</bold></color>"));
        lines.add(SetupMessages.parse("<gray>Team Score:</gray> <gold>" + teamScores.getOrDefault(team, 0) + "</gold>"));
        lines.add(SetupMessages.parse("<gray>Your Points:</gray> <yellow>" + playerState.matchPoints() + "</yellow>"));
        lines.add(SetupMessages.parse("<gray>Kills / Deaths:</gray> <green>" + playerState.matchKills()
                + "</green><gray>/</gray><red>" + playerState.matchDeaths() + "</red>"));
        lines.add(Component.empty());

        int owned = centerCounts.getOrDefault(team, 0);
        lines.add(SetupMessages.parse("<gray>Center 3x3:</gray> <aqua>" + owned + "/" + centerTotal + "</aqua>"));
        lines.add(SetupMessages.parse("<dark_gray>play.battlebox1920</dark_gray>"));
        return lines;
    }

    private static void syncTeamColors(
            @NotNull Scoreboard scoreboard,
            @NotNull Map<String, TeamColor> playerTeamNames
    ) {
        for (TeamColor color : TeamColor.values()) {
            String teamName = "bb_" + color.name().toLowerCase();
            Team sbTeam = scoreboard.getTeam(teamName);
            if (sbTeam == null) {
                sbTeam = scoreboard.registerNewTeam(teamName);
                sbTeam.color(color.textColor());
                sbTeam.setAllowFriendlyFire(false);
                sbTeam.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
            }
        }
        for (Map.Entry<String, TeamColor> entry : playerTeamNames.entrySet()) {
            String targetTeamName = "bb_" + entry.getValue().name().toLowerCase();
            Team targetTeam = scoreboard.getTeam(targetTeamName);
            if (targetTeam != null && !targetTeam.hasEntry(entry.getKey())) {
                targetTeam.addEntry(entry.getKey());
            }
        }
    }

    private static @NotNull String formatPhase(@NotNull MatchState state) {
        return switch (state) {
            case WAITING -> "Waiting";
            case STARTING -> "Starting";
            case KIT_SELECTION -> "Kit Select";
            case ACTIVE -> "In Fight";
            case ROUND_END -> "Round Over";
            case MATCH_END -> "Match End";
            case RESETTING -> "Resetting";
        };
    }

    private static @NotNull String formatTime(int seconds) {
        int safe = Math.max(0, seconds);
        int mins = safe / 60;
        int secs = safe % 60;
        return String.format("%d:%02d", mins, secs);
    }
}
