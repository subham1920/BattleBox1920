package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.config.ServerMode;
import io.github.subham1920.battlebox1920.kit.KitSelectionTracker;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DisconnectAndRejoinScenarioTest {

    @TempDir
    Path tempDir;

    @Test
    void disconnectDuringWaitingRemovesPlayerAndFreesLobbyTeamSlot() {
        MatchTestHarness h = new MatchTestHarness(tempDir, GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 1, 2, false, false);
        UUID p1 = UUID.randomUUID();
        h.joinPlayer(p1, "WaitingPlayer");
        h.match.selectLobbyTeam(p1, TeamColor.RED);
        assertEquals(1, h.match.teamMembers(TeamColor.RED).size());

        h.match.handleUnexpectedDisconnect(p1, "WaitingPlayer");
        assertEquals(0, h.match.playerCount());
        assertTrue(h.match.teamMembers(TeamColor.RED).isEmpty());
        assertNull(h.match.lobbyTeamOf(p1));
    }

    @Test
    void disconnectDuringKitSelectionReleasesKitForTeammatesImmediately() {
        MatchTestHarness h = new MatchTestHarness(tempDir, GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 2, 2, false, false);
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

        assertEquals(MatchState.KIT_SELECTION, h.match.state());
        String r1Kit = h.match.kitTracker().getSelectedKitId(r1).orElseThrow();
        h.platform.refreshedKitGuis.clear();

        // r1 disconnects mid kit selection -> kit freed + teammate GUIs refreshed
        h.match.handleUnexpectedDisconnect(r1, "R1");
        assertTrue(h.match.kitTracker().getKitOwner(TeamColor.RED, r1Kit).isEmpty());
        assertTrue(h.platform.refreshedKitGuis.contains(TeamColor.RED));
        assertEquals(KitSelectionTracker.SelectionResult.SELECTED,
                h.match.kitTracker().selectKit(TeamColor.RED, r2, r1Kit));
    }

    @Test
    void combatLoggedDisconnectAwardsKillCreditAndEvaluatesRoundEnd() {
        MatchTestHarness h = new MatchTestHarness(tempDir, GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 2, 2, true, false);
        UUID r1 = UUID.randomUUID();
        UUID b1 = UUID.randomUUID();
        UUID b2 = UUID.randomUUID();

        h.joinPlayer(r1, "Attacker");
        h.joinPlayer(b1, "TaggedLog");
        h.joinPlayer(b2, "Buddy");
        h.match.selectLobbyTeam(r1, TeamColor.RED);
        h.match.selectLobbyTeam(b1, TeamColor.BLUE);
        h.match.selectLobbyTeam(b2, TeamColor.BLUE);
        h.match.forceStart();
        h.startRoundFromKitSelection();

        // Hit b1 from r1, then b1 combat logs -> r1 gets kill points; round continues with b2 alive
        h.match.playerState(b1).orElseThrow().recordDamageFrom(r1, h.clock.millis());
        h.match.handleUnexpectedDisconnect(b1, "TaggedLog");
        assertFalse(h.match.playerState(b1).orElseThrow().isAlive());
        assertEquals(1, h.match.playerState(r1).orElseThrow().roundKills());
        assertEquals(15, h.match.teamScore(TeamColor.RED));
        assertEquals(MatchState.ACTIVE, h.match.state());

        // Now eliminate b2 -> Blue wiped with endRoundOnTeamWipe=true -> Red wins immediately
        h.match.handleElimination(b2, "Buddy", r1);
        assertEquals(MatchState.ROUND_END, h.match.state());
        assertEquals(TeamColor.RED, h.platform.roundEndEvents.getFirst().winner());
    }

    @Test
    void reconnectWithinGraceEntersAsSpectatorThenRevivesAtNextKitSelection() {
        MatchTestHarness h = new MatchTestHarness(tempDir, GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 2, 2, false, false);
        UUID r1 = UUID.randomUUID();
        UUID b1 = UUID.randomUUID();
        UUID b2 = UUID.randomUUID();

        h.joinPlayer(r1, "R1");
        h.joinPlayer(b1, "B1");
        h.joinPlayer(b2, "B2");
        h.match.selectLobbyTeam(r1, TeamColor.RED);
        h.match.selectLobbyTeam(b1, TeamColor.BLUE);
        h.match.selectLobbyTeam(b2, TeamColor.BLUE);
        h.match.forceStart();
        h.startRoundFromKitSelection();

        h.match.handleUnexpectedDisconnect(b1, "B1");
        h.clock.advance(Duration.ofSeconds(30));

        RejoinSession session = h.rejoinRegistry.consumeValid(b1).orElseThrow();
        assertTrue(h.match.rejoinPlayer(b1, "B1", session));
        assertFalse(h.match.playerState(b1).orElseThrow().isAlive());
        assertTrue(h.match.isSpectating(b1));

        // Red caps to end Round 1 -> Round 2 KIT_SELECTION revives B1 back to alive play
        h.fillAllCenterBlocks(r1);
        h.advancePhaseToNextRoundOrEnd();
        assertEquals(MatchState.KIT_SELECTION, h.match.state());
        assertEquals(2, h.match.currentRound());
        assertTrue(h.match.playerState(b1).orElseThrow().isAlive());
        assertFalse(h.match.isSpectating(b1));
    }

    @Test
    void reconnectAfterGraceExpiryRestoresPendingSnapshotOnce() {
        MatchTestHarness h = new MatchTestHarness(tempDir, GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 2, 2, false, false);
        UUID r1 = UUID.randomUUID();
        UUID b1 = UUID.randomUUID();
        UUID b2 = UUID.randomUUID();

        h.joinPlayer(r1, "R1");
        h.joinPlayer(b1, "B1");
        h.joinPlayer(b2, "B2");
        h.match.selectLobbyTeam(r1, TeamColor.RED);
        h.match.selectLobbyTeam(b1, TeamColor.BLUE);
        h.match.selectLobbyTeam(b2, TeamColor.BLUE);
        h.match.forceStart();
        h.startRoundFromKitSelection();

        h.match.handleUnexpectedDisconnect(b1, "B1");
        h.clock.advance(Duration.ofSeconds(65));
        assertTrue(h.rejoinRegistry.consumeValid(b1).isEmpty());

        h.platform.runAllDelayedTasks();
        assertTrue(h.match.playerState(b1).isEmpty());
        assertNotNull(h.pendingSnapshots.consume(b1));
        assertNull(h.pendingSnapshots.consume(b1), "Pending snapshot must clear after single consumption");
    }

    @Test
    void allOpponentsDisconnectMidMatchConcludesCleanlyWithoutHanging() {
        MatchTestHarness h = new MatchTestHarness(tempDir, GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 1, 3, false, false);
        UUID red = UUID.randomUUID();
        UUID blue = UUID.randomUUID();

        h.joinPlayer(red, "Red");
        h.joinPlayer(blue, "Blue");
        h.match.selectLobbyTeam(red, TeamColor.RED);
        h.match.selectLobbyTeam(blue, TeamColor.BLUE);
        h.match.forceStart();
        h.startRoundFromKitSelection();

        h.match.handleUnexpectedDisconnect(blue, "Blue");
        assertEquals(MatchState.MATCH_END, h.match.state());
        assertEquals(1, h.platform.matchEndEvents.size());
        assertTrue(h.platform.cancelledTimedOrbCount > 0);
    }
}
