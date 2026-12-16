package io.github.subham1920.battlebox1920.arena;

import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import io.github.subham1920.battlebox1920.config.GameModeType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArenaRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void yamlRoundTripSaveLoadAndDelete() throws IOException {
        ArenaRepository repo = new ArenaRepository(tempDir, null);

        ArenaDefinition original = new ArenaDefinition(
                "canal_clash",
                "Canal Clash",
                "battlebox_world",
                false,
                true,
                GameModeType.ROUND_ROBIN_4X4,
                ArenaTeamPair.RED_VS_BLUE,
                CenterMaterialType.WOOL,
                4,
                6,
                90,
                20,
                new SpawnPoint(0.5, 66.0, -32.5, 0.0f, 0.0f),
                new SpawnPoint(0.5, 82.0, 0.5, 180.0f, 45.0f),
                new CuboidRegion(new BlockPos(-40, 50, -40), new BlockPos(40, 95, 40)),
                CuboidRegion.fromCenter3x3(new BlockPos(0, 64, 0)),
                Map.of(
                        TeamColor.RED, new TeamArenaData(
                                new SpawnPoint(-20.5, 65.0, 0.5, -90.0f, 0.0f),
                                new CuboidRegion(new BlockPos(-17, 65, -2), new BlockPos(-17, 68, 2))
                        ),
                        TeamColor.BLUE, new TeamArenaData(
                                new SpawnPoint(20.5, 65.0, 0.5, 90.0f, 0.0f),
                                new CuboidRegion(new BlockPos(17, 65, -2), new BlockPos(17, 68, 2))
                        ),
                        TeamColor.LIME, new TeamArenaData(
                                new SpawnPoint(0.5, 65.0, -20.5, 0.0f, 0.0f),
                                null
                        ),
                        TeamColor.YELLOW, new TeamArenaData(
                                new SpawnPoint(0.5, 65.0, 20.5, 180.0f, 0.0f),
                                null
                        )
                )
        );

        repo.save(original);
        assertTrue(Files.exists(tempDir.resolve("canal_clash.yml")));

        List<ArenaDefinition> loadedList = repo.loadAll();
        assertEquals(1, loadedList.size());
        ArenaDefinition loaded = loadedList.getFirst();

        assertEquals(original.id(), loaded.id());
        assertEquals(original.displayName(), loaded.displayName());
        assertEquals(original.worldName(), loaded.worldName());
        assertEquals(original.enabled(), loaded.enabled());
        assertEquals(original.gameMode(), loaded.gameMode());
        assertEquals(original.teamPair(), loaded.teamPair());
        assertEquals(original.rounds(), loaded.rounds());
        assertEquals(original.minPlayers(), loaded.minPlayers());
        assertEquals(original.centerMaterial(), loaded.centerMaterial());
        assertEquals(original.roundDurationSeconds(), loaded.roundDurationSeconds());
        assertEquals(original.kitSelectionSeconds(), loaded.kitSelectionSeconds());
        assertEquals(original.lobbySpawn(), loaded.lobbySpawn());
        assertEquals(original.spectatorSpawn(), loaded.spectatorSpawn());
        assertEquals(original.arenaBounds(), loaded.arenaBounds());
        assertEquals(original.centerRegion(), loaded.centerRegion());
        assertEquals(original.teams(), loaded.teams());
        assertTrue(loaded.validate().valid());

        assertTrue(repo.delete("canal_clash"));
        assertFalse(Files.exists(tempDir.resolve("canal_clash.yml")));
        assertTrue(repo.loadAll().isEmpty());
    }

    @Test
    void savesAndLoadsWholeWorldFlag() throws IOException {
        ArenaRepository repo = new ArenaRepository(tempDir, null);
        ArenaDefinition wholeWorldArena = new ArenaDefinition(
                "sky_isle",
                "Sky Isle",
                "sky_isle_world",
                true,
                true,
                GameModeType.STANDALONE_4V4,
                CenterMaterialType.CONCRETE,
                60,
                15,
                new SpawnPoint(0.5, 65.0, 0.5, 0.0f, 0.0f),
                new SpawnPoint(0.5, 78.0, 0.5, 0.0f, 20.0f),
                null,
                CuboidRegion.fromCenter3x3(new BlockPos(0, 64, 0)),
                Map.of(
                        TeamColor.RED, new TeamArenaData(new SpawnPoint(-15.5, 65.0, 0.5, -90.0f, 0.0f), null),
                        TeamColor.BLUE, new TeamArenaData(new SpawnPoint(15.5, 65.0, 0.5, 90.0f, 0.0f), null)
                )
        );

        repo.save(wholeWorldArena);
        List<ArenaDefinition> loaded = repo.loadAll();
        assertEquals(1, loaded.size());
        ArenaDefinition roundTripped = loaded.getFirst();
        assertTrue(roundTripped.wholeWorld());
        assertNull(roundTripped.arenaBounds());
        assertTrue(roundTripped.validate().valid());
        assertTrue(roundTripped.isReadyAndEnabled());
    }
}
