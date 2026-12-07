package io.github.subham1920.battlebox1920.arena.world;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.arena.ArenaRepository;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.core.PlatformSupport;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import io.github.subham1920.battlebox1920.setup.SetupSessionManager;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Discovers, validates, imports, and configures Battle Box map worlds
 * from the server's world container and {@code plugins/BattleBox1920/worlds/}.
 */
public final class WorldImportManager {

    private static final Pattern SAFE_WORLD_NAME = Pattern.compile("^[A-Za-z0-9 _.-]+$");

    public enum WorldSource {
        SERVER_CONTAINER("Server World Folder"),
        PLUGIN_WORLDS("plugins/BattleBox1920/worlds"),
        LOADED_ONLY("Loaded World");

        private final String label;

        WorldSource(@NotNull String label) {
            this.label = label;
        }

        public @NotNull String label() {
            return label;
        }
    }

    public record ImportableWorld(
            @NotNull String name,
            @NotNull WorldSource source,
            boolean loaded
    ) {
    }

    public record ImportResult(
            boolean success,
            @NotNull String message,
            @Nullable ArenaDefinition arena
    ) {
    }

    private final Path serverWorldsDir;
    private final Path pluginWorldsDir;
    private final ArenaManager arenaManager;
    private final Supplier<BattleBoxConfig> configSupplier;
    private final @Nullable Logger logger;

    public WorldImportManager(
            @NotNull Plugin plugin,
            @NotNull ArenaManager arenaManager,
            @NotNull Supplier<BattleBoxConfig> configSupplier,
            @Nullable Logger logger
    ) {
        this(
                Bukkit.getWorldContainer().toPath(),
                Objects.requireNonNull(plugin, "plugin").getDataPath().resolve("worlds"),
                arenaManager,
                configSupplier,
                logger
        );
    }

    public WorldImportManager(
            @NotNull Path serverWorldsDir,
            @NotNull Path pluginWorldsDir,
            @NotNull ArenaManager arenaManager,
            @NotNull Supplier<BattleBoxConfig> configSupplier,
            @Nullable Logger logger
    ) {
        this.serverWorldsDir = Objects.requireNonNull(serverWorldsDir, "serverWorldsDir").toAbsolutePath().normalize();
        this.pluginWorldsDir = Objects.requireNonNull(pluginWorldsDir, "pluginWorldsDir").toAbsolutePath().normalize();
        this.arenaManager = Objects.requireNonNull(arenaManager, "arenaManager");
        this.configSupplier = Objects.requireNonNull(configSupplier, "configSupplier");
        this.logger = logger;
    }

    public @NotNull Path pluginWorldsDir() {
        return pluginWorldsDir;
    }

    public void ensurePluginWorldsDirExists() {
        try {
            Files.createDirectories(pluginWorldsDir);
        } catch (IOException ex) {
            if (logger != null) {
                logger.warning("Failed to create worlds directory: " + ex.getMessage());
            }
        }
    }

    public @NotNull List<ImportableWorld> discoverImportableWorlds() {
        Set<String> boundWorlds = new HashSet<>();
        for (ArenaDefinition arena : arenaManager.all()) {
            boundWorlds.add(arena.worldName().toLowerCase(Locale.ROOT));
        }

        String defaultWorld = resolveDefaultWorldName();
        Map<String, ImportableWorld> discovered = new LinkedHashMap<>();

        if (Bukkit.getServer() != null) {
            for (World loaded : Bukkit.getWorlds()) {
                String name = loaded.getName();
                if (!shouldSkipWorld(name, defaultWorld, boundWorlds)) {
                    discovered.put(name.toLowerCase(Locale.ROOT), new ImportableWorld(name, WorldSource.LOADED_ONLY, true));
                }
            }
        }

        scanDirectory(serverWorldsDir, WorldSource.SERVER_CONTAINER, defaultWorld, boundWorlds, discovered);
        scanDirectory(pluginWorldsDir, WorldSource.PLUGIN_WORLDS, defaultWorld, boundWorlds, discovered);

        return discovered.values().stream()
                .sorted(Comparator.comparing(ImportableWorld::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public @NotNull ImportResult importWorld(
            @NotNull String rawWorldFolder,
            @Nullable String requestedArenaId
    ) {
        if (!isValidWorldName(rawWorldFolder)) {
            return new ImportResult(false, "Invalid world folder name '" + rawWorldFolder + "'. Avoid '..' or path separators.", null);
        }
        String worldName = rawWorldFolder.trim();
        String arenaId = sanitizeArenaId(
                requestedArenaId != null && !requestedArenaId.isBlank() ? requestedArenaId : worldName
        );
        if (arenaId.isEmpty()) {
            return new ImportResult(false, "Could not derive a valid arena ID from '" + worldName + "'.", null);
        }
        if (arenaManager.find(arenaId).isPresent()) {
            return new ImportResult(false, "An arena with ID '" + arenaId + "' already exists.", null);
        }

        World world = Bukkit.getServer() != null ? Bukkit.getWorld(worldName) : null;
        if (world == null) {
            boolean readyOnDisk;
            try {
                readyOnDisk = prepareWorldFiles(worldName);
            } catch (IOException ex) {
                return new ImportResult(false, "Failed to prepare world files: " + ex.getMessage(), null);
            }

            if (PlatformSupport.isFolia()) {
                return new ImportResult(
                        false,
                        "Folia does not support dynamic runtime world loading. Pre-load '" + worldName
                                + "' on startup first, then re-run /bb import.",
                        null
                );
            }
            if (!readyOnDisk) {
                return new ImportResult(
                        false,
                        "World '" + worldName + "' with level.dat was not found in the server root or plugins/BattleBox1920/worlds/.",
                        null
                );
            }

            world = new WorldCreator(worldName)
                    .generator(new VoidChunkGenerator())
                    .createWorld();
            if (world == null) {
                return new ImportResult(false, "Paper failed to load world '" + worldName + "'. Check server logs.", null);
            }
        }

        applyMinigameSettings(world);

        BattleBoxConfig cfg = configSupplier.get();
        ArenaDefinition draft = ArenaDefinition.createDraft(
                arenaId,
                worldName,
                world.getName(),
                cfg.gameMode(),
                cfg.rules().defaultCenterMaterial(),
                cfg.rules().roundDurationSeconds(),
                cfg.rules().kitSelectionSeconds(),
                false,
                true
        );

        try {
            ArenaDefinition saved = arenaManager.save(draft);
            return new ImportResult(true, "Imported whole-world arena '" + saved.id() + "' from world '" + world.getName() + "'.", saved);
        } catch (IOException ex) {
            return new ImportResult(false, "Failed to save arena '" + arenaId + "': " + ex.getMessage(), null);
        }
    }

    public void importAndEnterSetup(
            @NotNull Player player,
            @NotNull String worldFolder,
            @Nullable String requestedArenaId,
            @NotNull SetupSessionManager setupManager,
            @NotNull FoliaScheduler scheduler
    ) {
        if (setupManager.isInSetup(player)) {
            SetupMessages.send(player, "<red>Exit your current setup session (<white>/bb setup exit</white>) first.</red>");
            return;
        }
        String previewId = sanitizeArenaId(
                requestedArenaId != null && !requestedArenaId.isBlank() ? requestedArenaId : worldFolder
        );
        ArenaDefinition guardPlaceholder = ArenaDefinition.createDraft(
                previewId.isEmpty() ? "import" : previewId,
                worldFolder,
                worldFolder,
                configSupplier.get().gameMode(),
                configSupplier.get().rules().defaultCenterMaterial(),
                60,
                15,
                false,
                true
        );
        if (!setupManager.canEnterSetup(player, guardPlaceholder)) {
            return;
        }

        ImportResult result = importWorld(worldFolder, requestedArenaId);
        if (!result.success() || result.arena() == null) {
            SetupMessages.send(player, "<red><msg></red>", Placeholder.unparsed("msg", result.message()));
            return;
        }

        ArenaDefinition arena = result.arena();
        World world = Bukkit.getWorld(arena.worldName());
        if (world == null) {
            SetupMessages.send(player, "<red>Imported arena, but world <yellow><world></yellow> is not loaded.</red>",
                    Placeholder.unparsed("world", arena.worldName()));
            return;
        }

        SetupMessages.send(player, "<green><msg></green>", Placeholder.unparsed("msg", result.message()));
        player.teleportAsync(world.getSpawnLocation()).thenRun(() ->
                scheduler.runForEntity(player, () -> setupManager.enterSetup(player, arena), null)
        );
    }

    public void loadArenaWorldsOnStartup() {
        ensurePluginWorldsDirExists();
        if (PlatformSupport.isFolia()) {
            return;
        }

        Set<String> seen = new HashSet<>();
        for (ArenaDefinition arena : arenaManager.all()) {
            String worldName = arena.worldName();
            if (worldName.isBlank() || !seen.add(worldName)) {
                continue;
            }
            World existing = Bukkit.getWorld(worldName);
            if (existing != null) {
                if (arena.wholeWorld()) {
                    applyMinigameSettings(existing);
                }
                continue;
            }
            if (!isValidWorldName(worldName)) {
                continue;
            }
            Path worldDir = serverWorldsDir.resolve(worldName).normalize();
            if (!isValidWorldDirectory(worldDir)) {
                continue;
            }
            try {
                deleteStaleWorldLocks(worldDir);
                World loaded = new WorldCreator(worldName)
                        .generator(new VoidChunkGenerator())
                        .createWorld();
                if (loaded != null) {
                    applyMinigameSettings(loaded);
                    if (logger != null) {
                        logger.info("Auto-loaded Battle Box arena world '" + worldName + "'.");
                    }
                }
            } catch (Exception ex) {
                if (logger != null) {
                    logger.warning("Failed to auto-load arena world '" + worldName + "': " + ex.getMessage());
                }
            }
        }
    }

    public boolean prepareWorldFiles(@NotNull String rawWorldName) throws IOException {
        if (!isValidWorldName(rawWorldName)) {
            throw new IllegalArgumentException("Invalid world folder name: " + rawWorldName);
        }
        String worldName = rawWorldName.trim();
        Path serverTarget = serverWorldsDir.resolve(worldName).normalize();
        Path pluginSource = pluginWorldsDir.resolve(worldName).normalize();
        if (!serverTarget.startsWith(serverWorldsDir) || !pluginSource.startsWith(pluginWorldsDir)) {
            throw new IllegalArgumentException("Path traversal detected for world: " + worldName);
        }

        if (!isValidWorldDirectory(serverTarget) && isValidWorldDirectory(pluginSource)) {
            copyDirectoryExcludingLocks(pluginSource, serverTarget);
        }

        if (Files.isDirectory(serverTarget)) {
            deleteStaleWorldLocks(serverTarget);
        }
        return isValidWorldDirectory(serverTarget);
    }

    public static void applyMinigameSettings(@NotNull World world) {
        world.setAutoSave(false);
        world.setDifficulty(Difficulty.NORMAL);
        world.setTime(6000L);
        world.setStorm(false);
        world.setThundering(false);
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        world.setGameRule(GameRule.DO_FIRE_TICK, false);
        world.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
        world.setGameRule(GameRule.KEEP_INVENTORY, true);
    }

    public static boolean isValidWorldName(@Nullable String name) {
        if (name == null) {
            return false;
        }
        String trimmed = name.trim();
        if (trimmed.isEmpty() || trimmed.equals(".") || trimmed.equals("..")) {
            return false;
        }
        if (trimmed.contains("..") || trimmed.contains("/") || trimmed.contains("\\")) {
            return false;
        }
        return SAFE_WORLD_NAME.matcher(trimmed).matches();
    }

    public static boolean isValidWorldDirectory(@NotNull Path dir) {
        return Files.isDirectory(dir) && Files.isRegularFile(dir.resolve("level.dat"));
    }

    public static void deleteStaleWorldLocks(@NotNull Path worldDir) throws IOException {
        Files.deleteIfExists(worldDir.resolve("uid.dat"));
        Files.deleteIfExists(worldDir.resolve("session.lock"));
    }

    public static @NotNull String sanitizeArenaId(@Nullable String raw) {
        if (raw == null) {
            return "";
        }
        String normalized = raw.trim()
                .toLowerCase(Locale.ROOT)
                .replace(' ', '_');
        return ArenaRepository.sanitizeId(normalized);
    }

    private void scanDirectory(
            @NotNull Path root,
            @NotNull WorldSource source,
            @NotNull String defaultWorld,
            @NotNull Set<String> boundWorlds,
            @NotNull Map<String, ImportableWorld> discovered
    ) {
        if (!Files.isDirectory(root)) {
            return;
        }
        try (Stream<Path> stream = Files.list(root)) {
            stream.filter(WorldImportManager::isValidWorldDirectory).forEach(dir -> {
                String name = dir.getFileName().toString();
                if (!isValidWorldName(name) || shouldSkipWorld(name, defaultWorld, boundWorlds)) {
                    return;
                }
                String key = name.toLowerCase(Locale.ROOT);
                boolean loaded = Bukkit.getServer() != null && Bukkit.getWorld(name) != null;
                discovered.putIfAbsent(key, new ImportableWorld(name, source, loaded));
            });
        } catch (IOException ex) {
            if (logger != null) {
                logger.warning("Failed to scan world directory '" + root + "': " + ex.getMessage());
            }
        }
    }

    private static boolean shouldSkipWorld(
            @NotNull String worldName,
            @NotNull String defaultWorld,
            @NotNull Set<String> boundWorlds
    ) {
        if (worldName.equalsIgnoreCase(defaultWorld)) {
            return true;
        }
        return boundWorlds.contains(worldName.toLowerCase(Locale.ROOT));
    }

    private static @NotNull String resolveDefaultWorldName() {
        if (Bukkit.getServer() != null && !Bukkit.getWorlds().isEmpty()) {
            return Bukkit.getWorlds().getFirst().getName();
        }
        return "world";
    }

    private static void copyDirectoryExcludingLocks(@NotNull Path source, @NotNull Path target) throws IOException {
        Files.walkFileTree(source, new SimpleFileVisitor<>() {
            @Override
            public @NotNull FileVisitResult preVisitDirectory(@NotNull Path dir, @NotNull BasicFileAttributes attrs) throws IOException {
                Path relative = source.relativize(dir);
                Files.createDirectories(target.resolve(relative));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public @NotNull FileVisitResult visitFile(@NotNull Path file, @NotNull BasicFileAttributes attrs) throws IOException {
                String fileName = file.getFileName().toString();
                if ("uid.dat".equals(fileName) || "session.lock".equals(fileName)) {
                    return FileVisitResult.CONTINUE;
                }
                Path dest = target.resolve(source.relativize(file));
                Files.copy(file, dest, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
