package io.github.subham1920.battlebox1920.integration;

import io.github.subham1920.battlebox1920.api.event.BattleBoxMatchEndEvent;
import io.github.subham1920.battlebox1920.api.event.BattleBoxRoundEndEvent;
import io.github.subham1920.battlebox1920.core.ErrorLogger;
import io.github.subham1920.battlebox1920.storage.PlayerStats;
import io.github.subham1920.battlebox1920.storage.StatsRepository;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Non-blocking per-player stats cache kept warm on join, round end, and match end
 * so PlaceholderAPI expansion requests never block the server thread.
 */
public final class PlayerStatsCache implements Listener {

    private final Supplier<StatsRepository> statsRepositorySupplier;
    private final ConcurrentHashMap<UUID, PlayerStats> cache = new ConcurrentHashMap<>();

    public PlayerStatsCache(@NotNull Supplier<StatsRepository> statsRepositorySupplier) {
        this.statsRepositorySupplier = Objects.requireNonNull(statsRepositorySupplier, "statsRepositorySupplier");
    }

    public @Nullable PlayerStats getCached(@NotNull UUID uuid) {
        return cache.get(Objects.requireNonNull(uuid, "uuid"));
    }

    public void put(@NotNull PlayerStats stats) {
        Objects.requireNonNull(stats, "stats");
        cache.put(stats.uuid(), stats);
    }

    public void refreshAsync(@NotNull UUID uuid, @NotNull String name) {
        ErrorLogger.global().handleFuture(
                statsRepositorySupplier.get().loadOrCreate(uuid, name).thenAccept(stats -> {
                    if (stats != null) {
                        cache.put(uuid, stats);
                    }
                }),
                "refreshing player stats cache for " + name + " (" + uuid + ")"
        );
    }

    public void refreshExistingReadOnlyAsync(@NotNull UUID uuid) {
        ErrorLogger.global().handleFuture(
                statsRepositorySupplier.get().findByUuid(uuid).thenAccept(optStats -> {
                    if (optStats != null && optStats.isPresent()) {
                        PlayerStats updated = optStats.get();
                        cache.computeIfPresent(uuid, (ignored, existing) -> updated);
                    }
                }),
                "refreshing cached stats for " + uuid
        );
    }

    @EventHandler
    public void onJoin(@NotNull PlayerJoinEvent event) {
        Player player = event.getPlayer();
        refreshAsync(player.getUniqueId(), player.getName());
    }

    @EventHandler
    public void onQuit(@NotNull PlayerQuitEvent event) {
        cache.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onRoundEnd(@NotNull BattleBoxRoundEndEvent event) {
        for (UUID uuid : ListCopy.copyKeys(cache)) {
            if (cache.containsKey(uuid)) {
                refreshExistingReadOnlyAsync(uuid);
            }
        }
    }

    @EventHandler
    public void onMatchEnd(@NotNull BattleBoxMatchEndEvent event) {
        for (UUID uuid : event.getFinalPlayerScores().keySet()) {
            if (cache.containsKey(uuid)) {
                refreshExistingReadOnlyAsync(uuid);
            }
        }
    }

    private static final class ListCopy {
        private static java.util.List<UUID> copyKeys(ConcurrentHashMap<UUID, PlayerStats> map) {
            return java.util.List.copyOf(map.keySet());
        }
    }
}
