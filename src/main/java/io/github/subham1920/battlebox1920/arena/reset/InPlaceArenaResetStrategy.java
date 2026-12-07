package io.github.subham1920.battlebox1920.arena.reset;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.BlockPos;
import io.github.subham1920.battlebox1920.arena.CuboidRegion;
import io.github.subham1920.battlebox1920.arena.TeamArenaData;
import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import io.github.subham1920.battlebox1920.core.ErrorLogger;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Projectile;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * Default Folia-safe in-place arena reset strategy.
 *
 * <p>Captures baseline {@link BlockData} for center and team gate regions, records any
 * runtime block modifications, and restores blocks + clears round entities strictly on the
 * owning chunk's {@code RegionScheduler} thread.
 */
public final class InPlaceArenaResetStrategy implements ArenaResetStrategy {

    private final FoliaScheduler scheduler;
    private final Logger logger;

    private final ConcurrentHashMap<String, Map<BlockPos, BlockData>> baselines = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ConcurrentHashMap<BlockPos, BlockData>> worldChanges = new ConcurrentHashMap<>();

    public InPlaceArenaResetStrategy(@NotNull FoliaScheduler scheduler, @NotNull Logger logger) {
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    @Override
    public @NotNull String id() {
        return "IN_PLACE";
    }

    @Override
    public @NotNull CompletableFuture<Void> captureBaseline(@NotNull ArenaDefinition arena) {
        Objects.requireNonNull(arena, "arena");
        World world = Bukkit.getWorld(arena.worldName());
        if (world == null) {
            logger.warning("Cannot capture baseline for arena '" + arena.id() + "': world '" + arena.worldName() + "' is not loaded.");
            return CompletableFuture.completedFuture(null);
        }

        List<BlockPos> targets = collectBaselinePositions(arena);
        if (targets.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }

        Map<Long, List<BlockPos>> byChunk = groupByChunk(targets);
        Map<BlockPos, BlockData> captured = new ConcurrentHashMap<>();
        List<CompletableFuture<Void>> futures = new ArrayList<>(byChunk.size());

        for (Map.Entry<Long, List<BlockPos>> entry : byChunk.entrySet()) {
            int cx = CuboidRegion.unpackChunkX(entry.getKey());
            int cz = CuboidRegion.unpackChunkZ(entry.getKey());
            List<BlockPos> chunkBlocks = entry.getValue();

            CompletableFuture<Void> chunkFuture = new CompletableFuture<>();
            futures.add(chunkFuture);
            scheduler.runAtChunk(world, cx, cz, () -> {
                try {
                    for (BlockPos pos : chunkBlocks) {
                        Block block = world.getBlockAt(pos.x(), pos.y(), pos.z());
                        captured.put(pos, block.getBlockData().clone());
                    }
                    chunkFuture.complete(null);
                } catch (Throwable t) {
                    chunkFuture.completeExceptionally(t);
                }
            });
        }

        return new ErrorLogger(logger).handleFuture(
                CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new))
                        .thenRun(() -> baselines.put(arena.id(), Map.copyOf(captured))),
                "capturing baseline for arena " + arena.id()
        );
    }

    @Override
    public void recordBlockChange(@NotNull Location location, @NotNull BlockData originalData) {
        Objects.requireNonNull(location, "location");
        Objects.requireNonNull(originalData, "originalData");
        World world = location.getWorld();
        if (world == null) {
            return;
        }
        BlockPos pos = BlockPos.fromLocation(location);
        worldChanges
                .computeIfAbsent(world.getName(), ignored -> new ConcurrentHashMap<>())
                .putIfAbsent(pos, originalData.clone());
    }

    @Override
    public @NotNull CompletableFuture<Void> resetArena(@NotNull ArenaDefinition arena) {
        Objects.requireNonNull(arena, "arena");
        World world = Bukkit.getWorld(arena.worldName());
        if (world == null) {
            logger.warning("Cannot reset arena '" + arena.id() + "': world '" + arena.worldName() + "' is not loaded.");
            return CompletableFuture.completedFuture(null);
        }

        Map<BlockPos, BlockData> blocksToRestore = new HashMap<>();

        Map<BlockPos, BlockData> baseline = baselines.get(arena.id());
        if (baseline != null) {
            blocksToRestore.putAll(baseline);
        }

        ConcurrentHashMap<BlockPos, BlockData> tracked = worldChanges.get(world.getName());
        if (tracked != null) {
            CuboidRegion bounds = arena.arenaBounds();
            List<BlockPos> matchedKeys = new ArrayList<>();
            for (Map.Entry<BlockPos, BlockData> entry : tracked.entrySet()) {
                if (arena.wholeWorld() || bounds == null || bounds.contains(entry.getKey())) {
                    blocksToRestore.putIfAbsent(entry.getKey(), entry.getValue());
                    matchedKeys.add(entry.getKey());
                }
            }
            for (BlockPos key : matchedKeys) {
                tracked.remove(key);
            }
        }

        Map<Long, List<Map.Entry<BlockPos, BlockData>>> blocksByChunk = new HashMap<>();
        for (Map.Entry<BlockPos, BlockData> entry : blocksToRestore.entrySet()) {
            long chunkKey = CuboidRegion.packChunkKey(entry.getKey().chunkX(), entry.getKey().chunkZ());
            blocksByChunk.computeIfAbsent(chunkKey, ignored -> new ArrayList<>()).add(entry);
        }

        Set<Long> allChunks = new HashSet<>(blocksByChunk.keySet());
        if (arena.wholeWorld()) {
            for (Chunk loaded : world.getLoadedChunks()) {
                allChunks.add(CuboidRegion.packChunkKey(loaded.getX(), loaded.getZ()));
            }
        } else if (arena.arenaBounds() != null) {
            allChunks.addAll(arena.arenaBounds().chunkKeys());
        }

        if (allChunks.isEmpty()) {
            return fillCenterNeutral(arena, arena.centerMaterial());
        }

        List<CompletableFuture<Void>> futures = new ArrayList<>(allChunks.size());
        CuboidRegion bounds = arena.arenaBounds();
        boolean wholeWorld = arena.wholeWorld();

        for (Long chunkKey : allChunks) {
            int cx = CuboidRegion.unpackChunkX(chunkKey);
            int cz = CuboidRegion.unpackChunkZ(chunkKey);
            List<Map.Entry<BlockPos, BlockData>> chunkRestores = blocksByChunk.getOrDefault(chunkKey, List.of());

            CompletableFuture<Void> chunkFuture = new CompletableFuture<>();
            futures.add(chunkFuture);
            scheduler.runAtChunk(world, cx, cz, () -> {
                try {
                    for (Map.Entry<BlockPos, BlockData> restore : chunkRestores) {
                        BlockPos pos = restore.getKey();
                        world.getBlockAt(pos.x(), pos.y(), pos.z()).setBlockData(restore.getValue(), false);
                    }
                    if ((wholeWorld || bounds != null) && world.isChunkLoaded(cx, cz)) {
                        Chunk chunk = world.getChunkAt(cx, cz);
                        for (Entity entity : chunk.getEntities()) {
                            if ((entity instanceof Item || entity instanceof Projectile)
                                    && (wholeWorld || bounds.contains(entity.getLocation()))) {
                                entity.remove();
                            }
                        }
                    }
                    chunkFuture.complete(null);
                } catch (Throwable t) {
                    chunkFuture.completeExceptionally(t);
                }
            });
        }

        CompletableFuture<Void> pipeline = CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new))
                .thenCompose(ignored -> fillCenterNeutral(arena, arena.centerMaterial()));
        return new ErrorLogger(logger).handleFuture(pipeline, "resetting arena " + arena.id());
    }

    /**
     * Resolves the neutral breakable center block material for {@code centerMaterial}.
     */
    public static @NotNull Material neutralMaterial(@NotNull CenterMaterialType centerMaterial) {
        Objects.requireNonNull(centerMaterial, "centerMaterial");
        return centerMaterial == CenterMaterialType.WOOL ? Material.WHITE_WOOL : Material.WHITE_CONCRETE;
    }

    @Override
    public @NotNull CompletableFuture<Void> fillCenterNeutral(
            @NotNull ArenaDefinition arena,
            @NotNull CenterMaterialType centerMaterial
    ) {
        Objects.requireNonNull(arena, "arena");
        Objects.requireNonNull(centerMaterial, "centerMaterial");
        CuboidRegion center = arena.centerRegion();
        if (center == null) {
            return CompletableFuture.completedFuture(null);
        }
        World world = Bukkit.getWorld(arena.worldName());
        if (world == null) {
            logger.warning("Cannot fill center for arena '" + arena.id() + "': world '" + arena.worldName() + "' is not loaded.");
            return CompletableFuture.completedFuture(null);
        }

        Material neutral = neutralMaterial(centerMaterial);
        List<BlockPos> positions = new ArrayList<>();
        center.forEachBlock(positions::add);
        if (positions.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }

        Map<Long, List<BlockPos>> byChunk = groupByChunk(positions);
        List<CompletableFuture<Void>> futures = new ArrayList<>(byChunk.size());
        for (Map.Entry<Long, List<BlockPos>> entry : byChunk.entrySet()) {
            int cx = CuboidRegion.unpackChunkX(entry.getKey());
            int cz = CuboidRegion.unpackChunkZ(entry.getKey());
            List<BlockPos> chunkBlocks = entry.getValue();
            CompletableFuture<Void> chunkFuture = new CompletableFuture<>();
            futures.add(chunkFuture);
            scheduler.runAtChunk(world, cx, cz, () -> {
                try {
                    for (BlockPos pos : chunkBlocks) {
                        world.getBlockAt(pos.x(), pos.y(), pos.z()).setType(neutral, false);
                    }
                    chunkFuture.complete(null);
                } catch (Throwable t) {
                    chunkFuture.completeExceptionally(t);
                }
            });
        }
        return new ErrorLogger(logger).handleFuture(
                CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)),
                "filling neutral center for arena " + arena.id()
        );
    }

    private static @NotNull List<BlockPos> collectBaselinePositions(@NotNull ArenaDefinition arena) {
        Set<BlockPos> unique = new HashSet<>();
        if (arena.centerRegion() != null) {
            arena.centerRegion().forEachBlock(unique::add);
        }
        for (TeamArenaData teamData : arena.teams().values()) {
            if (teamData.gateRegion() != null) {
                teamData.gateRegion().forEachBlock(unique::add);
            }
        }
        return List.copyOf(unique);
    }

    private static @NotNull Map<Long, List<BlockPos>> groupByChunk(@NotNull List<BlockPos> positions) {
        Map<Long, List<BlockPos>> map = new HashMap<>();
        for (BlockPos pos : positions) {
            long key = CuboidRegion.packChunkKey(pos.chunkX(), pos.chunkZ());
            map.computeIfAbsent(key, ignored -> new ArrayList<>()).add(pos);
        }
        return map;
    }
}
