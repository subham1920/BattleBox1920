package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaTeamPair;
import io.github.subham1920.battlebox1920.arena.BlockPos;
import io.github.subham1920.battlebox1920.arena.CuboidRegion;
import io.github.subham1920.battlebox1920.arena.SpawnPoint;
import io.github.subham1920.battlebox1920.arena.TeamArenaData;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.arena.reset.ArenaResetStrategy;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.config.ServerMode;
import io.github.subham1920.battlebox1920.item.CustomItemFactory;
import io.github.subham1920.battlebox1920.item.CustomItemRegistry;
import io.github.subham1920.battlebox1920.kit.KitLoadoutApplier;
import io.github.subham1920.battlebox1920.storage.RoundOutcome;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.data.BlockData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;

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

    @Test
    void failedResetOrBaselineCaptureRecoversMatchBackToWaitingInsteadOfSticking() {
        AtomicBoolean failBaseline = new AtomicBoolean(true);
        AtomicBoolean failReset = new AtomicBoolean(false);
        MatchTestHarness h = new MatchTestHarness(
                tempDir.resolve("failedReset"), GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 1, 2, false, false
        );
        BattleBoxMatch match = new BattleBoxMatch(
                h.match.arena(),
                () -> h.config,
                new ArenaResetStrategy() {
                    @Override public String id() { return "FAILABLE"; }
                    @Override public CompletableFuture<Void> captureBaseline(ArenaDefinition arena) {
                        return failBaseline.get()
                                ? CompletableFuture.failedFuture(new RuntimeException("Simulated baseline failure"))
                                : CompletableFuture.completedFuture(null);
                    }
                    @Override public void recordBlockChange(Location location, BlockData originalData) { }
                    @Override public CompletableFuture<Void> resetArena(ArenaDefinition arena) {
                        return failReset.get()
                                ? CompletableFuture.failedFuture(new RuntimeException("Simulated reset failure"))
                                : CompletableFuture.completedFuture(null);
                    }
                    @Override public CompletableFuture<Void> fillCenterNeutral(ArenaDefinition arena, CenterMaterialType mat) {
                        return CompletableFuture.completedFuture(null);
                    }
                },
                h.kitManager,
                new KitLoadoutApplier(
                        new NamespacedKey("battlebox1920", "locked_armor"),
                        new CustomItemRegistry(),
                        new CustomItemFactory(new CustomItemRegistry())
                ),
                h.statsRepository,
                h.rejoinRegistry,
                h.pendingSnapshots,
                h.platform,
                Logger.getLogger("FailedResetRecoveryTest"),
                h.removedCallbacks::add,
                ignored -> { }
        );

        UUID p1 = UUID.randomUUID(), p2 = UUID.randomUUID();
        h.platform.onlinePlayers.addAll(List.of(p1, p2));
        match.joinPlayer(p1, "P1");
        match.joinPlayer(p2, "P2");
        match.forceStart();

        assertEquals(MatchState.WAITING, match.state());
        assertTrue(match.canJoin());
        assertEquals(2, h.platform.restoredPlayers.size());

        // Case B: failed inter-round reset recovers cleanly to WAITING
        failBaseline.set(false);
        failReset.set(true);
        h.platform.restoredPlayers.clear();
        match.joinPlayer(p1, "P1");
        match.joinPlayer(p2, "P2");
        match.selectLobbyTeam(p1, TeamColor.RED);
        match.selectLobbyTeam(p2, TeamColor.BLUE);
        match.forceStart();
        for (int i = 0; i < 16; i++) match.tickSecond(); // -> ACTIVE
        MatchPlayerState p1State = match.playerState(p1).orElseThrow();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                match.onCenterBlockPlaced(new BlockPos(x, 64, z), p1State);
            }
        }
        for (int i = 0; i < 6; i++) match.tickSecond(); // trigger inter-round reset failure

        assertEquals(MatchState.WAITING, match.state());
        assertTrue(match.canJoin());
        assertEquals(2, h.platform.restoredPlayers.size());
    }

    @Test
    void perArenaMinPlayersRoundsAndLimeVsYellowPairWorkEndToEnd() {
        MatchTestHarness h = new MatchTestHarness(
                tempDir.resolve("customArena"), GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 2, 1, false, false
        );
        Map<TeamColor, TeamArenaData> limeYellowTeams = new EnumMap<>(TeamColor.class);
        limeYellowTeams.put(TeamColor.LIME, new TeamArenaData(new SpawnPoint(100, 65, 0, 0, 0), null));
        limeYellowTeams.put(TeamColor.YELLOW, new TeamArenaData(new SpawnPoint(120, 65, 0, 0, 0), null));
        ArenaDefinition customArena = new ArenaDefinition(
                "bb2",
                "Green vs Yellow",
                "world",
                false,
                true,
                GameModeType.STANDALONE_4V4,
                ArenaTeamPair.LIME_VS_YELLOW,
                CenterMaterialType.CONCRETE,
                4,
                3,
                60,
                15,
                new SpawnPoint(110, 80, 0, 0, 0),
                new SpawnPoint(110, 82, 0, 0, 0),
                new CuboidRegion(new BlockPos(90, 40, -20), new BlockPos(130, 100, 20)),
                CuboidRegion.fromCenter3x3(new BlockPos(110, 64, 0)),
                limeYellowTeams
        );

        BattleBoxConfig cfg = BattleBoxConfig.defaults();
        BattleBoxMatch match = new BattleBoxMatch(
                customArena,
                () -> cfg,
                h.resetStrategy,
                h.kitManager,
                new KitLoadoutApplier(
                        new NamespacedKey("battlebox1920", "locked_armor"),
                        new CustomItemRegistry(),
                        new CustomItemFactory(new CustomItemRegistry())
                ),
                h.statsRepository,
                h.rejoinRegistry,
                h.pendingSnapshots,
                h.platform,
                Logger.getLogger("CustomArenaScenarioTest"),
                h.removedCallbacks::add,
                ignored -> { }
        );

        assertEquals(4, match.totalRounds());
        assertEquals(3, match.minPlayersToStart());

        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID p3 = UUID.randomUUID();
        h.platform.onlinePlayers.addAll(List.of(p1, p2, p3));

        match.joinPlayer(p1, "One");
        match.joinPlayer(p2, "Two");
        assertEquals(MatchState.WAITING, match.state(), "Should wait for minPlayers=3 before starting countdown");

        assertEquals(TeamRoster.LobbyTeamResult.INVALID_TEAM, match.selectLobbyTeam(p1, TeamColor.RED));
        assertEquals(TeamRoster.LobbyTeamResult.JOINED, match.selectLobbyTeam(p1, TeamColor.LIME));
        assertEquals(TeamRoster.LobbyTeamResult.JOINED, match.selectLobbyTeam(p2, TeamColor.YELLOW));

        match.joinPlayer(p3, "Three");
        assertEquals(MatchState.STARTING, match.state(), "Reaching minPlayers=3 must start countdown");

        match.leavePlayer(p3, "Three", false);
        assertEquals(MatchState.WAITING, match.state(), "Dropping below minPlayers=3 cancels countdown");
    }
}
