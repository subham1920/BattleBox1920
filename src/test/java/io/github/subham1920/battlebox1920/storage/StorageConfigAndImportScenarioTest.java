package io.github.subham1920.battlebox1920.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.github.subham1920.battlebox1920.api.event.BattleBoxMatchEndEvent;
import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.arena.ArenaRepository;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.arena.world.WorldImportManager;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import io.github.subham1920.battlebox1920.config.ConfigLoader;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.config.MessageManager;
import io.github.subham1920.battlebox1920.config.StorageType;
import io.github.subham1920.battlebox1920.integration.PlayerStatsCache;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StorageConfigAndImportScenarioTest {

    @TempDir
    Path tempDir;

    private SqlStatsRepository newSqliteRepository(LeaderboardCache cache) {
        BattleBoxConfig.StorageConfig storageConfig = new BattleBoxConfig.StorageConfig(
                StorageType.SQLITE,
                "localhost",
                3306,
                "battlebox_scenario",
                "root",
                "",
                4
        );
        HikariConfig hikari = new HikariConfig();
        SqlDialect.SQLITE.configureHikari(hikari, storageConfig, tempDir.resolve("db"));
        try {
            Files.createDirectories(tempDir.resolve("db"));
        } catch (IOException ex) {
            throw new RuntimeException(ex);
        }
        HikariDataSource ds = new HikariDataSource(hikari);
        SqlStatsRepository repo = new SqlStatsRepository(ds, SqlDialect.SQLITE, 1, cache);
        repo.initialize().join();
        return repo;
    }

    @Test
    void concurrentEightPlayerStatsLeaderboardTiesAndZeroDeathKdSafety() {
        SqlStatsRepository repo = newSqliteRepository(new LeaderboardCache());
        try {
            List<UUID> ids = new ArrayList<>();
            List<CompletableFuture<Void>> writes = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                UUID id = UUID.randomUUID();
                ids.add(id);
                int kills = (i == 0) ? 5 : (i % 3 + 1);
                int deaths = (i == 0) ? 0 : 2;
                int points = (i == 7 || i == 6) ? 200 : (50 + i * 10);
                writes.add(repo.recordRoundResult(id, "Player_" + i, kills, deaths, 3, points, RoundOutcome.WIN));
                writes.add(repo.recordMatchResult(id, "Player_" + i, i % 2 == 0));
            }
            CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new)).join();

            PlayerStats zeroDeathPlayer = repo.findByUuid(ids.getFirst()).join().orElseThrow();
            assertEquals(0, zeroDeathPlayer.deaths());
            assertEquals(0.0, zeroDeathPlayer.kdRatio(), 1e-6);
            assertEquals(100.0, zeroDeathPlayer.winRatePercent(), 1e-6);

            PlayerStats zeroMatchStats = new PlayerStats(UUID.randomUUID(), "Newbie", 0, 0, 0, 0, 0, 0, 0, 0, 0, null);
            assertEquals(0.0, zeroMatchStats.kdRatio(), 1e-6);
            assertEquals(0.0, zeroMatchStats.winRatePercent(), 1e-6);

            List<LeaderboardEntry> top = repo.getTopPlayers(LeaderboardMetric.POINTS, 10).join();
            assertEquals(8, top.size());
            assertEquals(200, top.get(0).value());
            assertEquals(200, top.get(1).value());
            assertEquals(1, repo.getPlayerRank(top.get(0).uuid(), LeaderboardMetric.POINTS).join());
        } finally {
            repo.close();
        }
    }

    @Test
    void worldImportCoversZipFormatsZipSlipBedrockMcworldAndInvalidIds() throws IOException {
        Path arenasDir = tempDir.resolve("arenas");
        Path serverWorlds = tempDir.resolve("server_worlds");
        Path pluginWorlds = tempDir.resolve("plugin_worlds");
        Files.createDirectories(arenasDir);
        Files.createDirectories(serverWorlds);
        Files.createDirectories(pluginWorlds);

        // Valid folder
        Files.createDirectories(pluginWorlds.resolve("folder_map"));
        Files.write(pluginWorlds.resolve("folder_map").resolve("level.dat"), gzipNbtBytes());

        // Root .zip
        Path rootZip = pluginWorlds.resolve("root_map.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(rootZip))) {
            putEntry(zos, "level.dat", gzipNbtBytes());
            putEntry(zos, "region/r.0.0.mca", new byte[]{1, 2, 3});
        }
        Path rootDest = serverWorlds.resolve("root_map");
        WorldImportManager.extractZipArchive(rootZip, rootDest);
        assertTrue(WorldImportManager.isValidWorldDirectory(rootDest));

        // Nested wrapper folder .zip
        Path nestedZip = pluginWorlds.resolve("nested_map.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(nestedZip))) {
            putEntry(zos, "WrapperMap/level.dat", gzipNbtBytes());
            putEntry(zos, "WrapperMap/region/r.0.0.mca", new byte[]{4, 5});
        }
        Path nestedDest = serverWorlds.resolve("nested_map");
        WorldImportManager.extractZipArchive(nestedZip, nestedDest);
        assertTrue(WorldImportManager.isValidWorldDirectory(nestedDest));
        assertFalse(Files.exists(nestedDest.resolve("WrapperMap")));

        // Zip-Slip rejection
        Path evilZip = pluginWorlds.resolve("zipslip.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(evilZip))) {
            putEntry(zos, "level.dat", gzipNbtBytes());
            putEntry(zos, "../../escaped.txt", "bad".getBytes(StandardCharsets.UTF_8));
        }
        assertThrows(IOException.class, () -> WorldImportManager.extractZipArchive(evilZip, serverWorlds.resolve("slip")));
        assertFalse(Files.exists(tempDir.resolve("escaped.txt")));

        // Missing level.dat .zip
        Path noLevelZip = pluginWorlds.resolve("no_level.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(noLevelZip))) {
            putEntry(zos, "readme.txt", "hello".getBytes(StandardCharsets.UTF_8));
        }
        assertThrows(IOException.class, () -> WorldImportManager.extractZipArchive(noLevelZip, serverWorlds.resolve("no_level")));

        // Bedrock uncompressed folder & .mcworld file
        Path bedrockDir = pluginWorlds.resolve("bedrock_dir");
        Files.createDirectories(bedrockDir.resolve("db"));
        Files.writeString(bedrockDir.resolve("levelname.txt"), "Bedrock");
        Files.writeString(bedrockDir.resolve("level.dat"), "header");
        Files.writeString(pluginWorlds.resolve("sample.mcworld"), "mcworld");

        ArenaManager arenaManager = new ArenaManager(new ArenaRepository(arenasDir, null), null);
        WorldImportManager mgr = new WorldImportManager(serverWorlds, pluginWorlds, arenaManager, () -> null, null);
        List<WorldImportManager.ImportableWorld> found = mgr.discoverImportableWorlds();
        assertTrue(found.stream().anyMatch(w -> w.name().equals("folder_map") && w.importSource() == WorldImportManager.WorldImportSource.FOLDER));
        assertTrue(found.stream().anyMatch(w -> w.name().equals("root_map.zip") && w.importSource() == WorldImportManager.WorldImportSource.ZIP));
        assertTrue(found.stream().anyMatch(w -> w.name().equals("bedrock_dir") && w.importSource() == WorldImportManager.WorldImportSource.MCWORLD));
        assertTrue(found.stream().anyMatch(w -> w.name().equals("sample.mcworld") && w.importSource() == WorldImportManager.WorldImportSource.MCWORLD));

        assertEquals("", ArenaRepository.sanitizeId("!!!"));
        assertEquals("clean_id-1", ArenaRepository.sanitizeId(" Clean_ID-1! "));
    }

    @Test
    void malformedArenaAndConfigOrMessageYamlFallBackWithoutThrowing() throws IOException {
        Path arenasDir = tempDir.resolve("corrupt_arenas");
        Files.createDirectories(arenasDir);
        Files.writeString(arenasDir.resolve("broken.yml"), "id: [unterminated bracket\n  bad: ::::");
        ArenaRepository repo = new ArenaRepository(arenasDir, null);
        List<ArenaDefinition> arenas = repo.loadAll();
        assertTrue(arenas.isEmpty(), "Malformed YAML arena file should be skipped safely rather than throwing or creating a stub");

        BattleBoxConfig fallbackCfg = new ConfigLoader().load(new ByteArrayInputStream(new byte[]{0x00, (byte) 0xFF}));
        assertEquals(BattleBoxConfig.defaults(), fallbackCfg);

        MessageManager msgs = MessageManager.loadFromStream(
                new ByteArrayInputStream("invalid: [:::\n".getBytes(StandardCharsets.UTF_8)),
                StorageConfigAndImportScenarioTest.class.getClassLoader().getResourceAsStream("messages.yml")
        );
        assertNotNull(msgs);
        assertTrue(msgs.hasKey("match.joined"));
        assertTrue(msgs.hasKey("match.all-opponents-eliminated"));
    }

    @Test
    void playerStatsCacheNeverOverwritesDisconnectedPlayerNameWithUnknown() {
        SqlStatsRepository repo = newSqliteRepository(new LeaderboardCache());
        try {
            UUID aliceId = UUID.randomUUID();
            repo.loadOrCreate(aliceId, "Alice").join();
            repo.recordRoundResult(aliceId, "Alice", 2, 0, 3, 100, RoundOutcome.WIN).join();

            PlayerStatsCache statsCache = new PlayerStatsCache(() -> repo);
            statsCache.put(repo.findByUuid(aliceId).join().orElseThrow());

            Player aliceProxy = (Player) Proxy.newProxyInstance(
                    Player.class.getClassLoader(),
                    new Class<?>[]{Player.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "getUniqueId" -> aliceId;
                        case "getName" -> "Alice";
                        default -> null;
                    }
            );
            statsCache.onQuit(new PlayerQuitEvent(aliceProxy, Component.empty(), PlayerQuitEvent.QuitReason.DISCONNECTED));

            ArenaDefinition arena = ArenaDefinition.createDraft(
                    "a1", "Arena", "world", GameModeType.STANDALONE_4V4, CenterMaterialType.WOOL, 60, 15, false, true
            );
            statsCache.onMatchEnd(new BattleBoxMatchEndEvent(arena, TeamColor.RED, Map.of(aliceId, 100)));

            // Flush SQL executor
            PlayerStats after = repo.findByUuid(aliceId).join().orElseThrow();
            assertEquals("Alice", after.lastKnownName());
            assertEquals(null, statsCache.getCached(aliceId),
                    "Disconnected player should remain absent from cache after match end");

            // Also verify SqlDialect never overwrites real username even if Unknown is explicitly passed
            PlayerStats guarded = repo.loadOrCreate(aliceId, "Unknown").join();
            assertEquals("Alice", guarded.lastKnownName());
        } finally {
            repo.close();
        }
    }

    private static byte[] gzipNbtBytes() throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(baos)) {
            gz.write(new byte[]{0x0A, 0x00, 0x00});
        }
        return baos.toByteArray();
    }

    private static void putEntry(ZipOutputStream zos, String name, byte[] bytes) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(bytes);
        zos.closeEntry();
    }
}
