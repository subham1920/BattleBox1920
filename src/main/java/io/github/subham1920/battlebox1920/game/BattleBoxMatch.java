package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.BlockPos;
import io.github.subham1920.battlebox1920.arena.CuboidRegion;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.arena.reset.ArenaResetStrategy;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.config.MessageManager;
import io.github.subham1920.battlebox1920.config.ScoreboardConfig;
import io.github.subham1920.battlebox1920.config.ServerMode;
import io.github.subham1920.battlebox1920.config.TabConfig;
import io.github.subham1920.battlebox1920.core.ErrorLogger;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.item.CustomItemRegistry;
import io.github.subham1920.battlebox1920.item.TimedOrbManager;
import io.github.subham1920.battlebox1920.kit.KitDefinition;
import io.github.subham1920.battlebox1920.kit.KitLoadoutApplier;
import io.github.subham1920.battlebox1920.kit.KitManager;
import io.github.subham1920.battlebox1920.kit.KitSelectionTracker;
import io.github.subham1920.battlebox1920.storage.RoundOutcome;
import io.github.subham1920.battlebox1920.storage.StatsRepository;
import io.github.subham1920.battlebox1920.ui.MatchHotbarItems;
import io.github.subham1920.battlebox1920.ui.MatchHudManager;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Single live Battle Box match lifecycle running on an {@link ArenaDefinition}.
 */
public final class BattleBoxMatch {

    private static final int LOBBY_COUNTDOWN_SECONDS = 10;
    private static final int INTERMISSION_SECONDS = 5;

    private final ArenaDefinition arena;
    private final Supplier<BattleBoxConfig> configSupplier;
    private final ArenaResetStrategy resetStrategy;
    private final KitManager kitManager;
    private final KitLoadoutApplier loadoutApplier;
    private final StatsRepository statsRepository;
    private final RejoinRegistry rejoinRegistry;
    private final PendingSnapshotStore<MatchPlayerState.PlayerSnapshot> pendingSnapshotStore;
    private final MatchPlatform platform;
    private final Logger logger;
    private final Consumer<UUID> onPlayerRemoved;
    private final Consumer<String> onArenaStatusChanged;

    private final TeamRoster roster = new TeamRoster();
    private final ConcurrentHashMap<UUID, MatchPlayerState> playerStates = new ConcurrentHashMap<>();
    private final EnumMap<TeamColor, Integer> teamScores = new EnumMap<>(TeamColor.class);
    private final CenterCaptureTracker centerTracker;
    private final KitSelectionTracker kitTracker;
    private final RoundEndEvaluator.RoundGuard roundGuard = new RoundEndEvaluator.RoundGuard();
    private final AtomicLong transitionEpoch = new AtomicLong(0L);

    private volatile MatchState state = MatchState.WAITING;
    private volatile int currentRound = 0;
    private volatile int totalRounds = 1;
    private volatile int secondsLeft = 0;
    private volatile int totalPhaseSeconds = 0;
    private volatile boolean startedWithMultipleTeams = false;
    private volatile boolean resettingBetweenRounds = false;

    public BattleBoxMatch(
            @NotNull Plugin plugin,
            @NotNull ArenaDefinition arena,
            @NotNull FoliaScheduler scheduler,
            @NotNull Supplier<BattleBoxConfig> configSupplier,
            @NotNull Supplier<ScoreboardConfig> scoreboardConfigSupplier,
            @NotNull Supplier<TabConfig> tabConfigSupplier,
            @NotNull ArenaResetStrategy resetStrategy,
            @NotNull TimedOrbManager timedOrbManager,
            @NotNull CustomItemRegistry itemRegistry,
            @NotNull KitManager kitManager,
            @NotNull KitLoadoutApplier loadoutApplier,
            @NotNull StatsRepository statsRepository,
            @NotNull MatchHotbarItems hotbarItems,
            @NotNull RejoinRegistry rejoinRegistry,
            @NotNull PendingSnapshotStore<MatchPlayerState.PlayerSnapshot> pendingSnapshotStore,
            @NotNull Logger logger,
            @NotNull Consumer<UUID> onPlayerRemoved,
            @NotNull Consumer<String> onArenaStatusChanged
    ) {
        this(
                arena,
                configSupplier,
                resetStrategy,
                kitManager,
                loadoutApplier,
                statsRepository,
                rejoinRegistry,
                pendingSnapshotStore,
                new BukkitMatchPlatform(
                        Objects.requireNonNull(plugin, "plugin"),
                        Objects.requireNonNull(scheduler, "scheduler"),
                        Objects.requireNonNull(timedOrbManager, "timedOrbManager"),
                        Objects.requireNonNull(hotbarItems, "hotbarItems"),
                        new SpectatorManager(plugin, scheduler, hotbarItems),
                        new MatchHudManager(scheduler, scoreboardConfigSupplier, tabConfigSupplier)
                ),
                logger,
                onPlayerRemoved,
                onArenaStatusChanged
        );
        Objects.requireNonNull(itemRegistry, "itemRegistry");
    }

    public BattleBoxMatch(
            @NotNull ArenaDefinition arena,
            @NotNull Supplier<BattleBoxConfig> configSupplier,
            @NotNull ArenaResetStrategy resetStrategy,
            @NotNull KitManager kitManager,
            @NotNull KitLoadoutApplier loadoutApplier,
            @NotNull StatsRepository statsRepository,
            @NotNull RejoinRegistry rejoinRegistry,
            @NotNull PendingSnapshotStore<MatchPlayerState.PlayerSnapshot> pendingSnapshotStore,
            @NotNull MatchPlatform platform,
            @NotNull Logger logger,
            @NotNull Consumer<UUID> onPlayerRemoved,
            @NotNull Consumer<String> onArenaStatusChanged
    ) {
        this.arena = Objects.requireNonNull(arena, "arena");
        this.configSupplier = Objects.requireNonNull(configSupplier, "configSupplier");
        this.resetStrategy = Objects.requireNonNull(resetStrategy, "resetStrategy");
        this.kitManager = Objects.requireNonNull(kitManager, "kitManager");
        this.loadoutApplier = Objects.requireNonNull(loadoutApplier, "loadoutApplier");
        this.statsRepository = Objects.requireNonNull(statsRepository, "statsRepository");
        this.rejoinRegistry = Objects.requireNonNull(rejoinRegistry, "rejoinRegistry");
        this.pendingSnapshotStore = Objects.requireNonNull(pendingSnapshotStore, "pendingSnapshotStore");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.logger = Objects.requireNonNull(logger, "logger");
        this.onPlayerRemoved = Objects.requireNonNull(onPlayerRemoved, "onPlayerRemoved");
        this.onArenaStatusChanged = Objects.requireNonNull(onArenaStatusChanged, "onArenaStatusChanged");

        CuboidRegion center = arena.centerRegion() != null
                ? arena.centerRegion()
                : CuboidRegion.fromCenter3x3(new BlockPos(0, 64, 0));
        this.centerTracker = new CenterCaptureTracker(center);
        this.kitTracker = new KitSelectionTracker(kitManager);
        for (TeamColor color : TeamColor.values()) {
            teamScores.put(color, 0);
        }
        this.totalRounds = resolveRoundCount(arena, configSupplier.get());
    }

    public boolean isSpectating(@NotNull UUID playerId) {
        return platform.isSpectating(playerId);
    }

    public void syncBlindnessNametags(@NotNull UUID playerId, boolean blinded) {
        platform.syncBlindnessNametags(playerId, blinded);
    }

    public void syncArmorVisibility(@NotNull UUID playerId) {
        platform.syncArmorVisibility(playerId);
    }

    public @NotNull ArenaDefinition arena() {
        return arena;
    }

    public @NotNull MatchState state() {
        return state;
    }

    public int currentRound() {
        return currentRound;
    }

    public int totalRounds() {
        return totalRounds;
    }

    public int playerCount() {
        return playerStates.size();
    }

    public int maxPlayers() {
        return arena.requiredTeams().size()
                * Math.max(1, configSupplier.get().rules().teamSize());
    }

    public int minPlayersToStart() {
        return resolveMinPlayers(arena, configSupplier.get());
    }

    public int maxTeamSize() {
        return Math.max(1, configSupplier.get().rules().teamSize());
    }

    public synchronized int teamScore(@NotNull TeamColor team) {
        return teamScores.getOrDefault(Objects.requireNonNull(team, "team"), 0);
    }

    public synchronized @Nullable TeamColor lobbyTeamOf(@NotNull UUID playerId) {
        return roster.teamOf(playerId).orElse(null);
    }

    public synchronized @NotNull List<UUID> teamMembers(@NotNull TeamColor team) {
        return roster.membersOf(team);
    }

    public synchronized @NotNull TeamRoster.LobbyTeamResult selectLobbyTeam(
            @NotNull Player player,
            @NotNull TeamColor team
    ) {
        return selectLobbyTeam(player.getUniqueId(), team);
    }

    public synchronized @NotNull TeamRoster.LobbyTeamResult selectLobbyTeam(
            @NotNull UUID playerId,
            @NotNull TeamColor team
    ) {
        if (state != MatchState.WAITING && state != MatchState.STARTING) {
            return TeamRoster.LobbyTeamResult.INVALID_TEAM;
        }
        MatchPlayerState mp = playerStates.get(playerId);
        if (mp == null) {
            return TeamRoster.LobbyTeamResult.INVALID_TEAM;
        }
        TeamRoster.LobbyTeamResult result = roster.selectLobbyTeam(
                playerId,
                team,
                arena.requiredTeams(),
                maxTeamSize()
        );
        if (result == TeamRoster.LobbyTeamResult.JOINED) {
            mp.setTeam(team);
            platform.updateWaitingTeamItem(playerId, team);
            refreshHud();
        }
        return result;
    }

    public synchronized boolean clearLobbyTeam(@NotNull Player player) {
        return clearLobbyTeam(player.getUniqueId());
    }

    public synchronized boolean clearLobbyTeam(@NotNull UUID playerId) {
        if (state != MatchState.WAITING && state != MatchState.STARTING) {
            return false;
        }
        MatchPlayerState mp = playerStates.get(playerId);
        if (mp == null) {
            return false;
        }
        boolean cleared = roster.leaveLobbyTeam(playerId);
        if (cleared) {
            mp.setTeam(null);
            platform.updateWaitingTeamItem(playerId, null);
            refreshHud();
        }
        return cleared;
    }

    public boolean canJoin() {
        return (state == MatchState.WAITING || state == MatchState.STARTING) && playerCount() < maxPlayers();
    }

    public @NotNull Optional<MatchPlayerState> playerState(@NotNull UUID uuid) {
        return Optional.ofNullable(playerStates.get(uuid));
    }

    public boolean areTeammates(@NotNull UUID first, @NotNull UUID second) {
        MatchPlayerState a = playerStates.get(first);
        MatchPlayerState b = playerStates.get(second);
        return a != null && b != null && a.team() != null && a.team() == b.team();
    }

    public @NotNull CenterCaptureTracker centerTracker() {
        return centerTracker;
    }

    public @NotNull KitSelectionTracker kitTracker() {
        return kitTracker;
    }

    public boolean isRunningMatch() {
        return state != MatchState.WAITING;
    }

    public @NotNull List<MatchPlayerState> alivePlayers() {
        return playerStates.values().stream()
                .filter(mp -> mp.isAlive() && !mp.isDisconnected())
                .toList();
    }

    public synchronized void startTickerIfNeeded() {
        platform.startTickerIfNeeded(this::tickSecond);
    }

    public synchronized void tickSecond() {
        onSecondTick();
    }

    public synchronized boolean joinPlayer(@NotNull Player player) {
        return joinPlayer(player.getUniqueId(), player.getName());
    }

    public synchronized boolean joinPlayer(@NotNull UUID playerId, @NotNull String playerName) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(playerName, "playerName");
        if (!canJoin()) {
            return false;
        }
        if (playerStates.containsKey(playerId)) {
            return true;
        }
        if (!platform.isArenaWorldLoaded(arena) || arena.lobbySpawn() == null) {
            return false;
        }

        BattleBoxConfig config = configSupplier.get();
        MatchPlayerState.PlayerSnapshot snapshot = platform.capturePreMatchSnapshot(playerId, config.serverMode());

        roster.addUnassigned(playerId);
        MatchPlayerState mpState = new MatchPlayerState(playerId, playerName, null, snapshot);
        playerStates.put(playerId, mpState);

        platform.prepareJoiningPlayer(playerId, arena, roster.teamOf(playerId).orElse(null));
        watch(statsRepository.loadOrCreate(playerId, playerName), "loading stats on join for " + playerName);

        broadcastKey("match.joined",
                Placeholder.unparsed("player", playerName),
                Placeholder.unparsed("count", String.valueOf(playerCount())),
                Placeholder.unparsed("max", String.valueOf(maxPlayers())));

        startTickerIfNeeded();
        if (state == MatchState.WAITING && playerStates.size() >= minPlayersToStart()) {
            state = MatchState.STARTING;
            secondsLeft = LOBBY_COUNTDOWN_SECONDS;
            totalPhaseSeconds = LOBBY_COUNTDOWN_SECONDS;
        }
        refreshHud();
        notifySignUpdate();
        return true;
    }

    public synchronized void leavePlayer(@NotNull Player player, boolean shuttingDown) {
        leavePlayer(player.getUniqueId(), player.getName(), shuttingDown);
    }

    public synchronized void leavePlayer(@NotNull UUID playerId, @NotNull String playerName, boolean shuttingDown) {
        removePlayer(playerId, playerName, shuttingDown, false);
    }

    private synchronized void removePlayer(
            @NotNull UUID playerId,
            @NotNull String playerName,
            boolean shuttingDown,
            boolean disconnecting
    ) {
        MatchPlayerState removed = playerStates.remove(playerId);
        if (removed == null) {
            return;
        }
        TeamColor previousTeam = removed.team();
        roster.remove(playerId);
        kitTracker.releasePlayer(playerId);
        onPlayerRemoved.accept(playerId);

        if (!shuttingDown) {
            ServerMode serverMode = configSupplier.get().serverMode();
            boolean shouldPreserveOfflineSnapshot = disconnecting || !platform.isPlayerOnline(playerId);
            if (shouldPreserveOfflineSnapshot) {
                if (removed.preMatchSnapshot() != null
                        && !removed.isParkedOutsideArena()
                        && serverMode == ServerMode.MULTI_ARENA) {
                    pendingSnapshotStore.store(playerId, removed.preMatchSnapshot());
                }
                platform.cleanupOnDisconnect(playerId, serverMode);
            } else {
                pendingSnapshotStore.remove(playerId);
                platform.restoreOnLeaveOrReset(
                        playerId,
                        arena,
                        removed.preMatchSnapshot(),
                        serverMode,
                        playerStates.keySet(),
                        false
                );
            }
            broadcastKey("match.left", Placeholder.unparsed("player", playerName));

            if (state == MatchState.KIT_SELECTION && previousTeam != null) {
                platform.refreshKitSelectorForTeam(previousTeam, kitTracker);
            }

            if (playerStates.isEmpty() || connectedPlayerCount() == 0) {
                abortEmptyMatch();
                return;
            }

            if (state == MatchState.STARTING && playerStates.size() < minPlayersToStart()) {
                state = MatchState.WAITING;
                secondsLeft = 0;
                totalPhaseSeconds = 0;
                broadcastKey("match.countdown-cancelled");
            } else if ((state == MatchState.KIT_SELECTION || state == MatchState.ACTIVE || state == MatchState.ROUND_END)
                    && startedWithMultipleTeams
                    && activeOrRejoinableTeamsCount() < 2) {
                platform.cancelTimedOrbs(arena.id());
                broadcastKey("match.match-ending-no-opponents");
                endMatch();
            } else if (state == MatchState.ACTIVE) {
                evaluateRoundEndAfterChange();
            }
            refreshHud();
            notifySignUpdate();
        }
    }

    public synchronized void handleUnexpectedDisconnect(@NotNull Player player) {
        handleUnexpectedDisconnect(player.getUniqueId(), player.getName());
    }

    public synchronized void handleUnexpectedDisconnect(@NotNull UUID playerId, @NotNull String playerName) {
        BattleBoxConfig.RejoinConfig rejoinCfg = configSupplier.get().rejoin();
        boolean interRoundReset = state == MatchState.RESETTING && resettingBetweenRounds;
        boolean rejoinableState = state == MatchState.KIT_SELECTION
                || state == MatchState.ACTIVE
                || state == MatchState.ROUND_END
                || interRoundReset;
        if (!rejoinCfg.enabled() || !rejoinableState) {
            removePlayer(playerId, playerName, false, true);
            return;
        }

        MatchPlayerState mp = playerStates.get(playerId);
        if (mp == null) {
            return;
        }

        mp.setDisconnected(true);
        mp.setParkedOutsideArena(false);
        onPlayerRemoved.accept(playerId);

        String kitId = kitTracker.getSelectedKitId(playerId).orElse(null);
        if (state == MatchState.KIT_SELECTION) {
            kitTracker.releasePlayer(playerId);
            if (mp.team() != null) {
                platform.refreshKitSelectorForTeam(mp.team(), kitTracker);
            }
        } else if (state == MatchState.ACTIVE && mp.isAlive()) {
            UUID killer = mp.recentDamager(platform.currentTimeMillis());
            mp.addDeath();
            creditElimination(mp, playerName, killer);
        }

        rejoinRegistry.store(
                playerId,
                arena.id(),
                mp.team(),
                kitId,
                Duration.ofSeconds(rejoinCfg.graceSeconds())
        );

        broadcastKey("match.disconnected-grace",
                Placeholder.unparsed("player", playerName),
                Placeholder.unparsed("seconds", String.valueOf(rejoinCfg.graceSeconds())));

        platform.runGlobalDelayed(() -> expireRejoin(playerId), Math.max(1L, rejoinCfg.graceSeconds()) * 20L);

        if (connectedPlayerCount() == 0) {
            abortEmptyMatch();
            return;
        }
        if ((state == MatchState.KIT_SELECTION || state == MatchState.ACTIVE || state == MatchState.ROUND_END)
                && startedWithMultipleTeams
                && connectedTeamsCount() < 2) {
            platform.cancelTimedOrbs(arena.id());
            broadcastKey("match.match-ending-no-opponents");
            endMatch();
            return;
        }
        if (state == MatchState.ACTIVE) {
            evaluateRoundEndAfterChange();
        }
        refreshHud();
        notifySignUpdate();
    }

    public synchronized boolean parkReconnectingPlayerOutsideArena(@NotNull UUID playerId) {
        MatchPlayerState mp = playerStates.get(playerId);
        if (mp == null || !mp.isDisconnected()) {
            return false;
        }
        if (mp.isParkedOutsideArena()) {
            return true;
        }
        ServerMode serverMode = configSupplier.get().serverMode();
        platform.restoreOnLeaveOrReset(
                playerId,
                arena,
                mp.preMatchSnapshot(),
                serverMode,
                playerStates.keySet(),
                false
        );
        mp.setParkedOutsideArena(true);
        return true;
    }

    public synchronized boolean rejoinPlayer(@NotNull Player player, @NotNull RejoinSession session) {
        return rejoinPlayer(player.getUniqueId(), player.getName(), session);
    }

    public synchronized boolean rejoinPlayer(
            @NotNull UUID playerId,
            @NotNull String playerName,
            @NotNull RejoinSession session
    ) {
        boolean interRoundReset = state == MatchState.RESETTING && resettingBetweenRounds;
        if (state != MatchState.KIT_SELECTION
                && state != MatchState.ACTIVE
                && state != MatchState.ROUND_END
                && !interRoundReset) {
            return false;
        }
        MatchPlayerState mp = playerStates.get(playerId);
        if (mp == null) {
            return false;
        }
        if (!platform.isArenaWorldLoaded(arena)) {
            return false;
        }

        if (mp.isParkedOutsideArena()) {
            mp.setParkedOutsideArena(false);
            mp.setPreMatchSnapshot(platform.capturePreMatchSnapshot(playerId, configSupplier.get().serverMode()));
        }
        mp.setDisconnected(false);
        pendingSnapshotStore.remove(playerId);
        if (session.kitId() != null && kitTracker.getSelectedKitId(playerId).isEmpty() && mp.team() != null) {
            kitTracker.selectKit(mp.team(), playerId, session.kitId());
            if (state == MatchState.KIT_SELECTION) {
                platform.refreshKitSelectorForTeam(mp.team(), kitTracker);
            }
        }
        if (state == MatchState.ACTIVE) {
            mp.setAlive(false);
        } else {
            mp.setAlive(true);
            if (state == MatchState.KIT_SELECTION && mp.team() != null && kitTracker.getSelectedKitId(playerId).isEmpty()) {
                kitTracker.assignDefaultUnclaimedKit(mp.team(), playerId);
            }
        }

        platform.rejoinPlayerState(
                playerId,
                arena,
                state,
                mp.team(),
                playerStates.keySet(),
                kitManager,
                kitTracker,
                loadoutApplier
        );

        broadcastKey("match.reconnected-broadcast", Placeholder.unparsed("player", playerName));
        refreshHud();
        notifySignUpdate();
        return true;
    }

    public synchronized void expireRejoin(@NotNull UUID playerId) {
        MatchPlayerState mp = playerStates.get(playerId);
        if (mp == null || !mp.isDisconnected()) {
            return;
        }
        if (rejoinRegistry.peekValid(playerId).isPresent()) {
            return;
        }
        storePendingSnapshotIfDisconnected(mp);
        playerStates.remove(playerId);
        roster.remove(playerId);
        kitTracker.releasePlayer(playerId);
        broadcastKey("match.disconnected-timeout", Placeholder.unparsed("player", mp.name()));

        if (playerStates.isEmpty() || connectedPlayerCount() == 0) {
            abortEmptyMatch();
            return;
        }
        if ((state == MatchState.KIT_SELECTION || state == MatchState.ACTIVE || state == MatchState.ROUND_END)
                && startedWithMultipleTeams
                && activeOrRejoinableTeamsCount() < 2) {
            platform.cancelTimedOrbs(arena.id());
            broadcastKey("match.match-ending-timeout");
            endMatch();
        }
        notifySignUpdate();
    }

    public synchronized void abortAndRestore(@NotNull String reasonMessage) {
        long expectedEpoch = transitionEpoch.incrementAndGet();
        rejoinRegistry.clearArena(arena.id());
        platform.cancelTimedOrbs(arena.id());
        kitTracker.clearAll();
        broadcast(reasonMessage);

        ServerMode serverMode = configSupplier.get().serverMode();
        List<UUID> participantsSnapshot = List.copyOf(playerStates.keySet());
        for (UUID uuid : participantsSnapshot) {
            MatchPlayerState mp = playerStates.remove(uuid);
            roster.remove(uuid);
            onPlayerRemoved.accept(uuid);
            if (mp != null) {
                if (platform.isPlayerOnline(uuid)) {
                    platform.restoreOnLeaveOrReset(
                            uuid,
                            arena,
                            mp.preMatchSnapshot(),
                            serverMode,
                            participantsSnapshot,
                            false
                    );
                } else {
                    storePendingSnapshotIfDisconnected(mp);
                }
            }
        }
        platform.clearSpectators();
        platform.clearHud();
        currentRound = 0;
        secondsLeft = 0;
        totalPhaseSeconds = 0;
        startedWithMultipleTeams = false;
        resettingBetweenRounds = false;
        state = MatchState.RESETTING;
        notifySignUpdate();
        watch(resetStrategy.resetArena(arena).whenComplete((ignored, error) ->
                platform.runGlobal(() -> finishAbortReset(expectedEpoch))),
                "resetting arena after abort " + arena.id());
    }

    public synchronized boolean forceStart() {
        if ((state != MatchState.WAITING && state != MatchState.STARTING) || playerStates.isEmpty()) {
            return false;
        }
        beginMatch();
        return true;
    }

    public synchronized void openKitSelector(@NotNull Player player) {
        if (state != MatchState.KIT_SELECTION) {
            MessageManager.global().send(player, "match.kit-only-before-round");
            return;
        }
        MatchPlayerState mp = playerStates.get(player.getUniqueId());
        if (mp == null || mp.team() == null) {
            return;
        }
        platform.openKitSelector(player.getUniqueId(), arena, mp.team(), kitManager, kitTracker, loadoutApplier);
    }

    public synchronized void onCenterBlockPlaced(@NotNull BlockPos pos, @NotNull MatchPlayerState placer) {
        if (state != MatchState.ACTIVE || placer.team() == null) {
            return;
        }
        centerTracker.recordPlacement(pos, placer.team());
        placer.addWoolPlaced();
        refreshHud();
        Optional<TeamColor> fullWinner = centerTracker.checkFullCapture();
        if (fullWinner.isPresent()) {
            endRound(fullWinner.get(), true);
        } else {
            int owned = centerTracker.getBlockCounts().getOrDefault(placer.team(), 0);
            platform.playCaptureTensionCue(playerStates.values(), placer.team(), owned, centerTracker.totalBlocks());
        }
    }

    public synchronized void onCenterBlockBroken(@NotNull BlockPos pos) {
        if (state != MatchState.ACTIVE) {
            return;
        }
        centerTracker.recordBreak(pos);
        refreshHud();
    }

    public synchronized void handleElimination(@NotNull Player victim, @Nullable UUID killerUuid) {
        handleElimination(victim.getUniqueId(), victim.getName(), killerUuid);
    }

    public synchronized void handleElimination(
            @NotNull UUID victimId,
            @NotNull String victimName,
            @Nullable UUID killerUuid
    ) {
        if (state != MatchState.ACTIVE) {
            return;
        }
        MatchPlayerState victimState = playerStates.get(victimId);
        if (victimState == null || !victimState.isAlive()) {
            return;
        }

        UUID attributedKiller = killerUuid;
        if (attributedKiller == null) {
            attributedKiller = victimState.recentDamager(platform.currentTimeMillis());
        }
        if (attributedKiller != null && attributedKiller.equals(victimId)) {
            attributedKiller = null;
        }

        victimState.addDeath();
        creditElimination(victimState, victimName, attributedKiller);
        platform.eliminateToSpectator(victimId, arena, playerStates.keySet());
        refreshHud();
        evaluateRoundEndAfterChange();
    }

    public synchronized void shutdown() {
        transitionEpoch.incrementAndGet();
        platform.cancelTicker();
        rejoinRegistry.clearArena(arena.id());
        platform.cancelTimedOrbs(arena.id());
        kitTracker.clearAll();
        ServerMode serverMode = configSupplier.get().serverMode();
        List<UUID> participantsSnapshot = List.copyOf(playerStates.keySet());
        for (UUID uuid : participantsSnapshot) {
            MatchPlayerState mp = playerStates.remove(uuid);
            onPlayerRemoved.accept(uuid);
            if (mp != null) {
                platform.restoreOnLeaveOrReset(
                        uuid,
                        arena,
                        mp.preMatchSnapshot(),
                        serverMode,
                        participantsSnapshot,
                        true
                );
            }
        }
        platform.clearSpectators();
        platform.clearHud();
        roster.clear();
        currentRound = 0;
        secondsLeft = 0;
        totalPhaseSeconds = 0;
        startedWithMultipleTeams = false;
        resettingBetweenRounds = false;
        state = MatchState.WAITING;
        notifySignUpdate();
    }

    private synchronized void onSecondTick() {
        if (playerStates.isEmpty() && state != MatchState.WAITING) {
            state = MatchState.WAITING;
            currentRound = 0;
            secondsLeft = 0;
            platform.cancelTimedOrbs(arena.id());
            return;
        }

        MessageManager msgs = MessageManager.global();
        switch (state) {
            case WAITING -> {
                // Idle
            }
            case STARTING -> {
                if (secondsLeft <= 0) {
                    beginMatch();
                } else {
                    if (secondsLeft <= 3 || secondsLeft == 5 || secondsLeft == 10) {
                        platform.showTitleAndSound(
                                playerStates.values(),
                                msgs.raw("match.countdown-title").replace("<seconds>", String.valueOf(secondsLeft)),
                                msgs.raw("match.countdown-subtitle"),
                                MatchPlatform.TitleCue.COUNTDOWN
                        );
                    }
                    secondsLeft--;
                }
            }
            case KIT_SELECTION -> {
                if (secondsLeft <= 0) {
                    startActiveRound();
                } else {
                    if (secondsLeft <= 3) {
                        platform.showTitleAndSound(
                                playerStates.values(),
                                msgs.raw("match.kit-phase-countdown-title").replace("<seconds>", String.valueOf(secondsLeft)),
                                msgs.raw("match.kit-phase-countdown-subtitle"),
                                MatchPlatform.TitleCue.KIT_COUNTDOWN
                        );
                    }
                    secondsLeft--;
                }
            }
            case ACTIVE -> {
                if (secondsLeft <= 0) {
                    RoundEndEvaluator.Decision timeoutDecision = RoundEndEvaluator.evaluateTimeout(centerTracker);
                    endRound(timeoutDecision.team(), false);
                } else {
                    secondsLeft--;
                }
            }
            case ROUND_END -> {
                if (secondsLeft <= 0) {
                    if (currentRound < totalRounds) {
                        resettingBetweenRounds = true;
                        state = MatchState.RESETTING;
                        long expectedEpoch = transitionEpoch.get();
                        watch(resetStrategy.resetArena(arena).whenComplete((ignored, error) ->
                                platform.runGlobal(() -> {
                                    if (error != null) {
                                        recoverFromFailedReset(expectedEpoch, "inter-round reset");
                                    } else {
                                        startNextRound(expectedEpoch);
                                    }
                                })),
                                "resetting arena between rounds in " + arena.id());
                    } else {
                        endMatch();
                    }
                } else {
                    secondsLeft--;
                }
            }
            case MATCH_END -> {
                if (secondsLeft <= 0) {
                    finishAndResetMatch();
                } else {
                    secondsLeft--;
                }
            }
            case RESETTING -> {
                // Waiting on async region reset callback
            }
        }
        refreshHud();
    }

    private synchronized void beginMatch() {
        BattleBoxConfig config = configSupplier.get();
        this.totalRounds = resolveRoundCount(arena, config);
        this.currentRound = 0;

        List<TeamColor> allowedTeams = arena.requiredTeams();
        roster.assignFinalTeams(allowedTeams, config.rules().teamSize());
        this.startedWithMultipleTeams = roster.activeTeams().size() >= 2;
        for (MatchPlayerState mp : playerStates.values()) {
            TeamColor assigned = roster.teamOf(mp.uuid()).orElse(allowedTeams.getFirst());
            mp.setTeam(assigned);
            mp.resetMatchCounters();
        }
        for (TeamColor color : TeamColor.values()) {
            teamScores.put(color, 0);
        }
        kitTracker.clearAll();

        resettingBetweenRounds = true;
        state = MatchState.RESETTING;
        long expectedEpoch = transitionEpoch.incrementAndGet();
        platform.fireMatchStart(arena, Set.copyOf(playerStates.keySet()), arena.gameMode());
        watch(resetStrategy.captureBaseline(arena).whenComplete((ignored, error) ->
                platform.runGlobal(() -> {
                    if (error != null) {
                        recoverFromFailedReset(expectedEpoch, "baseline capture");
                    } else {
                        startNextRound(expectedEpoch);
                    }
                })),
                "capturing baseline at match start in " + arena.id());
    }

    private synchronized void startNextRound(long expectedEpoch) {
        if (transitionEpoch.get() != expectedEpoch || state != MatchState.RESETTING) {
            return;
        }
        resettingBetweenRounds = false;
        if (playerStates.isEmpty()) {
            state = MatchState.WAITING;
            return;
        }
        currentRound++;
        roundGuard.reset();
        centerTracker.reset();
        for (MatchPlayerState mp : playerStates.values()) {
            mp.resetRoundCounters();
        }

        state = MatchState.KIT_SELECTION;
        secondsLeft = arena.kitSelectionSeconds();
        totalPhaseSeconds = arena.kitSelectionSeconds();

        EnumMap<TeamColor, List<UUID>> roundTeams = new EnumMap<>(TeamColor.class);
        for (MatchPlayerState mp : playerStates.values()) {
            if (!mp.isDisconnected() && mp.team() != null) {
                roundTeams.computeIfAbsent(mp.team(), ignored -> new ArrayList<>()).add(mp.uuid());
            }
        }
        roundTeams.forEach(kitTracker::preAssignDefaultKits);

        platform.sealGates(arena, true);
        watch(resetStrategy.fillCenterNeutral(arena, arena.centerMaterial()),
                "filling 3x3 neutral center at round start in " + arena.id());

        List<UUID> participants = List.copyOf(playerStates.keySet());
        for (MatchPlayerState mp : playerStates.values()) {
            if (mp.isDisconnected()) {
                mp.setAlive(false);
                continue;
            }
            if (mp.team() != null) {
                platform.teleportAndPrepareKitSelection(
                        mp.uuid(),
                        arena,
                        mp.team(),
                        participants,
                        kitManager,
                        kitTracker,
                        loadoutApplier
                );
            }
        }

        String matchup = formatMatchupSummary();
        String matchupPart = matchup.isEmpty() ? "" : "<dark_gray>|</dark_gray> " + matchup + " ";
        broadcastKey("match.round-start-chat",
                Placeholder.unparsed("round", String.valueOf(currentRound)),
                Placeholder.unparsed("total", String.valueOf(totalRounds)),
                Placeholder.parsed("matchup", matchupPart));
        broadcastKeyRaw("match.round-kit-reopen");
        refreshHud();
        notifySignUpdate();
    }

    private synchronized void startActiveRound() {
        state = MatchState.ACTIVE;
        secondsLeft = arena.roundDurationSeconds();
        totalPhaseSeconds = arena.roundDurationSeconds();

        platform.sealGates(arena, false);

        List<UUID> participants = List.copyOf(playerStates.keySet());
        for (MatchPlayerState mp : playerStates.values()) {
            if (mp.isDisconnected() || mp.team() == null) {
                mp.setAlive(false);
                continue;
            }
            KitDefinition kit = kitTracker.assignDefaultUnclaimedKit(mp.team(), mp.uuid()).orElse(null);
            platform.prepareActiveCombatant(
                    mp.uuid(),
                    arena,
                    mp.team(),
                    participants,
                    kitManager.baseLoadout(),
                    loadoutApplier,
                    kit
            );
        }

        platform.fireRoundStart(arena, currentRound, totalRounds);

        MessageManager msgs = MessageManager.global();
        String matchup = formatMatchupSummary();
        if (!matchup.isEmpty()) {
            broadcastKey("match.round-active-chat",
                    Placeholder.unparsed("round", String.valueOf(currentRound)),
                    Placeholder.parsed("matchup", matchup));
        }

        platform.showTitleAndSound(
                playerStates.values(),
                msgs.raw("match.round-active-title"),
                matchup.isEmpty() ? msgs.raw("match.round-active-subtitle-default") : matchup,
                MatchPlatform.TitleCue.ROUND_START
        );
        refreshHud();
        notifySignUpdate();
    }

    private void evaluateRoundEndAfterChange() {
        if (state != MatchState.ACTIVE || roundGuard.isResolved()) {
            return;
        }
        Set<TeamColor> participatingTeams = EnumSet.noneOf(TeamColor.class);
        Set<TeamColor> aliveTeams = EnumSet.noneOf(TeamColor.class);
        for (TeamColor team : roster.activeTeams()) {
            participatingTeams.add(team);
        }
        for (MatchPlayerState mp : playerStates.values()) {
            TeamColor team = mp.team();
            if (team == null) {
                continue;
            }
            participatingTeams.add(team);
            if (mp.isAlive() && !mp.isDisconnected()) {
                aliveTeams.add(team);
            }
        }

        RoundEndEvaluator.Decision decision = RoundEndEvaluator.evaluateAfterElimination(
                participatingTeams,
                aliveTeams,
                centerTracker,
                configSupplier.get().rules().endRoundOnTeamWipe()
        );
        switch (decision.type()) {
            case END_WIN, END_DRAW -> endRound(decision.team(), false);
            case CONTINUE_NOTIFY_CAPTURE -> {
                if (decision.team() != null && roundGuard.tryMarkWipeCueSent()) {
                    notifySurvivingTeamToCapture(decision.team());
                }
            }
            case CONTINUE -> {
                // Keep combat active
            }
        }
    }

    private void notifySurvivingTeamToCapture(@NotNull TeamColor survivingTeam) {
        MessageManager msgs = MessageManager.global();
        List<MatchPlayerState> survivors = playerStates.values().stream()
                .filter(mp -> mp.team() == survivingTeam && !mp.isDisconnected())
                .toList();
        if (!survivors.isEmpty()) {
            platform.showTitleAndSound(
                    survivors,
                    msgs.raw("match.all-opponents-eliminated-title"),
                    msgs.raw("match.all-opponents-eliminated-subtitle"),
                    MatchPlatform.TitleCue.OPPONENTS_WIPED
            );
            for (MatchPlayerState survivor : survivors) {
                platform.sendMessageKey(survivor.uuid(), "match.all-opponents-eliminated");
            }
        }
    }

    private synchronized void endRound(@Nullable TeamColor winningTeam, boolean fullCapture) {
        if (state != MatchState.ACTIVE || !roundGuard.tryResolve()) {
            return;
        }
        state = MatchState.ROUND_END;
        secondsLeft = INTERMISSION_SECONDS;
        totalPhaseSeconds = INTERMISSION_SECONDS;

        platform.cancelTimedOrbs(arena.id());

        ScoreCalculator calculator = new ScoreCalculator(configSupplier.get().rules());
        EnumMap<TeamColor, RoundOutcome> teamOutcomes = new EnumMap<>(TeamColor.class);
        for (TeamColor color : roster.activeTeams()) {
            if (winningTeam == null) {
                teamOutcomes.put(color, RoundOutcome.DRAW);
            } else if (color == winningTeam) {
                teamOutcomes.put(color, RoundOutcome.WIN);
            } else {
                teamOutcomes.put(color, RoundOutcome.LOSS);
            }
        }

        for (MatchPlayerState mp : playerStates.values()) {
            RoundOutcome outcome = teamOutcomes.getOrDefault(mp.team(), RoundOutcome.DRAW);
            int teamCount = mp.team() != null ? roster.teamSize(mp.team()) : 1;
            int bonus = calculator.roundOutcomeBonus(outcome, Math.max(1, teamCount));
            if (bonus > 0) {
                mp.addPoints(bonus);
                if (mp.team() != null) {
                    addTeamScore(mp.team(), bonus);
                }
            }

            watch(statsRepository.recordRoundResult(
                    mp.uuid(),
                    mp.name(),
                    mp.roundKills(),
                    mp.roundDeaths(),
                    mp.roundWoolPlaced(),
                    mp.roundPoints(),
                    outcome
            ), "recording round result for " + mp.name());
        }

        platform.fireRoundEnd(arena, currentRound, winningTeam, teamOutcomes, fullCapture);

        MessageManager msgs = MessageManager.global();
        if (winningTeam != null) {
            String hex = winningTeam.textColor().asHexString();
            String colorTag = "<color:" + hex + ">";
            String winTitle = msgs.raw("match.round-win-title")
                    .replace("<team_color>", colorTag)
                    .replace("</team_color>", "</color>")
                    .replace("<team_upper>", winningTeam.displayName().toUpperCase(Locale.ROOT));
            String winSubtitle = msgs.raw("match.round-win-subtitle")
                    .replace("<round>", String.valueOf(currentRound))
                    .replace("<total>", String.valueOf(totalRounds));
            platform.showTitleAndSound(
                    playerStates.values(),
                    winTitle,
                    winSubtitle,
                    MatchPlatform.TitleCue.ROUND_WIN
            );
            broadcastKey("match.round-win-chat",
                    Placeholder.styling("team_color", winningTeam.textColor()),
                    Placeholder.unparsed("team", winningTeam.displayName()),
                    Placeholder.unparsed("round", String.valueOf(currentRound)));
        } else {
            platform.showTitleAndSound(
                    playerStates.values(),
                    msgs.raw("match.round-draw-title"),
                    msgs.raw("match.round-draw-subtitle"),
                    MatchPlatform.TitleCue.ROUND_DRAW
            );
            broadcastKey("match.round-draw-chat",
                    Placeholder.unparsed("round", String.valueOf(currentRound)));
        }
        refreshHud();
        notifySignUpdate();
    }

    private synchronized void endMatch() {
        state = MatchState.MATCH_END;
        secondsLeft = INTERMISSION_SECONDS;
        totalPhaseSeconds = INTERMISSION_SECONDS;

        TeamColor winningTeam = resolveMatchWinningTeam();
        rejoinRegistry.clearArena(arena.id());
        Map<UUID, Integer> finalScores = new HashMap<>();
        for (UUID uuid : List.copyOf(playerStates.keySet())) {
            MatchPlayerState mp = playerStates.get(uuid);
            if (mp == null) {
                continue;
            }
            if (mp.isDisconnected()) {
                storePendingSnapshotIfDisconnected(mp);
            }
            finalScores.put(mp.uuid(), mp.matchPoints());
            boolean won = winningTeam != null && mp.team() == winningTeam;
            watch(statsRepository.recordMatchResult(mp.uuid(), mp.name(), won),
                    "recording match result for " + mp.name());
            kitTracker.getSelectedKitId(mp.uuid())
                    .ifPresent(kitId -> watch(
                            statsRepository.updateFavoriteKit(mp.uuid(), kitId),
                            "updating favorite kit for " + mp.name()
                    ));
            if (mp.isDisconnected()) {
                playerStates.remove(uuid);
                roster.remove(uuid);
                kitTracker.releasePlayer(uuid);
            }
        }

        platform.fireMatchEnd(arena, winningTeam, finalScores);

        MessageManager msgs = MessageManager.global();
        if (winningTeam != null) {
            String hex = winningTeam.textColor().asHexString();
            String colorTag = "<color:" + hex + ">";
            String vicTitle = msgs.raw("match.match-victory-title")
                    .replace("<team_color>", colorTag)
                    .replace("</team_color>", "</color>")
                    .replace("<team_upper>", winningTeam.displayName().toUpperCase(Locale.ROOT));
            platform.showTitleAndSound(
                    playerStates.values(),
                    vicTitle,
                    msgs.raw("match.match-victory-subtitle"),
                    MatchPlatform.TitleCue.MATCH_VICTORY
            );
            broadcastKey("match.match-results-header");
            broadcastKey("match.match-results-winner",
                    Placeholder.styling("team_color", winningTeam.textColor()),
                    Placeholder.unparsed("team", winningTeam.displayName()),
                    Placeholder.unparsed("points", String.valueOf(teamScores.getOrDefault(winningTeam, 0))));
        } else {
            platform.showTitleAndSound(
                    playerStates.values(),
                    msgs.raw("match.match-tie-title"),
                    msgs.raw("match.match-tie-subtitle"),
                    MatchPlatform.TitleCue.MATCH_TIE
            );
            broadcastKey("match.match-results-tie");
        }

        List<MatchPlayerState> topPlayers = playerStates.values().stream()
                .sorted(Comparator.comparingInt(MatchPlayerState::matchPoints).reversed())
                .limit(3)
                .toList();
        for (int i = 0; i < topPlayers.size(); i++) {
            MatchPlayerState top = topPlayers.get(i);
            broadcastKey("match.match-results-top",
                    Placeholder.unparsed("rank", String.valueOf(i + 1)),
                    Placeholder.unparsed("name", top.name()),
                    Placeholder.unparsed("points", String.valueOf(top.matchPoints())),
                    Placeholder.unparsed("kills", String.valueOf(top.matchKills())));
        }
        refreshHud();
        notifySignUpdate();
    }

    private synchronized void finishAndResetMatch() {
        resettingBetweenRounds = false;
        state = MatchState.RESETTING;
        long expectedEpoch = transitionEpoch.incrementAndGet();
        rejoinRegistry.clearArena(arena.id());
        platform.cancelTimedOrbs(arena.id());
        kitTracker.clearAll();
        notifySignUpdate();

        watch(resetStrategy.resetArena(arena).whenComplete((ignored, error) ->
                platform.runGlobal(() -> finishResetOnGlobal(expectedEpoch))),
                "resetting match after completion in " + arena.id());
    }

    private synchronized void finishResetOnGlobal(long expectedEpoch) {
        if (transitionEpoch.get() != expectedEpoch) {
            return;
        }
        resettingBetweenRounds = false;
        ServerMode serverMode = configSupplier.get().serverMode();
        List<UUID> participantsSnapshot = List.copyOf(playerStates.keySet());
        if (serverMode == ServerMode.MULTI_ARENA) {
            for (UUID uuid : participantsSnapshot) {
                MatchPlayerState mp = playerStates.remove(uuid);
                roster.remove(uuid);
                onPlayerRemoved.accept(uuid);
                if (mp != null) {
                    if (platform.isPlayerOnline(uuid)) {
                        if (!mp.isParkedOutsideArena()) {
                            platform.restoreOnLeaveOrReset(
                                    uuid,
                                    arena,
                                    mp.preMatchSnapshot(),
                                    serverMode,
                                    participantsSnapshot,
                                    false
                            );
                        }
                    } else {
                        storePendingSnapshotIfDisconnected(mp);
                    }
                }
            }
            platform.clearSpectators();
            platform.clearHud();
            centerTracker.reset();
            for (TeamColor color : TeamColor.values()) {
                teamScores.put(color, 0);
            }
            state = MatchState.WAITING;
            currentRound = 0;
            startedWithMultipleTeams = false;
            notifySignUpdate();
        } else {
            // DEDICATED mode: prune disconnected players and completely reset scores, teams, kits, and HUD
            for (UUID uuid : participantsSnapshot) {
                MatchPlayerState mp = playerStates.get(uuid);
                if (mp != null && mp.isDisconnected()) {
                    storePendingSnapshotIfDisconnected(mp);
                    playerStates.remove(uuid);
                    roster.remove(uuid);
                    onPlayerRemoved.accept(uuid);
                }
            }
            List<UUID> remainingSnapshot = List.copyOf(playerStates.keySet());
            centerTracker.reset();
            for (TeamColor color : TeamColor.values()) {
                teamScores.put(color, 0);
            }
            kitTracker.clearAll();
            platform.clearSpectators();
            for (MatchPlayerState mp : playerStates.values()) {
                mp.resetMatchCounters();
                roster.addUnassigned(mp.uuid());
                mp.setTeam(null);
                mp.setParkedOutsideArena(false);
                platform.detachHud(mp.uuid(), ServerMode.DEDICATED);
                platform.resetDedicatedPlayerToLobby(mp.uuid(), arena, remainingSnapshot);
            }
            platform.clearHud();
            currentRound = 0;
            startedWithMultipleTeams = false;
            if (playerStates.size() >= minPlayersToStart()) {
                state = MatchState.STARTING;
                secondsLeft = LOBBY_COUNTDOWN_SECONDS;
                totalPhaseSeconds = LOBBY_COUNTDOWN_SECONDS;
            } else {
                state = MatchState.WAITING;
                secondsLeft = 0;
                totalPhaseSeconds = 0;
            }
            refreshHud();
            notifySignUpdate();
        }
    }

    private synchronized void finishAbortReset(long expectedEpoch) {
        if (transitionEpoch.get() == expectedEpoch && state == MatchState.RESETTING && playerStates.isEmpty()) {
            resettingBetweenRounds = false;
            state = MatchState.WAITING;
            notifySignUpdate();
        }
    }

    private synchronized void recoverFromFailedReset(long expectedEpoch, @NotNull String phase) {
        if (transitionEpoch.get() != expectedEpoch || state != MatchState.RESETTING) {
            return;
        }
        resettingBetweenRounds = false;
        logger.severe("Match in arena " + arena.id() + " aborted due to failure during " + phase + ".");
        String reason = MessageManager.global().raw("match.reset-failed-abort");
        rejoinRegistry.clearArena(arena.id());
        platform.cancelTimedOrbs(arena.id());
        kitTracker.clearAll();
        ServerMode serverMode = configSupplier.get().serverMode();
        List<UUID> participantsSnapshot = List.copyOf(playerStates.keySet());
        for (UUID uuid : participantsSnapshot) {
            MatchPlayerState mp = playerStates.remove(uuid);
            roster.remove(uuid);
            onPlayerRemoved.accept(uuid);
            if (mp != null) {
                if (platform.isPlayerOnline(uuid)) {
                    platform.sendMiniMessage(uuid, reason);
                    if (!mp.isParkedOutsideArena()) {
                        platform.restoreOnLeaveOrReset(
                                uuid,
                                arena,
                                mp.preMatchSnapshot(),
                                serverMode,
                                participantsSnapshot,
                                false
                        );
                    }
                } else {
                    storePendingSnapshotIfDisconnected(mp);
                }
            }
        }
        platform.clearSpectators();
        platform.clearHud();
        centerTracker.reset();
        for (TeamColor color : TeamColor.values()) {
            teamScores.put(color, 0);
        }
        currentRound = 0;
        secondsLeft = 0;
        totalPhaseSeconds = 0;
        startedWithMultipleTeams = false;
        state = MatchState.WAITING;
        notifySignUpdate();
    }

    private void refreshHud() {
        Set<UUID> spectatorIds = new HashSet<>();
        for (UUID uuid : playerStates.keySet()) {
            if (platform.isSpectating(uuid)) {
                spectatorIds.add(uuid);
            }
        }
        platform.updateHud(
                arena.displayName(),
                state,
                currentRound,
                totalRounds,
                secondsLeft,
                totalPhaseSeconds,
                maxPlayers(),
                playerStates.values(),
                Collections.unmodifiableMap(new EnumMap<>(teamScores)),
                centerTracker.getBlockCounts(),
                centerTracker.totalBlocks(),
                spectatorIds
        );
    }

    private void broadcastKey(@NotNull String key, TagResolver... resolvers) {
        for (UUID uuid : playerStates.keySet()) {
            platform.sendMessageKey(uuid, key, resolvers);
        }
    }

    private void broadcastKeyRaw(@NotNull String key, TagResolver... resolvers) {
        for (UUID uuid : playerStates.keySet()) {
            platform.sendRawMessageKey(uuid, key, resolvers);
        }
    }

    private void broadcast(@NotNull String miniMessage, TagResolver... resolvers) {
        for (UUID uuid : playerStates.keySet()) {
            platform.sendMiniMessage(uuid, miniMessage, resolvers);
        }
    }

    private void creditElimination(
            @NotNull MatchPlayerState victimState,
            @NotNull String victimName,
            @Nullable UUID attributedKiller
    ) {
        if (victimState.team() == null) {
            return;
        }
        ScoreCalculator calculator = new ScoreCalculator(configSupplier.get().rules());
        MatchPlayerState killerState = attributedKiller != null ? playerStates.get(attributedKiller) : null;
        if (killerState != null && killerState.team() != null && killerState.team() != victimState.team()) {
            int killPts = calculator.killPoints(1);
            killerState.addKill(killPts);
            addTeamScore(killerState.team(), killPts);
            broadcastKey("match.elimination-killed",
                    Placeholder.styling("victim_color", victimState.team().textColor()),
                    Placeholder.unparsed("victim", victimName),
                    Placeholder.styling("killer_color", killerState.team().textColor()),
                    Placeholder.unparsed("killer", killerState.name()),
                    Placeholder.unparsed("points", String.valueOf(killPts)));
            platform.notifyKillerElimination(killerState.uuid(), victimName, killPts);
        } else {
            broadcastKey("match.elimination-generic",
                    Placeholder.styling("victim_color", victimState.team().textColor()),
                    Placeholder.unparsed("victim", victimName));
        }
    }

    private void abortEmptyMatch() {
        MatchState previousState = state;
        long expectedEpoch = transitionEpoch.incrementAndGet();
        rejoinRegistry.clearArena(arena.id());
        for (MatchPlayerState mp : playerStates.values()) {
            storePendingSnapshotIfDisconnected(mp);
        }
        for (UUID uuid : List.copyOf(playerStates.keySet())) {
            onPlayerRemoved.accept(uuid);
        }
        playerStates.clear();
        platform.clearSpectators();
        platform.clearHud();
        roster.clear();
        kitTracker.clearAll();
        centerTracker.reset();
        for (TeamColor color : TeamColor.values()) {
            teamScores.put(color, 0);
        }
        currentRound = 0;
        secondsLeft = 0;
        totalPhaseSeconds = 0;
        startedWithMultipleTeams = false;
        resettingBetweenRounds = false;
        platform.cancelTimedOrbs(arena.id());
        if (previousState != MatchState.WAITING && previousState != MatchState.STARTING) {
            state = MatchState.RESETTING;
            notifySignUpdate();
            watch(resetStrategy.resetArena(arena).whenComplete((ignored, error) ->
                    platform.runGlobal(() -> finishAbortReset(expectedEpoch))),
                    "resetting empty match arena " + arena.id());
        } else {
            state = MatchState.WAITING;
            notifySignUpdate();
        }
    }

    private void storePendingSnapshotIfDisconnected(@NotNull MatchPlayerState mp) {
        if (mp.isDisconnected()
                && !mp.isParkedOutsideArena()
                && mp.preMatchSnapshot() != null
                && configSupplier.get().serverMode() == ServerMode.MULTI_ARENA) {
            pendingSnapshotStore.store(mp.uuid(), mp.preMatchSnapshot());
        }
    }

    private void notifySignUpdate() {
        onArenaStatusChanged.accept(arena.id());
    }

    private long connectedPlayerCount() {
        return playerStates.values().stream().filter(mp -> !mp.isDisconnected()).count();
    }

    private int connectedTeamsCount() {
        Set<TeamColor> connected = EnumSet.noneOf(TeamColor.class);
        for (MatchPlayerState mp : playerStates.values()) {
            if (!mp.isDisconnected() && mp.team() != null) {
                connected.add(mp.team());
            }
        }
        return connected.size();
    }

    private int activeOrRejoinableTeamsCount() {
        int count = 0;
        for (TeamColor color : roster.activeTeams()) {
            boolean hasConnected = playerStates.values().stream()
                    .anyMatch(mp -> mp.team() == color && !mp.isDisconnected());
            if (hasConnected || rejoinRegistry.hasActiveSessionForTeam(arena.id(), color)) {
                count++;
            }
        }
        return count;
    }

    private void addTeamScore(@NotNull TeamColor team, int delta) {
        teamScores.merge(team, delta, Integer::sum);
    }

    private @Nullable TeamColor resolveMatchWinningTeam() {
        TeamColor best = null;
        int max = -1;
        boolean tied = false;
        for (TeamColor color : roster.activeTeams()) {
            int score = teamScores.getOrDefault(color, 0);
            if (score > max) {
                max = score;
                best = color;
                tied = false;
            } else if (score == max) {
                tied = true;
            }
        }
        return tied ? null : best;
    }

    public static int resolveRoundCount(@NotNull ArenaDefinition arena, @NotNull BattleBoxConfig config) {
        if (arena.rounds() > 0) {
            return arena.rounds();
        }
        int configured = Math.max(1, config.rules().rounds());
        if (arena.gameMode() == GameModeType.STANDALONE_4V4
                && config.gameMode() == GameModeType.ROUND_ROBIN_4X4
                && configured == 3) {
            return 1;
        }
        return configured;
    }

    public static int resolveMinPlayers(@NotNull ArenaDefinition arena, @NotNull BattleBoxConfig config) {
        int raw = arena.minPlayers() > 0 ? arena.minPlayers() : config.rules().minPlayers();
        int maxPlayers = Math.max(1, arena.requiredTeams().size() * Math.max(1, config.rules().teamSize()));
        return Math.clamp(raw, 1, maxPlayers);
    }

    private static <T> @NotNull CompletableFuture<T> watch(
            @NotNull CompletableFuture<T> future,
            @NotNull String context
    ) {
        return ErrorLogger.global().handleFuture(future, context);
    }

    private @NotNull String formatMatchupSummary() {
        List<TeamColor> active = List.copyOf(roster.activeTeams());
        if (active.isEmpty()) {
            return "";
        }
        if (active.size() == 2) {
            return formatTeamLabel(active.get(0)) + " <gray>vs</gray> " + formatTeamLabel(active.get(1));
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < active.size(); i++) {
            if (i > 0) {
                sb.append("<gray>, </gray>");
            }
            sb.append(formatTeamLabel(active.get(i)));
        }
        return sb.toString();
    }

    private static @NotNull String formatTeamLabel(@NotNull TeamColor color) {
        return "<color:" + color.textColor().asHexString() + "><bold>" + color.displayName() + "</bold></color>";
    }
}
