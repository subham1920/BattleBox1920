package io.github.subham1920.battlebox1920.integration;

import io.github.subham1920.battlebox1920.game.MatchManager;
import io.github.subham1920.battlebox1920.storage.LeaderboardCache;
import io.github.subham1920.battlebox1920.storage.StatsRepository;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

/**
 * Isolated soft-dependency bootstrapper for PlaceholderAPI so {@code BattleBox1920Plugin}
 * never eagerly resolves {@code me.clip.placeholderapi.*} when PlaceholderAPI is absent.
 */
public final class PlaceholderHook {

    private PlaceholderHook() {
    }

    public static void registerIfPresent(
            @NotNull Plugin plugin,
            @NotNull PlayerStatsCache playerStatsCache,
            @NotNull MatchManager matchManager,
            @NotNull Supplier<LeaderboardCache> leaderboardCacheSupplier,
            @NotNull Supplier<StatsRepository> statsRepositorySupplier
    ) {
        if (!Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            return;
        }
        BattleBoxPlaceholderExpansion expansion = new BattleBoxPlaceholderExpansion(
                plugin,
                playerStatsCache,
                matchManager,
                leaderboardCacheSupplier,
                statsRepositorySupplier
        );
        if (expansion.register()) {
            plugin.getLogger().info("Registered PlaceholderAPI expansion (%battlebox1920_*%).");
        } else {
            plugin.getLogger().warning("PlaceholderAPI detected, but expansion registration returned false.");
        }
    }
}
