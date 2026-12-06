package io.github.subham1920.battlebox1920.api.event;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.config.GameModeType;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Fired when a Battle Box match transitions out of lobby/countdown into active rounds.
 */
public final class BattleBoxMatchStartEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final ArenaDefinition arena;
    private final Set<UUID> participants;
    private final GameModeType gameMode;

    public BattleBoxMatchStartEvent(
            @NotNull ArenaDefinition arena,
            @NotNull Set<UUID> participants,
            @NotNull GameModeType gameMode
    ) {
        this.arena = Objects.requireNonNull(arena, "arena");
        this.participants = Set.copyOf(Objects.requireNonNull(participants, "participants"));
        this.gameMode = Objects.requireNonNull(gameMode, "gameMode");
    }

    public @NotNull ArenaDefinition getArena() {
        return arena;
    }

    public @NotNull Set<UUID> getParticipants() {
        return participants;
    }

    public @NotNull GameModeType getGameMode() {
        return gameMode;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
