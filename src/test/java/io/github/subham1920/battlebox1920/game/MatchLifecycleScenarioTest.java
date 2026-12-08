package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.BlockPos;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.config.ServerMode;
import io.github.subham1920.battlebox1920.storage.RoundOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatchLifecycleScenarioTest {

    @TempDir
    Path tempDir;

    @Test
    void fullThreeRoundStandaloneMatchWithCaptureTimeoutAndDrawScoring() {
        MatchTestHarness h = new MatchTestHarness(tempDir, GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 2, 3, false, false);
        UUID r1 = UUID.randomUUID();
        UUID r2 = UUID.randomUUID();
        UUID b1 = UUID.randomUUID();
        UUID b2 = UUID.randomUUID();

        h.joinPlayer(r1, "RedOne");
        h.joinPlayer(r2, "RedTwo");
        h.joinPlayer(b1, "BlueOne");
        h.joinPlayer(b2, "BlueTwo");
        h.match.selectLobbyTeam(r1, TeamColor.RED);
        h.match.selectLobbyTeam(r2, TeamColor.RED);
        h.match.selectLobbyTeam(b1, TeamColor.BLUE);
        h.match.selectLobbyTeam(b2, TeamColor.BLUE);

        assertEquals(MatchState.STARTING, h.match.state());
        h.match.forceStart();
        assertEquals(MatchState.KIT_SELECTION, h.match.state());
        assertEquals(1, h.match.currentRound());
        assertEquals(3, h.match.totalRounds());

        // Round 1: Red wins by 9/9 capture + 1 kill
        h.startRoundFromKitSelection();
        assertEquals(MatchState.ACTIVE, h.match.state());
        h.match.handleElimination(b1, "BlueOne", r1);
        h.fillAllCenterBlocks(r1);
        assertEquals(MatchState.ROUND_END, h.match.state());
        assertTrue(h.platform.roundEndEvents.getFirst().fullCapture());
        assertEquals(TeamColor.RED, h.platform.roundEndEvents.getFirst().winner());

        // Advance to Round 2
        h.advancePhaseToNextRoundOrEnd();
        assertEquals(MatchState.KIT_SELECTION, h.match.state());
        assertEquals(2, h.match.currentRound());
        h.startRoundFromKitSelection();

        // Round 2: Blue holds 5-2 majority when timer hits 0
        MatchPlayerState b1State = h.match.playerState(b1).orElseThrow();
        MatchPlayerState r2State = h.match.playerState(r2).orElseThrow();
        h.match.onCenterBlockPlaced(new BlockPos(-1, 64, -1), b1State);
        h.match.onCenterBlockPlaced(new BlockPos(0, 64, -1), b1State);
        h.match.onCenterBlockPlaced(new BlockPos(1, 64, -1), b1State);
        h.match.onCenterBlockPlaced(new BlockPos(-1, 64, 0), b1State);
        h.match.onCenterBlockPlaced(new BlockPos(0, 64, 0), b1State);
        h.match.onCenterBlockPlaced(new BlockPos(0, 64, 1), r2State);
        h.match.onCenterBlockPlaced(new BlockPos(1, 64, 1), r2State);
        h.tickSeconds(61);
        assertEquals(MatchState.ROUND_END, h.match.state());
        assertEquals(TeamColor.BLUE, h.platform.roundEndEvents.get(1).winner());
        assertFalse(h.platform.roundEndEvents.get(1).fullCapture());

        // Advance to Round 3: 0-0 timeout draw
        h.advancePhaseToNextRoundOrEnd();
        h.startRoundFromKitSelection();
        h.tickSeconds(61);
        assertEquals(MatchState.ROUND_END, h.match.state());
        assertNull(h.platform.roundEndEvents.get(2).winner());
        assertEquals(RoundOutcome.DRAW, h.platform.roundEndEvents.get(2).outcomes().get(TeamColor.RED));

        // Match concludes (Red: 80*2 + 15 kill + 30*2 draw split = 235; Blue: 80*2 + 30*2 = 220)
        h.advancePhaseToNextRoundOrEnd();
        assertEquals(MatchState.MATCH_END, h.match.state());
        assertEquals(235, h.match.teamScore(TeamColor.RED));
        assertEquals(220, h.match.teamScore(TeamColor.BLUE));
        assertEquals(95 + 30, h.match.playerState(r1).orElseThrow().matchPoints()); // 80 win + 15 kill + 30 draw = 125
        assertEquals(80 + 30, h.match.playerState(r2).orElseThrow().matchPoints());
        assertEquals(TeamColor.RED, h.platform.matchEndEvents.getFirst().winner());

        h.advancePhaseToNextRoundOrEnd();
        assertEquals(MatchState.WAITING, h.match.state());
        assertEquals(4, h.platform.restoredPlayers.size());
    }

    @Test
    void fourTeamRoundRobinStandingsAndTieMatchResult() {
        MatchTestHarness h = new MatchTestHarness(tempDir, GameModeType.ROUND_ROBIN_4X4, ServerMode.MULTI_ARENA, 1, 2, false, false);
        UUID red = UUID.randomUUID();
        UUID blue = UUID.randomUUID();
        UUID lime = UUID.randomUUID();
        UUID yellow = UUID.randomUUID();

        h.joinPlayer(red, "Red");
        h.joinPlayer(blue, "Blue");
        h.joinPlayer(lime, "Lime");
        h.joinPlayer(yellow, "Yellow");
        h.match.selectLobbyTeam(red, TeamColor.RED);
        h.match.selectLobbyTeam(blue, TeamColor.BLUE);
        h.match.selectLobbyTeam(lime, TeamColor.LIME);
        h.match.selectLobbyTeam(yellow, TeamColor.YELLOW);

        h.match.forceStart();
        // Round 1: Red wins via 9/9
        h.startRoundFromKitSelection();
        h.fillAllCenterBlocks(red);
        h.advancePhaseToNextRoundOrEnd();

        // Round 2: Blue wins via 9/9 -> Red 160, Blue 160, Lime 0, Yellow 0 -> tie match!
        h.startRoundFromKitSelection();
        h.fillAllCenterBlocks(blue);
        h.advancePhaseToNextRoundOrEnd();

        assertEquals(MatchState.MATCH_END, h.match.state());
        assertEquals(160, h.match.teamScore(TeamColor.RED));
        assertEquals(160, h.match.teamScore(TeamColor.BLUE));
        assertEquals(0, h.match.teamScore(TeamColor.LIME));
        assertEquals(0, h.match.teamScore(TeamColor.YELLOW));
        assertNull(h.platform.matchEndEvents.getFirst().winner(), "Top tie across Red and Blue should end in a draw");
        // Both win=1 and others won=false recorded
        long matchWinnersRecorded = h.statsRepository.matchResults.stream().filter(MatchTestHarness.RecordedMatchResult::won).count();
        assertEquals(0, matchWinnersRecorded);
    }

    @Test
    void startingCountdownAbortsBelowMinPlayersAndRestartsWhenFilled() {
        MatchTestHarness h = new MatchTestHarness(tempDir, GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 2, 1, false, false);
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();

        h.joinPlayer(p1, "One");
        assertEquals(MatchState.WAITING, h.match.state());

        h.joinPlayer(p2, "Two");
        assertEquals(MatchState.STARTING, h.match.state());
        h.tickSeconds(3);

        h.match.leavePlayer(p2, "Two", false);
        assertEquals(MatchState.WAITING, h.match.state());
        assertTrue(h.platform.sentMessageKeys.contains("match.countdown-cancelled"));

        h.joinPlayer(p2, "Two");
        assertEquals(MatchState.STARTING, h.match.state());
    }

    @Test
    void dedicatedModeResetsScoresKitsTeamsAndHudCleanlyBetweenMatches() {
        MatchTestHarness h = new MatchTestHarness(tempDir, GameModeType.STANDALONE_4V4, ServerMode.DEDICATED, 1, 1, false, false);
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();

        h.joinPlayer(p1, "One");
        h.joinPlayer(p2, "Two");
        h.match.selectLobbyTeam(p1, TeamColor.RED);
        h.match.selectLobbyTeam(p2, TeamColor.BLUE);
        h.match.forceStart();
        h.startRoundFromKitSelection();
        h.match.handleElimination(p2, "Two", p1);
        h.fillAllCenterBlocks(p1);
        h.advancePhaseToNextRoundOrEnd(); // MATCH_END
        assertEquals(MatchState.MATCH_END, h.match.state());

        h.advancePhaseToNextRoundOrEnd(); // DEDICATED reset to STARTING with zero leakage
        assertEquals(MatchState.STARTING, h.match.state());
        assertEquals(0, h.match.currentRound());
        assertEquals(0, h.match.teamScore(TeamColor.RED));
        assertEquals(0, h.match.teamScore(TeamColor.BLUE));
        assertTrue(h.match.kitTracker().getSelectedKitId(p1).isEmpty());
        assertNull(h.match.lobbyTeamOf(p1));
        assertEquals(0, h.match.playerState(p1).orElseThrow().matchPoints());
        assertEquals(0, h.match.playerState(p1).orElseThrow().matchKills());
        assertEquals(0, h.match.playerState(p2).orElseThrow().matchDeaths());
        assertTrue(h.platform.hudClearedCount > 0);
        assertEquals(2, h.platform.dedicatedResetPlayers.size());
    }

    @Test
    void midMatchAbortAndShutdownRestoreSnapshotsCancelOrbsAndResetArena() {
        MatchTestHarness h1 = new MatchTestHarness(tempDir.resolve("a"), GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 1, 2, false, false);
        UUID a1 = UUID.randomUUID();
        UUID a2 = UUID.randomUUID();
        h1.joinPlayer(a1, "A1");
        h1.joinPlayer(a2, "A2");
        h1.match.forceStart();
        h1.startRoundFromKitSelection();

        h1.match.abortAndRestore("Stopped by admin");
        assertEquals(MatchState.WAITING, h1.match.state());
        assertEquals(2, h1.platform.restoredPlayers.size());
        assertTrue(h1.platform.cancelledTimedOrbCount > 0);
        assertTrue(h1.resetStrategy.resetCalls.get() >= 1);

        // Plugin disable / shutdown restores synchronously
        MatchTestHarness h2 = new MatchTestHarness(tempDir.resolve("b"), GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 1, 2, false, false);
        UUID s1 = UUID.randomUUID();
        UUID s2 = UUID.randomUUID();
        h2.joinPlayer(s1, "S1");
        h2.joinPlayer(s2, "S2");
        h2.match.forceStart();
        h2.startRoundFromKitSelection();

        h2.match.shutdown();
        assertEquals(MatchState.WAITING, h2.match.state());
        assertEquals(2, h2.platform.syncShutdownRestored.size());
        assertTrue(h2.platform.cancelledTimedOrbCount > 0);
    }
}
