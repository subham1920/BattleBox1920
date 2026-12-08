package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.BlockPos;
import io.github.subham1920.battlebox1920.arena.CuboidRegion;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoundEndEvaluatorTest {

    private static CenterCaptureTracker newCenterTracker() {
        return new CenterCaptureTracker(CuboidRegion.fromCenter3x3(new BlockPos(0, 64, 0)));
    }

    @Test
    void allTeamsDeadAwardsStrictMajorityOwnerImmediately() {
        CenterCaptureTracker tracker = newCenterTracker();
        // Red places 4 blocks
        tracker.recordPlacement(new BlockPos(-1, 64, -1), TeamColor.RED);
        tracker.recordPlacement(new BlockPos(0, 64, -1), TeamColor.RED);
        tracker.recordPlacement(new BlockPos(1, 64, -1), TeamColor.RED);
        tracker.recordPlacement(new BlockPos(-1, 64, 0), TeamColor.RED);
        // Blue places 2 blocks
        tracker.recordPlacement(new BlockPos(0, 64, 1), TeamColor.BLUE);
        tracker.recordPlacement(new BlockPos(1, 64, 1), TeamColor.BLUE);

        RoundEndEvaluator.Decision decision = RoundEndEvaluator.evaluateAfterElimination(
                Set.of(TeamColor.RED, TeamColor.BLUE),
                Set.of(),
                tracker,
                false
        );

        assertTrue(decision.endsRound());
        assertEquals(RoundEndEvaluator.DecisionType.END_WIN, decision.type());
        assertEquals(TeamColor.RED, decision.team());
    }

    @Test
    void allTeamsDeadWithZeroOrTiedCenterBlocksIsImmediateDraw() {
        CenterCaptureTracker emptyTracker = newCenterTracker();
        RoundEndEvaluator.Decision zeroDraw = RoundEndEvaluator.evaluateAfterElimination(
                Set.of(TeamColor.RED, TeamColor.BLUE),
                Set.of(),
                emptyTracker,
                false
        );
        assertEquals(RoundEndEvaluator.DecisionType.END_DRAW, zeroDraw.type());
        assertNull(zeroDraw.team());

        CenterCaptureTracker tiedTracker = newCenterTracker();
        for (int x = -1; x <= 1; x++) {
            tiedTracker.recordPlacement(new BlockPos(x, 64, -1), TeamColor.RED);
            tiedTracker.recordPlacement(new BlockPos(x, 64, 1), TeamColor.BLUE);
        }
        RoundEndEvaluator.Decision tiedDraw = RoundEndEvaluator.evaluateAfterElimination(
                Set.of(TeamColor.RED, TeamColor.BLUE),
                Set.of(),
                tiedTracker,
                true
        );
        assertEquals(RoundEndEvaluator.DecisionType.END_DRAW, tiedDraw.type());
        assertNull(tiedDraw.team());
    }

    @Test
    void enemyTeamWipedWithEndRoundOnTeamWipeFalseContinuesAndNotifiesSurvivor() {
        CenterCaptureTracker tracker = newCenterTracker();
        RoundEndEvaluator.Decision decision = RoundEndEvaluator.evaluateAfterElimination(
                Set.of(TeamColor.RED, TeamColor.BLUE),
                Set.of(TeamColor.BLUE),
                tracker,
                false
        );

        assertFalse(decision.endsRound());
        assertEquals(RoundEndEvaluator.DecisionType.CONTINUE_NOTIFY_CAPTURE, decision.type());
        assertEquals(TeamColor.BLUE, decision.team());
    }

    @Test
    void enemyTeamWipedWithEndRoundOnTeamWipeTrueWinsImmediately() {
        CenterCaptureTracker tracker = newCenterTracker();
        RoundEndEvaluator.Decision decision = RoundEndEvaluator.evaluateAfterElimination(
                Set.of(TeamColor.RED, TeamColor.BLUE),
                Set.of(TeamColor.RED),
                tracker,
                true
        );

        assertTrue(decision.endsRound());
        assertEquals(RoundEndEvaluator.DecisionType.END_WIN, decision.type());
        assertEquals(TeamColor.RED, decision.team());
    }

    @Test
    void soloTestStaysActiveWhileAliveAndResolvesWhenPlayerDies() {
        CenterCaptureTracker tracker = newCenterTracker();
        tracker.recordPlacement(new BlockPos(0, 64, 0), TeamColor.RED);

        RoundEndEvaluator.Decision aliveSolo = RoundEndEvaluator.evaluateAfterElimination(
                Set.of(TeamColor.RED),
                Set.of(TeamColor.RED),
                tracker,
                true
        );
        assertFalse(aliveSolo.endsRound());
        assertEquals(RoundEndEvaluator.DecisionType.CONTINUE, aliveSolo.type());

        RoundEndEvaluator.Decision deadSolo = RoundEndEvaluator.evaluateAfterElimination(
                Set.of(TeamColor.RED),
                Set.of(),
                tracker,
                true
        );
        assertTrue(deadSolo.endsRound());
        assertEquals(RoundEndEvaluator.DecisionType.END_WIN, deadSolo.type());
        assertEquals(TeamColor.RED, deadSolo.team());
    }

    @Test
    void doubleTriggerGuardAllowsOnlySingleResolutionPerRound() {
        RoundEndEvaluator.RoundGuard guard = new RoundEndEvaluator.RoundGuard();
        assertTrue(guard.tryMarkWipeCueSent());
        assertFalse(guard.tryMarkWipeCueSent());

        assertTrue(guard.tryResolve());
        assertFalse(guard.tryResolve());
        assertTrue(guard.isResolved());

        guard.reset();
        assertFalse(guard.isResolved());
        assertTrue(guard.tryResolve());
        assertTrue(guard.tryMarkWipeCueSent());
    }
}
