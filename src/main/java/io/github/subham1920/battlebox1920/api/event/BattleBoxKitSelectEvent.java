package io.github.subham1920.battlebox1920.api.event;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Cancellable event fired when a player selects a kit inside {@code KitSelectorGui}.
 */
public final class BattleBoxKitSelectEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final @Nullable ArenaDefinition arena;
    private final TeamColor team;
    private final String kitId;
    private boolean cancelled;

    public BattleBoxKitSelectEvent(
            @NotNull Player player,
            @Nullable ArenaDefinition arena,
            @NotNull TeamColor team,
            @NotNull String kitId
    ) {
        this.player = Objects.requireNonNull(player, "player");
        this.arena = arena;
        this.team = Objects.requireNonNull(team, "team");
        this.kitId = Objects.requireNonNull(kitId, "kitId");
    }

    public @NotNull Player getPlayer() {
        return player;
    }

    public @Nullable ArenaDefinition getArena() {
        return arena;
    }

    public @NotNull TeamColor getTeam() {
        return team;
    }

    public @NotNull String getKitId() {
        return kitId;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
