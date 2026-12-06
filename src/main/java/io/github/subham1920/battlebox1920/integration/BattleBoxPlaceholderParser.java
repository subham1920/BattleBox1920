package io.github.subham1920.battlebox1920.integration;

import io.github.subham1920.battlebox1920.storage.LeaderboardEntry;
import io.github.subham1920.battlebox1920.storage.LeaderboardMetric;
import io.github.subham1920.battlebox1920.storage.PlayerStats;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Pure, server-independent PlaceholderAPI request parser for {@code %battlebox1920_<param>%}.
 */
public final class BattleBoxPlaceholderParser {

    /**
     * Snapshot of a player's live match context for match placeholders.
     */
    public record LiveMatchView(
            @NotNull String arenaId,
            @NotNull String stateName,
            @NotNull String teamName,
            int currentRound,
            int totalRounds,
            int matchPoints
    ) {
    }

    /**
     * Data source abstraction decouples placeholder parsing from Bukkit/PlaceholderAPI runtime classes.
     */
    public interface DataSource {
        @Nullable PlayerStats getCachedPlayerStats(@NotNull UUID uuid);

        @Nullable LiveMatchView getLiveMatchView(@NotNull UUID uuid);

        @Nullable List<LeaderboardEntry> getCachedTopPlayers(@NotNull LeaderboardMetric metric, int limit);
    }

    private final DataSource dataSource;

    public BattleBoxPlaceholderParser(@NotNull DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    public @Nullable String resolve(@Nullable UUID playerId, @NotNull String params) {
        Objects.requireNonNull(params, "params");
        String normalized = params.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return null;
        }

        if (normalized.startsWith("top_")) {
            return resolveLeaderboard(normalized.substring(4));
        }

        if (playerId == null) {
            return null;
        }

        return switch (normalized) {
            case "points" -> statValue(playerId, PlayerStats::points);
            case "kills" -> statValue(playerId, PlayerStats::kills);
            case "deaths" -> statValue(playerId, PlayerStats::deaths);
            case "match_wins" -> statValue(playerId, PlayerStats::matchWins);
            case "round_wins" -> statValue(playerId, PlayerStats::roundWins);
            case "wool_placed" -> statValue(playerId, PlayerStats::woolPlaced);
            case "favorite_kit" -> {
                PlayerStats stats = dataSource.getCachedPlayerStats(playerId);
                yield (stats != null && stats.favoriteKit() != null && !stats.favoriteKit().isBlank())
                        ? stats.favoriteKit()
                        : "None";
            }
            case "arena" -> {
                LiveMatchView match = dataSource.getLiveMatchView(playerId);
                yield match != null ? match.arenaId() : "None";
            }
            case "state" -> {
                LiveMatchView match = dataSource.getLiveMatchView(playerId);
                yield match != null ? match.stateName() : "IDLE";
            }
            case "team" -> {
                LiveMatchView match = dataSource.getLiveMatchView(playerId);
                yield match != null ? match.teamName() : "None";
            }
            case "round" -> {
                LiveMatchView match = dataSource.getLiveMatchView(playerId);
                yield match != null ? (match.currentRound() + "/" + match.totalRounds()) : "0/0";
            }
            case "match_points" -> {
                LiveMatchView match = dataSource.getLiveMatchView(playerId);
                yield match != null ? String.valueOf(match.matchPoints()) : "0";
            }
            default -> null;
        };
    }

    private @NotNull String statValue(
            @NotNull UUID playerId,
            @NotNull java.util.function.ToIntFunction<PlayerStats> extractor
    ) {
        PlayerStats stats = dataSource.getCachedPlayerStats(playerId);
        return stats != null ? String.valueOf(extractor.applyAsInt(stats)) : "0";
    }

    private @Nullable String resolveLeaderboard(@NotNull String suffix) {
        // Expected formats:
        //   <metric>_<rank>_name
        //   <metric>_<rank>_value
        // where <metric> may contain an underscore (match_wins, round_wins, wool_placed).
        boolean wantsName = suffix.endsWith("_name");
        boolean wantsValue = suffix.endsWith("_value");
        if (!wantsName && !wantsValue) {
            return null;
        }

        String withoutField = wantsName
                ? suffix.substring(0, suffix.length() - "_name".length())
                : suffix.substring(0, suffix.length() - "_value".length());

        int lastUnderscore = withoutField.lastIndexOf('_');
        if (lastUnderscore <= 0 || lastUnderscore >= withoutField.length() - 1) {
            return null;
        }

        String metricRaw = withoutField.substring(0, lastUnderscore);
        String rankRaw = withoutField.substring(lastUnderscore + 1);

        LeaderboardMetric metric = parseMetric(metricRaw);
        if (metric == null) {
            return null;
        }

        int rank;
        try {
            rank = Integer.parseInt(rankRaw);
        } catch (NumberFormatException ex) {
            return null;
        }
        if (rank < 1 || rank > 100) {
            return null;
        }

        List<LeaderboardEntry> entries = dataSource.getCachedTopPlayers(metric, Math.max(10, rank));
        if (entries == null || rank > entries.size()) {
            return wantsName ? "---" : "0";
        }
        LeaderboardEntry entry = entries.get(rank - 1);
        return wantsName ? entry.playerName() : String.valueOf(entry.value());
    }

    public static @Nullable LeaderboardMetric parseMetric(@NotNull String raw) {
        return switch (raw.toLowerCase(Locale.ROOT)) {
            case "points" -> LeaderboardMetric.POINTS;
            case "kills" -> LeaderboardMetric.KILLS;
            case "wins", "match_wins" -> LeaderboardMetric.MATCH_WINS;
            case "round_wins" -> LeaderboardMetric.ROUND_WINS;
            case "wool", "wool_placed" -> LeaderboardMetric.WOOL_PLACED;
            default -> null;
        };
    }
}
