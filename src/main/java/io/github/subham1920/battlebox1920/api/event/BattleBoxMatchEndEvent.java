package io.github.subham1920.battlebox1920.api.event;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Fired once all rounds in a Battle Box match finish and final scores are tallied.
 */
public final class BattleBoxMatchEndEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final ArenaDefinition arena;
    private final @Nullable TeamColor winningTeam;
    private final Map<UUID, Integer> finalPlayerScores;

    public BattleBoxMatchEndEvent(
            @NotNull ArenaDefinition arena,
            @Nullable TeamColor winningTeam,
            @NotNull Map<UUID, Integer> finalPlayerScores
    ) {
        this.arena = Objects.requireNonNull(arena, "arena");
        this.winningTeam = winningTeam;
        this.finalPlayerScores = Map.copyOf(Objects.requireNonNull(finalPlayerScores, "finalPlayerScores"));
    }

    public @NotNull ArenaDefinition getArena() {
        return arena;
    }

    public @Nullable TeamColor getWinningTeam() {
        return winningTeam;
    }

    public @NotNull Map<UUID, Integer> getFinalPlayerScores() {
        return finalPlayerScores;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
