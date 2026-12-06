package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.storage.RoundOutcome;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

/**
 * Pure scoring calculator using {@link BattleBoxConfig.RulesConfig} settings.
 */
public final class ScoreCalculator {

    private final int pointsPerKill;
    private final int pointsRoundWinSplit;
    private final int pointsRoundDrawSplit;

    public ScoreCalculator(@NotNull BattleBoxConfig.RulesConfig rules) {
        Objects.requireNonNull(rules, "rules");
        this.pointsPerKill = Math.max(0, rules.pointsPerKill());
        this.pointsRoundWinSplit = Math.max(0, rules.pointsRoundWinSplit());
        this.pointsRoundDrawSplit = Math.max(0, rules.pointsRoundDrawSplit());
    }

    public ScoreCalculator(int pointsPerKill, int pointsRoundWinSplit, int pointsRoundDrawSplit) {
        this.pointsPerKill = Math.max(0, pointsPerKill);
        this.pointsRoundWinSplit = Math.max(0, pointsRoundWinSplit);
        this.pointsRoundDrawSplit = Math.max(0, pointsRoundDrawSplit);
    }

    public int pointsPerKill() {
        return pointsPerKill;
    }

    public int killPoints(int kills) {
        return Math.max(0, kills) * pointsPerKill;
    }

    public int roundWinBonus(int teamPlayerCount) {
        if (teamPlayerCount <= 0) {
            return 0;
        }
        return pointsRoundWinSplit / teamPlayerCount;
    }

    public int roundDrawBonus(int teamPlayerCount) {
        if (teamPlayerCount <= 0) {
            return 0;
        }
        return pointsRoundDrawSplit / teamPlayerCount;
    }

    public int roundOutcomeBonus(@NotNull RoundOutcome outcome, int teamPlayerCount) {
        Objects.requireNonNull(outcome, "outcome");
        return switch (outcome) {
            case WIN -> roundWinBonus(teamPlayerCount);
            case DRAW -> roundDrawBonus(teamPlayerCount);
            case LOSS -> 0;
        };
    }
}
