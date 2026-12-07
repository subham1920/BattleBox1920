package io.github.subham1920.battlebox1920.arena.world;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.arena.ArenaRepository;
import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import io.github.subham1920.battlebox1920.config.GameModeType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldImportManagerTest {

    @TempDir
    Path tempDir;

    @Test
    void rejectsPathTraversalAndInvalidWorldNames() {
        assertFalse(WorldImportManager.isValidWorldName(null));
        assertFalse(WorldImportManager.isValidWorldName(""));
        assertFalse(WorldImportManager.isValidWorldName("   "));
        assertFalse(WorldImportManager.isValidWorldName("."));
        assertFalse(WorldImportManager.isValidWorldName(".."));
        assertFalse(WorldImportManager.isValidWorldName("../escape"));
        assertFalse(WorldImportManager.isValidWorldName("foo/bar"));
        assertFalse(WorldImportManager.isValidWorldName("foo\\bar"));

        assertTrue(WorldImportManager.isValidWorldName("bb_canal"));
        assertTrue(WorldImportManager.isValidWorldName("Arena-Map-01"));

        assertEquals("bb-canal_01", WorldImportManager.sanitizeArenaId("bb-canal 01!"));
        assertEquals("", WorldImportManager.sanitizeArenaId("///"));
    }

    @Test
    void discoversValidImportableWorldsFromBothDirectoriesExcludingBoundAndDefault() throws IOException {
        Path arenasDir = tempDir.resolve("arenas");
        Path serverWorldsDir = tempDir.resolve("server_worlds");
        Path pluginWorldsDir = tempDir.resolve("plugin_worlds");
        Files.createDirectories(arenasDir);
        Files.createDirectories(serverWorldsDir);
        Files.createDirectories(pluginWorldsDir);

        // Bind "bound_map" to an existing arena so it is skipped.
        ArenaRepository repo = new ArenaRepository(arenasDir, Logger.getLogger("WorldImportManagerTest"));
        ArenaManager arenaManager = new ArenaManager(repo, Logger.getLogger("WorldImportManagerTest"));
        arenaManager.save(ArenaDefinition.createDraft(
                "bound_arena",
                "Bound Arena",
                "bound_map",
                GameModeType.STANDALONE_4V4,
                CenterMaterialType.WOOL,
                60,
                15,
                false,
                true
        ));

        createFakeWorld(serverWorldsDir.resolve("world")); // Default server world -> skipped
        createFakeWorld(serverWorldsDir.resolve("bound_map")); // Bound to arena -> skipped
        createFakeWorld(serverWorldsDir.resolve("canal_map")); // Valid server world
        Files.createDirectories(serverWorldsDir.resolve("not_a_world")); // No level.dat -> skipped
        createFakeWorld(pluginWorldsDir.resolve("sky_temple")); // Valid plugin/worlds folder

        WorldImportManager manager = new WorldImportManager(
                serverWorldsDir,
                pluginWorldsDir,
                arenaManager,
                () -> null,
                Logger.getLogger("WorldImportManagerTest")
        );

        List<WorldImportManager.ImportableWorld> discovered = manager.discoverImportableWorlds();
        assertEquals(2, discovered.size());
        assertEquals("canal_map", discovered.get(0).name());
        assertEquals(WorldImportManager.WorldSource.SERVER_CONTAINER, discovered.get(0).source());
        assertEquals("sky_temple", discovered.get(1).name());
        assertEquals(WorldImportManager.WorldSource.PLUGIN_WORLDS, discovered.get(1).source());
    }

    @Test
    void prepareWorldFilesCopiesFromPluginWorldsAndRemovesStaleLocks() throws IOException {
        Path arenasDir = tempDir.resolve("arenas");
        Path serverWorldsDir = tempDir.resolve("server_worlds");
        Path pluginWorldsDir = tempDir.resolve("plugin_worlds");
        Files.createDirectories(arenasDir);
        Files.createDirectories(serverWorldsDir);
        Files.createDirectories(pluginWorldsDir);

        Path sourceWorld = pluginWorldsDir.resolve("citadel");
        createFakeWorld(sourceWorld);
        Files.createDirectories(sourceWorld.resolve("region"));
        Files.writeString(sourceWorld.resolve("region").resolve("r.0.0.mca"), "region-data");
        Files.writeString(sourceWorld.resolve("uid.dat"), "stale-uid");
        Files.writeString(sourceWorld.resolve("session.lock"), "stale-lock");

        ArenaRepository repo = new ArenaRepository(arenasDir, Logger.getLogger("WorldImportManagerTest"));
        ArenaManager arenaManager = new ArenaManager(repo, Logger.getLogger("WorldImportManagerTest"));
        WorldImportManager manager = new WorldImportManager(
                serverWorldsDir,
                pluginWorldsDir,
                arenaManager,
                () -> null,
                Logger.getLogger("WorldImportManagerTest")
        );

        assertTrue(manager.prepareWorldFiles("citadel"));

        Path copiedTarget = serverWorldsDir.resolve("citadel");
        assertTrue(WorldImportManager.isValidWorldDirectory(copiedTarget));
        assertTrue(Files.exists(copiedTarget.resolve("region").resolve("r.0.0.mca")));
        assertFalse(Files.exists(copiedTarget.resolve("uid.dat")));
        assertFalse(Files.exists(copiedTarget.resolve("session.lock")));

        assertFalse(manager.prepareWorldFiles("nonexistent_world"));
    }

    private static void createFakeWorld(Path worldDir) throws IOException {
        Files.createDirectories(worldDir);
        Files.writeString(worldDir.resolve("level.dat"), "fake-nbt");
    }
}
