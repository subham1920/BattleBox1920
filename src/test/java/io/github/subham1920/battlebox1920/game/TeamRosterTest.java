package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.config.GameModeType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TeamRosterTest {

    @Test
    void balancesTeamsEvenlyForStandalone4v4() {
        List<UUID> players = IntStream.range(0, 8)
                .mapToObj(ignored -> UUID.randomUUID())
                .toList();

        Map<UUID, TeamColor> assigned = TeamRoster.assignBalanced(players, GameModeType.STANDALONE_4V4, 4);
        assertEquals(8, assigned.size());

        long redCount = assigned.values().stream().filter(c -> c == TeamColor.RED).count();
        long blueCount = assigned.values().stream().filter(c -> c == TeamColor.BLUE).count();
        assertEquals(4, redCount);
        assertEquals(4, blueCount);
    }

    @Test
    void balancesTeamsEvenlyForRoundRobin4x4() {
        List<UUID> players = IntStream.range(0, 14)
                .mapToObj(ignored -> UUID.randomUUID())
                .toList();

        Map<UUID, TeamColor> assigned = TeamRoster.assignBalanced(players, GameModeType.ROUND_ROBIN_4X4, 4);
        assertEquals(14, assigned.size());

        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (TeamColor color : TeamColor.requiredTeams(GameModeType.ROUND_ROBIN_4X4)) {
            int count = (int) assigned.values().stream().filter(c -> c == color).count();
            min = Math.min(min, count);
            max = Math.max(max, count);
            assertTrue(count <= 4);
        }
        assertTrue(max - min <= 1, "Team sizes must differ by at most 1");
    }
}
