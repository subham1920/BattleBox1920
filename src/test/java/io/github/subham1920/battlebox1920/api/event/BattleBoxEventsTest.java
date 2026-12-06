package io.github.subham1920.battlebox1920.api.event;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.storage.RoundOutcome;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BattleBoxEventsTest {

    private static ArenaDefinition sampleArena() {
        return ArenaDefinition.createDraft(
                "test_arena",
                "Test Arena",
                "world",
                GameModeType.STANDALONE_4V4,
                CenterMaterialType.CONCRETE,
                60,
                15,
                true
        );
    }

    @Test
    void matchAndRoundEventsExposeImmutablePayloadAndHandlers() {
        ArenaDefinition arena = sampleArena();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();

        BattleBoxMatchStartEvent matchStart = new BattleBoxMatchStartEvent(
                arena,
                Set.of(p1, p2),
                GameModeType.STANDALONE_4V4
        );
        assertEquals(arena, matchStart.getArena());
        assertEquals(Set.of(p1, p2), matchStart.getParticipants());
        assertEquals(GameModeType.STANDALONE_4V4, matchStart.getGameMode());
        assertNotNull(matchStart.getHandlers());
        assertNotNull(BattleBoxMatchStartEvent.getHandlerList());

        BattleBoxRoundStartEvent roundStart = new BattleBoxRoundStartEvent(arena, 1, 3);
        assertEquals(1, roundStart.getRoundNumber());
        assertEquals(3, roundStart.getTotalRounds());
        assertNotNull(BattleBoxRoundStartEvent.getHandlerList());

        BattleBoxRoundEndEvent roundEnd = new BattleBoxRoundEndEvent(
                arena,
                1,
                TeamColor.RED,
                Map.of(TeamColor.RED, RoundOutcome.WIN, TeamColor.BLUE, RoundOutcome.LOSS),
                true
        );
        assertEquals(TeamColor.RED, roundEnd.getWinningTeam());
        assertEquals(RoundOutcome.WIN, roundEnd.getTeamOutcomes().get(TeamColor.RED));
        assertTrue(roundEnd.isFullCapture());
        assertNotNull(BattleBoxRoundEndEvent.getHandlerList());

        BattleBoxRoundEndEvent drawEnd = new BattleBoxRoundEndEvent(
                arena,
                2,
                null,
                Map.of(TeamColor.RED, RoundOutcome.DRAW, TeamColor.BLUE, RoundOutcome.DRAW),
                false
        );
        assertNull(drawEnd.getWinningTeam());
        assertFalse(drawEnd.isFullCapture());

        BattleBoxMatchEndEvent matchEnd = new BattleBoxMatchEndEvent(
                arena,
                TeamColor.RED,
                Map.of(p1, 180, p2, 60)
        );
        assertEquals(TeamColor.RED, matchEnd.getWinningTeam());
        assertEquals(180, matchEnd.getFinalPlayerScores().get(p1));
        assertNotNull(BattleBoxMatchEndEvent.getHandlerList());
    }

    @Test
    void kitSelectEventSupportsCancellation() {
        ArenaDefinition arena = sampleArena();
        Player dummyPlayer = (Player) Proxy.newProxyInstance(
                BattleBoxEventsTest.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> "DummyPlayer";
                    default -> null;
                }
        );

        BattleBoxKitSelectEvent event = new BattleBoxKitSelectEvent(dummyPlayer, arena, TeamColor.BLUE, "healer");
        assertEquals(dummyPlayer, event.getPlayer());
        assertEquals(arena, event.getArena());
        assertEquals(TeamColor.BLUE, event.getTeam());
        assertEquals("healer", event.getKitId());
        assertFalse(event.isCancelled());

        event.setCancelled(true);
        assertTrue(event.isCancelled());
        assertNotNull(BattleBoxKitSelectEvent.getHandlerList());
    }
}
