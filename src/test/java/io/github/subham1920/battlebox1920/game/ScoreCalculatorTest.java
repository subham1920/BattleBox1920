package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.storage.RoundOutcome;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScoreCalculatorTest {

    @Test
    void computesKillPointsAndRoundSplitsForTwoAndFourPlayerTeams() {
        ScoreCalculator calculator = new ScoreCalculator(BattleBoxConfig.defaults().rules());

        assertEquals(15, calculator.pointsPerKill());
        assertEquals(45, calculator.killPoints(3));

        // 4-player team: 160 / 4 = 40 win, 60 / 4 = 15 draw
        assertEquals(40, calculator.roundWinBonus(4));
        assertEquals(15, calculator.roundDrawBonus(4));
        assertEquals(40, calculator.roundOutcomeBonus(RoundOutcome.WIN, 4));
        assertEquals(15, calculator.roundOutcomeBonus(RoundOutcome.DRAW, 4));
        assertEquals(0, calculator.roundOutcomeBonus(RoundOutcome.LOSS, 4));

        // 2-player team: 160 / 2 = 80 win, 60 / 2 = 30 draw
        assertEquals(80, calculator.roundWinBonus(2));
        assertEquals(30, calculator.roundDrawBonus(2));
        assertEquals(0, calculator.roundWinBonus(0));
    }
}
