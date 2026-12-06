package io.github.subham1920.battlebox1920.storage;

import org.jetbrains.annotations.NotNull;

/**
 * Supported player leaderboard ranking metrics.
 */
public enum LeaderboardMetric {
    POINTS("points"),
    KILLS("kills"),
    MATCH_WINS("match_wins"),
    ROUND_WINS("round_wins"),
    WOOL_PLACED("wool_placed");

    private final String columnName;

    LeaderboardMetric(@NotNull String columnName) {
        this.columnName = columnName;
    }

    /**
     * Returns the safe SQL column name corresponding to this metric.
     */
    public @NotNull String columnName() {
        return columnName;
    }
}
