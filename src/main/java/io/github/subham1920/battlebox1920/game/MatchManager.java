package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.arena.reset.ArenaResetStrategy;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.config.MessageManager;
import io.github.subham1920.battlebox1920.config.ScoreboardConfig;
import io.github.subham1920.battlebox1920.config.ServerMode;
import io.github.subham1920.battlebox1920.config.TabConfig;
import io.github.subham1920.battlebox1920.core.ErrorLogger;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.item.CombatContext;
import io.github.subham1920.battlebox1920.item.CustomItemRegistry;
import io.github.subham1920.battlebox1920.item.TargetFilter;
import io.github.subham1920.battlebox1920.item.TimedOrbManager;
import io.github.subham1920.battlebox1920.kit.KitLoadoutApplier;
import io.github.subham1920.battlebox1920.kit.KitManager;
import io.github.subham1920.battlebox1920.kit.KitSelectorGui;
import io.github.subham1920.battlebox1920.storage.StatsRepository;
import io.github.subham1920.battlebox1920.ui.MatchHotbarItems;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Coordinates active {@link BattleBoxMatch} instances across arenas and implements {@link CombatContext}.
 */
public final class MatchManager implements CombatContext {

    private final Plugin plugin;
    private final ArenaManager arenaManager;
    private final FoliaScheduler scheduler;
    private final Supplier<BattleBoxConfig> configSupplier;
    private final Supplier<ScoreboardConfig> scoreboardConfigSupplier;
    private final Supplier<TabConfig> tabConfigSupplier;
    private final ArenaResetStrategy resetStrategy;
    private final TimedOrbManager timedOrbManager;
    private final CustomItemRegistry itemRegistry;
    private final KitManager kitManager;
    private final KitLoadoutApplier loadoutApplier;
    private final Supplier<StatsRepository> statsRepositorySupplier;
    private final MatchHotbarItems hotbarItems;
    private final Predicate<UUID> inSetupCheck;
    private final Logger logger;

    private final ConcurrentHashMap<String, BattleBoxMatch> matchesByArena = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, BattleBoxMatch> matchByPlayer = new ConcurrentHashMap<>();
    private final RejoinRegistry rejoinRegistry = new RejoinRegistry();
    private final PendingSnapshotStore<MatchPlayerState.PlayerSnapshot> pendingSnapshotRestores = new PendingSnapshotStore<>();
    private volatile Consumer<String> arenaStatusListener = arenaId -> { };

    public MatchManager(
            @NotNull Plugin plugin,
            @NotNull ArenaManager arenaManager,
            @NotNull FoliaScheduler scheduler,
            @NotNull Supplier<BattleBoxConfig> configSupplier,
            @NotNull Supplier<ScoreboardConfig> scoreboardConfigSupplier,
            @NotNull Supplier<TabConfig> tabConfigSupplier,
            @NotNull ArenaResetStrategy resetStrategy,
            @NotNull TimedOrbManager timedOrbManager,
            @NotNull CustomItemRegistry itemRegistry,
            @NotNull KitManager kitManager,
            @NotNull KitLoadoutApplier loadoutApplier,
            @NotNull Supplier<StatsRepository> statsRepositorySupplier,
            @NotNull MatchHotbarItems hotbarItems,
            @NotNull Predicate<UUID> inSetupCheck,
            @NotNull Logger logger
    ) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.arenaManager = Objects.requireNonNull(arenaManager, "arenaManager");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.configSupplier = Objects.requireNonNull(configSupplier, "configSupplier");
        this.scoreboardConfigSupplier = Objects.requireNonNull(scoreboardConfigSupplier, "scoreboardConfigSupplier");
        this.tabConfigSupplier = Objects.requireNonNull(tabConfigSupplier, "tabConfigSupplier");
        this.resetStrategy = Objects.requireNonNull(resetStrategy, "resetStrategy");
        this.timedOrbManager = Objects.requireNonNull(timedOrbManager, "timedOrbManager");
        this.itemRegistry = Objects.requireNonNull(itemRegistry, "itemRegistry");
        this.kitManager = Objects.requireNonNull(kitManager, "kitManager");
        this.loadoutApplier = Objects.requireNonNull(loadoutApplier, "loadoutApplier");
        this.statsRepositorySupplier = Objects.requireNonNull(statsRepositorySupplier, "statsRepositorySupplier");
        this.hotbarItems = Objects.requireNonNull(hotbarItems, "hotbarItems");
        this.inSetupCheck = Objects.requireNonNull(inSetupCheck, "inSetupCheck");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    public void setArenaStatusListener(@NotNull Consumer<String> arenaStatusListener) {
        this.arenaStatusListener = Objects.requireNonNull(arenaStatusListener, "arenaStatusListener");
    }

    public @NotNull Supplier<BattleBoxConfig> configSupplier() {
        return configSupplier;
    }

    public boolean hasRejoinSession(@NotNull UUID playerId) {
        return rejoinRegistry.peekValid(playerId).isPresent();
    }

    public boolean isArenaRunningMatch(@NotNull String arenaId) {
        BattleBoxMatch match = matchesByArena.get(arenaId);
        return match != null && match.isRunningMatch();
    }

    public boolean abortMatch(@NotNull String arenaId, @NotNull String reasonMessage) {
        BattleBoxMatch match = matchesByArena.get(arenaId);
        if (match == null || (!match.isRunningMatch() && match.playerCount() == 0)) {
            return false;
        }
        match.abortAndRestore(reasonMessage);
        return true;
    }

    public boolean isInMatch(@NotNull UUID playerId) {
        return matchByPlayer.containsKey(Objects.requireNonNull(playerId, "playerId"));
    }

    public @NotNull Optional<BattleBoxMatch> matchForPlayer(@NotNull UUID playerId) {
        return Optional.ofNullable(matchByPlayer.get(playerId));
    }

    public @NotNull Optional<BattleBoxMatch> matchForArena(@NotNull String arenaId) {
        return Optional.ofNullable(matchesByArena.get(arenaId));
    }

    public boolean joinArena(@NotNull Player player, @Nullable String arenaId) {
        return joinArenaInternal(player, arenaId, null);
    }

    public boolean joinBestArena(@NotNull Player player, @Nullable GameModeType modeFilter) {
        return joinArenaInternal(player, null, modeFilter);
    }

    private boolean joinArenaInternal(
            @NotNull Player player,
            @Nullable String arenaId,
            @Nullable GameModeType modeFilter
    ) {
        MessageManager msgs = MessageManager.global();
        if (inSetupCheck.test(player.getUniqueId())) {
            msgs.send(player, "match.exit-setup-first");
            return false;
        }
        if (matchByPlayer.containsKey(player.getUniqueId())) {
            msgs.send(player, "match.already-in-match");
            return false;
        }

        ArenaDefinition targetArena;
        if (arenaId != null && !arenaId.isBlank()) {
            targetArena = arenaManager.find(arenaId).orElse(null);
            if (targetArena == null || !targetArena.isReadyAndEnabled()) {
                msgs.send(player, "match.arena-unavailable", Placeholder.unparsed("id", arenaId));
                return false;
            }
        } else {
            targetArena = findBestAvailableArena(modeFilter).orElse(null);
            if (targetArena == null) {
                if (modeFilter != null) {
                    msgs.send(player, "match.no-mode-arenas-available",
                            Placeholder.unparsed("mode", modeFilter == GameModeType.STANDALONE_4V4 ? "4v4" : "4x4"));
                } else {
                    msgs.send(player, "match.no-arenas-available");
                }
                return false;
            }
        }

        BattleBoxMatch match = getOrCreateMatch(targetArena);
        if (!match.joinPlayer(player)) {
            msgs.send(player, "match.arena-full-or-running",
                    Placeholder.unparsed("id", targetArena.id()));
            return false;
        }
        matchByPlayer.put(player.getUniqueId(), match);
        return true;
    }

    public boolean leaveMatch(@NotNull Player player) {
        rejoinRegistry.clearPlayer(player.getUniqueId());
        BattleBoxMatch match = matchByPlayer.remove(player.getUniqueId());
        if (match == null) {
            MessageManager.global().send(player, "match.not-in-match");
            return false;
        }
        match.leavePlayer(player, false);
        return true;
    }

    public boolean rejoinMatch(@NotNull Player player, boolean auto) {
        BattleBoxConfig cfg = configSupplier.get();
        MessageManager msgs = MessageManager.global();
        if (!cfg.rejoin().enabled()) {
            if (!auto) {
                msgs.send(player, "match.rejoin-disabled");
            }
            return false;
        }
        if (inSetupCheck.test(player.getUniqueId())) {
            if (!auto) {
                msgs.send(player, "match.exit-setup-first");
            }
            return false;
        }
        if (matchByPlayer.containsKey(player.getUniqueId())) {
            if (!auto) {
                msgs.send(player, "match.rejoin-already-in-match");
            }
            return false;
        }
        RejoinSession session = rejoinRegistry.peekValid(player.getUniqueId()).orElse(null);
        if (session == null) {
            restorePendingSnapshotIfAny(player);
            if (!auto) {
                msgs.send(player, "match.rejoin-none");
            }
            return false;
        }
        BattleBoxMatch match = matchesByArena.get(session.arenaId());
        if (match == null || !match.isRejoinWindowOpen() || !match.rejoinPlayer(player, session)) {
            rejoinRegistry.consumeIfMatches(player.getUniqueId(), session);
            restorePendingSnapshotIfAny(player);
            msgs.send(player, "match.rejoin-already-ended");
            return false;
        }
        rejoinRegistry.consumeIfMatches(player.getUniqueId(), session);
        matchByPlayer.put(player.getUniqueId(), match);
        return true;
    }

    public void handleJoin(@NotNull Player player) {
        BattleBoxConfig cfg = configSupplier.get();
        if (cfg.rejoin().enabled() && rejoinRegistry.peekValid(player.getUniqueId()).isPresent()) {
            if (cfg.rejoin().autoRejoinOnConnect()) {
                scheduler.runForEntityDelayed(player, () -> {
                    if (!player.isOnline() || matchByPlayer.containsKey(player.getUniqueId())) {
                        return;
                    }
                    boolean rejoined = rejoinMatch(player, true);
                    if (!rejoined && configSupplier.get().serverMode() == ServerMode.DEDICATED
                            && !matchByPlayer.containsKey(player.getUniqueId())) {
                        joinArena(player, null);
                    }
                }, null, 5L);
                return;
            }
            RejoinSession pendingSession = rejoinRegistry.peekValid(player.getUniqueId()).orElse(null);
            scheduler.runForEntityDelayed(player, () -> {
                if (!player.isOnline() || matchByPlayer.containsKey(player.getUniqueId())) {
                    return;
                }
                boolean stillRejoinable = false;
                if (pendingSession != null && rejoinRegistry.peekValid(player.getUniqueId()).isPresent()) {
                    BattleBoxMatch match = matchesByArena.get(pendingSession.arenaId());
                    if (match != null && match.isRejoinWindowOpen()
                            && match.parkReconnectingPlayerOutsideArena(player.getUniqueId())) {
                        stillRejoinable = true;
                    }
                }
                if (stillRejoinable && rejoinRegistry.peekValid(player.getUniqueId()).isPresent()) {
                    MessageManager.global().send(player, "match.rejoin-prompt");
                    return;
                }
                if (pendingSession != null) {
                    rejoinRegistry.consumeIfMatches(player.getUniqueId(), pendingSession);
                }
                restorePendingSnapshotIfAny(player);
                if (configSupplier.get().serverMode() == ServerMode.DEDICATED
                        && !matchByPlayer.containsKey(player.getUniqueId())) {
                    joinArena(player, null);
                }
            }, null, 10L);
            if (cfg.serverMode() == ServerMode.DEDICATED) {
                return;
            }
        } else {
            restorePendingSnapshotIfAny(player);
        }
        if (cfg.serverMode() != ServerMode.DEDICATED) {
            return;
        }
        scheduler.runForEntityDelayed(player, () -> {
            if (player.isOnline() && !matchByPlayer.containsKey(player.getUniqueId())) {
                joinArena(player, null);
            }
        }, null, 5L);
    }

    private void restorePendingSnapshotIfAny(@NotNull Player player) {
        MatchPlayerState.PlayerSnapshot pending = pendingSnapshotRestores.consume(player.getUniqueId());
        if (pending != null) {
            scheduler.runForEntityDelayed(player, () -> {
                if (!player.isOnline()) {
                    return;
                }
                MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
                new ErrorLogger(logger).handleFuture(
                        player.teleportAsync(pending.location()).thenRun(() -> scheduler.runForEntity(player, () -> {
                            if (player.isOnline()) {
                                pending.restoreTo(player);
                                MessageManager.global().send(player, "match.snapshot-restored");
                            }
                        }, null)),
                        "restoring expired-rejoin snapshot for " + player.getName()
                );
            }, null, 5L);
        }
    }

    public void handleQuit(@NotNull Player player) {
        KitSelectorGui.clearPlayerState(player.getUniqueId());
        BattleBoxMatch match = matchByPlayer.get(player.getUniqueId());
        if (match != null) {
            match.handleUnexpectedDisconnect(player);
        }
    }

    public void shutdownAll() {
        for (BattleBoxMatch match : List.copyOf(matchesByArena.values())) {
            try {
                match.shutdown();
            } catch (Throwable t) {
                new ErrorLogger(logger).log("shutting down match for arena " + match.arena().id(), t);
            }
        }
        matchesByArena.clear();
        matchByPlayer.clear();
        rejoinRegistry.clearAll();
        pendingSnapshotRestores.clear();
        KitSelectorGui.clearAllCooldowns();
    }

    @Override
    public boolean isSpectating(@NotNull UUID playerUuid) {
        BattleBoxMatch match = matchByPlayer.get(playerUuid);
        return match != null && match.isSpectating(playerUuid);
    }

    @Override
    public boolean isArenaCombatActive(@Nullable String arenaId) {
        if (arenaId == null || arenaId.isBlank()) {
            return true;
        }
        BattleBoxMatch match = matchesByArena.get(arenaId);
        if (match == null || !match.isRunningMatch()) {
            return true;
        }
        return match.state() == MatchState.ACTIVE;
    }

    @Override
    public boolean canUseCustomItems(@NotNull Player player) {
        if (player.getGameMode() == GameMode.SPECTATOR) {
            return false;
        }
        BattleBoxMatch match = matchByPlayer.get(player.getUniqueId());
        if (match == null) {
            return true;
        }
        if (match.state() != MatchState.ACTIVE || match.isSpectating(player.getUniqueId())) {
            return false;
        }
        return match.playerState(player.getUniqueId()).map(MatchPlayerState::isAlive).orElse(false);
    }

    @Override
    public boolean canAffect(@Nullable UUID sourceUuid, @NotNull Entity target, @NotNull TargetFilter filter) {
        if (target instanceof Player player) {
            BattleBoxMatch targetMatch = matchByPlayer.get(player.getUniqueId());
            if (targetMatch != null) {
                if (targetMatch.state() != MatchState.ACTIVE || targetMatch.isSpectating(player.getUniqueId())) {
                    return false;
                }
                if (!targetMatch.playerState(player.getUniqueId()).map(MatchPlayerState::isAlive).orElse(false)) {
                    return false;
                }
            }
        }
        return CombatContext.super.canAffect(sourceUuid, target, filter);
    }

    @Override
    public void recordDamage(@NotNull UUID targetUuid, @Nullable UUID attackerUuid) {
        if (attackerUuid == null || targetUuid.equals(attackerUuid)) {
            return;
        }
        BattleBoxMatch match = matchByPlayer.get(targetUuid);
        if (match == null || match.state() != MatchState.ACTIVE) {
            return;
        }
        match.playerState(targetUuid).ifPresent(state -> state.recordDamageFrom(attackerUuid, System.currentTimeMillis()));
    }

    @Override
    public boolean areTeammates(@NotNull UUID first, @NotNull UUID second) {
        if (first.equals(second)) {
            return true;
        }
        BattleBoxMatch m1 = matchByPlayer.get(first);
        BattleBoxMatch m2 = matchByPlayer.get(second);
        return m1 != null && m1 == m2 && m1.areTeammates(first, second);
    }

    /**
     * Evicts idle ({@code WAITING} with zero players) cached matches whose arena definition was
     * edited or deleted so the next join binds to the latest {@link ArenaDefinition}.
     */
    public void invalidateArena(@org.jetbrains.annotations.Nullable String arenaId) {
        if (arenaId == null) {
            for (String key : List.copyOf(matchesByArena.keySet())) {
                invalidateArena(key);
            }
            return;
        }
        BattleBoxMatch existing = matchesByArena.get(arenaId);
        if (existing == null || existing.isRunningMatch() || existing.playerCount() > 0) {
            return;
        }
        ArenaDefinition latest = arenaManager.find(arenaId).orElse(null);
        if (latest == null || !existing.arena().equals(latest)) {
            if (matchesByArena.remove(arenaId, existing)) {
                existing.shutdown();
            }
        }
    }

    @Override
    public @Nullable String activeArenaId(@NotNull Location location) {
        if (location.getWorld() == null) {
            return null;
        }
        String fallbackIdle = null;
        for (BattleBoxMatch match : matchesByArena.values()) {
            ArenaDefinition arena = match.arena();
            if (!match.isRunningMatch() && arenaManager.find(arena.id()).isEmpty()) {
                continue;
            }
            if (arena.containsLocation(location)) {
                if (match.isRunningMatch()) {
                    return arena.id();
                }
                if (fallbackIdle == null) {
                    fallbackIdle = arena.id();
                }
            }
        }
        return fallbackIdle;
    }

    private @NotNull BattleBoxMatch getOrCreateMatch(@NotNull ArenaDefinition arena) {
        return matchesByArena.compute(arena.id(), (ignored, existing) -> {
            if (existing != null) {
                if (existing.isRunningMatch() || existing.playerCount() > 0 || existing.arena().equals(arena)) {
                    return existing;
                }
            }
            return new BattleBoxMatch(
                    plugin,
                    arena,
                    scheduler,
                    configSupplier,
                    scoreboardConfigSupplier,
                    tabConfigSupplier,
                    resetStrategy,
                    timedOrbManager,
                    itemRegistry,
                    kitManager,
                    loadoutApplier,
                    statsRepositorySupplier.get(),
                    hotbarItems,
                    rejoinRegistry,
                    pendingSnapshotRestores,
                    logger,
                    matchByPlayer::remove,
                    arenaId -> arenaStatusListener.accept(arenaId)
            );
        });
    }

    private @NotNull Optional<ArenaDefinition> findBestAvailableArena(@Nullable GameModeType modeFilter) {
        List<ArenaDefinition> ready = arenaManager.readyArenas();
        if (ready.isEmpty()) {
            return Optional.empty();
        }
        return ready.stream()
                .filter(arena -> modeFilter == null || arena.gameMode() == modeFilter)
                .filter(arena -> {
                    BattleBoxMatch existing = matchesByArena.get(arena.id());
                    return existing == null || existing.canJoin();
                })
                .max(Comparator.comparingInt(arena -> {
                    BattleBoxMatch existing = matchesByArena.get(arena.id());
                    return existing != null ? existing.playerCount() : 0;
                }));
    }
}
