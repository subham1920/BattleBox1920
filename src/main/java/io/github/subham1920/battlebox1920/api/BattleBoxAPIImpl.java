package io.github.subham1920.battlebox1920.api;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.arena.reset.ArenaResetStrategy;
import io.github.subham1920.battlebox1920.game.BattleBoxMatch;
import io.github.subham1920.battlebox1920.game.MatchManager;
import io.github.subham1920.battlebox1920.item.CustomItemDefinition;
import io.github.subham1920.battlebox1920.item.CustomItemRegistry;
import io.github.subham1920.battlebox1920.kit.KitDefinition;
import io.github.subham1920.battlebox1920.kit.KitManager;
import io.github.subham1920.battlebox1920.storage.LeaderboardCache;
import io.github.subham1920.battlebox1920.storage.StatsRepository;
import io.github.subham1920.battlebox1920.storage.StorageManager;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Default runtime implementation of {@link BattleBoxAPI}.
 */
public final class BattleBoxAPIImpl implements BattleBoxAPI {

    private final ArenaManager arenaManager;
    private final MatchManager matchManager;
    private final Supplier<StorageManager> storageManagerSupplier;
    private final KitManager kitManager;
    private final CustomItemRegistry itemRegistry;
    private final ConcurrentHashMap<String, ArenaResetStrategy> resetStrategies = new ConcurrentHashMap<>();

    public BattleBoxAPIImpl(
            @NotNull ArenaManager arenaManager,
            @NotNull MatchManager matchManager,
            @NotNull Supplier<StorageManager> storageManagerSupplier,
            @NotNull KitManager kitManager,
            @NotNull CustomItemRegistry itemRegistry,
            @NotNull ArenaResetStrategy defaultResetStrategy
    ) {
        this.arenaManager = Objects.requireNonNull(arenaManager, "arenaManager");
        this.matchManager = Objects.requireNonNull(matchManager, "matchManager");
        this.storageManagerSupplier = Objects.requireNonNull(storageManagerSupplier, "storageManagerSupplier");
        this.kitManager = Objects.requireNonNull(kitManager, "kitManager");
        this.itemRegistry = Objects.requireNonNull(itemRegistry, "itemRegistry");
        registerArenaResetStrategy(defaultResetStrategy.id(), defaultResetStrategy);
    }

    @Override
    public @NotNull Optional<ArenaDefinition> getArena(@NotNull String id) {
        return arenaManager.find(Objects.requireNonNull(id, "id"));
    }

    @Override
    public @NotNull Collection<ArenaDefinition> getArenas() {
        return arenaManager.all();
    }

    @Override
    public @NotNull Optional<BattleBoxMatch> getPlayerMatch(@NotNull UUID playerId) {
        return matchManager.matchForPlayer(Objects.requireNonNull(playerId, "playerId"));
    }

    @Override
    public @NotNull StatsRepository getStatsRepository() {
        return storageManagerSupplier.get().getRepository();
    }

    @Override
    public @NotNull LeaderboardCache getLeaderboardCache() {
        return storageManagerSupplier.get().getLeaderboardCache();
    }

    @Override
    public @NotNull Optional<KitDefinition> getKit(@NotNull String id) {
        return kitManager.findKit(Objects.requireNonNull(id, "id"));
    }

    @Override
    public void registerCustomItem(@NotNull CustomItemDefinition definition) {
        itemRegistry.register(definition);
    }

    @Override
    public void registerArenaResetStrategy(@NotNull String name, @NotNull ArenaResetStrategy strategy) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(strategy, "strategy");
        resetStrategies.put(name.trim().toUpperCase(Locale.ROOT), strategy);
    }

    @Override
    public @NotNull Optional<ArenaResetStrategy> getArenaResetStrategy(@NotNull String name) {
        Objects.requireNonNull(name, "name");
        return Optional.ofNullable(resetStrategies.get(name.trim().toUpperCase(Locale.ROOT)));
    }
}
