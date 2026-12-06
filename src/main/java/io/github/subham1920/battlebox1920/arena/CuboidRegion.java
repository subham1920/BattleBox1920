package io.github.subham1920.battlebox1920.arena;

import org.bukkit.Location;
import org.jetbrains.annotations.NotNull;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Normalized inclusive 3D cuboid region between {@code min} and {@code max}.
 */
public record CuboidRegion(@NotNull BlockPos min, @NotNull BlockPos max) {

    public CuboidRegion {
        Objects.requireNonNull(min, "min");
        Objects.requireNonNull(max, "max");
        int minX = Math.min(min.x(), max.x());
        int minY = Math.min(min.y(), max.y());
        int minZ = Math.min(min.z(), max.z());
        int maxX = Math.max(min.x(), max.x());
        int maxY = Math.max(min.y(), max.y());
        int maxZ = Math.max(min.z(), max.z());
        min = new BlockPos(minX, minY, minZ);
        max = new BlockPos(maxX, maxY, maxZ);
    }

    /**
     * Builds a horizontal 3x3 single-layer region centered on {@code center}.
     */
    public static @NotNull CuboidRegion fromCenter3x3(@NotNull BlockPos center) {
        Objects.requireNonNull(center, "center");
        return new CuboidRegion(
                new BlockPos(center.x() - 1, center.y(), center.z() - 1),
                new BlockPos(center.x() + 1, center.y(), center.z() + 1)
        );
    }

    public boolean contains(@NotNull BlockPos pos) {
        Objects.requireNonNull(pos, "pos");
        return contains(pos.x(), pos.y(), pos.z());
    }

    public boolean contains(int x, int y, int z) {
        return x >= min.x() && x <= max.x()
                && y >= min.y() && y <= max.y()
                && z >= min.z() && z <= max.z();
    }

    public boolean contains(@NotNull Location location) {
        Objects.requireNonNull(location, "location");
        return contains(location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    public boolean containsRegion(@NotNull CuboidRegion inner) {
        Objects.requireNonNull(inner, "inner");
        return contains(inner.min()) && contains(inner.max());
    }

    public int sizeX() {
        return max.x() - min.x() + 1;
    }

    public int sizeY() {
        return max.y() - min.y() + 1;
    }

    public int sizeZ() {
        return max.z() - min.z() + 1;
    }

    public long volume() {
        return (long) sizeX() * sizeY() * sizeZ();
    }

    public boolean isFlat3x3() {
        return sizeX() == 3 && sizeY() == 1 && sizeZ() == 3;
    }

    public @NotNull BlockPos centerBlock() {
        return new BlockPos(
                (min.x() + max.x()) / 2,
                (min.y() + max.y()) / 2,
                (min.z() + max.z()) / 2
        );
    }

    public void forEachBlock(@NotNull Consumer<BlockPos> action) {
        Objects.requireNonNull(action, "action");
        for (int x = min.x(); x <= max.x(); x++) {
            for (int y = min.y(); y <= max.y(); y++) {
                for (int z = min.z(); z <= max.z(); z++) {
                    action.accept(new BlockPos(x, y, z));
                }
            }
        }
    }

    /**
     * Returns packed chunk keys ({@code (long) chunkX << 32 | (chunkZ & 0xFFFFFFFFL)}) overlapped by this region.
     */
    public @NotNull Set<Long> chunkKeys() {
        int minChunkX = min.chunkX();
        int maxChunkX = max.chunkX();
        int minChunkZ = min.chunkZ();
        int maxChunkZ = max.chunkZ();
        Set<Long> keys = new HashSet<>();
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                keys.add(packChunkKey(cx, cz));
            }
        }
        return keys;
    }

    public static long packChunkKey(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
    }

    public static int unpackChunkX(long packed) {
        return (int) (packed >> 32);
    }

    public static int unpackChunkZ(long packed) {
        return (int) packed;
    }
}
