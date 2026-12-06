package io.github.subham1920.battlebox1920.integration;

import io.github.subham1920.battlebox1920.game.BattleBoxMatch;
import io.github.subham1920.battlebox1920.game.MatchManager;
import io.github.subham1920.battlebox1920.game.MatchPlayerState;
import io.github.subham1920.battlebox1920.storage.LeaderboardCache;
import io.github.subham1920.battlebox1920.storage.LeaderboardEntry;
import io.github.subham1920.battlebox1920.storage.LeaderboardMetric;
import io.github.subham1920.battlebox1920.storage.PlayerStats;
import io.github.subham1920.battlebox1920.storage.StatsRepository;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Optional PlaceholderAPI expansion ({@code %battlebox1920_<placeholder>%}).
 * All lookups read from {@link PlayerStatsCache}, live {@link MatchManager}, and {@link LeaderboardCache}
 * so {@link #onRequest(OfflinePlayer, String)} never blocks the server thread.
 */
public final class BattleBoxPlaceholderExpansion extends PlaceholderExpansion {

    private final Plugin plugin;
    private final PlayerStatsCache playerStatsCache;
    private final MatchManager matchManager;
    private final Supplier<LeaderboardCache> leaderboardCacheSupplier;
    private final Supplier<StatsRepository> statsRepositorySupplier;
    private final BattleBoxPlaceholderParser parser;

    public BattleBoxPlaceholderExpansion(
            @NotNull Plugin plugin,
            @NotNull PlayerStatsCache playerStatsCache,
            @NotNull MatchManager matchManager,
            @NotNull Supplier<LeaderboardCache> leaderboardCacheSupplier,
            @NotNull Supplier<StatsRepository> statsRepositorySupplier
    ) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.playerStatsCache = Objects.requireNonNull(playerStatsCache, "playerStatsCache");
        this.matchManager = Objects.requireNonNull(matchManager, "matchManager");
        this.leaderboardCacheSupplier = Objects.requireNonNull(leaderboardCacheSupplier, "leaderboardCacheSupplier");
        this.statsRepositorySupplier = Objects.requireNonNull(statsRepositorySupplier, "statsRepositorySupplier");
        this.parser = new BattleBoxPlaceholderParser(new LiveDataSource());
    }

    @Override
    public @NotNull String getIdentifier() {
        return "battlebox1920";
    }

    @Override
    public @NotNull String getAuthor() {
        return "subham1920";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public @Nullable String onRequest(@Nullable OfflinePlayer player, @NotNull String params) {
        UUID playerId = player != null ? player.getUniqueId() : null;
        return parser.resolve(playerId, params);
    }

    private final class LiveDataSource implements BattleBoxPlaceholderParser.DataSource {

        @Override
        public @Nullable PlayerStats getCachedPlayerStats(@NotNull UUID uuid) {
            return playerStatsCache.getCached(uuid);
        }

        @Override
        public @Nullable BattleBoxPlaceholderParser.LiveMatchView getLiveMatchView(@NotNull UUID uuid) {
            BattleBoxMatch match = matchManager.matchForPlayer(uuid).orElse(null);
            if (match == null) {
                return null;
            }
            MatchPlayerState state = match.playerState(uuid).orElse(null);
            if (state == null) {
                return null;
            }
            return new BattleBoxPlaceholderParser.LiveMatchView(
                    match.arena().id(),
                    match.state().name(),
                    state.team() != null ? state.team().displayName() : "Random",
                    match.currentRound(),
                    match.totalRounds(),
                    state.matchPoints()
            );
        }

        @Override
        public @Nullable List<LeaderboardEntry> getCachedTopPlayers(@NotNull LeaderboardMetric metric, int limit) {
            LeaderboardCache cache = leaderboardCacheSupplier.get();
            List<LeaderboardEntry> cached = cache.getTopPlayers(metric, limit);
            if (cached == null) {
                // Trigger non-blocking background warm-up without stalling the caller thread.
                statsRepositorySupplier.get().getTopPlayers(metric, limit);
            }
            return cached;
        }
    }
}
