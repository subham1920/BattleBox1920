package io.github.subham1920.battlebox1920.arena.world;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.arena.ArenaRepository;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.core.ErrorLogger;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.core.PlatformSupport;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import io.github.subham1920.battlebox1920.setup.SetupSessionManager;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRule;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.function.Supplier;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Discovers, validates, asynchronously extracts (.zip), imports, and configures Battle Box map worlds
 * from the server's world container and {@code plugins/BattleBox1920/worlds/}.
 */
public final class WorldImportManager {

    public static final int MAX_ZIP_ENTRIES = 50_000;
    public static final long MAX_ZIP_UNCOMPRESSED_BYTES = 1L * 1024L * 1024L * 1024L;
    public static final String CHUNKER_URL = "https://chunker.app";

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

    public enum WorldImportSource {
        FOLDER("World Folder"),
        ZIP(".zip Archive"),
        MCWORLD("Bedrock .mcworld (Unsupported)"),
        LOADED_WORLD("Loaded World");

        private final String label;

        WorldImportSource(@NotNull String label) {
            this.label = label;
        }

        public @NotNull String label() {
            return label;
        }
    }

    public record ImportableWorld(
            @NotNull String name,
            @NotNull WorldSource source,
            @NotNull WorldImportSource importSource,
            boolean loaded
    ) {
        public ImportableWorld(
                @NotNull String name,
                @NotNull WorldSource source,
                boolean loaded
        ) {
            this(
                    name,
                    source,
                    source == WorldSource.LOADED_ONLY ? WorldImportSource.LOADED_WORLD : WorldImportSource.FOLDER,
                    loaded
            );
        }
    }

    public record ImportResult(
            boolean success,
            @NotNull String message,
            @Nullable ArenaDefinition arena
    ) {
    }

    private static final class BedrockArchiveException extends IOException {
        BedrockArchiveException(@NotNull String message) {
            super(message);
        }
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
            errorLogger().log("creating plugin worlds directory " + pluginWorldsDir, ex);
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
                    discovered.put(
                            name.toLowerCase(Locale.ROOT),
                            new ImportableWorld(name, WorldSource.LOADED_ONLY, WorldImportSource.LOADED_WORLD, true)
                    );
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
            return new ImportResult(false, "Invalid world name '" + rawWorldFolder + "'. Avoid '..' or path separators.", null);
        }
        String trimmedInput = rawWorldFolder.trim();
        if (isMcWorld(trimmedInput)) {
            return bedrockConversionResult(trimmedInput);
        }

        String worldName = stripArchiveExtension(trimmedInput);
        if (!isValidWorldName(worldName)) {
            return new ImportResult(false, "Invalid target world name derived from '" + trimmedInput + "'.", null);
        }
        String arenaId = sanitizeArenaId(
                requestedArenaId != null && !requestedArenaId.isBlank() ? requestedArenaId : worldName
        );
        if (arenaId.isEmpty()) {
            return new ImportResult(false, "Could not derive a valid arena ID from '" + worldName + "'.", null);
        }
        if (arenaManager.find(arenaId).isPresent()) {
            return new ImportResult(false, "An arena with ID '" + arenaId + "' already exists.", null);
        }

        if (isZipArchive(trimmedInput)) {
            Path zipPath = resolveZipSourcePath(trimmedInput);
            if (zipPath == null) {
                return new ImportResult(
                        false,
                        "Archive '" + trimmedInput + "' was not found in plugins/BattleBox1920/worlds/ or server root.",
                        null
                );
            }
            if (PlatformSupport.isFolia() && (Bukkit.getServer() == null || Bukkit.getWorld(worldName) == null)) {
                return new ImportResult(
                        false,
                        "Folia does not support dynamic runtime world loading. Pre-load '" + worldName
                                + "' on startup first, then re-run /bb import.",
                        null
                );
            }
            try {
                Path targetDir = serverWorldsDir.resolve(worldName).normalize();
                if (!targetDir.startsWith(serverWorldsDir)) {
                    throw new IOException("Path traversal detected for archive target: " + worldName);
                }
                extractZipArchive(zipPath, targetDir);
            } catch (BedrockArchiveException ex) {
                errorLogger().log("importing Bedrock-structured archive '" + trimmedInput + "'", ex);
                return bedrockConversionResult(trimmedInput);
            } catch (Throwable t) {
                errorLogger().log("extracting zip archive '" + trimmedInput + "'", t);
                return new ImportResult(
                        false,
                        "Failed to extract archive '" + trimmedInput + "' (" + describeThrowable(t) + "). Check console for details.",
                        null
                );
            }
        }

        return finalizeWorldImport(worldName, arenaId);
    }

    /**
     * Asynchronously extracts a {@code .zip} world archive via {@link FoliaScheduler#runAsync}, then loads
     * the world on the global thread if needed.
     */
    public @NotNull CompletableFuture<ImportResult> importZipAsync(
            @NotNull String zipFileName,
            @Nullable String requestedArenaId,
            @Nullable FoliaScheduler scheduler
    ) {
        if (!isValidWorldName(zipFileName)) {
            return CompletableFuture.completedFuture(
                    new ImportResult(false, "Invalid archive name '" + zipFileName + "'.", null)
            );
        }
        String trimmed = zipFileName.trim();
        String worldName = stripArchiveExtension(trimmed);
        if (!isValidWorldName(worldName)) {
            return CompletableFuture.completedFuture(
                    new ImportResult(false, "Invalid world name derived from archive '" + trimmed + "'.", null)
            );
        }
        String arenaId = sanitizeArenaId(
                requestedArenaId != null && !requestedArenaId.isBlank() ? requestedArenaId : worldName
        );
        if (arenaId.isEmpty()) {
            return CompletableFuture.completedFuture(
                    new ImportResult(false, "Could not derive a valid arena ID from '" + trimmed + "'.", null)
            );
        }
        if (arenaManager.find(arenaId).isPresent()) {
            return CompletableFuture.completedFuture(
                    new ImportResult(false, "An arena with ID '" + arenaId + "' already exists.", null)
            );
        }
        Path zipPath = resolveZipSourcePath(trimmed);
        if (zipPath == null) {
            return CompletableFuture.completedFuture(
                    new ImportResult(false, "Archive '" + trimmed + "' was not found in plugins/BattleBox1920/worlds/ or server root.", null)
            );
        }
        if (PlatformSupport.isFolia() && (Bukkit.getServer() == null || Bukkit.getWorld(worldName) == null)) {
            return CompletableFuture.completedFuture(new ImportResult(
                    false,
                    "Folia does not support dynamic runtime world loading. Pre-load '" + worldName
                            + "' on startup first, then re-run /bb import.",
                    null
            ));
        }

        Path targetDir = serverWorldsDir.resolve(worldName).normalize();
        if (!targetDir.startsWith(serverWorldsDir)) {
            return CompletableFuture.completedFuture(
                    new ImportResult(false, "Path traversal detected for archive target '" + worldName + "'.", null)
            );
        }

        Executor asyncExecutor = scheduler != null
                ? scheduler::runAsync
                : ForkJoinPool.commonPool();

        CompletableFuture<Path> extractFuture = CompletableFuture.supplyAsync(() -> {
            try {
                if (Bukkit.getServer() == null || Bukkit.getWorld(worldName) == null) {
                    extractZipArchive(zipPath, targetDir);
                }
                return targetDir;
            } catch (Throwable t) {
                throw new CompletionWrapper(t);
            }
        }, asyncExecutor);

        CompletableFuture<ImportResult> pipeline = extractFuture.thenCompose(ignored -> {
            if (scheduler == null || Bukkit.getServer() == null || (!PlatformSupport.isFolia() && Bukkit.isPrimaryThread())) {
                return CompletableFuture.completedFuture(finalizeWorldImport(worldName, arenaId));
            }
            CompletableFuture<ImportResult> resultFuture = new CompletableFuture<>();
            scheduler.runGlobal(() -> {
                try {
                    resultFuture.complete(finalizeWorldImport(worldName, arenaId));
                } catch (Throwable t) {
                    resultFuture.completeExceptionally(t);
                }
            });
            return resultFuture;
        }).exceptionally(error -> {
            Throwable root = unwrapWrapper(error);
            errorLogger().log("importing archive '" + trimmed + "'", root);
            if (root instanceof BedrockArchiveException) {
                return bedrockConversionResult(trimmed);
            }
            return new ImportResult(
                    false,
                    "Failed to import archive '" + trimmed + "' (" + describeThrowable(root) + "). Check console for details.",
                    null
            );
        });

        return errorLogger().handleFuture(pipeline, "async zip import of '" + trimmed + "'");
    }

    public void importAndEnterSetup(
            @NotNull Player player,
            @NotNull String worldFolder,
            @Nullable String requestedArenaId,
            @NotNull SetupSessionManager setupManager,
            @NotNull FoliaScheduler scheduler
    ) {
        if (!PlatformSupport.isFolia() && !Bukkit.isPrimaryThread()) {
            scheduler.runGlobal(() -> {
                if (player.isOnline()) {
                    importAndEnterSetup(player, worldFolder, requestedArenaId, setupManager, scheduler);
                }
            });
            return;
        }
        if (!isValidWorldName(worldFolder)) {
            SetupMessages.send(player, "<red>Invalid world name <yellow><name></yellow>. Avoid '..' or path separators.</red>",
                    Placeholder.unparsed("name", String.valueOf(worldFolder)));
            return;
        }
        String trimmed = worldFolder.trim();
        if (isMcWorld(trimmed)) {
            sendMcWorldNotice(player, trimmed);
            return;
        }
        if (setupManager.isInSetup(player)) {
            SetupMessages.send(player, "<red>Exit your current setup session (<white>/bb setup exit</white>) first.</red>");
            return;
        }

        String strippedName = stripArchiveExtension(trimmed);
        String previewId = sanitizeArenaId(
                requestedArenaId != null && !requestedArenaId.isBlank() ? requestedArenaId : strippedName
        );
        ArenaDefinition guardPlaceholder = ArenaDefinition.createDraft(
                previewId.isEmpty() ? "import" : previewId,
                strippedName,
                strippedName,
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

        if (isZipArchive(trimmed)) {
            SetupMessages.send(player, "<aqua>Extracting <white><archive></white> asynchronously...</aqua>",
                    Placeholder.unparsed("archive", trimmed));
            importZipAsync(trimmed, requestedArenaId, scheduler).whenComplete((result, error) ->
                    scheduler.runForEntity(player, () -> {
                        if (!player.isOnline()) {
                            return;
                        }
                        if (error != null) {
                            errorLogger().logAndNotify(
                                    player,
                                    "importing zip world '" + trimmed + "'",
                                    "Failed to import '" + trimmed + "'.",
                                    error
                            );
                            return;
                        }
                        if (result == null || !result.success() || result.arena() == null) {
                            String msg = result != null ? result.message() : "Unknown import failure.";
                            if (msg.contains(CHUNKER_URL)) {
                                sendMcWorldNotice(player, trimmed);
                            } else {
                                SetupMessages.send(player, "<red><msg></red>", Placeholder.unparsed("msg", msg));
                            }
                            return;
                        }
                        teleportAdminIntoImportedArena(player, result, setupManager, scheduler);
                    }, () -> {
                        if (error != null) {
                            errorLogger().log("importing zip world '" + trimmed + "' (player offline)", error);
                        }
                    })
            );
            return;
        }

        ImportResult result;
        try {
            result = importWorld(trimmed, requestedArenaId);
        } catch (Throwable t) {
            errorLogger().logAndNotify(
                    player,
                    "importing world '" + trimmed + "'",
                    "Failed to import world '" + trimmed + "'.",
                    t
            );
            return;
        }
        if (!result.success() || result.arena() == null) {
            if (result.message().contains(CHUNKER_URL)) {
                sendMcWorldNotice(player, trimmed);
            } else {
                SetupMessages.send(player, "<red><msg></red>", Placeholder.unparsed("msg", result.message()));
            }
            return;
        }
        teleportAdminIntoImportedArena(player, result, setupManager, scheduler);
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
                validateGzipLevelDat(worldDir.resolve("level.dat"));
                deleteStaleWorldLocks(worldDir);
                World loaded = new WorldCreator(worldName)
                        .generator(new VoidChunkGenerator())
                        .createWorld();
                if (loaded != null) {
                    applyMinigameSettings(loaded, errorLogger());
                    if (logger != null) {
                        logger.info("Auto-loaded Battle Box arena world '" + worldName + "'.");
                    }
                }
            } catch (Throwable t) {
                errorLogger().log("auto-loading arena world '" + worldName + "' on startup", t);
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

    /**
     * Safely validates and extracts a Java Edition {@code .zip} map archive into {@code destWorldDir}.
     * Supports both root-level {@code level.dat} and single nested wrapper folders (e.g., {@code MyMap/level.dat}),
     * protects against Zip-Slip and zip bombs, skips macOS metadata and lock files, and detects Bedrock structure.
     */
    public static void extractZipArchive(@NotNull Path zipFile, @NotNull Path destWorldDir) throws IOException {
        Objects.requireNonNull(zipFile, "zipFile");
        Objects.requireNonNull(destWorldDir, "destWorldDir");
        if (!Files.isRegularFile(zipFile)) {
            throw new IOException("Archive does not exist: " + zipFile);
        }
        Path normalizedDest = destWorldDir.toAbsolutePath().normalize();
        Path destParent = normalizedDest.getParent();
        if (destParent == null) {
            throw new IOException("Invalid destination world directory: " + normalizedDest);
        }
        if (Files.exists(normalizedDest) && !isEmptyDirectory(normalizedDest)) {
            throw new IOException("Target world folder '" + normalizedDest.getFileName() + "' already exists on disk.");
        }

        Files.createDirectories(destParent);
        Path stagingDir = Files.createTempDirectory(destParent, ".bb_import_staging_");
        boolean moved = false;

        try (ZipFile zip = new ZipFile(zipFile.toFile(), StandardCharsets.UTF_8)) {
            boolean hasRootLevelDat = false;
            Set<String> wrapperDirsWithLevelDat = new HashSet<>();
            boolean hasBedrockDb = false;
            boolean hasBedrockLevelName = false;
            int entryCount = 0;

            Enumeration<? extends ZipEntry> scanEntries = zip.entries();
            while (scanEntries.hasMoreElements()) {
                ZipEntry entry = scanEntries.nextElement();
                entryCount++;
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw new IOException("Archive exceeds maximum allowed entry count (" + MAX_ZIP_ENTRIES + ").");
                }
                String normalized = validateAndNormalizeZipPath(entry.getName());
                if (isMacJunkPath(normalized) || normalized.isEmpty()) {
                    continue;
                }

                String withoutTrailingSlash = normalized.endsWith("/")
                        ? normalized.substring(0, normalized.length() - 1)
                        : normalized;
                if (withoutTrailingSlash.isEmpty()) {
                    continue;
                }

                if ("level.dat".equals(withoutTrailingSlash) && !entry.isDirectory()) {
                    hasRootLevelDat = true;
                } else {
                    String[] parts = withoutTrailingSlash.split("/");
                    if (parts.length == 2 && "level.dat".equals(parts[1]) && !entry.isDirectory()) {
                        wrapperDirsWithLevelDat.add(parts[0]);
                    }
                    if ("db".equals(parts[0]) || (parts.length >= 2 && "db".equals(parts[1]))) {
                        hasBedrockDb = true;
                    }
                    if ("levelname.txt".equals(withoutTrailingSlash)
                            || (parts.length == 2 && "levelname.txt".equals(parts[1]))) {
                        hasBedrockLevelName = true;
                    }
                }
            }

            if (hasBedrockDb && hasBedrockLevelName && !hasRootLevelDat) {
                throw new BedrockArchiveException(
                        "Detected Bedrock Edition world structure (db/ + levelname.txt) inside archive. Convert it at "
                                + CHUNKER_URL + " first."
                );
            }

            String commonPrefix;
            if (hasRootLevelDat) {
                commonPrefix = "";
            } else if (wrapperDirsWithLevelDat.size() == 1) {
                commonPrefix = wrapperDirsWithLevelDat.iterator().next() + "/";
            } else if (wrapperDirsWithLevelDat.size() > 1) {
                throw new IOException("Archive contains multiple world folders ("
                        + String.join(", ", wrapperDirsWithLevelDat) + "); package one world per zip.");
            } else {
                if (hasBedrockDb && hasBedrockLevelName) {
                    throw new BedrockArchiveException(
                            "Detected Bedrock Edition world structure (db/ + levelname.txt) inside archive. Convert it at "
                                    + CHUNKER_URL + " first."
                    );
                }
                throw new IOException("Archive '" + zipFile.getFileName() + "' does not contain a valid Java Edition level.dat.");
            }

            long totalUncompressedBytes = 0L;
            byte[] buffer = new byte[8192];
            Enumeration<? extends ZipEntry> extractEntries = zip.entries();
            while (extractEntries.hasMoreElements()) {
                ZipEntry entry = extractEntries.nextElement();
                String normalized = validateAndNormalizeZipPath(entry.getName());
                if (isMacJunkPath(normalized) || normalized.isEmpty()) {
                    continue;
                }
                if (!commonPrefix.isEmpty()) {
                    if (!normalized.startsWith(commonPrefix)) {
                        continue;
                    }
                    normalized = normalized.substring(commonPrefix.length());
                }
                while (normalized.startsWith("/")) {
                    normalized = normalized.substring(1);
                }
                if (normalized.isEmpty()) {
                    continue;
                }

                String fileName = leafName(normalized);
                if (!entry.isDirectory() && ("uid.dat".equals(fileName) || "session.lock".equals(fileName))) {
                    continue;
                }

                Path resolvedTarget = stagingDir.resolve(normalized).normalize();
                if (!resolvedTarget.startsWith(stagingDir)) {
                    throw new IOException("Zip-Slip path traversal rejected: " + entry.getName());
                }

                if (entry.isDirectory()) {
                    Files.createDirectories(resolvedTarget);
                } else {
                    Path parent = resolvedTarget.getParent();
                    if (parent != null) {
                        Files.createDirectories(parent);
                    }
                    try (InputStream in = zip.getInputStream(entry);
                         OutputStream out = Files.newOutputStream(resolvedTarget)) {
                        int read;
                        while ((read = in.read(buffer)) != -1) {
                            totalUncompressedBytes += read;
                            if (totalUncompressedBytes > MAX_ZIP_UNCOMPRESSED_BYTES) {
                                throw new IOException("Archive exceeds maximum uncompressed size limit (1 GiB).");
                            }
                            out.write(buffer, 0, read);
                        }
                    }
                }
            }

            deleteStaleWorldLocks(stagingDir);
            try {
                validateGzipLevelDat(stagingDir.resolve("level.dat"));
            } catch (IOException ex) {
                if (hasBedrockDb || hasBedrockLevelName) {
                    throw new BedrockArchiveException(
                            "Detected Bedrock Edition level.dat inside archive. Convert it to Java Edition at " + CHUNKER_URL + "."
                    );
                }
                throw ex;
            }

            if (Files.exists(normalizedDest)) {
                Files.deleteIfExists(normalizedDest);
            }
            Files.move(stagingDir, normalizedDest, StandardCopyOption.REPLACE_EXISTING);
            moved = true;
        } finally {
            if (!moved) {
                deleteRecursivelyQuietly(stagingDir);
            }
        }
    }

    public @Nullable Path resolveZipSourcePath(@NotNull String rawArchiveName) {
        if (!isValidWorldName(rawArchiveName)) {
            return null;
        }
        String trimmed = rawArchiveName.trim();
        Path pluginArchive = pluginWorldsDir.resolve(trimmed).normalize();
        if (pluginArchive.startsWith(pluginWorldsDir) && Files.isRegularFile(pluginArchive)) {
            return pluginArchive;
        }
        Path serverArchive = serverWorldsDir.resolve(trimmed).normalize();
        if (serverArchive.startsWith(serverWorldsDir) && Files.isRegularFile(serverArchive)) {
            return serverArchive;
        }
        return null;
    }

    public static void sendMcWorldNotice(@NotNull CommandSender sender, @NotNull String fileName) {
        SetupMessages.send(
                sender,
                "<red><bold>.mcworld is a Bedrock Edition archive</bold></red> <gray>(<white><file></white>) and cannot be loaded directly on Java/Paper servers.</gray>",
                Placeholder.unparsed("file", fileName)
        );
        sender.sendMessage(
                SetupMessages.parse("<yellow>Convert it to a Java Edition 26.1+ <white>.zip</white> first using </yellow>")
                        .append(
                                SetupMessages.parse("<aqua><underlined>" + CHUNKER_URL + "</underlined></aqua>")
                                        .clickEvent(ClickEvent.openUrl(CHUNKER_URL))
                                        .hoverEvent(HoverEvent.showText(
                                                SetupMessages.parse("<green>Click to open Chunker World Converter</green>")
                                        ))
                        )
                        .append(SetupMessages.parse("<yellow>, then place the converted <white>.zip</white> into <aqua>plugins/BattleBox1920/worlds/</aqua>.</yellow>"))
        );
    }

    public static void applyMinigameSettings(@NotNull World world) {
        applyMinigameSettings(world, ErrorLogger.global());
    }

    public static void applyMinigameSettings(@NotNull World world, @NotNull ErrorLogger errorLogger) {
        world.setAutoSave(false);
        world.setDifficulty(Difficulty.NORMAL);
        world.setTime(6000L);
        world.setStorm(false);
        world.setThundering(false);
        setGameRuleSafely(world, GameRules.ADVANCE_TIME, false, errorLogger);
        setGameRuleSafely(world, GameRules.ADVANCE_WEATHER, false, errorLogger);
        setGameRuleSafely(world, GameRules.SPAWN_MOBS, false, errorLogger);
        setGameRuleSafely(world, GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0, errorLogger);
        setGameRuleSafely(world, GameRules.SHOW_ADVANCEMENT_MESSAGES, false, errorLogger);
        setGameRuleSafely(world, GameRules.KEEP_INVENTORY, true, errorLogger);
    }

    /**
     * Verifies {@code level.dat} exists, is non-empty, and starts with the standard GZIP magic bytes ({@code 0x1F 0x8B}).
     */
    public static void validateGzipLevelDat(@NotNull Path levelDat) throws IOException {
        if (!Files.isRegularFile(levelDat)) {
            throw new IOException("Missing level.dat file at " + levelDat);
        }
        long size = Files.size(levelDat);
        if (size < 2L) {
            throw new IOException("level.dat is empty or truncated (" + size + " bytes)");
        }
        byte[] header = new byte[2];
        try (InputStream in = Files.newInputStream(levelDat)) {
            int read = in.readNBytes(header, 0, 2);
            if (read < 2 || header[0] != (byte) 0x1F || header[1] != (byte) 0x8B) {
                String hex = String.format(Locale.ROOT, "0x%02X 0x%02X", header[0] & 0xFF, header[1] & 0xFF);
                throw new IOException("level.dat is not in GZIP format (header bytes: " + hex + ")");
            }
        }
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

    public static boolean isBedrockWorldDirectory(@NotNull Path dir) {
        return Files.isDirectory(dir)
                && Files.isDirectory(dir.resolve("db"))
                && Files.isRegularFile(dir.resolve("levelname.txt"));
    }

    public static boolean isZipArchive(@Nullable String name) {
        return name != null && name.trim().toLowerCase(Locale.ROOT).endsWith(".zip");
    }

    public static boolean isMcWorld(@Nullable String name) {
        return name != null && name.trim().toLowerCase(Locale.ROOT).endsWith(".mcworld");
    }

    public static @NotNull String stripArchiveExtension(@NotNull String name) {
        String trimmed = name.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".zip")) {
            return trimmed.substring(0, trimmed.length() - 4);
        }
        if (lower.endsWith(".mcworld")) {
            return trimmed.substring(0, trimmed.length() - 8);
        }
        return trimmed;
    }

    public static void deleteStaleWorldLocks(@NotNull Path worldDir) throws IOException {
        Files.deleteIfExists(worldDir.resolve("uid.dat"));
        Files.deleteIfExists(worldDir.resolve("session.lock"));
    }

    public static @NotNull String sanitizeArenaId(@Nullable String raw) {
        if (raw == null) {
            return "";
        }
        String normalized = stripArchiveExtension(raw)
                .trim()
                .toLowerCase(Locale.ROOT)
                .replace(' ', '_');
        return ArenaRepository.sanitizeId(normalized);
    }

    private @NotNull ImportResult finalizeWorldImport(@NotNull String worldName, @NotNull String arenaId) {
        World world = Bukkit.getServer() != null ? Bukkit.getWorld(worldName) : null;
        if (world == null) {
            Path serverCandidate = serverWorldsDir.resolve(worldName).normalize();
            Path pluginCandidate = pluginWorldsDir.resolve(worldName).normalize();
            if ((serverCandidate.startsWith(serverWorldsDir) && isBedrockWorldDirectory(serverCandidate))
                    || (pluginCandidate.startsWith(pluginWorldsDir) && isBedrockWorldDirectory(pluginCandidate))) {
                return bedrockConversionResult(worldName);
            }
            if (Bukkit.getServer() != null && !PlatformSupport.isFolia() && !Bukkit.isPrimaryThread()) {
                IllegalStateException threadEx = new IllegalStateException(
                        "World import for '" + worldName + "' must execute on the server main thread.");
                errorLogger().log("/bb import main-thread assertion for " + worldName, threadEx);
                return new ImportResult(false, "World import must run on the main server thread.", null);
            }
            boolean readyOnDisk;
            try {
                readyOnDisk = prepareWorldFiles(worldName);
            } catch (IOException ex) {
                errorLogger().log("preparing world files for '" + worldName + "'", ex);
                return new ImportResult(false, "Failed to prepare world files for '" + worldName + "'. Check console for details.", null);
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

            Path serverTarget = serverWorldsDir.resolve(worldName).normalize();
            try {
                validateGzipLevelDat(serverTarget.resolve("level.dat"));
            } catch (IOException ex) {
                errorLogger().log("validating level.dat for world '" + worldName + "'", ex);
                return new ImportResult(
                        false,
                        "World '" + worldName + "' has an invalid or non-GZIP level.dat (" + ex.getMessage() + "). Check console for details.",
                        null
                );
            }

            if (Bukkit.getServer() == null) {
                return new ImportResult(false, "Bukkit server is not available to load world '" + worldName + "'.", null);
            }
            try {
                world = new WorldCreator(worldName)
                        .generator(new VoidChunkGenerator())
                        .createWorld();
            } catch (Throwable t) {
                errorLogger().log("loading world '" + worldName + "' via WorldCreator", t);
                return new ImportResult(
                        false,
                        "Paper failed to load world '" + worldName + "' (" + describeThrowable(t) + "). Check server console for full stack trace.",
                        null
                );
            }
            if (world == null) {
                IllegalStateException nullEx = new IllegalStateException("WorldCreator returned null for '" + worldName + "'.");
                errorLogger().log("loading world '" + worldName + "'", nullEx);
                return new ImportResult(false, "Paper failed to load world '" + worldName + "'. Check server console.", null);
            }
        }

        applyMinigameSettings(world, errorLogger());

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
            errorLogger().log("saving imported arena '" + arenaId + "'", ex);
            return new ImportResult(false, "Failed to save arena '" + arenaId + "'. Check server console for details.", null);
        }
    }

    private void teleportAdminIntoImportedArena(
            @NotNull Player player,
            @NotNull ImportResult result,
            @NotNull SetupSessionManager setupManager,
            @NotNull FoliaScheduler scheduler
    ) {
        ArenaDefinition arena = result.arena();
        if (arena == null) {
            return;
        }
        World world = Bukkit.getWorld(arena.worldName());
        if (world == null) {
            SetupMessages.send(player, "<red>Imported arena, but world <yellow><world></yellow> is not loaded.</red>",
                    Placeholder.unparsed("world", arena.worldName()));
            return;
        }
        SetupMessages.send(player, "<green><msg></green>", Placeholder.unparsed("msg", result.message()));
        Location teleportTarget = resolveSafeSpawnLocation(world);
        errorLogger().handleFuture(
                player.teleportAsync(teleportTarget).thenRun(() ->
                        scheduler.runForEntity(player, () -> {
                            if (player.isOnline()) {
                                setupManager.enterSetup(player, arena);
                            }
                        }, null)
                ),
                "teleporting " + player.getName() + " into imported world '" + world.getName() + "'"
        );
    }

    private static @NotNull ImportResult bedrockConversionResult(@NotNull String fileName) {
        return new ImportResult(
                false,
                "Bedrock Edition archive '" + fileName + "' is unsupported directly. Convert it to Java Edition 26.1+ .zip at "
                        + CHUNKER_URL + " and place the .zip into plugins/BattleBox1920/worlds/.",
                null
        );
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
            stream.forEach(entry -> {
                String name = entry.getFileName().toString();
                if (!isValidWorldName(name)) {
                    return;
                }
                if (isBedrockWorldDirectory(entry)) {
                    if (shouldSkipWorld(name, defaultWorld, boundWorlds)) {
                        return;
                    }
                    discovered.putIfAbsent(
                            name.toLowerCase(Locale.ROOT),
                            new ImportableWorld(name, source, WorldImportSource.MCWORLD, false)
                    );
                } else if (isValidWorldDirectory(entry)) {
                    if (shouldSkipWorld(name, defaultWorld, boundWorlds)) {
                        return;
                    }
                    String key = name.toLowerCase(Locale.ROOT);
                    boolean loaded = Bukkit.getServer() != null && Bukkit.getWorld(name) != null;
                    discovered.putIfAbsent(key, new ImportableWorld(name, source, WorldImportSource.FOLDER, loaded));
                } else if (Files.isRegularFile(entry)) {
                    if (isZipArchive(name)) {
                        String baseName = stripArchiveExtension(name);
                        if (baseName.isBlank() || shouldSkipWorld(baseName, defaultWorld, boundWorlds)) {
                            return;
                        }
                        discovered.putIfAbsent(
                                name.toLowerCase(Locale.ROOT),
                                new ImportableWorld(name, source, WorldImportSource.ZIP, false)
                        );
                    } else if (isMcWorld(name)) {
                        discovered.putIfAbsent(
                                name.toLowerCase(Locale.ROOT),
                                new ImportableWorld(name, source, WorldImportSource.MCWORLD, false)
                        );
                    }
                }
            });
        } catch (IOException ex) {
            errorLogger().log("scanning world directory '" + root + "'", ex);
        }
    }

    private static @NotNull String validateAndNormalizeZipPath(@Nullable String rawEntryName) throws IOException {
        if (rawEntryName == null) {
            throw new IOException("Zip entry has null name.");
        }
        String normalized = rawEntryName.replace('\\', '/');
        if (normalized.startsWith("/") || normalized.matches("^[A-Za-z]:.*")) {
            throw new IOException("Zip-Slip absolute path rejected: " + rawEntryName);
        }
        boolean trailingSlash = normalized.endsWith("/");
        List<String> cleanSegments = new ArrayList<>();
        for (String segment : normalized.split("/")) {
            if (segment.isEmpty() || ".".equals(segment)) {
                continue;
            }
            if ("..".equals(segment)) {
                throw new IOException("Zip-Slip traversal segment '..' rejected: " + rawEntryName);
            }
            cleanSegments.add(segment);
        }
        if (cleanSegments.isEmpty()) {
            return "";
        }
        String joined = String.join("/", cleanSegments);
        return trailingSlash ? joined + "/" : joined;
    }

    private static boolean isMacJunkPath(@NotNull String normalizedPath) {
        if (normalizedPath.startsWith("__MACOSX/") || normalizedPath.contains("/__MACOSX/")) {
            return true;
        }
        String leaf = leafName(normalizedPath);
        return ".DS_Store".equals(leaf) || leaf.startsWith("._");
    }

    private static @NotNull String leafName(@NotNull String normalizedPath) {
        String trimmed = normalizedPath.endsWith("/")
                ? normalizedPath.substring(0, normalizedPath.length() - 1)
                : normalizedPath;
        int idx = trimmed.lastIndexOf('/');
        return idx >= 0 ? trimmed.substring(idx + 1) : trimmed;
    }

    private static boolean isEmptyDirectory(@NotNull Path dir) throws IOException {
        if (!Files.isDirectory(dir)) {
            return false;
        }
        try (Stream<Path> s = Files.list(dir)) {
            return s.findAny().isEmpty();
        }
    }

    private static void deleteRecursivelyQuietly(@NotNull Path dir) {
        if (!Files.exists(dir)) {
            return;
        }
        try {
            Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                @Override
                public @NotNull FileVisitResult visitFile(@NotNull Path file, @NotNull BasicFileAttributes attrs) throws IOException {
                    Files.deleteIfExists(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public @NotNull FileVisitResult postVisitDirectory(@NotNull Path d, @Nullable IOException exc) throws IOException {
                    Files.deleteIfExists(d);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException ignored) {
            // Best-effort cleanup of temp staging folder
        }
    }

    private static <T> void setGameRuleSafely(
            @NotNull World world,
            @Nullable GameRule<T> rule,
            @NotNull T value,
            @NotNull ErrorLogger errorLogger
    ) {
        if (rule == null) {
            return;
        }
        try {
            world.setGameRule(rule, value);
        } catch (Throwable t) {
            errorLogger.log("applying GameRule " + rule.getKey() + " to world '" + world.getName() + "'", t);
        }
    }

    private static @NotNull Location resolveSafeSpawnLocation(@NotNull World world) {
        Location spawn = world.getSpawnLocation();
        int bx = spawn.getBlockX();
        int bz = spawn.getBlockZ();
        int minY = world.getMinHeight();
        for (int y = Math.min(world.getMaxHeight() - 2, spawn.getBlockY() + 2); y >= minY; y--) {
            if (!world.getBlockAt(bx, y, bz).getType().isAir()) {
                return new Location(world, bx + 0.5, y + 1.0, bz + 0.5, spawn.getYaw(), spawn.getPitch());
            }
        }
        return new Location(world, 0.5, 65.0, 0.5);
    }

    private static @NotNull String describeThrowable(@NotNull Throwable throwable) {
        Throwable root = unwrapWrapper(throwable);
        String msg = root.getMessage();
        return msg != null && !msg.isBlank() ? root.getClass().getSimpleName() + ": " + msg : root.getClass().getSimpleName();
    }

    private static @NotNull Throwable unwrapWrapper(@NotNull Throwable throwable) {
        Throwable current = throwable;
        while ((current instanceof CompletionWrapper || current.getClass().getSimpleName().equals("CompletionException"))
                && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private @NotNull ErrorLogger errorLogger() {
        return logger != null ? new ErrorLogger(logger) : ErrorLogger.global();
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

    private static final class CompletionWrapper extends RuntimeException {
        CompletionWrapper(@NotNull Throwable cause) {
            super(cause);
        }
    }
}
