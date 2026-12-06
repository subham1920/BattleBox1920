package io.github.subham1920.battlebox1920.arena;

import org.bukkit.Location;
import org.bukkit.World;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

/**
 * Immutable player/spectator spawn coordinate with facing orientation.
 */
public record SpawnPoint(double x, double y, double z, float yaw, float pitch) {

    public static @NotNull SpawnPoint fromLocation(@NotNull Location location) {
        Objects.requireNonNull(location, "location");
        return new SpawnPoint(location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch());
    }

    public @NotNull Location toLocation(@NotNull World world) {
        Objects.requireNonNull(world, "world");
        return new Location(world, x, y, z, yaw, pitch);
    }

    public @NotNull BlockPos toBlockPos() {
        return new BlockPos((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }
}
