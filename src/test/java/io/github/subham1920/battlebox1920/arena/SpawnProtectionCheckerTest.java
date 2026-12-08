package io.github.subham1920.battlebox1920.arena;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpawnProtectionCheckerTest {

    @Test
    void detectsCenterOverlapInPrimaryWorldWhenSpawnRadiusPositive() {
        CuboidRegion center = CuboidRegion.fromCenter3x3(new BlockPos(10, 64, -8));
        CuboidRegion bounds = new CuboidRegion(new BlockPos(-20, 50, -30), new BlockPos(30, 90, 30));

        Optional<SpawnProtectionChecker.OverlapReport> report = SpawnProtectionChecker.detectOverlap(
                "shipyard",
                "world",
                center,
                bounds,
                "world",
                0,
                0,
                16
        );

        assertTrue(report.isPresent());
        assertTrue(report.get().overlapsCenter());
        assertEquals("shipyard", report.get().arenaId());
        assertEquals(16, report.get().spawnRadius());
    }

    @Test
    void cleanWhenSpawnRadiusZeroOrDifferentWorldOrFarOutsideRadius() {
        CuboidRegion center = CuboidRegion.fromCenter3x3(new BlockPos(10, 64, -8));
        CuboidRegion bounds = new CuboidRegion(new BlockPos(-20, 50, -30), new BlockPos(30, 90, 30));

        assertFalse(SpawnProtectionChecker.detectOverlap(
                "shipyard", "world", center, bounds, "world", 0, 0, 0
        ).isPresent());

        assertFalse(SpawnProtectionChecker.detectOverlap(
                "shipyard", "bb_shipyard", center, bounds, "world", 0, 0, 16
        ).isPresent());

        CuboidRegion farCenter = CuboidRegion.fromCenter3x3(new BlockPos(500, 64, 500));
        CuboidRegion farBounds = new CuboidRegion(new BlockPos(480, 50, 480), new BlockPos(520, 90, 520));
        assertFalse(SpawnProtectionChecker.detectOverlap(
                "shipyard", "world", farCenter, farBounds, "world", 0, 0, 16
        ).isPresent());
    }
}
