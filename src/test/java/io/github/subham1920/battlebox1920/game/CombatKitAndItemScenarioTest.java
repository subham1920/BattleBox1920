package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.config.ServerMode;
import io.github.subham1920.battlebox1920.item.CombatContext;
import io.github.subham1920.battlebox1920.item.TargetFilter;
import io.github.subham1920.battlebox1920.item.TimedOrbManager;
import io.github.subham1920.battlebox1920.kit.KitSelectionTracker;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CombatKitAndItemScenarioTest {

    @TempDir
    Path tempDir;

    @Test
    void friendlyFireBlockedAndHealOrbsRespectTargetFilters() {
        MatchTestHarness h = new MatchTestHarness(tempDir, GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 2, 1, false, false);
        UUID r1 = UUID.randomUUID();
        UUID r2 = UUID.randomUUID();
        UUID b1 = UUID.randomUUID();
        h.joinPlayer(r1, "R1");
        h.joinPlayer(r2, "R2");
        h.joinPlayer(b1, "B1");
        h.match.selectLobbyTeam(r1, TeamColor.RED);
        h.match.selectLobbyTeam(r2, TeamColor.RED);
        h.match.selectLobbyTeam(b1, TeamColor.BLUE);
        h.match.forceStart();
        h.startRoundFromKitSelection();

        assertTrue(h.match.areTeammates(r1, r2));
        assertFalse(h.match.areTeammates(r1, b1));

        CombatContext matchContext = new CombatContext() {
            @Override
            public boolean areTeammates(UUID first, UUID second) {
                return first.equals(second) || h.match.areTeammates(first, second);
            }

            @Override
            public String activeArenaId(org.bukkit.Location location) {
                return h.match.arena().id();
            }
        };

        // Harming Orb / Timed Orb hits enemies only, never self or teammate
        assertFalse(CombatContext.evaluateTargetFilter(r1, r1, true, TargetFilter.ENEMIES_ONLY, matchContext));
        assertFalse(CombatContext.evaluateTargetFilter(r1, r2, true, TargetFilter.ENEMIES_ONLY, matchContext));
        assertTrue(CombatContext.evaluateTargetFilter(r1, b1, true, TargetFilter.ENEMIES_ONLY, matchContext));

        // Healing / Speed Orbs target allies & self only, never enemy
        assertTrue(CombatContext.evaluateTargetFilter(r1, r1, true, TargetFilter.ALLIES_ONLY, matchContext));
        assertTrue(CombatContext.evaluateTargetFilter(r1, r2, true, TargetFilter.ALLIES_ONLY, matchContext));
        assertFalse(CombatContext.evaluateTargetFilter(r1, b1, true, TargetFilter.ALLIES_ONLY, matchContext));
    }

    @Test
    void killAttributionDirectVoidWithinTtlExpiredTtlAndBetweenRoundReset() {
        MatchTestHarness h = new MatchTestHarness(tempDir, GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 2, 2, false, false);
        UUID r1 = UUID.randomUUID();
        UUID b1 = UUID.randomUUID();
        UUID b2 = UUID.randomUUID();
        h.joinPlayer(r1, "Attacker");
        h.joinPlayer(b1, "VoidWithinTtl");
        h.joinPlayer(b2, "VoidExpiredTtl");
        h.match.selectLobbyTeam(r1, TeamColor.RED);
        h.match.selectLobbyTeam(b1, TeamColor.BLUE);
        h.match.selectLobbyTeam(b2, TeamColor.BLUE);
        h.match.forceStart();
        h.startRoundFromKitSelection();

        // Hit b1, void fall 5s later -> credited to r1
        h.match.playerState(b1).orElseThrow().recordDamageFrom(r1, h.clock.millis());
        h.clock.advance(Duration.ofSeconds(5));
        h.match.handleElimination(b1, "VoidWithinTtl", null);
        assertEquals(1, h.match.playerState(r1).orElseThrow().roundKills());

        // Hit b2, void fall 15s later (past 10s ATTRIBUTION_WINDOW_MS) -> no false killer credit!
        h.match.playerState(b2).orElseThrow().recordDamageFrom(r1, h.clock.millis());
        h.clock.advance(Duration.ofSeconds(15));
        h.match.handleElimination(b2, "VoidExpiredTtl", null);
        assertEquals(1, h.match.playerState(r1).orElseThrow().roundKills());

        // Round 1 ends via cap; r1 also tagged right before Round 1 ended -> cleared in Round 2!
        h.match.playerState(b1).orElseThrow().recordDamageFrom(r1, h.clock.millis());
        h.fillAllCenterBlocks(r1);
        h.advancePhaseToNextRoundOrEnd();
        assertEquals(2, h.match.currentRound());
        assertEquals(0, h.match.playerState(r1).orElseThrow().roundKills());

        h.startRoundFromKitSelection();
        h.match.handleElimination(b1, "VoidWithinTtl", null);
        assertEquals(0, h.match.playerState(r1).orElseThrow().roundKills(),
                "Round 1 damage tag must never leak into Round 2");
    }

    @Test
    void kitPreAssignmentPreviousPreferenceSwitchAndConcurrentFourPlayerClaim() throws Exception {
        MatchTestHarness h = new MatchTestHarness(tempDir, GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 4, 2, false, false);
        KitSelectionTracker tracker = h.match.kitTracker();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID p3 = UUID.randomUUID();
        UUID p4 = UUID.randomUUID();
        List<UUID> team = List.of(p1, p2, p3, p4);

        // Concurrent 4-way contention for "flanker": strictly 1 winner
        CountDownLatch ready = new CountDownLatch(4);
        CountDownLatch go = new CountDownLatch(1);
        List<KitSelectionTracker.SelectionResult> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
            List<Future<KitSelectionTracker.SelectionResult>> futures = new ArrayList<>();
            for (UUID player : team) {
                Callable<KitSelectionTracker.SelectionResult> task = () -> {
                    ready.countDown();
                    go.await(5, TimeUnit.SECONDS);
                    return tracker.selectKit(TeamColor.RED, player, "flanker");
                };
                futures.add(pool.submit(task));
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            go.countDown();
            for (Future<KitSelectionTracker.SelectionResult> f : futures) {
                results.add(f.get(5, TimeUnit.SECONDS));
            }
        }
        long winners = results.stream().filter(r -> r == KitSelectionTracker.SelectionResult.SELECTED).count();
        long taken = results.stream().filter(r -> r == KitSelectionTracker.SelectionResult.ALREADY_TAKEN).count();
        assertEquals(1, winners);
        assertEquals(3, taken);

        // Pre-assign Round 1, switch, verify Round 2 preserves previous selections cleanly
        tracker.clearAll();
        tracker.preAssignDefaultKits(TeamColor.BLUE, team);
        String p1First = tracker.getSelectedKitId(p1).orElseThrow();
        String p2First = tracker.getSelectedKitId(p2).orElseThrow();
        assertNotEquals(p1First, p2First);

        assertEquals(KitSelectionTracker.SelectionResult.SELECTED, tracker.selectKit(TeamColor.BLUE, p1, "healer"));
        assertTrue(tracker.getKitOwner(TeamColor.BLUE, p1First).isEmpty());

        tracker.preAssignDefaultKits(TeamColor.BLUE, List.of(p4, p3, p2, p1));
        assertEquals("healer", tracker.getSelectedKitId(p1).orElseThrow());
        assertEquals(p2First, tracker.getSelectedKitId(p2).orElseThrow());
    }

    @Test
    void timedOrbEpochAndCombatPhaseInvalidationBlocksRound1OrbInRoundEnd() {
        TimedOrbManager orbManager = new TimedOrbManager();
        AtomicBoolean combatActive = new AtomicBoolean(true);
        CombatContext ctx = new CombatContext() {
            @Override
            public boolean areTeammates(UUID first, UUID second) {
                return first.equals(second);
            }

            @Override
            public String activeArenaId(org.bukkit.Location location) {
                return "shipyard";
            }

            @Override
            public boolean isArenaCombatActive(String arenaId) {
                return combatActive.get();
            }
        };

        long round1Epoch = orbManager.currentEpoch("shipyard");
        assertTrue(orbManager.shouldExecuteTick("shipyard", round1Epoch, "shipyard", ctx));

        // Round ends: TimedOrbManager invalidates epoch AND MatchManager marks combat inactive
        orbManager.cancelAllForArena("shipyard");
        combatActive.set(false);
        assertFalse(orbManager.shouldExecuteTick("shipyard", round1Epoch, "shipyard", ctx));

        // Even after Round 2 combat starts, Round 1's expectedEpoch stays invalidated forever
        combatActive.set(true);
        assertFalse(orbManager.shouldExecuteTick("shipyard", round1Epoch, "shipyard", ctx));
        long round2Epoch = orbManager.currentEpoch("shipyard");
        assertTrue(round2Epoch > round1Epoch);
        assertTrue(orbManager.shouldExecuteTick("shipyard", round2Epoch, "shipyard", ctx));
    }
}
