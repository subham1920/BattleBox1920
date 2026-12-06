package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatchPlayerStateTest {

    @Test
    void resetsRoundAndMatchCountersIndependentlyAndEnforcesTenSecondAttribution() {
        UUID playerId = UUID.randomUUID();
        UUID attackerId = UUID.randomUUID();

        MatchPlayerState state = new MatchPlayerState(playerId, "Tester", TeamColor.RED, null);
        state.addKill(15);
        state.addWoolPlaced();
        state.addPoints(40);
        state.addDeath();
        state.recordDamageFrom(attackerId, 1_000L);

        assertFalse(state.isAlive());
        assertEquals(attackerId, state.recentDamager(10_500L));
        assertNull(state.recentDamager(11_001L));

        state.resetRoundCounters();
        assertTrue(state.isAlive());
        assertEquals(0, state.roundKills());
        assertEquals(0, state.roundDeaths());
        assertEquals(0, state.roundWoolPlaced());
        assertEquals(0, state.roundPoints());
        assertNull(state.recentDamager(1_500L));

        // Match counters preserved across rounds
        assertEquals(1, state.matchKills());
        assertEquals(1, state.matchDeaths());
        assertEquals(1, state.matchWoolPlaced());
        assertEquals(55, state.matchPoints());

        // Match counters cleared for next dedicated match cycle
        state.resetMatchCounters();
        assertEquals(0, state.matchKills());
        assertEquals(0, state.matchDeaths());
        assertEquals(0, state.matchWoolPlaced());
        assertEquals(0, state.matchPoints());
    }
}
