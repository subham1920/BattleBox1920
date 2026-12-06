package io.github.subham1920.battlebox1920.arena;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Per-team spawn point and optional starting gate barrier region inside an arena.
 */
public record TeamArenaData(
        @Nullable SpawnPoint spawn,
        @Nullable CuboidRegion gateRegion
) {
    public @NotNull TeamArenaData withSpawn(@Nullable SpawnPoint spawn) {
        return new TeamArenaData(spawn, gateRegion);
    }

    public @NotNull TeamArenaData withGateRegion(@Nullable CuboidRegion gateRegion) {
        return new TeamArenaData(spawn, gateRegion);
    }
}
