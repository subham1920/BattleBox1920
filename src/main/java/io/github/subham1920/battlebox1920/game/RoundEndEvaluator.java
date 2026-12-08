package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Pure, deterministic round-end evaluator enforcing authentic MCCI majority-capture
 * tiebreaks, optional team-wipe ending, solo-test safety, and double-trigger idempotency.
 */
public final class RoundEndEvaluator {

    public enum DecisionType {
        END_WIN,
        END_DRAW,
        CONTINUE_NOTIFY_CAPTURE,
        CONTINUE
    }

    public record Decision(
            @NotNull DecisionType type,
            @Nullable TeamColor team
    ) {
        public Decision {
            Objects.requireNonNull(type, "type");
        }

        public boolean endsRound() {
            return type == DecisionType.END_WIN || type == DecisionType.END_DRAW;
        }
    }

    private RoundEndEvaluator() {
    }

    /**
     * Evaluates whether the active round should resolve or continue after an elimination
     * or disconnect elimination.
     */
    public static @NotNull Decision evaluateAfterElimination(
            @NotNull Set<TeamColor> participatingTeams,
            @NotNull Set<TeamColor> aliveTeams,
            @NotNull CenterCaptureTracker centerTracker,
            boolean endRoundOnTeamWipe
    ) {
        Objects.requireNonNull(participatingTeams, "participatingTeams");
        Objects.requireNonNull(aliveTeams, "aliveTeams");
        Objects.requireNonNull(centerTracker, "centerTracker");

        if (aliveTeams.isEmpty()) {
            return evaluateTimeout(centerTracker);
        }

        if (participatingTeams.size() >= 2 && aliveTeams.size() == 1) {
            TeamColor survivor = aliveTeams.iterator().next();
            if (endRoundOnTeamWipe) {
                return new Decision(DecisionType.END_WIN, survivor);
            }
            return new Decision(DecisionType.CONTINUE_NOTIFY_CAPTURE, survivor);
        }

        return new Decision(DecisionType.CONTINUE, null);
    }

    /**
     * Resolves strict majority 3x3 capture on timeout (or total mutual wipe).
     */
    public static @NotNull Decision evaluateTimeout(@NotNull CenterCaptureTracker centerTracker) {
        Objects.requireNonNull(centerTracker, "centerTracker");
        Optional<TeamColor> winner = centerTracker.resolveTimeoutWinner();
        return winner.map(team -> new Decision(DecisionType.END_WIN, team))
                .orElseGet(() -> new Decision(DecisionType.END_DRAW, null));
    }

    /**
     * Per-round atomic idempotency guard ensuring simultaneous deaths, timeouts,
     * and full captures resolve {@code endRound} at most once per round.
     */
    public static final class RoundGuard {
        private final AtomicBoolean resolved = new AtomicBoolean(false);
        private final AtomicBoolean wipeCueSent = new AtomicBoolean(false);

        public void reset() {
            resolved.set(false);
            wipeCueSent.set(false);
        }

        public boolean tryResolve() {
            return resolved.compareAndSet(false, true);
        }

        public boolean tryMarkWipeCueSent() {
            return wipeCueSent.compareAndSet(false, true);
        }

        public boolean isResolved() {
            return resolved.get();
        }
    }
}
