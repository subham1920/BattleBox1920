package io.github.subham1920.battlebox1920.ui;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.config.ScoreboardConfig;
import io.github.subham1920.battlebox1920.config.ServerMode;
import io.github.subham1920.battlebox1920.config.TabConfig;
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
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * Coordinates per-match Adventure {@link BossBar}, {@link Title} announcements, sounds,
 * {@link MatchSidebarRenderer}, and {@link MatchTabManager} updates across Folia/Paper entities.
 */
public final class MatchHudManager {

    private final FoliaScheduler scheduler;
    private final MatchSidebarRenderer sidebarRenderer;
    private final MatchTabManager tabManager;
    private final BossBar bossBar;
    private final AtomicLong epochSequence = new AtomicLong(0L);
    private final ConcurrentHashMap<UUID, Long> epochByPlayer = new ConcurrentHashMap<>();

    public MatchHudManager(
            @NotNull FoliaScheduler scheduler,
            @NotNull Supplier<ScoreboardConfig> scoreboardConfigSupplier,
            @NotNull Supplier<TabConfig> tabConfigSupplier
    ) {
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.sidebarRenderer = new MatchSidebarRenderer(scoreboardConfigSupplier);
        this.tabManager = new MatchTabManager(tabConfigSupplier);
        this.bossBar = BossBar.bossBar(
                SetupMessages.parse("<gold>Battle Box — Waiting for Players</gold>"),
                1.0f,
                BossBar.Color.YELLOW,
                BossBar.Overlay.PROGRESS
        );
    }

    public void attachPlayer(@NotNull Player player) {
        UUID uuid = player.getUniqueId();
        long attachedEpoch = bumpPlayerEpoch(uuid);
        if (!scheduler.isPluginEnabled()) {
            return;
        }
        scheduler.runForEntity(player, () -> {
            if (player.isOnline() && isCurrentEpoch(uuid, attachedEpoch)) {
                player.showBossBar(bossBar);
            }
        }, null);
    }

    public void detachPlayer(@NotNull Player player, @NotNull ServerMode serverMode) {
        detachPlayer(player, serverMode, false);
    }

    public void detachPlayer(@NotNull Player player, @NotNull ServerMode serverMode, boolean synchronousShutdown) {
        UUID uuid = player.getUniqueId();
        bumpPlayerEpoch(uuid);
        boolean wasTabTracked = tabManager.isTracked(uuid);
        Runnable clearVisuals = () -> {
            player.hideBossBar(bossBar);
            sidebarRenderer.clear(player);
            tabManager.clear(player, serverMode, wasTabTracked);
        };
        if (synchronousShutdown || !scheduler.isPluginEnabled()) {
            try {
                clearVisuals.run();
            } catch (Throwable ignored) {
                // During Folia shutdown some entity region operations may reject cross-thread calls.
            } finally {
                sidebarRenderer.clearByUuid(uuid);
                tabManager.clearByUuid(uuid);
            }
            return;
        }
        scheduler.runForEntity(player, clearVisuals, () -> {
            sidebarRenderer.clearByUuid(uuid);
            tabManager.clearByUuid(uuid);
        });
    }

    public void clearAll() {
        epochSequence.incrementAndGet();
        epochByPlayer.clear();
        sidebarRenderer.clearAll();
        tabManager.clearAll();
    }

    public void syncNametagVisibility(@NotNull Player player, boolean blinded) {
        if (!io.github.subham1920.battlebox1920.core.PlatformSupport.isFolia() && player.isOnline()) {
            MatchTabManager.applyNametagVisibility(player.getScoreboard(), blinded);
        }
    }

    private long getOrInitEpoch(@NotNull UUID playerId) {
        return epochByPlayer.computeIfAbsent(playerId, ignored -> epochSequence.incrementAndGet());
    }

    private long bumpPlayerEpoch(@NotNull UUID playerId) {
        long next = epochSequence.incrementAndGet();
        epochByPlayer.put(playerId, next);
        return next;
    }

    private boolean isCurrentEpoch(@NotNull UUID playerId, long expectedEpoch) {
        return epochByPlayer.getOrDefault(playerId, -1L) == expectedEpoch;
    }

    public void updateAll(
            @NotNull String arenaDisplayName,
            @NotNull MatchState state,
            int currentRound,
            int totalRounds,
            int secondsLeft,
            int totalPhaseSeconds,
            int maxPlayers,
            @NotNull Collection<MatchPlayerState> states,
            @NotNull Map<TeamColor, Integer> teamScores,
            @NotNull Map<TeamColor, Integer> centerCounts,
            int centerTotal,
            @NotNull Set<UUID> spectatorIds
    ) {
        TeamColor leader = leadingCenterTeam(centerCounts);
        updateBossBar(state, currentRound, totalRounds, secondsLeft, totalPhaseSeconds, leader, centerCounts, centerTotal);

        List<MatchTabManager.ParticipantTabEntry> tabEntries = new ArrayList<>(states.size());
        int connectedPlayers = 0;
        for (MatchPlayerState s : states) {
            if (!s.isDisconnected()) {
                connectedPlayers++;
                tabEntries.add(new MatchTabManager.ParticipantTabEntry(
                        s.name(),
                        s.team(),
                        spectatorIds.contains(s.uuid())
                ));
            }
        }

        String formattedTime = UiPlaceholderResolver.formatTime(secondsLeft);
        String phaseName = formatPhase(state);
        String leaderName = leader != null ? leader.displayName() : "None";
        int totalOnline = connectedPlayers;

        for (MatchPlayerState playerState : states) {
            if (playerState.isDisconnected()) {
                continue;
            }
            Player player = Bukkit.getPlayer(playerState.uuid());
            if (player == null || !player.isOnline()) {
                continue;
            }

            TeamColor team = playerState.team();
            int teamPoints = team != null ? teamScores.getOrDefault(team, 0) : 0;
            int ownedCenter = team != null ? centerCounts.getOrDefault(team, 0) : 0;
            boolean spectating = spectatorIds.contains(playerState.uuid());

            int teammatesAlive = 0;
            int opponentsAlive = 0;
            if (team != null) {
                for (MatchPlayerState s : states) {
                    if (s.isDisconnected() || !s.isAlive() || s.team() == null) {
                        continue;
                    }
                    if (s.team() == team) {
                        teammatesAlive++;
                    } else {
                        opponentsAlive++;
                    }
                }
            }

            UiPlaceholderResolver.Context context = new UiPlaceholderResolver.Context(
                    arenaDisplayName,
                    phaseName,
                    currentRound,
                    totalRounds,
                    formattedTime,
                    team != null ? team.displayName() : "Random",
                    UiPlaceholderResolver.teamShortCode(team),
                    UiPlaceholderResolver.miniMessageTeamColor(team),
                    playerState.matchPoints(),
                    teamPoints,
                    playerState.matchKills(),
                    playerState.matchDeaths(),
                    totalOnline,
                    maxPlayers,
                    teammatesAlive,
                    opponentsAlive,
                    ownedCenter + "/" + centerTotal,
                    leaderName,
                    player.getName()
            );

            UUID uuid = player.getUniqueId();
            long expectedEpoch = getOrInitEpoch(uuid);
            if (!scheduler.isPluginEnabled()) {
                continue;
            }
            scheduler.runForEntity(player, () -> {
                if (!player.isOnline() || !isCurrentEpoch(uuid, expectedEpoch)) {
                    return;
                }
                player.showBossBar(bossBar);
                sidebarRenderer.render(player, state, context);
                tabManager.render(player, state, spectating, context, tabEntries);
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
            if (state.isDisconnected()) {
                continue;
            }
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

    public void playCaptureTensionCue(
            @NotNull Collection<MatchPlayerState> states,
            @NotNull TeamColor team,
            int ownedCount,
            int totalBlocks
    ) {
        if (totalBlocks <= 0) {
            return;
        }
        float pitch;
        if (ownedCount == totalBlocks - 1) {
            pitch = 1.85f;
        } else if (ownedCount == totalBlocks - 2) {
            pitch = 1.45f;
        } else {
            return;
        }

        String hex = team.textColor().asHexString();
        Component bar = SetupMessages.parse(
                "<color:" + hex + "><bold>" + team.displayName() + "</bold></color> "
                        + "<yellow>is capturing the center (<white>" + ownedCount + "/" + totalBlocks + "</white>)!</yellow>"
        );

        for (MatchPlayerState state : states) {
            if (state.isDisconnected()) {
                continue;
            }
            Player player = Bukkit.getPlayer(state.uuid());
            if (player == null || !player.isOnline()) {
                continue;
            }
            scheduler.runForEntity(player, () -> {
                if (player.isOnline()) {
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.9f, pitch);
                    player.sendActionBar(bar);
                }
            }, null);
        }
    }

    private void updateBossBar(
            @NotNull MatchState state,
            int currentRound,
            int totalRounds,
            int secondsLeft,
            int totalPhaseSeconds,
            @Nullable TeamColor leader,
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
                int maxBlocks = leader != null ? centerCounts.getOrDefault(leader, 0) : 0;
                color = leader != null ? toBossBarColor(leader) : BossBar.Color.WHITE;
                String centerInfo = leader != null
                        ? "<color:" + leader.textColor().asHexString() + ">" + leader.displayName() + " " + maxBlocks + "/" + centerTotal + "</color>"
                        : "<gray>Contested</gray>";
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

    private static @Nullable TeamColor leadingCenterTeam(@NotNull Map<TeamColor, Integer> centerCounts) {
        TeamColor best = null;
        int max = 0;
        boolean tied = false;
        for (Map.Entry<TeamColor, Integer> entry : centerCounts.entrySet()) {
            int count = entry.getValue();
            if (count > max) {
                max = count;
                best = entry.getKey();
                tied = false;
            } else if (count > 0 && count == max) {
                tied = true;
            }
        }
        return tied ? null : best;
    }

    private static @NotNull BossBar.Color toBossBarColor(@NotNull TeamColor team) {
        return switch (team) {
            case RED -> BossBar.Color.RED;
            case BLUE -> BossBar.Color.BLUE;
            case LIME -> BossBar.Color.GREEN;
            case YELLOW -> BossBar.Color.YELLOW;
        };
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
}
