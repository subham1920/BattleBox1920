package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.BlockPos;
import io.github.subham1920.battlebox1920.arena.CuboidRegion;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.arena.reset.InPlaceArenaResetStrategy;
import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CenterCaptureTrackerTest {

    private static CuboidRegion center3x3() {
        return CuboidRegion.fromCenter3x3(new BlockPos(0, 64, 0));
    }

    @Test
    void detectsFullCaptureAndOpponentOverwrite() {
        CuboidRegion region = center3x3();
        CenterCaptureTracker tracker = new CenterCaptureTracker(region);

        assertEquals(9, tracker.totalBlocks());
        assertEquals(Optional.empty(), tracker.checkFullCapture());

        // Red fills 8 of 9 blocks, Blue places the 9th
        int count = 0;
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos pos = new BlockPos(x, 64, z);
                if (count < 8) {
                    tracker.recordPlacement(pos, TeamColor.RED);
                } else {
                    tracker.recordPlacement(pos, TeamColor.BLUE);
                }
                count++;
            }
        }
        assertEquals(Optional.empty(), tracker.checkFullCapture());
        assertEquals(8, tracker.getBlockCounts().get(TeamColor.RED));
        assertEquals(1, tracker.getBlockCounts().get(TeamColor.BLUE));

        // Blue breaks one Red block -> still not full
        tracker.recordBreak(new BlockPos(-1, 64, -1));
        assertEquals(Optional.empty(), tracker.checkFullCapture());

        // Red overwrites Blue's block and refills broken block -> instant 9/9 capture
        tracker.recordPlacement(new BlockPos(1, 64, 1), TeamColor.RED);
        tracker.recordPlacement(new BlockPos(-1, 64, -1), TeamColor.RED);
        assertEquals(Optional.of(TeamColor.RED), tracker.checkFullCapture());
    }

    @Test
    void resolvesTimeoutMajorityWinAndTieOrEmptyDraws() {
        CenterCaptureTracker tracker = new CenterCaptureTracker(center3x3());

        // Empty center -> draw
        assertEquals(Optional.empty(), tracker.resolveTimeoutWinner());

        // Tie 2 vs 2 -> draw
        tracker.recordPlacement(new BlockPos(-1, 64, -1), TeamColor.RED);
        tracker.recordPlacement(new BlockPos(-1, 64, 0), TeamColor.RED);
        tracker.recordPlacement(new BlockPos(1, 64, 1), TeamColor.BLUE);
        tracker.recordPlacement(new BlockPos(1, 64, 0), TeamColor.BLUE);
        assertEquals(Optional.empty(), tracker.resolveTimeoutWinner());

        // Blue pulls ahead 3 vs 2 -> Blue wins timeout
        tracker.recordPlacement(new BlockPos(0, 64, 0), TeamColor.BLUE);
        assertEquals(Optional.of(TeamColor.BLUE), tracker.resolveTimeoutWinner());

        Map<TeamColor, Integer> counts = tracker.getBlockCounts();
        assertEquals(2, counts.get(TeamColor.RED));
        assertEquals(3, counts.get(TeamColor.BLUE));
        assertTrue(tracker.captureProgress(TeamColor.BLUE) > tracker.captureProgress(TeamColor.RED));
    }

    @Test
    void neutralWhiteBlocksDoNotCountAsTeamCaptureAndBreakingClearsOwnership() {
        assertEquals(Material.WHITE_CONCRETE, InPlaceArenaResetStrategy.neutralMaterial(CenterMaterialType.CONCRETE));
        assertEquals(Material.WHITE_WOOL, InPlaceArenaResetStrategy.neutralMaterial(CenterMaterialType.WOOL));
        assertEquals(Optional.empty(), TeamColor.fromBlockMaterial(Material.WHITE_CONCRETE));
        assertEquals(Optional.empty(), TeamColor.fromBlockMaterial(Material.WHITE_WOOL));

        CenterCaptureTracker tracker = new CenterCaptureTracker(center3x3());

        // Fill all 9 cells with neutral material (no team owner) -> counts stay 0 and no full capture
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos pos = new BlockPos(x, 64, z);
                TeamColor owner = TeamColor.fromBlockMaterial(Material.WHITE_CONCRETE).orElse(null);
                tracker.recordBlockState(pos, owner);
            }
        }
        assertEquals(Optional.empty(), tracker.checkFullCapture());
        for (TeamColor color : TeamColor.values()) {
            assertEquals(0, tracker.getBlockCounts().get(color));
        }

        // Red places 9/9 -> full capture, then breaking one block clears ownership back to neutral
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                tracker.recordPlacement(new BlockPos(x, 64, z), TeamColor.RED);
            }
        }
        assertEquals(Optional.of(TeamColor.RED), tracker.checkFullCapture());
        assertEquals(9, tracker.getBlockCounts().get(TeamColor.RED));

        tracker.recordBreak(new BlockPos(0, 64, 0));
        assertEquals(8, tracker.getBlockCounts().get(TeamColor.RED));
        assertEquals(Optional.empty(), tracker.checkFullCapture());
    }
}
