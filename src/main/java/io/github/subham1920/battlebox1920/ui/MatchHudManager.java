package io.github.subham1920.battlebox1920.ui;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.game.MatchPlayerState;
import io.github.subham1920.battlebox1920.game.MatchState;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;

/**
 * Coordinates per-match Adventure {@link BossBar}, {@link Title} announcements, sounds,
 * and {@link MatchSidebarRenderer} updates across Folia/Paper entities.
 */
public final class MatchHudManager {

    private final FoliaScheduler scheduler;
    private final MatchSidebarRenderer sidebarRenderer = new MatchSidebarRenderer();
    private final BossBar bossBar;

    public MatchHudManager(@NotNull FoliaScheduler scheduler) {
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.bossBar = BossBar.bossBar(
                SetupMessages.parse("<gold>Battle Box — Waiting for Players</gold>"),
                1.0f,
                BossBar.Color.YELLOW,
                BossBar.Overlay.PROGRESS
        );
    }

    public void attachPlayer(@NotNull Player player) {
        scheduler.runForEntity(player, () -> player.showBossBar(bossBar), null);
    }

    public void detachPlayer(@NotNull Player player) {
        scheduler.runForEntity(player, () -> {
            player.hideBossBar(bossBar);
            sidebarRenderer.clear(player);
        }, null);
    }

    public void updateAll(
            @NotNull String arenaDisplayName,
            @NotNull MatchState state,
            int currentRound,
            int totalRounds,
            int secondsLeft,
            int totalPhaseSeconds,
            @NotNull Collection<MatchPlayerState> states,
            @NotNull Map<TeamColor, Integer> teamScores,
            @NotNull Map<TeamColor, Integer> centerCounts,
            int centerTotal,
            @NotNull Map<String, TeamColor> playerTeamNames
    ) {
        updateBossBar(state, currentRound, totalRounds, secondsLeft, totalPhaseSeconds, centerCounts, centerTotal);

        for (MatchPlayerState playerState : states) {
            Player player = Bukkit.getPlayer(playerState.uuid());
            if (player == null || !player.isOnline()) {
                continue;
            }
            scheduler.runForEntity(player, () -> {
                player.showBossBar(bossBar);
                sidebarRenderer.render(
                        player,
                        arenaDisplayName,
                        state,
                        currentRound,
                        totalRounds,
                        secondsLeft,
                        playerState,
                        teamScores,
                        centerCounts,
                        centerTotal,
                        playerTeamNames
                );
            }, null);
        }
    }

    public void showTitleAndSound(
            @NotNull Collection<MatchPlayerState> states,
            @NotNull String titleMini,
            @NotNull String subtitleMini,
            @NotNull Sound sound,
            float pitch
    ) {
        Component titleComp = SetupMessages.parse(titleMini);
        Component subComp = SetupMessages.parse(subtitleMini);
        Title title = Title.title(
                titleComp,
                subComp,
                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(1400), Duration.ofMillis(350))
        );

        for (MatchPlayerState state : states) {
            Player player = Bukkit.getPlayer(state.uuid());
            if (player == null || !player.isOnline()) {
                continue;
            }
            scheduler.runForEntity(player, () -> {
                player.showTitle(title);
                player.playSound(player.getLocation(), sound, 0.9f, pitch);
            }, null);
        }
    }

    private void updateBossBar(
            @NotNull MatchState state,
            int currentRound,
            int totalRounds,
            int secondsLeft,
            int totalPhaseSeconds,
            @NotNull Map<TeamColor, Integer> centerCounts,
            int centerTotal
    ) {
        float progress = totalPhaseSeconds > 0
                ? Math.clamp((float) secondsLeft / totalPhaseSeconds, 0.0f, 1.0f)
                : 1.0f;

        BossBar.Color color;
        String text;
        switch (state) {
            case WAITING -> {
                color = BossBar.Color.YELLOW;
                progress = 1.0f;
                text = "<yellow>Waiting for players...</yellow>";
            }
            case STARTING -> {
                color = BossBar.Color.GREEN;
                text = "<green>Match starting in <bold>" + secondsLeft + "s</bold></green>";
            }
            case KIT_SELECTION -> {
                color = BossBar.Color.BLUE;
                text = "<aqua>Round " + currentRound + "/" + totalRounds + "</aqua> <gray>— Choose Your Kit:</gray> <yellow><bold>" + secondsLeft + "s</bold></yellow>";
            }
            case ACTIVE -> {
                TeamColor leader = leadingCenterTeam(centerCounts);
                int maxBlocks = leader != null ? centerCounts.getOrDefault(leader, 0) : 0;
                color = leader != null ? toBossBarColor(leader) : BossBar.Color.RED;
                String centerInfo = leader != null
                        ? "<color:" + leader.textColor().asHexString() + ">" + leader.displayName() + " " + maxBlocks + "/" + centerTotal + "</color>"
                        : "<gray>0/" + centerTotal + "</gray>";
                text = "<gold><bold>Round " + currentRound + "/" + totalRounds + "</bold></gold> <dark_gray>|</dark_gray> <white>"
                        + secondsLeft + "s</white> <dark_gray>|</dark_gray> <gray>Center:</gray> " + centerInfo;
            }
            case ROUND_END -> {
                color = BossBar.Color.PURPLE;
                text = "<light_purple>Round " + currentRound + " Complete</light_purple> <gray>(" + secondsLeft + "s)</gray>";
            }
            case MATCH_END, RESETTING -> {
                color = BossBar.Color.WHITE;
                progress = 1.0f;
                text = "<gold><bold>Match Complete!</bold></gold>";
            }
            default -> {
                color = BossBar.Color.WHITE;
                text = "<white>Battle Box</white>";
            }
        }

        bossBar.name(SetupMessages.parse(text));
        bossBar.progress(progress);
        bossBar.color(color);
    }

    private static @org.jetbrains.annotations.Nullable TeamColor leadingCenterTeam(
            @NotNull Map<TeamColor, Integer> centerCounts
    ) {
        TeamColor best = null;
        int max = 0;
        for (Map.Entry<TeamColor, Integer> entry : centerCounts.entrySet()) {
            if (entry.getValue() > max) {
                max = entry.getValue();
                best = entry.getKey();
            }
        }
        return best;
    }

    private static @NotNull BossBar.Color toBossBarColor(@NotNull TeamColor team) {
        return switch (team) {
            case RED -> BossBar.Color.RED;
            case BLUE -> BossBar.Color.BLUE;
            case LIME -> BossBar.Color.GREEN;
            case YELLOW -> BossBar.Color.YELLOW;
        };
    }
}
