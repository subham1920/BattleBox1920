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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PendingSnapshotRestoreTest {

    @Test
    void expiredRejoinRetainsPendingSnapshotUntilConsumedOnJoin() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T12:00:00Z"));
        RejoinRegistry rejoinRegistry = new RejoinRegistry(clock);
        PendingSnapshotStore<String> pendingRestores = new PendingSnapshotStore<>();

        UUID playerId = UUID.randomUUID();
        String savedSnapshot = "lobby:10,64,-12|inv=diamond_pick";

        rejoinRegistry.store(playerId, "canal", TeamColor.RED, "knight", Duration.ofSeconds(60));
        clock.advance(Duration.ofSeconds(61));

        List<RejoinSession> expired = rejoinRegistry.purgeExpired();
        assertEquals(1, expired.size());
        pendingRestores.store(expired.getFirst().playerId(), savedSnapshot);

        assertTrue(pendingRestores.peek(playerId).isPresent());
        assertEquals(1, pendingRestores.size());

        // Consumed once when player reconnects after expiry
        assertEquals(savedSnapshot, pendingRestores.consume(playerId));
        assertNull(pendingRestores.consume(playerId));
        assertEquals(0, pendingRestores.size());
    }

    @Test
    void timelyRejoinOrDisableClearsPendingSnapshot() {
        PendingSnapshotStore<String> pendingRestores = new PendingSnapshotStore<>();
        UUID rejoiningId = UUID.randomUUID();
        UUID shutdownId = UUID.randomUUID();

        pendingRestores.store(rejoiningId, "snapshot_a");
        pendingRestores.store(shutdownId, "snapshot_b");

        pendingRestores.remove(rejoiningId);
        assertTrue(pendingRestores.peek(rejoiningId).isEmpty());
        assertEquals(1, pendingRestores.size());

        pendingRestores.clear();
        assertEquals(0, pendingRestores.size());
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
