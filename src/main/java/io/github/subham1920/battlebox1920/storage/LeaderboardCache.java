package io.github.subham1920.battlebox1920.storage;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Lightweight thread-safe TTL cache for leaderboard queries and player rank lookups.
 */
public final class LeaderboardCache {

    public static final Duration DEFAULT_TTL = Duration.ofSeconds(30);

    private record TopKey(@NotNull LeaderboardMetric metric, int limit) {
    }

    private record RankKey(@NotNull UUID uuid, @NotNull LeaderboardMetric metric) {
    }

    private record CacheEntry<T>(@NotNull T value, long expiresAtNanos) {
        boolean isExpired(long nowNanos) {
            return nowNanos >= expiresAtNanos;
        }
    }

    private final long ttlNanos;
    private final LongSupplier nanoClock;
    private final ConcurrentHashMap<TopKey, CacheEntry<List<LeaderboardEntry>>> topCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<RankKey, CacheEntry<Integer>> rankCache = new ConcurrentHashMap<>();

    public LeaderboardCache() {
        this(DEFAULT_TTL, System::nanoTime);
    }

    public LeaderboardCache(@NotNull Duration ttl) {
        this(ttl, System::nanoTime);
    }

    public LeaderboardCache(@NotNull Duration ttl, @NotNull LongSupplier nanoClock) {
        Objects.requireNonNull(ttl, "ttl");
        Objects.requireNonNull(nanoClock, "nanoClock");
        this.ttlNanos = Math.max(0L, ttl.toNanos());
        this.nanoClock = nanoClock;
    }

    public @Nullable List<LeaderboardEntry> getTopPlayers(@NotNull LeaderboardMetric metric, int limit) {
        if (ttlNanos <= 0L) {
            return null;
        }
        TopKey key = new TopKey(Objects.requireNonNull(metric, "metric"), limit);
        CacheEntry<List<LeaderboardEntry>> entry = topCache.get(key);
        if (entry == null) {
            return null;
        }
        if (entry.isExpired(nanoClock.getAsLong())) {
            topCache.remove(key, entry);
            return null;
        }
        return entry.value();
    }

    public void putTopPlayers(
            @NotNull LeaderboardMetric metric,
            int limit,
            @NotNull List<LeaderboardEntry> entries
    ) {
        if (ttlNanos <= 0L) {
            return;
        }
        Objects.requireNonNull(metric, "metric");
        Objects.requireNonNull(entries, "entries");
        long expiresAt = nanoClock.getAsLong() + ttlNanos;
        topCache.put(new TopKey(metric, limit), new CacheEntry<>(List.copyOf(entries), expiresAt));
    }

    public @Nullable Integer getPlayerRank(@NotNull UUID uuid, @NotNull LeaderboardMetric metric) {
        if (ttlNanos <= 0L) {
            return null;
        }
        RankKey key = new RankKey(
                Objects.requireNonNull(uuid, "uuid"),
                Objects.requireNonNull(metric, "metric")
        );
        CacheEntry<Integer> entry = rankCache.get(key);
        if (entry == null) {
            return null;
        }
        if (entry.isExpired(nanoClock.getAsLong())) {
            rankCache.remove(key, entry);
            return null;
        }
        return entry.value();
    }

    public void putPlayerRank(@NotNull UUID uuid, @NotNull LeaderboardMetric metric, int rank) {
        if (ttlNanos <= 0L) {
            return;
        }
        Objects.requireNonNull(uuid, "uuid");
        Objects.requireNonNull(metric, "metric");
        long expiresAt = nanoClock.getAsLong() + ttlNanos;
        rankCache.put(new RankKey(uuid, metric), new CacheEntry<>(rank, expiresAt));
    }

    /**
     * Clears all cached leaderboard and rank entries after a stat mutation.
     */
    public void invalidateAll() {
        topCache.clear();
        rankCache.clear();
    }
}
