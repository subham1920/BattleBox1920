package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.arena.reset.ArenaResetStrategy;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.config.ServerMode;
import io.github.subham1920.battlebox1920.item.CustomItemFactory;
import io.github.subham1920.battlebox1920.item.CustomItemRegistry;
import io.github.subham1920.battlebox1920.kit.KitLoadoutApplier;
import io.github.subham1920.battlebox1920.kit.KitSelectionTracker;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.data.BlockData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;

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

    @Test
    void disconnectInWaitingOrWithRejoinDisabledPreservesPendingSnapshot() {
        // Case A: Quit event fires while player.isOnline() is still true in WAITING (MULTI_ARENA)
        MatchTestHarness h1 = new MatchTestHarness(
                tempDir.resolve("wait"), GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 1, 1, false, false
        );
        UUID p1 = UUID.randomUUID();
        h1.joinPlayer(p1, "Alice");
        h1.match.handleUnexpectedDisconnect(p1, "Alice");
        assertTrue(h1.match.playerState(p1).isEmpty());
        assertTrue(h1.pendingSnapshots.peek(p1).isPresent(),
                "Expected pre-match snapshot to be preserved for next login after unexpected disconnect");

        // Case B: Quit mid-ACTIVE with rejoin.enabled = false
        MatchTestHarness h2 = new MatchTestHarness(
                tempDir.resolve("disabled"), GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 1, 1, false, false
        );
        h2.config = new BattleBoxConfig(
                ServerMode.MULTI_ARENA,
                GameModeType.STANDALONE_4V4,
                h2.config.rules(),
                h2.config.arenaReset(),
                h2.config.storage(),
                false,
                new BattleBoxConfig.RejoinConfig(false, 60, true),
                false
        );
        UUID r1 = UUID.randomUUID(), b1 = UUID.randomUUID();
        h2.joinPlayer(r1, "R1");
        h2.joinPlayer(b1, "B1");
        h2.match.forceStart();
        h2.startRoundFromKitSelection();

        h2.match.handleUnexpectedDisconnect(r1, "R1");
        assertTrue(h2.pendingSnapshots.peek(r1).isPresent(),
                "Expected rejoin-disabled unexpected disconnect to store pending snapshot");
    }

    @Test
    void autoRejoinDisabledParksPlayerOutsideArenaWithoutLosingGraceAndRecapturesOnRejoin() {
        MatchTestHarness h = new MatchTestHarness(
                tempDir.resolve("park"), GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 2, 2, false, false
        );
        UUID r1 = UUID.randomUUID(), b1 = UUID.randomUUID(), b2 = UUID.randomUUID();
        h.joinPlayer(r1, "R1");
        h.joinPlayer(b1, "B1");
        h.joinPlayer(b2, "B2");
        h.match.selectLobbyTeam(r1, TeamColor.RED);
        h.match.selectLobbyTeam(b1, TeamColor.BLUE);
        h.match.selectLobbyTeam(b2, TeamColor.BLUE);
        h.match.forceStart();
        h.startRoundFromKitSelection();

        h.match.handleUnexpectedDisconnect(b1, "B1");
        RejoinSession session = h.rejoinRegistry.peekValid(b1).orElseThrow();

        // Reconnect with autoRejoinOnConnect=false parks outside arena while keeping RejoinSession active
        h.platform.onlinePlayers.add(b1);
        h.platform.restoredPlayers.clear();
        assertTrue(h.match.parkReconnectingPlayerOutsideArena(b1));
        assertTrue(h.platform.restoredPlayers.contains(b1));
        assertTrue(h.rejoinRegistry.peekValid(b1).isPresent());
        assertTrue(h.match.playerState(b1).orElseThrow().isParkedOutsideArena());

        // Subsequent /bb rejoin recaptures snapshot cleanly and re-enters match
        assertTrue(h.match.rejoinPlayer(b1, "B1", session));
        assertTrue(h.rejoinRegistry.consumeIfMatches(b1, session));
        assertFalse(h.match.playerState(b1).orElseThrow().isDisconnected());
        assertFalse(h.match.playerState(b1).orElseThrow().isParkedOutsideArena());
    }

    @Test
    void reconnectDuringInterRoundResettingSucceedsSeamlesslyIntoNextRound() {
        CompletableFuture<Void> pendingReset = new CompletableFuture<>();
        MatchTestHarness h = new MatchTestHarness(
                tempDir.resolve("inter"), GameModeType.STANDALONE_4V4, ServerMode.MULTI_ARENA, 2, 2, false, false
        );
        BattleBoxMatch match = new BattleBoxMatch(
                h.match.arena(),
                () -> h.config,
                new ArenaResetStrategy() {
                    @Override public String id() { return "CTRL"; }
                    @Override public CompletableFuture<Void> captureBaseline(ArenaDefinition arena) {
                        return CompletableFuture.completedFuture(null);
                    }
                    @Override public void recordBlockChange(Location location, BlockData originalData) { }
                    @Override public CompletableFuture<Void> resetArena(ArenaDefinition arena) {
                        return pendingReset;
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
                Logger.getLogger("InterRoundRejoinTest"),
                h.removedCallbacks::add,
                ignored -> { }
        );

        UUID r1 = UUID.randomUUID(), b1 = UUID.randomUUID(), b2 = UUID.randomUUID();
        h.platform.onlinePlayers.addAll(List.of(r1, b1, b2));
        match.joinPlayer(r1, "R1");
        match.joinPlayer(b1, "B1");
        match.joinPlayer(b2, "B2");
        match.selectLobbyTeam(r1, TeamColor.RED);
        match.selectLobbyTeam(b1, TeamColor.BLUE);
        match.selectLobbyTeam(b2, TeamColor.BLUE);
        match.forceStart();
        for (int i = 0; i < 16; i++) match.tickSecond(); // -> ACTIVE

        match.handleUnexpectedDisconnect(b1, "B1");
        RejoinSession session = h.rejoinRegistry.peekValid(b1).orElseThrow();

        // Red caps -> ROUND_END -> inter-round RESETTING
        MatchPlayerState r1State = match.playerState(r1).orElseThrow();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                match.onCenterBlockPlaced(new io.github.subham1920.battlebox1920.arena.BlockPos(x, 64, z), r1State);
            }
        }
        for (int i = 0; i < 6; i++) match.tickSecond();
        assertEquals(MatchState.RESETTING, match.state());

        // Reconnect during inter-round RESETTING succeeds without burning session before next round
        assertTrue(match.rejoinPlayer(b1, "B1", session));
        assertTrue(h.rejoinRegistry.consumeIfMatches(b1, session));

        // Reset finishes -> Round 2 KIT_SELECTION includes reconnected B1, grace expiry does not evict
        pendingReset.complete(null);
        assertEquals(MatchState.KIT_SELECTION, match.state());
        assertFalse(match.playerState(b1).orElseThrow().isDisconnected());
        assertTrue(match.playerState(b1).orElseThrow().isAlive());
        h.platform.runAllDelayedTasks();
        assertTrue(match.playerState(b1).isPresent());
    }
}
