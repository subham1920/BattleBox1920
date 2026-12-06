package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.arena.reset.ArenaResetStrategy;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.config.ServerMode;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.item.CombatContext;
import io.github.subham1920.battlebox1920.item.CustomItemRegistry;
import io.github.subham1920.battlebox1920.item.TimedOrbManager;
import io.github.subham1920.battlebox1920.kit.KitLoadoutApplier;
import io.github.subham1920.battlebox1920.kit.KitManager;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import io.github.subham1920.battlebox1920.storage.StatsRepository;
import io.github.subham1920.battlebox1920.ui.MatchHotbarItems;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Coordinates active {@link BattleBoxMatch} instances across arenas and implements {@link CombatContext}.
 */
public final class MatchManager implements CombatContext {

    private final ArenaManager arenaManager;
    private final FoliaScheduler scheduler;
    private final Supplier<BattleBoxConfig> configSupplier;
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

    public MatchManager(
            @NotNull ArenaManager arenaManager,
            @NotNull FoliaScheduler scheduler,
            @NotNull Supplier<BattleBoxConfig> configSupplier,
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
        this.arenaManager = Objects.requireNonNull(arenaManager, "arenaManager");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.configSupplier = Objects.requireNonNull(configSupplier, "configSupplier");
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

    public @NotNull Optional<BattleBoxMatch> matchForPlayer(@NotNull UUID playerId) {
        return Optional.ofNullable(matchByPlayer.get(playerId));
    }

    public @NotNull Optional<BattleBoxMatch> matchForArena(@NotNull String arenaId) {
        return Optional.ofNullable(matchesByArena.get(arenaId));
    }

    public boolean joinArena(@NotNull Player player, @Nullable String arenaId) {
        if (inSetupCheck.test(player.getUniqueId())) {
            SetupMessages.send(player, "<red>Exit setup mode first with <white>/bb setup exit</white>.</red>");
            return false;
        }
        if (matchByPlayer.containsKey(player.getUniqueId())) {
            SetupMessages.send(player, "<red>You are already in a match! Use <white>/bb leave</white> first.</red>");
            return false;
        }

        ArenaDefinition targetArena;
        if (arenaId != null && !arenaId.isBlank()) {
            targetArena = arenaManager.find(arenaId).orElse(null);
            if (targetArena == null || !targetArena.isReadyAndEnabled()) {
                SetupMessages.send(player, "<red>Arena <yellow><id></yellow> is not available.</red>",
                        Placeholder.unparsed("id", arenaId));
                return false;
            }
        } else {
            targetArena = findBestAvailableArena().orElse(null);
            if (targetArena == null) {
                SetupMessages.send(player, "<red>No enabled Battle Box arenas are available right now.</red>");
                return false;
            }
        }

        BattleBoxMatch match = getOrCreateMatch(targetArena);
        if (!match.joinPlayer(player)) {
            SetupMessages.send(player, "<red>Could not join arena <yellow><id></yellow> (full or already in progress).</red>",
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
            SetupMessages.send(player, "<red>You are not currently in a match.</red>");
            return false;
        }
        match.leavePlayer(player, false);
        return true;
    }

    public boolean rejoinMatch(@NotNull Player player, boolean auto) {
        BattleBoxConfig cfg = configSupplier.get();
        if (!cfg.rejoin().enabled()) {
            if (!auto) {
                SetupMessages.send(player, "<red>Match rejoin is currently disabled.</red>");
            }
            return false;
        }
        if (inSetupCheck.test(player.getUniqueId())) {
            if (!auto) {
                SetupMessages.send(player, "<red>Exit setup mode first with <white>/bb setup exit</white>.</red>");
            }
            return false;
        }
        if (matchByPlayer.containsKey(player.getUniqueId())) {
            if (!auto) {
                SetupMessages.send(player, "<red>You are already in a match.</red>");
            }
            return false;
        }
        RejoinSession session = rejoinRegistry.consumeValid(player.getUniqueId()).orElse(null);
        if (session == null) {
            if (!auto) {
                SetupMessages.send(player, "<red>You have no active match to rejoin (or your grace period expired).</red>");
            }
            return false;
        }
        BattleBoxMatch match = matchesByArena.get(session.arenaId());
        if (match == null || !match.rejoinPlayer(player, session)) {
            SetupMessages.send(player, "<yellow>The match you disconnected from has already ended.</yellow>");
            return false;
        }
        matchByPlayer.put(player.getUniqueId(), match);
        return true;
    }

    public void handleJoin(@NotNull Player player) {
        BattleBoxConfig cfg = configSupplier.get();
        if (cfg.rejoin().enabled() && rejoinRegistry.peekValid(player.getUniqueId()).isPresent()) {
            if (cfg.rejoin().autoRejoinOnConnect()) {
                scheduler.runForEntityDelayed(player, () -> {
                    if (player.isOnline() && !matchByPlayer.containsKey(player.getUniqueId())) {
                        rejoinMatch(player, true);
                    }
                }, null, 5L);
                return;
            }
            scheduler.runForEntityDelayed(player, () -> {
                if (player.isOnline() && rejoinRegistry.peekValid(player.getUniqueId()).isPresent()) {
                    SetupMessages.send(player, "<yellow>You have an active Battle Box match! Run <white>/bb rejoin</white> to return.</yellow>");
                }
            }, null, 10L);
            if (cfg.serverMode() == ServerMode.DEDICATED) {
                return;
            }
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

    public void handleQuit(@NotNull Player player) {
        BattleBoxMatch match = matchByPlayer.get(player.getUniqueId());
        if (match != null) {
            match.handleUnexpectedDisconnect(player);
        }
    }

    public void shutdownAll() {
        for (BattleBoxMatch match : List.copyOf(matchesByArena.values())) {
            match.shutdown();
        }
        matchesByArena.clear();
        matchByPlayer.clear();
        rejoinRegistry.clearAll();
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

    @Override
    public @Nullable String activeArenaId(@NotNull Location location) {
        if (location.getWorld() == null) {
            return null;
        }
        String worldName = location.getWorld().getName();
        for (BattleBoxMatch match : matchesByArena.values()) {
            ArenaDefinition arena = match.arena();
            if (!arena.worldName().equals(worldName)) {
                continue;
            }
            if (arena.arenaBounds() == null || arena.arenaBounds().contains(location)) {
                return arena.id();
            }
        }
        return null;
    }

    private @NotNull BattleBoxMatch getOrCreateMatch(@NotNull ArenaDefinition arena) {
        return matchesByArena.computeIfAbsent(arena.id(), ignored -> new BattleBoxMatch(
                arena,
                scheduler,
                configSupplier,
                resetStrategy,
                timedOrbManager,
                itemRegistry,
                kitManager,
                loadoutApplier,
                statsRepositorySupplier.get(),
                hotbarItems,
                rejoinRegistry,
                logger,
                matchByPlayer::remove
        ));
    }

    private @NotNull Optional<ArenaDefinition> findBestAvailableArena() {
        List<ArenaDefinition> ready = arenaManager.readyArenas();
        if (ready.isEmpty()) {
            return Optional.empty();
        }
        return ready.stream()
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
