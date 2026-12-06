package io.github.subham1920.battlebox1920.arena;

import org.bukkit.Location;
import org.bukkit.World;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

/**
 * Immutable integer block coordinate.
 */
public record BlockPos(int x, int y, int z) {

    public static @NotNull BlockPos fromLocation(@NotNull Location location) {
        Objects.requireNonNull(location, "location");
        return new BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    public @NotNull Location toLocation(@NotNull World world) {
        Objects.requireNonNull(world, "world");
        return new Location(world, x, y, z);
    }

    public int chunkX() {
        return x >> 4;
    }

    public int chunkZ() {
        return z >> 4;
    }
}
