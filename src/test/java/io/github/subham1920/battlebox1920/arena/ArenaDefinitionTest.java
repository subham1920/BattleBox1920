package io.github.subham1920.battlebox1920.arena;

import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import io.github.subham1920.battlebox1920.config.GameModeType;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArenaDefinitionTest {

    @Test
    void cuboidRegionNormalizesCornersAndComputesFromCenter3x3() {
        CuboidRegion region = new CuboidRegion(new BlockPos(10, 70, 5), new BlockPos(-4, 60, 12));
        assertEquals(new BlockPos(-4, 60, 5), region.min());
        assertEquals(new BlockPos(10, 70, 12), region.max());
        assertEquals(15, region.sizeX());
        assertEquals(11, region.sizeY());
        assertEquals(8, region.sizeZ());
        assertEquals(1320L, region.volume());
        assertTrue(region.contains(new BlockPos(0, 65, 8)));
        assertFalse(region.contains(new BlockPos(11, 65, 8)));

        CuboidRegion center3x3 = CuboidRegion.fromCenter3x3(new BlockPos(2, 64, 8));
        assertEquals(new BlockPos(1, 64, 7), center3x3.min());
        assertEquals(new BlockPos(3, 64, 9), center3x3.max());
        assertTrue(center3x3.isFlat3x3());
        assertEquals(9L, center3x3.volume());
        assertTrue(region.containsRegion(center3x3));
    }

    @Test
    void validateChecksRequiredTeamsForStandaloneAndRoundRobin() {
        CuboidRegion bounds = new CuboidRegion(new BlockPos(-25, 50, -25), new BlockPos(25, 90, 25));
        CuboidRegion center = CuboidRegion.fromCenter3x3(new BlockPos(0, 64, 0));
        SpawnPoint lobby = new SpawnPoint(0.5, 65.0, -20.5, 0f, 0f);
        SpawnPoint spectator = new SpawnPoint(0.5, 78.0, 0.5, 0f, 45f);

        ArenaDefinition standaloneMissingBlue = new ArenaDefinition(
                "duel_map",
                "Duel Map",
                "world",
                false,
                GameModeType.STANDALONE_4V4,
                CenterMaterialType.CONCRETE,
                60,
                15,
                lobby,
                spectator,
                bounds,
                center,
                Map.of(TeamColor.RED, new TeamArenaData(new SpawnPoint(-15, 65, 0, -90f, 0f), null))
        );

        ArenaValidationResult missingBlueResult = standaloneMissingBlue.validate();
        assertFalse(missingBlueResult.valid());
        assertEquals(1, missingBlueResult.missingChecks().size());
        assertEquals("team_blue", missingBlueResult.missingChecks().getFirst().key());

        ArenaDefinition standaloneValid = standaloneMissingBlue.withTeamSpawn(
                TeamColor.BLUE,
                new SpawnPoint(15, 65, 0, 90f, 0f)
        ).withEnabled(true);
        assertTrue(standaloneValid.validate().valid());
        assertTrue(standaloneValid.isReadyAndEnabled());

        ArenaDefinition roundRobinIncomplete = standaloneValid.withSettings(
                "Tournament Map",
                GameModeType.ROUND_ROBIN_4X4,
                CenterMaterialType.WOOL,
                60,
                15,
                true
        );
        ArenaValidationResult rrMissing = roundRobinIncomplete.validate();
        assertFalse(rrMissing.valid());
        assertFalse(roundRobinIncomplete.isReadyAndEnabled());
        assertEquals(2, rrMissing.missingChecks().size());

        ArenaDefinition roundRobinValid = roundRobinIncomplete
                .withTeamSpawn(TeamColor.LIME, new SpawnPoint(0, 65, -15, 0f, 0f))
                .withTeamSpawn(TeamColor.YELLOW, new SpawnPoint(0, 65, 15, 180f, 0f));
        assertTrue(roundRobinValid.validate().valid());
        assertTrue(roundRobinValid.isReadyAndEnabled());
    }

    @Test
    void validateRejectsCenterOutsideBoundsOrNonFlatCenter() {
        CuboidRegion bounds = new CuboidRegion(new BlockPos(-10, 60, -10), new BlockPos(10, 80, 10));
        CuboidRegion outsideCenter = CuboidRegion.fromCenter3x3(new BlockPos(20, 64, 20));
        CuboidRegion tallCenter = new CuboidRegion(new BlockPos(-1, 64, -1), new BlockPos(1, 65, 1));

        ArenaDefinition base = ArenaDefinition.createDraft(
                "check_center",
                "Check Center",
                "world",
                GameModeType.STANDALONE_4V4,
                CenterMaterialType.CONCRETE,
                60,
                15,
                false
        ).withLobbySpawn(new SpawnPoint(0, 65, 0, 0f, 0f))
         .withSpectatorSpawn(new SpawnPoint(0, 75, 0, 0f, 0f))
         .withArenaBounds(bounds)
         .withTeamSpawn(TeamColor.RED, new SpawnPoint(-5, 65, 0, 0f, 0f))
         .withTeamSpawn(TeamColor.BLUE, new SpawnPoint(5, 65, 0, 0f, 0f));

        assertFalse(base.withCenterRegion(outsideCenter).validate().valid());
        assertFalse(base.withCenterRegion(tallCenter).validate().valid());
        assertTrue(base.withCenterRegion(CuboidRegion.fromCenter3x3(new BlockPos(0, 64, 0))).validate().valid());
    }

    @Test
    void wholeWorldArenaValidatesWithoutBoundsAndMatchesWorldBlocks() {
        ArenaDefinition wholeWorld = ArenaDefinition.createDraft(
                "imported_isle",
                "Imported Isle",
                "bb_isle",
                GameModeType.STANDALONE_4V4,
                CenterMaterialType.WOOL,
                60,
                15,
                true,
                true
        ).withLobbySpawn(new SpawnPoint(0, 65, 0, 0f, 0f))
         .withSpectatorSpawn(new SpawnPoint(0, 75, 0, 0f, 0f))
         .withCenterRegion(CuboidRegion.fromCenter3x3(new BlockPos(0, 64, 0)))
         .withTeamSpawn(TeamColor.RED, new SpawnPoint(-12, 65, 0, -90f, 0f))
         .withTeamSpawn(TeamColor.BLUE, new SpawnPoint(12, 65, 0, 90f, 0f));

        ArenaValidationResult result = wholeWorld.validate();
        assertTrue(result.valid());
        assertTrue(wholeWorld.isReadyAndEnabled());
        assertTrue(result.checks().stream()
                .anyMatch(c -> "arena_bounds".equals(c.key()) && c.passed() && c.detail().contains("Whole-world arena")));

        assertTrue(wholeWorld.containsBlock("bb_isle", new BlockPos(999, 120, -500)));
        assertFalse(wholeWorld.containsBlock("world", new BlockPos(0, 64, 0)));
    }

    @Test
    void standaloneLimeVsYellowPairAndBoundedTeamCyclingWorkWithoutRedBlue() {
        CuboidRegion bounds = new CuboidRegion(new BlockPos(100, 60, 100), new BlockPos(140, 80, 140));
        ArenaDefinition limeYellow = ArenaDefinition.createDraft(
                "bb2",
                "Green vs Yellow Map",
                "world",
                GameModeType.STANDALONE_4V4,
                ArenaTeamPair.LIME_VS_YELLOW,
                CenterMaterialType.CONCRETE,
                5,
                4,
                60,
                15,
                true,
                false
        ).withLobbySpawn(new SpawnPoint(120, 65, 102, 0f, 0f))
         .withSpectatorSpawn(new SpawnPoint(120, 75, 120, 0f, 0f))
         .withArenaBounds(bounds)
         .withCenterRegion(CuboidRegion.fromCenter3x3(new BlockPos(120, 64, 120)))
         .withTeamSpawn(TeamColor.LIME, new SpawnPoint(108, 65, 120, -90f, 0f))
         .withTeamSpawn(TeamColor.YELLOW, new SpawnPoint(132, 65, 120, 90f, 0f));

        assertEquals(List.of(TeamColor.LIME, TeamColor.YELLOW), limeYellow.requiredTeams());
        assertTrue(limeYellow.validate().valid(), "Lime vs Yellow arena must validate without Red or Blue spawns");
        assertEquals(5, limeYellow.rounds());
        assertEquals(4, limeYellow.minPlayers());

        // Bounded cycling: Red vs Blue stays within RED <-> BLUE; Lime vs Yellow stays within LIME <-> YELLOW
        List<TeamColor> redBlue = ArenaTeamPair.RED_VS_BLUE.teamsFor(GameModeType.STANDALONE_4V4);
        assertEquals(TeamColor.BLUE, TeamColor.RED.next(redBlue));
        assertEquals(TeamColor.RED, TeamColor.BLUE.next(redBlue));
        assertEquals(TeamColor.RED, TeamColor.LIME.next(redBlue));

        assertEquals(TeamColor.YELLOW, TeamColor.LIME.next(limeYellow.requiredTeams()));
        assertEquals(TeamColor.LIME, TeamColor.YELLOW.next(limeYellow.requiredTeams()));
        assertEquals(TeamColor.LIME, TeamColor.RED.next(limeYellow.requiredTeams()));

        // Floor auto-detection recognizes both LIME_* and GREEN_* materials
        assertEquals(Optional.of(TeamColor.LIME), TeamColor.fromBlockMaterial(Material.LIME_WOOL));
        assertEquals(Optional.of(TeamColor.LIME), TeamColor.fromBlockMaterial(Material.GREEN_WOOL));
        assertEquals(Optional.of(TeamColor.LIME), TeamColor.fromBlockMaterial(Material.GREEN_CONCRETE));
    }
}
