package io.github.subham1920.battlebox1920.arena.world;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.arena.ArenaRepository;
import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import io.github.subham1920.battlebox1920.config.GameModeType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
        assertEquals("canal_map", WorldImportManager.sanitizeArenaId("Canal_Map.zip"));
        assertEquals("bedrock_map", WorldImportManager.sanitizeArenaId("Bedrock_Map.mcworld"));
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

    @Test
    void validatesGzipLevelDatAndLogsSevereErrorOnNonGzipImport() throws IOException {
        Path arenasDir = tempDir.resolve("arenas");
        Path serverWorldsDir = tempDir.resolve("server_worlds");
        Path pluginWorldsDir = tempDir.resolve("plugin_worlds");
        Files.createDirectories(arenasDir);
        Files.createDirectories(serverWorldsDir);
        Files.createDirectories(pluginWorldsDir);

        Path corruptWorld = serverWorldsDir.resolve("bbmap1");
        createFakeWorld(corruptWorld); // plain text "fake-nbt", not GZIP

        Path validGzipWorld = serverWorldsDir.resolve("valid_gzip");
        Files.createDirectories(validGzipWorld);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(baos)) {
            gz.write(new byte[]{0x0A, 0x00, 0x00});
        }
        Files.write(validGzipWorld.resolve("level.dat"), baos.toByteArray());

        WorldImportManager.validateGzipLevelDat(validGzipWorld.resolve("level.dat"));
        assertThrows(IOException.class, () -> WorldImportManager.validateGzipLevelDat(corruptWorld.resolve("level.dat")));

        List<LogRecord> logs = new ArrayList<>();
        Logger capturingLogger = Logger.getAnonymousLogger();
        capturingLogger.setUseParentHandlers(false);
        capturingLogger.addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                logs.add(record);
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });

        ArenaRepository repo = new ArenaRepository(arenasDir, capturingLogger);
        ArenaManager arenaManager = new ArenaManager(repo, capturingLogger);
        WorldImportManager manager = new WorldImportManager(
                serverWorldsDir,
                pluginWorldsDir,
                arenaManager,
                () -> null,
                capturingLogger
        );

        WorldImportManager.ImportResult result = manager.importWorld("bbmap1", null);
        assertFalse(result.success());
        assertTrue(result.message().contains("GZIP"));
        assertTrue(logs.stream().anyMatch(r -> r.getLevel() == Level.SEVERE && r.getThrown() != null));
    }

    @Test
    void extractsRootZipCleanlySkippingLocksAndMacMetadata() throws IOException {
        Path pluginWorldsDir = tempDir.resolve("plugin_worlds");
        Path serverWorldsDir = tempDir.resolve("server_worlds");
        Files.createDirectories(pluginWorldsDir);
        Files.createDirectories(serverWorldsDir);

        Path zipPath = pluginWorldsDir.resolve("root_map.zip");
        byte[] validLevelDat = createGzipLevelDatBytes();
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            putBytes(zos, "level.dat", validLevelDat);
            putBytes(zos, "region/r.0.0.mca", "mca-bytes".getBytes());
            putBytes(zos, "uid.dat", "stale-uid".getBytes());
            putBytes(zos, "session.lock", "stale-lock".getBytes());
            putBytes(zos, "__MACOSX/._level.dat", "mac-junk".getBytes());
            putBytes(zos, ".DS_Store", "ds".getBytes());
        }

        Path dest = serverWorldsDir.resolve("root_map");
        WorldImportManager.extractZipArchive(zipPath, dest);

        assertTrue(WorldImportManager.isValidWorldDirectory(dest));
        assertTrue(Files.exists(dest.resolve("region").resolve("r.0.0.mca")));
        assertFalse(Files.exists(dest.resolve("uid.dat")));
        assertFalse(Files.exists(dest.resolve("session.lock")));
        assertFalse(Files.exists(dest.resolve("__MACOSX")));
        assertFalse(Files.exists(dest.resolve(".DS_Store")));
    }

    @Test
    void extractsNestedWrapperFolderZipCleanly() throws IOException {
        Path pluginWorldsDir = tempDir.resolve("plugin_worlds");
        Path serverWorldsDir = tempDir.resolve("server_worlds");
        Files.createDirectories(pluginWorldsDir);
        Files.createDirectories(serverWorldsDir);

        Path zipPath = pluginWorldsDir.resolve("Canal_Map.zip");
        byte[] validLevelDat = createGzipLevelDatBytes();
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            putBytes(zos, "__MACOSX/._MyMap", "mac".getBytes());
            putBytes(zos, "MyMap/level.dat", validLevelDat);
            putBytes(zos, "MyMap/region/r.0.0.mca", "region".getBytes());
            putBytes(zos, "MyMap/uid.dat", "uid".getBytes());
            putBytes(zos, "MyMap/session.lock", "lock".getBytes());
        }

        Path dest = serverWorldsDir.resolve("Canal_Map");
        WorldImportManager.extractZipArchive(zipPath, dest);

        assertTrue(WorldImportManager.isValidWorldDirectory(dest));
        assertTrue(Files.exists(dest.resolve("region").resolve("r.0.0.mca")));
        assertFalse(Files.exists(dest.resolve("MyMap")));
        assertFalse(Files.exists(dest.resolve("uid.dat")));
        assertFalse(Files.exists(dest.resolve("session.lock")));
    }

    @Test
    void rejectsZipSlipArchiveAndLeavesNoOutsideFiles() throws IOException {
        Path pluginWorldsDir = tempDir.resolve("plugin_worlds");
        Path serverWorldsDir = tempDir.resolve("server_worlds");
        Files.createDirectories(pluginWorldsDir);
        Files.createDirectories(serverWorldsDir);

        Path evilZip = pluginWorldsDir.resolve("evil.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(evilZip))) {
            putBytes(zos, "level.dat", createGzipLevelDatBytes());
            putBytes(zos, "../../evil.txt", "pwned".getBytes());
        }

        Path dest = serverWorldsDir.resolve("evil");
        assertThrows(IOException.class, () -> WorldImportManager.extractZipArchive(evilZip, dest));
        assertFalse(Files.exists(tempDir.resolve("evil.txt")));
        assertFalse(Files.exists(dest));
    }

    @Test
    void extractsDotSlashWrapperAndMixedDotSlashRootArchivesCleanly() throws IOException {
        Path pluginWorldsDir = tempDir.resolve("plugin_worlds");
        Path serverWorldsDir = tempDir.resolve("server_worlds");
        Files.createDirectories(pluginWorldsDir);
        Files.createDirectories(serverWorldsDir);
        byte[] validLevelDat = createGzipLevelDatBytes();

        // Case A: ./MyMap/level.dat wrapper archive (zip -r map.zip ./MyMap)
        Path dotNestedZip = pluginWorldsDir.resolve("dot_nested.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(dotNestedZip))) {
            putBytes(zos, "./MyMap/level.dat", validLevelDat);
            putBytes(zos, "./MyMap/region/r.0.0.mca", new byte[]{1, 2, 3});
        }
        Path destA = serverWorldsDir.resolve("dot_nested");
        WorldImportManager.extractZipArchive(dotNestedZip, destA);
        assertTrue(WorldImportManager.isValidWorldDirectory(destA));
        assertTrue(Files.exists(destA.resolve("region").resolve("r.0.0.mca")));
        assertFalse(Files.exists(destA.resolve("MyMap")));

        // Case B: ./level.dat mixed with unprefixed region/r.0.0.mca
        Path dotMixedZip = pluginWorldsDir.resolve("dot_mixed.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(dotMixedZip))) {
            putBytes(zos, "./level.dat", validLevelDat);
            putBytes(zos, "region/r.0.0.mca", new byte[]{4, 5, 6});
        }
        Path destB = serverWorldsDir.resolve("dot_mixed");
        WorldImportManager.extractZipArchive(dotMixedZip, destB);
        assertTrue(WorldImportManager.isValidWorldDirectory(destB));
        assertTrue(Files.exists(destB.resolve("region").resolve("r.0.0.mca")));
    }

    @Test
    void detectsMcworldAndReturnsBedrockChunkerConversionError() throws IOException {
        Path arenasDir = tempDir.resolve("arenas");
        Path serverWorldsDir = tempDir.resolve("server_worlds");
        Path pluginWorldsDir = tempDir.resolve("plugin_worlds");
        Files.createDirectories(arenasDir);
        Files.createDirectories(serverWorldsDir);
        Files.createDirectories(pluginWorldsDir);

        Files.writeString(pluginWorldsDir.resolve("bedrock_box.mcworld"), "fake-mcworld");
        Files.writeString(pluginWorldsDir.resolve("Canal_Map.zip"), "fake-zip");

        ArenaRepository repo = new ArenaRepository(arenasDir, null);
        ArenaManager arenaManager = new ArenaManager(repo, null);
        WorldImportManager manager = new WorldImportManager(
                serverWorldsDir,
                pluginWorldsDir,
                arenaManager,
                () -> null,
                null
        );

        List<WorldImportManager.ImportableWorld> discovered = manager.discoverImportableWorlds();
        assertTrue(discovered.stream().anyMatch(w ->
                w.name().equals("bedrock_box.mcworld")
                        && w.importSource() == WorldImportManager.WorldImportSource.MCWORLD));
        assertTrue(discovered.stream().anyMatch(w ->
                w.name().equals("Canal_Map.zip")
                        && w.importSource() == WorldImportManager.WorldImportSource.ZIP));

        WorldImportManager.ImportResult result = manager.importWorld("bedrock_box.mcworld", null);
        assertFalse(result.success());
        assertTrue(result.message().contains("Bedrock"));
        assertTrue(result.message().contains(WorldImportManager.CHUNKER_URL));
    }

    @Test
    void detectsUncompressedBedrockFolderWithoutThrowingException() throws IOException {
        Path arenasDir = tempDir.resolve("arenas");
        Path serverWorldsDir = tempDir.resolve("server_worlds");
        Path pluginWorldsDir = tempDir.resolve("plugin_worlds");
        Files.createDirectories(arenasDir);
        Files.createDirectories(serverWorldsDir);
        Files.createDirectories(pluginWorldsDir);

        Path bedrockFolder = pluginWorldsDir.resolve("bb_bedrock_map");
        Files.createDirectories(bedrockFolder.resolve("db"));
        Files.writeString(bedrockFolder.resolve("levelname.txt"), "Bedrock Map");
        Files.writeString(bedrockFolder.resolve("level.dat"), "uncompressed-bedrock-header");

        List<LogRecord> logs = new ArrayList<>();
        Logger capturingLogger = Logger.getAnonymousLogger();
        capturingLogger.setUseParentHandlers(false);
        capturingLogger.addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                logs.add(record);
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });

        ArenaRepository repo = new ArenaRepository(arenasDir, capturingLogger);
        ArenaManager arenaManager = new ArenaManager(repo, capturingLogger);
        WorldImportManager manager = new WorldImportManager(
                serverWorldsDir,
                pluginWorldsDir,
                arenaManager,
                () -> null,
                capturingLogger
        );

        assertTrue(WorldImportManager.isBedrockWorldDirectory(bedrockFolder));
        assertTrue(manager.discoverImportableWorlds().stream().anyMatch(w ->
                w.name().equals("bb_bedrock_map")
                        && w.importSource() == WorldImportManager.WorldImportSource.MCWORLD));

        WorldImportManager.ImportResult result = manager.importWorld("bb_bedrock_map", null);
        assertFalse(result.success());
        assertTrue(result.message().contains("Bedrock"));
        assertTrue(result.message().contains(WorldImportManager.CHUNKER_URL));
        assertTrue(logs.stream().noneMatch(r -> r.getLevel() == Level.SEVERE));
    }

    private static byte[] createGzipLevelDatBytes() throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(baos)) {
            gz.write(new byte[]{0x0A, 0x00, 0x00});
        }
        return baos.toByteArray();
    }

    private static void putBytes(ZipOutputStream zos, String name, byte[] bytes) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(bytes);
        zos.closeEntry();
    }

    private static void createFakeWorld(Path worldDir) throws IOException {
        Files.createDirectories(worldDir);
        Files.writeString(worldDir.resolve("level.dat"), "fake-nbt");
    }
}
