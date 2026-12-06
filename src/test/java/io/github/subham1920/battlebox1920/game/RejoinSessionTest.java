package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RejoinSessionTest {

    @Test
    void reconnectBeforeExpiryRestoresSessionOnce() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T12:00:00Z"));
        RejoinRegistry registry = new RejoinRegistry(clock);
        UUID playerId = UUID.randomUUID();

        registry.store(playerId, "canal", TeamColor.BLUE, "archer", Duration.ofSeconds(60));
        clock.advance(Duration.ofSeconds(30));

        assertTrue(registry.peekValid(playerId).isPresent());
        assertTrue(registry.hasActiveSessionForTeam("canal", TeamColor.BLUE));

        RejoinSession consumed = registry.consumeValid(playerId).orElseThrow();
        assertEquals("canal", consumed.arenaId());
        assertEquals(TeamColor.BLUE, consumed.team());
        assertEquals("archer", consumed.kitId());
        assertFalse(registry.consumeValid(playerId).isPresent());
    }

    @Test
    void expiredSessionCannotBeRejoinedAndPurgesCleanly() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T12:00:00Z"));
        RejoinRegistry registry = new RejoinRegistry(clock);
        UUID playerId = UUID.randomUUID();

        registry.store(playerId, "dojo", TeamColor.RED, "knight", Duration.ofSeconds(60));
        clock.advance(Duration.ofSeconds(60));

        assertFalse(registry.hasActiveSessionForTeam("dojo", TeamColor.RED));
        List<RejoinSession> expired = registry.purgeExpired();
        assertEquals(1, expired.size());
        assertEquals(playerId, expired.getFirst().playerId());
        assertTrue(registry.consumeValid(playerId).isEmpty());
    }

    @Test
    void explicitLeaveAndArenaClearInvalidateRejoinSession() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T12:00:00Z"));
        RejoinRegistry registry = new RejoinRegistry(clock);
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();

        registry.store(p1, "canal", TeamColor.RED, "rusher", Duration.ofSeconds(60));
        registry.store(p2, "canal", TeamColor.BLUE, "tank", Duration.ofSeconds(60));

        registry.clearPlayer(p1);
        assertTrue(registry.peekValid(p1).isEmpty());
        assertTrue(registry.peekValid(p2).isPresent());

        registry.clearArena("canal");
        assertTrue(registry.peekValid(p2).isEmpty());
    }

    @Test
    void disconnectPreservesMatchScoreAndSupportsActiveCombatLogAttribution() {
        UUID victimId = UUID.randomUUID();
        UUID attackerId = UUID.randomUUID();
        MatchPlayerState state = new MatchPlayerState(victimId, "Runner", TeamColor.LIME, null);

        state.addKill(15);
        state.addPoints(160);
        state.recordDamageFrom(attackerId, 5_000L);
        state.setDisconnected(true);
        state.addDeath();

        assertTrue(state.isDisconnected());
        assertFalse(state.isAlive());
        assertEquals(attackerId, state.recentDamager(10_000L));
        assertEquals(175, state.matchPoints());

        // Returning during the same active round stays dead spectator, then revives next round
        state.setDisconnected(false);
        assertFalse(state.isAlive());
        state.resetRoundCounters();
        assertTrue(state.isAlive());
        assertEquals(175, state.matchPoints());
        assertEquals(1, state.matchKills());
    }

    private static final class MutableClock extends Clock {

        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        void advance(Duration delta) {
            this.current = this.current.plus(delta);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
