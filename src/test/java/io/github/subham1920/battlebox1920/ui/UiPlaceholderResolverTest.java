package io.github.subham1920.battlebox1920.ui;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiPlaceholderResolverTest {

    @Test
    void substitutesScoreboardAndTabPlaceholdersCleanly() {
        UiPlaceholderResolver.Context ctx = new UiPlaceholderResolver.Context(
                "Canal",
                "In Fight",
                2,
                3,
                "1:05",
                TeamColor.BLUE.displayName(),
                UiPlaceholderResolver.teamShortCode(TeamColor.BLUE),
                UiPlaceholderResolver.miniMessageTeamColor(TeamColor.BLUE),
                175,
                320,
                3,
                1,
                8,
                8,
                3,
                4,
                "7/9",
                TeamColor.BLUE.displayName(),
                "Alex"
        );

        String sidebarLine = UiPlaceholderResolver.apply(
                "<gray>Arena:</gray> {arena} | <{team_color}>{team}</{team_color}> | {points}/{team_points} | {teammates_alive}v{opponents_alive} | {center_progress} | {leader_team} | {round}/{max_rounds} {time} ({players}/{max_players}) K:{kills} D:{deaths}",
                ctx
        );
        assertEquals(
                "<gray>Arena:</gray> Canal | <blue>Blue</blue> | 175/320 | 3v4 | 7/9 | Blue | 2/3 1:05 (8/8) K:3 D:1",
                sidebarLine
        );

        String tabLine = UiPlaceholderResolver.apply(
                "<{team_color}>[{team_short}]</{team_color}> <white>{player}</white> <gray>({points})</gray>",
                ctx
        );
        assertEquals("<blue>[B]</blue> <white>Alex</white> <gray>(175)</gray>", tabLine);
    }

    @Test
    void handlesEmptyMissingValuesAndEscapesTagInjection() {
        UiPlaceholderResolver.Context ctx = new UiPlaceholderResolver.Context(
                "<red>Injected",
                "",
                0,
                1,
                UiPlaceholderResolver.formatTime(-5),
                "",
                UiPlaceholderResolver.teamShortCode(null),
                "",
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                "",
                "",
                "<bold>EvilName"
        );

        assertEquals("0:00", ctx.time());
        assertEquals("gray", ctx.teamColor());
        assertEquals("-", ctx.teamShort());
        assertEquals("", UiPlaceholderResolver.apply("", ctx));

        String resolved = UiPlaceholderResolver.apply("<{team_color}>{player} @ {arena}</{team_color}>", ctx);
        assertTrue(resolved.startsWith("<gray>"));
        assertTrue(resolved.endsWith("</gray>"));
        assertTrue(resolved.contains("\\<bold>EvilName"));
        assertTrue(resolved.contains("\\<red>Injected"));
    }
}
