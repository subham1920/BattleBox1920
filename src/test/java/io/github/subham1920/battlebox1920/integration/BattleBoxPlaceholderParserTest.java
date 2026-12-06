package io.github.subham1920.battlebox1920.integration;

import io.github.subham1920.battlebox1920.storage.LeaderboardEntry;
import io.github.subham1920.battlebox1920.storage.LeaderboardMetric;
import io.github.subham1920.battlebox1920.storage.PlayerStats;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BattleBoxPlaceholderParserTest {

    @Test
    void parsesPlayerStatsLiveMatchAndLeaderboardPlaceholders() {
        UUID playerUuid = UUID.randomUUID();
        UUID top2Uuid = UUID.randomUUID();

        PlayerStats stats = new PlayerStats(
                playerUuid,
                "Subham",
                24,
                8,
                12,
                3,
                1,
                5,
                7,
                42,
                910,
                "flanker"
        );
        BattleBoxPlaceholderParser.LiveMatchView live = new BattleBoxPlaceholderParser.LiveMatchView(
                "canal_clash",
                "ACTIVE",
                "Red",
                2,
                3,
                145
        );
        Map<LeaderboardMetric, List<LeaderboardEntry>> boards = Map.of(
                LeaderboardMetric.POINTS, List.of(
                        new LeaderboardEntry(1, playerUuid, "Subham", 910),
                        new LeaderboardEntry(2, top2Uuid, "Alex", 640)
                ),
                LeaderboardMetric.MATCH_WINS, List.of(
                        new LeaderboardEntry(1, playerUuid, "Subham", 5)
                )
        );

        BattleBoxPlaceholderParser parser = new BattleBoxPlaceholderParser(new BattleBoxPlaceholderParser.DataSource() {
            @Override
            public PlayerStats getCachedPlayerStats(UUID uuid) {
                return playerUuid.equals(uuid) ? stats : null;
            }

            @Override
            public BattleBoxPlaceholderParser.LiveMatchView getLiveMatchView(UUID uuid) {
                return playerUuid.equals(uuid) ? live : null;
            }

            @Override
            public List<LeaderboardEntry> getCachedTopPlayers(LeaderboardMetric metric, int limit) {
                return boards.get(metric);
            }
        });

        // Player stats
        assertEquals("910", parser.resolve(playerUuid, "points"));
        assertEquals("24", parser.resolve(playerUuid, "kills"));
        assertEquals("8", parser.resolve(playerUuid, "deaths"));
        assertEquals("5", parser.resolve(playerUuid, "match_wins"));
        assertEquals("12", parser.resolve(playerUuid, "round_wins"));
        assertEquals("42", parser.resolve(playerUuid, "wool_placed"));
        assertEquals("flanker", parser.resolve(playerUuid, "favorite_kit"));

        // Live match state
        assertEquals("canal_clash", parser.resolve(playerUuid, "arena"));
        assertEquals("ACTIVE", parser.resolve(playerUuid, "state"));
        assertEquals("Red", parser.resolve(playerUuid, "team"));
        assertEquals("2/3", parser.resolve(playerUuid, "round"));
        assertEquals("145", parser.resolve(playerUuid, "match_points"));

        // Leaderboard entries (including multi-word metrics like match_wins)
        assertEquals("Subham", parser.resolve(playerUuid, "top_points_1_name"));
        assertEquals("910", parser.resolve(playerUuid, "top_points_1_value"));
        assertEquals("Alex", parser.resolve(playerUuid, "top_points_2_name"));
        assertEquals("640", parser.resolve(playerUuid, "top_points_2_value"));
        assertEquals("Subham", parser.resolve(playerUuid, "top_match_wins_1_name"));
        assertEquals("5", parser.resolve(playerUuid, "top_match_wins_1_value"));

        // Out-of-bounds rank fallback & missing player defaults
        assertEquals("---", parser.resolve(playerUuid, "top_points_3_name"));
        assertEquals("0", parser.resolve(playerUuid, "top_points_3_value"));

        UUID unknown = UUID.randomUUID();
        assertEquals("0", parser.resolve(unknown, "points"));
        assertEquals("None", parser.resolve(unknown, "favorite_kit"));
        assertEquals("None", parser.resolve(unknown, "arena"));
        assertEquals("IDLE", parser.resolve(unknown, "state"));
        assertEquals("0/0", parser.resolve(unknown, "round"));

        // Invalid placeholders
        assertNull(parser.resolve(playerUuid, ""));
        assertNull(parser.resolve(playerUuid, "unknown_key"));
        assertNull(parser.resolve(playerUuid, "top_invalid_1_name"));
        assertNull(parser.resolve(playerUuid, "top_points_0_name"));
        assertNull(parser.resolve(null, "points"));
    }
}
