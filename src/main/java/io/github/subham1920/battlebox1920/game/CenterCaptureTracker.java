package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.BlockPos;
import io.github.subham1920.battlebox1920.arena.CuboidRegion;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks team ownership of blocks inside an arena's 3x3 capture center.
 */
public final class CenterCaptureTracker {

    private final CuboidRegion centerRegion;
    private final int totalBlocks;
    private final ConcurrentHashMap<BlockPos, TeamColor> ownership = new ConcurrentHashMap<>();

    public CenterCaptureTracker(@NotNull CuboidRegion centerRegion) {
        this.centerRegion = Objects.requireNonNull(centerRegion, "centerRegion");
        this.totalBlocks = (int) Math.max(1L, centerRegion.volume());
    }

    public @NotNull CuboidRegion centerRegion() {
        return centerRegion;
    }

    public int totalBlocks() {
        return totalBlocks;
    }

    public void recordPlacement(@NotNull BlockPos pos, @NotNull TeamColor team) {
        Objects.requireNonNull(pos, "pos");
        Objects.requireNonNull(team, "team");
        if (centerRegion.contains(pos)) {
            ownership.put(pos, team);
        }
    }

    /**
     * Records either team ownership or clears ownership when {@code teamOrNull} is {@code null} (neutral/air).
     */
    public void recordBlockState(@NotNull BlockPos pos, @Nullable TeamColor teamOrNull) {
        Objects.requireNonNull(pos, "pos");
        if (teamOrNull == null) {
            ownership.remove(pos);
        } else if (centerRegion.contains(pos)) {
            ownership.put(pos, teamOrNull);
        }
    }

    public void recordBreak(@NotNull BlockPos pos) {
        Objects.requireNonNull(pos, "pos");
        ownership.remove(pos);
    }

    public void reset() {
        ownership.clear();
    }

    /**
     * Returns the winning team immediately if 100% of blocks in {@code centerRegion} belong to one team.
     */
    public @NotNull Optional<TeamColor> checkFullCapture() {
        if (ownership.size() < totalBlocks) {
            return Optional.empty();
        }
        TeamColor candidate = null;
        int matched = 0;
        for (Map.Entry<BlockPos, TeamColor> entry : ownership.entrySet()) {
            if (!centerRegion.contains(entry.getKey())) {
                continue;
            }
            if (candidate == null) {
                candidate = entry.getValue();
            } else if (candidate != entry.getValue()) {
                return Optional.empty();
            }
            matched++;
        }
        return matched == totalBlocks && candidate != null ? Optional.of(candidate) : Optional.empty();
    }

    /**
     * Resolves the strict majority owner when round time expires, or {@link Optional#empty()} on a tie or 0 blocks.
     */
    public @NotNull Optional<TeamColor> resolveTimeoutWinner() {
        Map<TeamColor, Integer> counts = getBlockCounts();
        TeamColor leader = null;
        int maxCount = 0;
        boolean tied = false;

        for (Map.Entry<TeamColor, Integer> entry : counts.entrySet()) {
            int count = entry.getValue();
            if (count <= 0) {
                continue;
            }
            if (count > maxCount) {
                maxCount = count;
                leader = entry.getKey();
                tied = false;
            } else if (count == maxCount) {
                tied = true;
            }
        }
        return (!tied && leader != null) ? Optional.of(leader) : Optional.empty();
    }

    public @NotNull Map<TeamColor, Integer> getBlockCounts() {
        EnumMap<TeamColor, Integer> counts = new EnumMap<>(TeamColor.class);
        for (TeamColor color : TeamColor.values()) {
            counts.put(color, 0);
        }
        for (TeamColor color : ownership.values()) {
            counts.merge(color, 1, Integer::sum);
        }
        return Collections.unmodifiableMap(counts);
    }

    public double captureProgress(@NotNull TeamColor team) {
        Objects.requireNonNull(team, "team");
        int count = getBlockCounts().getOrDefault(team, 0);
        return Math.min(1.0, (double) count / totalBlocks);
    }
}
