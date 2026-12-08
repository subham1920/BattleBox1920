package io.github.subham1920.battlebox1920.arena;

import io.github.subham1920.battlebox1920.setup.SetupMessages;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Logger;

/**
 * Detects overlap between an arena's 3x3 capture center (or bounds) and vanilla spawn
 * protection in the server's primary default world, which silently blocks non-OP players
 * from breaking or placing blocks.
 */
public final class SpawnProtectionChecker {

    public record OverlapReport(
            @NotNull String arenaId,
            @NotNull String worldName,
            int spawnRadius,
            int spawnX,
            int spawnZ,
            boolean overlapsCenter
    ) {
        public @NotNull String regionLabel() {
            return overlapsCenter ? "3x3 capture center" : "arena bounds";
        }

        public @NotNull String consoleWarning() {
            return String.format(
                    "[BattleBox1920] WARNING: Arena '%s' (%s) overlaps vanilla spawn protection on primary world '%s' "
                            + "(spawn=%d,%d, radius=%d). Non-OP players will NOT be able to break or place center blocks! "
                            + "Set spawn-protection=0 in server.properties or use /bb import to host the map in a separate world.",
                    arenaId, regionLabel(), worldName, spawnX, spawnZ, spawnRadius
            );
        }
    }

    private SpawnProtectionChecker() {
    }

    public static @NotNull Optional<OverlapReport> checkArena(@NotNull ArenaDefinition arena) {
        Objects.requireNonNull(arena, "arena");
        int radius = Bukkit.getSpawnRadius();
        if (radius <= 0) {
            return Optional.empty();
        }
        List<World> worlds = Bukkit.getWorlds();
        if (worlds.isEmpty()) {
            return Optional.empty();
        }
        World primaryWorld = worlds.getFirst();
        Location spawn = primaryWorld.getSpawnLocation();
        return detectOverlap(
                arena.id(),
                arena.worldName(),
                arena.centerRegion(),
                arena.arenaBounds(),
                primaryWorld.getName(),
                spawn.getBlockX(),
                spawn.getBlockZ(),
                radius
        );
    }

    public static @NotNull Optional<OverlapReport> detectOverlap(
            @NotNull String arenaId,
            @Nullable String arenaWorldName,
            @Nullable CuboidRegion centerRegion,
            @Nullable CuboidRegion boundsRegion,
            @Nullable String primaryWorldName,
            int spawnX,
            int spawnZ,
            int spawnRadius
    ) {
        Objects.requireNonNull(arenaId, "arenaId");
        if (spawnRadius <= 0 || arenaWorldName == null || primaryWorldName == null) {
            return Optional.empty();
        }
        if (!arenaWorldName.equals(primaryWorldName)) {
            return Optional.empty();
        }
        if (centerRegion != null && overlapsSquare(centerRegion, spawnX, spawnZ, spawnRadius)) {
            return Optional.of(new OverlapReport(arenaId, primaryWorldName, spawnRadius, spawnX, spawnZ, true));
        }
        if (boundsRegion != null && overlapsSquare(boundsRegion, spawnX, spawnZ, spawnRadius)) {
            return Optional.of(new OverlapReport(arenaId, primaryWorldName, spawnRadius, spawnX, spawnZ, false));
        }
        return Optional.empty();
    }

    public static void warnIfOverlapping(@NotNull ArenaDefinition arena, @Nullable CommandSender recipient) {
        if (recipient == null) {
            return;
        }
        checkArena(arena).ifPresent(report -> SetupMessages.send(
                recipient,
                "<gold><bold>Spawn-Protection Warning:</bold></gold> <yellow>Arena <white><id></white> (<region>) "
                        + "overlaps vanilla spawn protection on <white><world></white> (radius=<radius>). Non-OP players "
                        + "cannot break/place blocks! Set <white>spawn-protection=0</white> in <white>server.properties</white> "
                        + "or use <white>/bb import</white>.</yellow>",
                Placeholder.unparsed("id", report.arenaId()),
                Placeholder.unparsed("region", report.regionLabel()),
                Placeholder.unparsed("world", report.worldName()),
                Placeholder.unparsed("radius", String.valueOf(report.spawnRadius()))
        ));
    }

    public static void warnAllOnStartup(@NotNull Iterable<ArenaDefinition> arenas, @NotNull Logger logger) {
        Objects.requireNonNull(arenas, "arenas");
        Objects.requireNonNull(logger, "logger");
        for (ArenaDefinition arena : arenas) {
            checkArena(arena).ifPresent(report -> logger.warning(report.consoleWarning()));
        }
    }

    static boolean overlapsSquare(
            @NotNull CuboidRegion region,
            int spawnX,
            int spawnZ,
            int radius
    ) {
        int minProtectX = spawnX - radius;
        int maxProtectX = spawnX + radius;
        int minProtectZ = spawnZ - radius;
        int maxProtectZ = spawnZ + radius;
        return region.max().x() >= minProtectX
                && region.min().x() <= maxProtectX
                && region.max().z() >= minProtectZ
                && region.min().z() <= maxProtectZ;
    }
}
