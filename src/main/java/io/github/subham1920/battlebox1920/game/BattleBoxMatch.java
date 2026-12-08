package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.api.event.BattleBoxMatchEndEvent;
import io.github.subham1920.battlebox1920.api.event.BattleBoxMatchStartEvent;
import io.github.subham1920.battlebox1920.api.event.BattleBoxRoundEndEvent;
import io.github.subham1920.battlebox1920.api.event.BattleBoxRoundStartEvent;
import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.BlockPos;
import io.github.subham1920.battlebox1920.arena.CuboidRegion;
import io.github.subham1920.battlebox1920.arena.SpawnPoint;
import io.github.subham1920.battlebox1920.arena.TeamArenaData;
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
import io.github.subham1920.battlebox1920.kit.KitSelectorGui;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import io.github.subham1920.battlebox1920.storage.RoundOutcome;
import io.github.subham1920.battlebox1920.storage.StatsRepository;
import io.github.subham1920.battlebox1920.ui.MatchHotbarItems;
import io.github.subham1920.battlebox1920.ui.MatchHudManager;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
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
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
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
    private final FoliaScheduler scheduler;
    private final Supplier<BattleBoxConfig> configSupplier;
    private final ArenaResetStrategy resetStrategy;
    private final TimedOrbManager timedOrbManager;
    private final CustomItemRegistry itemRegistry;
    private final KitManager kitManager;
    private final KitLoadoutApplier loadoutApplier;
    private final StatsRepository statsRepository;
    private final MatchHotbarItems hotbarItems;
    private final RejoinRegistry rejoinRegistry;
    private final PendingSnapshotStore<MatchPlayerState.PlayerSnapshot> pendingSnapshotStore;
    private final SpectatorManager spectatorManager;
    private final MatchHudManager hudManager;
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
    private @Nullable ScheduledTask tickTask;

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
        Objects.requireNonNull(plugin, "plugin");
        this.arena = Objects.requireNonNull(arena, "arena");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.configSupplier = Objects.requireNonNull(configSupplier, "configSupplier");
        this.resetStrategy = Objects.requireNonNull(resetStrategy, "resetStrategy");
        this.timedOrbManager = Objects.requireNonNull(timedOrbManager, "timedOrbManager");
        this.itemRegistry = Objects.requireNonNull(itemRegistry, "itemRegistry");
        this.kitManager = Objects.requireNonNull(kitManager, "kitManager");
        this.loadoutApplier = Objects.requireNonNull(loadoutApplier, "loadoutApplier");
        this.statsRepository = Objects.requireNonNull(statsRepository, "statsRepository");
        this.hotbarItems = Objects.requireNonNull(hotbarItems, "hotbarItems");
        this.rejoinRegistry = Objects.requireNonNull(rejoinRegistry, "rejoinRegistry");
        this.pendingSnapshotStore = Objects.requireNonNull(pendingSnapshotStore, "pendingSnapshotStore");
        this.logger = Objects.requireNonNull(logger, "logger");
        this.onPlayerRemoved = Objects.requireNonNull(onPlayerRemoved, "onPlayerRemoved");
        this.onArenaStatusChanged = Objects.requireNonNull(onArenaStatusChanged, "onArenaStatusChanged");

        CuboidRegion center = arena.centerRegion() != null
                ? arena.centerRegion()
                : CuboidRegion.fromCenter3x3(new io.github.subham1920.battlebox1920.arena.BlockPos(0, 64, 0));
        this.centerTracker = new CenterCaptureTracker(center);
        this.kitTracker = new KitSelectionTracker(kitManager);
        for (TeamColor color : TeamColor.values()) {
            teamScores.put(color, 0);
        }
        this.spectatorManager = new SpectatorManager(plugin, scheduler, hotbarItems);
        this.hudManager = new MatchHudManager(scheduler, scoreboardConfigSupplier, tabConfigSupplier);
        this.totalRounds = resolveRoundCount(arena, configSupplier.get());
    }

    public boolean isSpectating(@NotNull UUID playerId) {
        return spectatorManager.isSpectating(playerId);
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
        return TeamColor.requiredTeams(arena.gameMode()).size()
                * Math.max(1, configSupplier.get().rules().teamSize());
    }

    public int maxTeamSize() {
        return Math.max(1, configSupplier.get().rules().teamSize());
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
        if (state != MatchState.WAITING && state != MatchState.STARTING) {
            return TeamRoster.LobbyTeamResult.INVALID_TEAM;
        }
        MatchPlayerState mp = playerStates.get(player.getUniqueId());
        if (mp == null) {
            return TeamRoster.LobbyTeamResult.INVALID_TEAM;
        }
        TeamRoster.LobbyTeamResult result = roster.selectLobbyTeam(
                player.getUniqueId(),
                team,
                arena.gameMode(),
                maxTeamSize()
        );
        if (result == TeamRoster.LobbyTeamResult.JOINED) {
            mp.setTeam(team);
            hotbarItems.updateWaitingTeamItem(player, team);
            refreshHud();
        }
        return result;
    }

    public synchronized boolean clearLobbyTeam(@NotNull Player player) {
        if (state != MatchState.WAITING && state != MatchState.STARTING) {
            return false;
        }
        MatchPlayerState mp = playerStates.get(player.getUniqueId());
        if (mp == null) {
            return false;
        }
        boolean cleared = roster.leaveLobbyTeam(player.getUniqueId());
        if (cleared) {
            mp.setTeam(null);
            hotbarItems.updateWaitingTeamItem(player, null);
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
        return a != null && b != null && a.team() == b.team();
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
        if (tickTask != null && !tickTask.isCancelled()) {
            return;
        }
        tickTask = scheduler.runGlobalTimer(ignored -> onSecondTick(), 20L, 20L);
    }

    public synchronized boolean joinPlayer(@NotNull Player player) {
        if (!canJoin()) {
            return false;
        }
        if (playerStates.containsKey(player.getUniqueId())) {
            return true;
        }
        World world = Bukkit.getWorld(arena.worldName());
        if (world == null || arena.lobbySpawn() == null) {
            return false;
        }

        BattleBoxConfig config = configSupplier.get();
        MatchPlayerState.PlayerSnapshot snapshot = config.serverMode() == ServerMode.MULTI_ARENA
                ? MatchPlayerState.PlayerSnapshot.capture(player)
                : null;

        roster.addUnassigned(player.getUniqueId());
        MatchPlayerState mpState = new MatchPlayerState(player.getUniqueId(), player.getName(), null, snapshot);
        playerStates.put(player.getUniqueId(), mpState);

        Location lobbyLoc = arena.lobbySpawn().toLocation(world);
        MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
        watch(
                player.teleportAsync(lobbyLoc).thenRun(() -> scheduler.runForEntity(player, () -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
                    resetPlayerVitals(player, GameMode.ADVENTURE);
                    player.setInvulnerable(false);
                    player.getInventory().setArmorContents(new ItemStack[4]);
                    player.getInventory().setItemInOffHand(ItemStack.empty());
                    hotbarItems.giveWaitingHotbar(player, roster.teamOf(player.getUniqueId()).orElse(null));
                    hudManager.attachPlayer(player);
                }, null)),
                "teleporting joining player " + player.getName() + " to lobby in " + arena.id()
        );

        watch(
                statsRepository.loadOrCreate(player.getUniqueId(), player.getName()),
                "loading stats on join for " + player.getName()
        );

        broadcastKey("match.joined",
                Placeholder.unparsed("player", player.getName()),
                Placeholder.unparsed("count", String.valueOf(playerCount())),
                Placeholder.unparsed("max", String.valueOf(maxPlayers())));

        startTickerIfNeeded();
        if (state == MatchState.WAITING && playerStates.size() >= 2) {
            state = MatchState.STARTING;
            secondsLeft = LOBBY_COUNTDOWN_SECONDS;
            totalPhaseSeconds = LOBBY_COUNTDOWN_SECONDS;
        }
        refreshHud();
        notifySignUpdate();
        return true;
    }

    public synchronized void leavePlayer(@NotNull Player player, boolean shuttingDown) {
        MatchPlayerState removed = playerStates.remove(player.getUniqueId());
        if (removed == null) {
            return;
        }
        roster.remove(player.getUniqueId());
        kitTracker.releasePlayer(player.getUniqueId());
        pendingSnapshotStore.remove(player.getUniqueId());
        onPlayerRemoved.accept(player.getUniqueId());

        if (!shuttingDown) {
            ServerMode serverMode = configSupplier.get().serverMode();
            hudManager.detachPlayer(player, serverMode);
            MatchPlayerState.PlayerSnapshot snapshot = removed.preMatchSnapshot();
            if (snapshot != null && serverMode == ServerMode.MULTI_ARENA) {
                safeTeleportToSnapshot(player, snapshot, playerStates.keySet());
            } else {
                scheduler.runForEntity(player, () -> {
                    if (player.isOnline()) {
                        spectatorManager.restoreCombatOrLobbyState(player, playerStates.keySet(), GameMode.ADVENTURE);
                    }
                }, null);
            }
            broadcastKey("match.left", Placeholder.unparsed("player", player.getName()));

            if (playerStates.isEmpty() || connectedPlayerCount() == 0) {
                abortEmptyMatch();
                return;
            }

            if (state == MatchState.STARTING && playerStates.size() < 2) {
                state = MatchState.WAITING;
                secondsLeft = 0;
                totalPhaseSeconds = 0;
                broadcastKey("match.countdown-cancelled");
            } else if ((state == MatchState.KIT_SELECTION || state == MatchState.ACTIVE || state == MatchState.ROUND_END)
                    && startedWithMultipleTeams
                    && activeOrRejoinableTeamsCount() < 2) {
                timedOrbManager.cancelAllForArena(arena.id());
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
        BattleBoxConfig.RejoinConfig rejoinCfg = configSupplier.get().rejoin();
        if (!rejoinCfg.enabled()
                || (state != MatchState.KIT_SELECTION && state != MatchState.ACTIVE && state != MatchState.ROUND_END)) {
            leavePlayer(player, false);
            return;
        }

        MatchPlayerState mp = playerStates.get(player.getUniqueId());
        if (mp == null) {
            return;
        }

        mp.setDisconnected(true);
        onPlayerRemoved.accept(player.getUniqueId());

        if (state == MatchState.ACTIVE && mp.isAlive()) {
            UUID killer = mp.recentDamager(System.currentTimeMillis());
            mp.addDeath();
            creditElimination(mp, player.getName(), killer);
        }

        String kitId = kitTracker.getSelectedKitId(player.getUniqueId()).orElse(null);
        rejoinRegistry.store(
                player.getUniqueId(),
                arena.id(),
                mp.team(),
                kitId,
                Duration.ofSeconds(rejoinCfg.graceSeconds())
        );

        broadcastKey("match.disconnected-grace",
                Placeholder.unparsed("player", player.getName()),
                Placeholder.unparsed("seconds", String.valueOf(rejoinCfg.graceSeconds())));

        UUID playerUuid = player.getUniqueId();
        scheduler.runGlobalDelayed(() -> expireRejoin(playerUuid), Math.max(1L, rejoinCfg.graceSeconds()) * 20L);

        if (connectedPlayerCount() == 0) {
            abortEmptyMatch();
            return;
        }
        if (state == MatchState.ACTIVE) {
            evaluateRoundEndAfterChange();
        }
        refreshHud();
        notifySignUpdate();
    }

    public synchronized boolean rejoinPlayer(@NotNull Player player, @NotNull RejoinSession session) {
        if (state != MatchState.KIT_SELECTION && state != MatchState.ACTIVE && state != MatchState.ROUND_END) {
            return false;
        }
        MatchPlayerState mp = playerStates.get(player.getUniqueId());
        if (mp == null) {
            return false;
        }

        mp.setDisconnected(false);
        pendingSnapshotStore.remove(player.getUniqueId());
        if (session.kitId() != null && kitTracker.getSelectedKitId(player.getUniqueId()).isEmpty()) {
            kitTracker.selectKit(mp.team(), player.getUniqueId(), session.kitId());
        }

        World world = Bukkit.getWorld(arena.worldName());
        if (world == null) {
            return false;
        }

        if (state == MatchState.ACTIVE) {
            mp.setAlive(false);
            SpawnPoint spec = arena.spectatorSpawn();
            Location target = spec != null ? spec.toLocation(world) : player.getLocation();
            watch(player.teleportAsync(target).thenRun(() -> scheduler.runForEntity(player, () -> {
                if (!player.isOnline()) {
                    return;
                }
                spectatorManager.applySpectatorState(player, playerStates.keySet(), true);
                hudManager.attachPlayer(player);
                MessageManager.global().send(player, "match.reconnected-spectator");
            }, null)), "teleporting rejoining spectator in " + arena.id());
        } else if (state == MatchState.KIT_SELECTION) {
            TeamArenaData teamData = arena.teams().get(mp.team());
            Location target = (teamData != null && teamData.spawn() != null)
                    ? teamData.spawn().toLocation(world)
                    : (arena.lobbySpawn() != null ? arena.lobbySpawn().toLocation(world) : player.getLocation());
            watch(player.teleportAsync(target).thenRun(() -> scheduler.runForEntity(player, () -> {
                if (!player.isOnline()) {
                    return;
                }
                spectatorManager.restoreCombatOrLobbyState(player, playerStates.keySet(), GameMode.ADVENTURE);
                resetPlayerVitals(player, GameMode.ADVENTURE);
                hotbarItems.giveKitSelectionHotbar(player);
                hudManager.attachPlayer(player);
                KitSelectorGui.open(player, arena, mp.team(), kitManager, kitTracker, loadoutApplier);
                MessageManager.global().send(player, "match.reconnected-kit");
            }, null)), "teleporting rejoining kit-selection player in " + arena.id());
        } else {
            SpawnPoint spec = arena.spectatorSpawn();
            Location target = spec != null ? spec.toLocation(world) : player.getLocation();
            watch(player.teleportAsync(target).thenRun(() -> scheduler.runForEntity(player, () -> {
                if (!player.isOnline()) {
                    return;
                }
                spectatorManager.applySpectatorState(player, playerStates.keySet(), false);
                hudManager.attachPlayer(player);
                MessageManager.global().send(player, "match.reconnected-waiting");
            }, null)), "teleporting rejoining waiting player in " + arena.id());
        }

        broadcastKey("match.reconnected-broadcast",
                Placeholder.unparsed("player", player.getName()));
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
        broadcastKey("match.disconnected-timeout",
                Placeholder.unparsed("player", mp.name()));

        if (playerStates.isEmpty() || connectedPlayerCount() == 0) {
            abortEmptyMatch();
            return;
        }
        if ((state == MatchState.KIT_SELECTION || state == MatchState.ACTIVE || state == MatchState.ROUND_END)
                && startedWithMultipleTeams
                && activeOrRejoinableTeamsCount() < 2) {
            timedOrbManager.cancelAllForArena(arena.id());
            broadcastKey("match.match-ending-timeout");
            endMatch();
        }
        notifySignUpdate();
    }

    public synchronized void abortAndRestore(@NotNull String reasonMessage) {
        rejoinRegistry.clearArena(arena.id());
        timedOrbManager.cancelAllForArena(arena.id());
        kitTracker.clearAll();
        broadcast(reasonMessage);

        BattleBoxConfig config = configSupplier.get();
        List<UUID> participantsSnapshot = List.copyOf(playerStates.keySet());
        for (UUID uuid : participantsSnapshot) {
            MatchPlayerState mp = playerStates.remove(uuid);
            roster.remove(uuid);
            onPlayerRemoved.accept(uuid);
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                hudManager.detachPlayer(player, config.serverMode());
                if (mp != null && mp.preMatchSnapshot() != null && config.serverMode() == ServerMode.MULTI_ARENA) {
                    safeTeleportToSnapshot(player, mp.preMatchSnapshot(), participantsSnapshot);
                } else if (config.serverMode() == ServerMode.DEDICATED) {
                    World world = Bukkit.getWorld(arena.worldName());
                    SpawnPoint lobby = arena.lobbySpawn();
                    Runnable resetEntity = () -> {
                        if (player.isOnline()) {
                            MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
                            spectatorManager.restoreCombatOrLobbyState(player, participantsSnapshot, GameMode.ADVENTURE);
                            resetPlayerVitals(player, GameMode.ADVENTURE);
                            player.setInvulnerable(false);
                            player.getInventory().clear();
                            player.getInventory().setArmorContents(new ItemStack[4]);
                        }
                    };
                    if (world != null && lobby != null) {
                        MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
                        watch(player.teleportAsync(lobby.toLocation(world))
                                .thenRun(() -> scheduler.runForEntity(player, resetEntity, null)),
                                "teleporting aborted dedicated match player to lobby");
                    } else {
                        scheduler.runForEntity(player, resetEntity, null);
                    }
                }
            } else if (mp != null) {
                storePendingSnapshotIfDisconnected(mp);
            }
        }
        spectatorManager.clearTracking();
        currentRound = 0;
        secondsLeft = 0;
        totalPhaseSeconds = 0;
        startedWithMultipleTeams = false;
        state = MatchState.RESETTING;
        long expectedEpoch = transitionEpoch.incrementAndGet();
        notifySignUpdate();
        watch(resetStrategy.resetArena(arena).thenRun(() -> scheduler.runGlobal(() -> finishAbortReset(expectedEpoch))),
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
        if (mp == null) {
            return;
        }
        KitSelectorGui.open(player, arena, mp.team(), kitManager, kitTracker, loadoutApplier);
    }

    public synchronized void onCenterBlockPlaced(@NotNull BlockPos pos, @NotNull MatchPlayerState placer) {
        if (state != MatchState.ACTIVE) {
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
            hudManager.playCaptureTensionCue(playerStates.values(), placer.team(), owned, centerTracker.totalBlocks());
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
        if (state != MatchState.ACTIVE) {
            return;
        }
        MatchPlayerState victimState = playerStates.get(victim.getUniqueId());
        if (victimState == null || !victimState.isAlive()) {
            return;
        }

        UUID attributedKiller = killerUuid;
        if (attributedKiller == null) {
            attributedKiller = victimState.recentDamager(System.currentTimeMillis());
        }
        if (attributedKiller != null && attributedKiller.equals(victim.getUniqueId())) {
            attributedKiller = null;
        }

        victimState.addDeath();
        creditElimination(victimState, victim.getName(), attributedKiller);

        World world = Bukkit.getWorld(arena.worldName());
        SpawnPoint specSpawn = arena.spectatorSpawn();
        Runnable eliminateOnEntity = () -> {
            if (!victim.isOnline()) {
                return;
            }
            spectatorManager.applySpectatorState(victim, playerStates.keySet(), true);
            victim.playSound(victim.getLocation(), Sound.ENTITY_PLAYER_DEATH, 0.8f, 1.0f);
        };
        if (world != null && specSpawn != null) {
            MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(victim);
            watch(victim.teleportAsync(specSpawn.toLocation(world))
                    .thenRun(() -> scheduler.runForEntity(victim, eliminateOnEntity, null)),
                    "teleporting eliminated player " + victim.getName() + " in " + arena.id());
        } else {
            scheduler.runForEntity(victim, eliminateOnEntity, null);
        }

        refreshHud();
        evaluateRoundEndAfterChange();
    }

    public synchronized void shutdown() {
        transitionEpoch.incrementAndGet();
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        rejoinRegistry.clearArena(arena.id());
        timedOrbManager.cancelAllForArena(arena.id());
        kitTracker.clearAll();
        ServerMode serverMode = configSupplier.get().serverMode();
        List<UUID> participantsSnapshot = List.copyOf(playerStates.keySet());
        for (UUID uuid : participantsSnapshot) {
            MatchPlayerState state = playerStates.remove(uuid);
            onPlayerRemoved.accept(uuid);
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                hudManager.detachPlayer(player, serverMode);
                if (state != null && state.preMatchSnapshot() != null && serverMode == ServerMode.MULTI_ARENA) {
                    MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
                    spectatorManager.restoreCombatOrLobbyState(player, participantsSnapshot, state.preMatchSnapshot().gameMode());
                    state.preMatchSnapshot().restoreTo(player);
                    watch(player.teleportAsync(state.preMatchSnapshot().location()).thenRun(() ->
                            scheduler.runForEntity(player, () -> {
                                if (player.isOnline()) {
                                    MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
                                    player.setInvulnerable(false);
                                }
                            }, null)), "restoring snapshot teleport on shutdown for " + player.getName());
                } else {
                    MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
                    spectatorManager.restoreCombatOrLobbyState(player, participantsSnapshot, GameMode.ADVENTURE);
                }
            }
        }
        spectatorManager.clearTracking();
        hudManager.clearAll();
        roster.clear();
        state = MatchState.WAITING;
        notifySignUpdate();
    }

    private synchronized void onSecondTick() {
        if (playerStates.isEmpty() && state != MatchState.WAITING) {
            state = MatchState.WAITING;
            currentRound = 0;
            secondsLeft = 0;
            timedOrbManager.cancelAllForArena(arena.id());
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
                        hudManager.showTitleAndSound(
                                playerStates.values(),
                                msgs.raw("match.countdown-title").replace("<seconds>", String.valueOf(secondsLeft)),
                                msgs.raw("match.countdown-subtitle"),
                                Sound.BLOCK_NOTE_BLOCK_PLING,
                                1.0f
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
                        hudManager.showTitleAndSound(
                                playerStates.values(),
                                msgs.raw("match.kit-phase-countdown-title").replace("<seconds>", String.valueOf(secondsLeft)),
                                msgs.raw("match.kit-phase-countdown-subtitle"),
                                Sound.BLOCK_NOTE_BLOCK_HAT,
                                1.2f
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
                        state = MatchState.RESETTING;
                        long expectedEpoch = transitionEpoch.get();
                        watch(resetStrategy.resetArena(arena).thenRun(() ->
                                scheduler.runGlobal(() -> startNextRound(expectedEpoch))),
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

        roster.assignFinalTeams(arena.gameMode(), config.rules().teamSize());
        this.startedWithMultipleTeams = roster.activeTeams().size() >= 2;
        for (MatchPlayerState mp : playerStates.values()) {
            TeamColor assigned = roster.teamOf(mp.uuid()).orElse(TeamColor.RED);
            mp.setTeam(assigned);
            mp.resetMatchCounters();
        }
        for (TeamColor color : TeamColor.values()) {
            teamScores.put(color, 0);
        }
        kitTracker.clearAll();

        state = MatchState.RESETTING;
        long expectedEpoch = transitionEpoch.incrementAndGet();
        scheduler.runGlobal(() -> Bukkit.getPluginManager().callEvent(new BattleBoxMatchStartEvent(
                arena,
                playerStates.keySet(),
                arena.gameMode()
        )));
        watch(resetStrategy.captureBaseline(arena).thenRun(() ->
                scheduler.runGlobal(() -> startNextRound(expectedEpoch))),
                "capturing baseline at match start in " + arena.id());
    }

    private synchronized void startNextRound(long expectedEpoch) {
        if (transitionEpoch.get() != expectedEpoch || state != MatchState.RESETTING) {
            return;
        }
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
            if (!mp.isDisconnected()) {
                roundTeams.computeIfAbsent(mp.team(), ignored -> new ArrayList<>()).add(mp.uuid());
            }
        }
        roundTeams.forEach(kitTracker::preAssignDefaultKits);

        sealGates(true);
        watch(resetStrategy.fillCenterNeutral(arena, arena.centerMaterial()),
                "filling 3x3 neutral center at round start in " + arena.id());

        World world = Bukkit.getWorld(arena.worldName());
        for (MatchPlayerState mp : playerStates.values()) {
            if (mp.isDisconnected()) {
                mp.setAlive(false);
                continue;
            }
            Player player = Bukkit.getPlayer(mp.uuid());
            if (player == null || !player.isOnline()) {
                continue;
            }
            TeamArenaData teamData = arena.teams().get(mp.team());
            Runnable prepareKitSelection = () -> {
                if (!player.isOnline()) {
                    return;
                }
                spectatorManager.restoreCombatOrLobbyState(player, playerStates.keySet(), GameMode.ADVENTURE);
                resetPlayerVitals(player, GameMode.ADVENTURE);
                hotbarItems.giveKitSelectionHotbar(player);
                KitSelectorGui.open(player, arena, mp.team(), kitManager, kitTracker, loadoutApplier);
            };
            if (world != null && teamData != null && teamData.spawn() != null) {
                watch(player.teleportAsync(teamData.spawn().toLocation(world))
                        .thenRun(() -> scheduler.runForEntity(player, prepareKitSelection, null)),
                        "teleporting player " + player.getName() + " to round spawn in " + arena.id());
            } else {
                scheduler.runForEntity(player, prepareKitSelection, null);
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

        sealGates(false);

        for (MatchPlayerState mp : playerStates.values()) {
            if (mp.isDisconnected()) {
                mp.setAlive(false);
                continue;
            }
            Player player = Bukkit.getPlayer(mp.uuid());
            if (player == null || !player.isOnline()) {
                continue;
            }
            KitDefinition kit = kitTracker.assignDefaultUnclaimedKit(mp.team(), mp.uuid())
                    .orElse(null);
            scheduler.runForEntity(player, () -> {
                player.closeInventory();
                player.setItemOnCursor(ItemStack.empty());
                spectatorManager.syncVisibilityForAlivePlayer(player, playerStates.keySet());
                resetPlayerVitals(player, GameMode.SURVIVAL);
                if (kit != null) {
                    loadoutApplier.applyLoadout(
                            player,
                            mp.team(),
                            arena.centerMaterial(),
                            kitManager.baseLoadout(),
                            kit
                    );
                }
            }, null);
        }

        Bukkit.getPluginManager().callEvent(new BattleBoxRoundStartEvent(arena, currentRound, totalRounds));

        MessageManager msgs = MessageManager.global();
        String matchup = formatMatchupSummary();
        if (!matchup.isEmpty()) {
            broadcastKey("match.round-active-chat",
                    Placeholder.unparsed("round", String.valueOf(currentRound)),
                    Placeholder.parsed("matchup", matchup));
        }

        hudManager.showTitleAndSound(
                playerStates.values(),
                msgs.raw("match.round-active-title"),
                matchup.isEmpty() ? msgs.raw("match.round-active-subtitle-default") : matchup,
                Sound.ENTITY_ENDER_DRAGON_GROWL,
                1.2f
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
                // Keep active combat running
            }
        }
    }

    private void notifySurvivingTeamToCapture(@NotNull TeamColor survivingTeam) {
        MessageManager msgs = MessageManager.global();
        List<MatchPlayerState> survivors = playerStates.values().stream()
                .filter(mp -> mp.team() == survivingTeam && !mp.isDisconnected())
                .toList();
        if (!survivors.isEmpty()) {
            hudManager.showTitleAndSound(
                    survivors,
                    msgs.raw("match.all-opponents-eliminated-title"),
                    msgs.raw("match.all-opponents-eliminated-subtitle"),
                    Sound.BLOCK_NOTE_BLOCK_CHIME,
                    1.2f
            );
            for (MatchPlayerState survivor : survivors) {
                Player online = Bukkit.getPlayer(survivor.uuid());
                if (online != null && online.isOnline()) {
                    msgs.send(online, "match.all-opponents-eliminated");
                }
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

        timedOrbManager.cancelAllForArena(arena.id());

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

            int teamCount = roster.teamSize(mp.team());
            int bonus = calculator.roundOutcomeBonus(outcome, teamCount);
            if (bonus > 0) {
                mp.addPoints(bonus);
                addTeamScore(mp.team(), bonus);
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

        Bukkit.getPluginManager().callEvent(new BattleBoxRoundEndEvent(
                arena,
                currentRound,
                winningTeam,
                teamOutcomes,
                fullCapture
        ));

        MessageManager msgs = MessageManager.global();
        if (winningTeam != null) {
            String hex = winningTeam.textColor().asHexString();
            String colorTag = "<color:" + hex + ">";
            String winTitle = msgs.raw("match.round-win-title")
                    .replace("<team_color>", colorTag)
                    .replace("</team_color>", "</color>")
                    .replace("<team_upper>", winningTeam.displayName().toUpperCase(java.util.Locale.ROOT));
            String winSubtitle = msgs.raw("match.round-win-subtitle")
                    .replace("<round>", String.valueOf(currentRound))
                    .replace("<total>", String.valueOf(totalRounds));
            hudManager.showTitleAndSound(
                    playerStates.values(),
                    winTitle,
                    winSubtitle,
                    Sound.UI_TOAST_CHALLENGE_COMPLETE,
                    1.1f
            );
            broadcastKey("match.round-win-chat",
                    Placeholder.parsed("team_color", colorTag),
                    Placeholder.unparsed("team", winningTeam.displayName()),
                    Placeholder.unparsed("round", String.valueOf(currentRound)));
        } else {
            hudManager.showTitleAndSound(
                    playerStates.values(),
                    msgs.raw("match.round-draw-title"),
                    msgs.raw("match.round-draw-subtitle"),
                    Sound.BLOCK_NOTE_BLOCK_BASS,
                    1.0f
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

        Bukkit.getPluginManager().callEvent(new BattleBoxMatchEndEvent(arena, winningTeam, finalScores));

        MessageManager msgs = MessageManager.global();
        if (winningTeam != null) {
            String hex = winningTeam.textColor().asHexString();
            String colorTag = "<color:" + hex + ">";
            String vicTitle = msgs.raw("match.match-victory-title")
                    .replace("<team_color>", colorTag)
                    .replace("</team_color>", "</color>")
                    .replace("<team_upper>", winningTeam.displayName().toUpperCase(java.util.Locale.ROOT));
            hudManager.showTitleAndSound(
                    playerStates.values(),
                    vicTitle,
                    msgs.raw("match.match-victory-subtitle"),
                    Sound.UI_TOAST_CHALLENGE_COMPLETE,
                    1.0f
            );
            broadcastKey("match.match-results-header");
            broadcastKey("match.match-results-winner",
                    Placeholder.parsed("team_color", colorTag),
                    Placeholder.unparsed("team", winningTeam.displayName()),
                    Placeholder.unparsed("points", String.valueOf(teamScores.getOrDefault(winningTeam, 0))));
        } else {
            hudManager.showTitleAndSound(
                    playerStates.values(),
                    msgs.raw("match.match-tie-title"),
                    msgs.raw("match.match-tie-subtitle"),
                    Sound.BLOCK_NOTE_BLOCK_CHIME,
                    1.1f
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
        state = MatchState.RESETTING;
        long expectedEpoch = transitionEpoch.incrementAndGet();
        rejoinRegistry.clearArena(arena.id());
        timedOrbManager.cancelAllForArena(arena.id());
        kitTracker.clearAll();
        notifySignUpdate();

        watch(resetStrategy.resetArena(arena).thenRun(() -> scheduler.runGlobal(() -> finishResetOnGlobal(expectedEpoch))),
                "resetting match after completion in " + arena.id());
    }

    private synchronized void finishResetOnGlobal(long expectedEpoch) {
        if (transitionEpoch.get() != expectedEpoch) {
            return;
        }
        BattleBoxConfig config = configSupplier.get();
        List<UUID> participantsSnapshot = List.copyOf(playerStates.keySet());
        if (config.serverMode() == ServerMode.MULTI_ARENA) {
            for (UUID uuid : participantsSnapshot) {
                MatchPlayerState mp = playerStates.remove(uuid);
                roster.remove(uuid);
                onPlayerRemoved.accept(uuid);
                Player player = Bukkit.getPlayer(uuid);
                if (player != null && player.isOnline()) {
                    hudManager.detachPlayer(player, config.serverMode());
                    if (mp != null && mp.preMatchSnapshot() != null) {
                        safeTeleportToSnapshot(player, mp.preMatchSnapshot(), participantsSnapshot);
                    } else {
                        scheduler.runForEntity(player, () -> {
                            if (player.isOnline()) {
                                spectatorManager.restoreCombatOrLobbyState(player, participantsSnapshot, GameMode.ADVENTURE);
                            }
                        }, null);
                    }
                } else if (mp != null) {
                    storePendingSnapshotIfDisconnected(mp);
                }
            }
            spectatorManager.clearTracking();
            hudManager.clearAll();
            state = MatchState.WAITING;
            currentRound = 0;
            startedWithMultipleTeams = false;
            notifySignUpdate();
        } else {
            // DEDICATED mode: prune disconnected players, keep online players for next match cycle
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
            World world = Bukkit.getWorld(arena.worldName());
            SpawnPoint lobby = arena.lobbySpawn();
            for (MatchPlayerState mp : playerStates.values()) {
                mp.resetMatchCounters();
                roster.addUnassigned(mp.uuid());
                mp.setTeam(null);
                Player player = Bukkit.getPlayer(mp.uuid());
                if (player != null && player.isOnline()) {
                    Runnable resetLobbyEntity = () -> {
                        if (!player.isOnline()) {
                            return;
                        }
                        MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
                        spectatorManager.restoreCombatOrLobbyState(player, remainingSnapshot, GameMode.ADVENTURE);
                        resetPlayerVitals(player, GameMode.ADVENTURE);
                        player.setInvulnerable(false);
                        player.getInventory().setArmorContents(new ItemStack[4]);
                        hotbarItems.giveWaitingHotbar(player, null);
                    };
                    if (world != null && lobby != null) {
                        MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
                        watch(player.teleportAsync(lobby.toLocation(world))
                                .thenRun(() -> scheduler.runForEntity(player, resetLobbyEntity, null)),
                                "teleporting dedicated match winner to lobby");
                    } else {
                        scheduler.runForEntity(player, resetLobbyEntity, null);
                    }
                }
            }
            spectatorManager.clearTracking();
            hudManager.clearAll();
            currentRound = 0;
            if (playerStates.size() >= 2) {
                state = MatchState.STARTING;
                secondsLeft = LOBBY_COUNTDOWN_SECONDS;
                totalPhaseSeconds = LOBBY_COUNTDOWN_SECONDS;
            } else {
                state = MatchState.WAITING;
                secondsLeft = 0;
            }
            refreshHud();
            notifySignUpdate();
        }
    }

    private synchronized void finishAbortReset(long expectedEpoch) {
        if (transitionEpoch.get() == expectedEpoch && state == MatchState.RESETTING && playerStates.isEmpty()) {
            state = MatchState.WAITING;
            notifySignUpdate();
        }
    }

    private void sealGates(boolean seal) {
        World world = Bukkit.getWorld(arena.worldName());
        if (world == null) {
            return;
        }
        for (Map.Entry<TeamColor, TeamArenaData> entry : arena.teams().entrySet()) {
            CuboidRegion gate = entry.getValue().gateRegion();
            if (gate == null) {
                continue;
            }
            Material mat = seal ? entry.getKey().glassMaterial() : Material.AIR;
            Map<Long, List<BlockPos>> byChunk = new HashMap<>();
            gate.forEachBlock(pos -> {
                long key = CuboidRegion.packChunkKey(pos.chunkX(), pos.chunkZ());
                byChunk.computeIfAbsent(key, ignored -> new ArrayList<>()).add(pos);
            });
            for (Map.Entry<Long, List<BlockPos>> chunkEntry : byChunk.entrySet()) {
                int cx = CuboidRegion.unpackChunkX(chunkEntry.getKey());
                int cz = CuboidRegion.unpackChunkZ(chunkEntry.getKey());
                List<BlockPos> positions = chunkEntry.getValue();
                scheduler.runAtChunk(world, cx, cz, () -> {
                    for (BlockPos pos : positions) {
                        world.getBlockAt(pos.x(), pos.y(), pos.z()).setType(mat, false);
                    }
                });
            }
        }
    }

    private void refreshHud() {
        Set<UUID> spectatorIds = new HashSet<>();
        for (UUID uuid : playerStates.keySet()) {
            if (spectatorManager.isSpectating(uuid)) {
                spectatorIds.add(uuid);
            }
        }
        hudManager.updateAll(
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

    private void broadcastKey(@NotNull String key, net.kyori.adventure.text.minimessage.tag.resolver.TagResolver... resolvers) {
        MessageManager msgs = MessageManager.global();
        for (UUID uuid : playerStates.keySet()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                msgs.send(player, key, resolvers);
            }
        }
    }

    private void broadcastKeyRaw(@NotNull String key, net.kyori.adventure.text.minimessage.tag.resolver.TagResolver... resolvers) {
        MessageManager msgs = MessageManager.global();
        for (UUID uuid : playerStates.keySet()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                msgs.sendRaw(player, key, resolvers);
            }
        }
    }

    private void broadcast(@NotNull String miniMessage, net.kyori.adventure.text.minimessage.tag.resolver.TagResolver... resolvers) {
        for (UUID uuid : playerStates.keySet()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                SetupMessages.send(player, miniMessage, resolvers);
            }
        }
    }

    private void creditElimination(
            @NotNull MatchPlayerState victimState,
            @NotNull String victimName,
            @Nullable UUID attributedKiller
    ) {
        ScoreCalculator calculator = new ScoreCalculator(configSupplier.get().rules());
        MatchPlayerState killerState = attributedKiller != null ? playerStates.get(attributedKiller) : null;
        String victimColor = "<color:" + victimState.team().textColor().asHexString() + ">";
        if (killerState != null && killerState.team() != victimState.team()) {
            int killPts = calculator.killPoints(1);
            killerState.addKill(killPts);
            addTeamScore(killerState.team(), killPts);
            String killerColor = "<color:" + killerState.team().textColor().asHexString() + ">";
            broadcastKey("match.elimination-killed",
                    Placeholder.parsed("victim_color", victimColor),
                    Placeholder.unparsed("victim", victimName),
                    Placeholder.parsed("killer_color", killerColor),
                    Placeholder.unparsed("killer", killerState.name()),
                    Placeholder.unparsed("points", String.valueOf(killPts)));

            Player killerPlayer = Bukkit.getPlayer(killerState.uuid());
            if (killerPlayer != null && killerPlayer.isOnline()) {
                scheduler.runForEntity(killerPlayer, () -> {
                    if (killerPlayer.isOnline()) {
                        killerPlayer.playSound(killerPlayer.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.25f);
                        killerPlayer.sendActionBar(MessageManager.global().formatRaw(
                                "match.kill-actionbar",
                                Placeholder.unparsed("points", String.valueOf(killPts)),
                                Placeholder.unparsed("victim", victimName)
                        ));
                    }
                }, null);
            }
        } else {
            broadcastKey("match.elimination-generic",
                    Placeholder.parsed("victim_color", victimColor),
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
        spectatorManager.clearTracking();
        hudManager.clearAll();
        roster.clear();
        kitTracker.clearAll();
        currentRound = 0;
        secondsLeft = 0;
        totalPhaseSeconds = 0;
        startedWithMultipleTeams = false;
        timedOrbManager.cancelAllForArena(arena.id());
        if (previousState != MatchState.WAITING && previousState != MatchState.STARTING) {
            state = MatchState.RESETTING;
            notifySignUpdate();
            watch(resetStrategy.resetArena(arena).thenRun(() ->
                    scheduler.runGlobal(() -> finishAbortReset(expectedEpoch))),
                    "resetting empty match arena " + arena.id());
        } else {
            state = MatchState.WAITING;
            notifySignUpdate();
        }
    }

    private void storePendingSnapshotIfDisconnected(@NotNull MatchPlayerState mp) {
        if (mp.isDisconnected()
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

    private static int resolveRoundCount(@NotNull ArenaDefinition arena, @NotNull BattleBoxConfig config) {
        int configured = Math.max(1, config.rules().rounds());
        if (arena.gameMode() == GameModeType.STANDALONE_4V4
                && config.gameMode() == GameModeType.ROUND_ROBIN_4X4
                && configured == 3) {
            return 1;
        }
        return configured;
    }

    private void safeTeleportToSnapshot(
            @NotNull Player player,
            @NotNull MatchPlayerState.PlayerSnapshot snapshot,
            @NotNull Collection<UUID> participantsSnapshot
    ) {
        MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
        watch(player.teleportAsync(snapshot.location()).thenRun(() -> scheduler.runForEntity(player, () -> {
            if (!player.isOnline()) {
                return;
            }
            MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
            spectatorManager.restoreCombatOrLobbyState(player, participantsSnapshot, snapshot.gameMode());
            snapshot.restoreTo(player);
        }, null)), "restoring snapshot teleport for " + player.getName());
    }

    private static <T> @NotNull java.util.concurrent.CompletableFuture<T> watch(
            @NotNull java.util.concurrent.CompletableFuture<T> future,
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

    private static void resetPlayerVitals(@NotNull Player player, @NotNull GameMode mode) {
        player.setGameMode(mode);
        AttributeInstance maxAttr = player.getAttribute(Attribute.MAX_HEALTH);
        double maxHealth = maxAttr != null ? maxAttr.getValue() : 20.0;
        player.setHealth(maxHealth);
        player.setFoodLevel(20);
        player.setSaturation(20.0f);
        player.setFallDistance(0.0f);
        player.setFireTicks(0);
        player.setVelocity(new org.bukkit.util.Vector(0.0, 0.0, 0.0));
        player.setNoDamageTicks(10);
        player.getActivePotionEffects().forEach(effect -> player.removePotionEffect(effect.getType()));
    }
}
