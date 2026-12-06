package io.github.subham1920.battlebox1920.api.event;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

/**
 * Fired when a Battle Box round enters active combat (gates open).
 */
public final class BattleBoxRoundStartEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final ArenaDefinition arena;
    private final int roundNumber;
    private final int totalRounds;

    public BattleBoxRoundStartEvent(
            @NotNull ArenaDefinition arena,
            int roundNumber,
            int totalRounds
    ) {
        this.arena = Objects.requireNonNull(arena, "arena");
        this.roundNumber = roundNumber;
        this.totalRounds = totalRounds;
    }

    public @NotNull ArenaDefinition getArena() {
        return arena;
    }

    public int getRoundNumber() {
        return roundNumber;
    }

    public int getTotalRounds() {
        return totalRounds;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
