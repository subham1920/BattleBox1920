package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.BlockPos;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.config.ServerMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CaptureAndRoundEndScenarioTest {

    @TempDir
    Path tempDir;

    @Test
    void breakingOpponentWoolThenPlacingFinalBlockTriggersInstantFullCapture() {
        MatchTestHarness h = new MatchTestHarness(tempDir, GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 1, 1, false, false);
        UUID red = UUID.randomUUID();
        UUID blue = UUID.randomUUID();
        h.joinPlayer(red, "Red");
        h.joinPlayer(blue, "Blue");
        h.match.selectLobbyTeam(red, TeamColor.RED);
        h.match.selectLobbyTeam(blue, TeamColor.BLUE);
        h.match.forceStart();
        h.startRoundFromKitSelection();

        MatchPlayerState redState = h.match.playerState(red).orElseThrow();
        MatchPlayerState blueState = h.match.playerState(blue).orElseThrow();

        // Blue owns center block (0,64,0); Red fills the other 8
        h.match.onCenterBlockPlaced(new BlockPos(0, 64, 0), blueState);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x != 0 || z != 0) {
                    h.match.onCenterBlockPlaced(new BlockPos(x, 64, z), redState);
                }
            }
        }
        assertEquals(MatchState.ACTIVE, h.match.state());

        // Red breaks Blue's center block, then places Red concrete
        h.match.onCenterBlockBroken(new BlockPos(0, 64, 0));
        assertEquals(MatchState.ACTIVE, h.match.state());
        h.match.onCenterBlockPlaced(new BlockPos(0, 64, 0), redState);

        assertEquals(MatchState.ROUND_END, h.match.state());
        assertEquals(TeamColor.RED, h.platform.roundEndEvents.getFirst().winner());
        assertTrue(h.platform.roundEndEvents.getFirst().fullCapture());
    }

    @Test
    void timeoutStrictMajorityAndMultiTeamTieRules() {
        // Three-way 3-3-3 tie in 4x4 draws cleanly
        MatchTestHarness h = new MatchTestHarness(tempDir, GameModeType.ROUND_ROBIN_4X4, ServerMode.MULTI_ARENA, 1, 1, false, false);
        UUID red = UUID.randomUUID();
        UUID blue = UUID.randomUUID();
        UUID lime = UUID.randomUUID();
        h.joinPlayer(red, "Red");
        h.joinPlayer(blue, "Blue");
        h.joinPlayer(lime, "Lime");
        h.match.selectLobbyTeam(red, TeamColor.RED);
        h.match.selectLobbyTeam(blue, TeamColor.BLUE);
        h.match.selectLobbyTeam(lime, TeamColor.LIME);
        h.match.forceStart();
        h.startRoundFromKitSelection();

        for (int x = -1; x <= 1; x++) {
            h.match.onCenterBlockPlaced(new BlockPos(x, 64, -1), h.match.playerState(red).orElseThrow());
            h.match.onCenterBlockPlaced(new BlockPos(x, 64, 0), h.match.playerState(blue).orElseThrow());
            h.match.onCenterBlockPlaced(new BlockPos(x, 64, 1), h.match.playerState(lime).orElseThrow());
        }
        h.tickSeconds(61);
        assertEquals(MatchState.ROUND_END, h.match.state());
        assertNull(h.platform.roundEndEvents.getFirst().winner());
    }

    @Test
    void enemyWipedWithWipeDisabledStaysActiveAndAwardsWipedMajorityOnTimeout() {
        // Case A: Survivor caps all 9 after cue -> wins
        MatchTestHarness hCap = new MatchTestHarness(tempDir.resolve("cap"), GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 1, 1, false, false);
        UUID rA = UUID.randomUUID();
        UUID bA = UUID.randomUUID();
        hCap.joinPlayer(rA, "RA");
        hCap.joinPlayer(bA, "BA");
        hCap.match.selectLobbyTeam(rA, TeamColor.RED);
        hCap.match.selectLobbyTeam(bA, TeamColor.BLUE);
        hCap.match.forceStart();
        hCap.startRoundFromKitSelection();

        hCap.match.handleElimination(bA, "BA", rA);
        assertEquals(MatchState.ACTIVE, hCap.match.state());
        assertTrue(hCap.platform.sentMessageKeys.contains("match.all-opponents-eliminated"));
        hCap.fillAllCenterBlocks(rA);
        assertEquals(MatchState.ROUND_END, hCap.match.state());
        assertEquals(TeamColor.RED, hCap.platform.roundEndEvents.getFirst().winner());

        // Case B: Eliminated Blue placed 5/9 blocks before dying; survivor Red fails to cap in time -> Blue wins on timeout!
        MatchTestHarness hTimeout = new MatchTestHarness(tempDir.resolve("to"), GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 1, 1, false, false);
        UUID rB = UUID.randomUUID();
        UUID bB = UUID.randomUUID();
        hTimeout.joinPlayer(rB, "RB");
        hTimeout.joinPlayer(bB, "BB");
        hTimeout.match.selectLobbyTeam(rB, TeamColor.RED);
        hTimeout.match.selectLobbyTeam(bB, TeamColor.BLUE);
        hTimeout.match.forceStart();
        hTimeout.startRoundFromKitSelection();

        MatchPlayerState blueState = hTimeout.match.playerState(bB).orElseThrow();
        hTimeout.match.onCenterBlockPlaced(new BlockPos(-1, 64, -1), blueState);
        hTimeout.match.onCenterBlockPlaced(new BlockPos(0, 64, -1), blueState);
        hTimeout.match.onCenterBlockPlaced(new BlockPos(1, 64, -1), blueState);
        hTimeout.match.onCenterBlockPlaced(new BlockPos(-1, 64, 0), blueState);
        hTimeout.match.onCenterBlockPlaced(new BlockPos(0, 64, 0), blueState);

        hTimeout.match.handleElimination(bB, "BB", rB);
        assertEquals(MatchState.ACTIVE, hTimeout.match.state());
        hTimeout.tickSeconds(61);
        assertEquals(MatchState.ROUND_END, hTimeout.match.state());
        assertEquals(TeamColor.BLUE, hTimeout.platform.roundEndEvents.getFirst().winner());
    }

    @Test
    void simultaneousAllTeamsWipeResolvesOnceViaMajorityOrDraw() {
        // Mutual wipe with majority -> Red wins immediately, resolved once
        MatchTestHarness hWin = new MatchTestHarness(tempDir.resolve("mwin"), GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 1, 1, false, false);
        UUID r1 = UUID.randomUUID();
        UUID b1 = UUID.randomUUID();
        hWin.joinPlayer(r1, "R1");
        hWin.joinPlayer(b1, "B1");
        hWin.match.selectLobbyTeam(r1, TeamColor.RED);
        hWin.match.selectLobbyTeam(b1, TeamColor.BLUE);
        hWin.match.forceStart();
        hWin.startRoundFromKitSelection();

        hWin.match.onCenterBlockPlaced(new BlockPos(0, 64, 0), hWin.match.playerState(r1).orElseThrow());
        hWin.match.handleElimination(r1, "R1", b1);
        hWin.match.handleElimination(b1, "B1", r1);
        hWin.match.handleElimination(b1, "B1", r1); // duplicate call guard

        assertEquals(MatchState.ROUND_END, hWin.match.state());
        assertEquals(1, hWin.platform.roundEndEvents.size());
        assertEquals(TeamColor.RED, hWin.platform.roundEndEvents.getFirst().winner());
        assertEquals(2, hWin.statsRepository.roundResults.size());

        // Mutual wipe with 0-0 -> instant draw
        MatchTestHarness hDraw = new MatchTestHarness(tempDir.resolve("mdraw"), GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 1, 1, false, false);
        UUID r2 = UUID.randomUUID();
        UUID b2 = UUID.randomUUID();
        hDraw.joinPlayer(r2, "R2");
        hDraw.joinPlayer(b2, "B2");
        hDraw.match.selectLobbyTeam(r2, TeamColor.RED);
        hDraw.match.selectLobbyTeam(b2, TeamColor.BLUE);
        hDraw.match.forceStart();
        hDraw.startRoundFromKitSelection();

        hDraw.match.handleElimination(r2, "R2", b2);
        hDraw.match.handleElimination(b2, "B2", r2);
        assertEquals(MatchState.ROUND_END, hDraw.match.state());
        assertNull(hDraw.platform.roundEndEvents.getFirst().winner());
    }

    @Test
    void soloAdminTestStaysActiveWhileAliveAndResolvesOnDeath() {
        MatchTestHarness h = new MatchTestHarness(tempDir, GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 1, 1, true, false);
        UUID admin = UUID.randomUUID();
        h.joinPlayer(admin, "Admin");
        assertTrue(h.match.forceStart());
        h.startRoundFromKitSelection();
        assertEquals(MatchState.ACTIVE, h.match.state());

        h.match.onCenterBlockPlaced(new BlockPos(0, 64, 0), h.match.playerState(admin).orElseThrow());
        assertEquals(MatchState.ACTIVE, h.match.state());

        h.match.handleElimination(admin, "Admin", null);
        assertEquals(MatchState.ROUND_END, h.match.state());
        assertEquals(1, h.platform.roundEndEvents.size());
        assertFalse(h.platform.roundEndEvents.getFirst().fullCapture());
    }
}
