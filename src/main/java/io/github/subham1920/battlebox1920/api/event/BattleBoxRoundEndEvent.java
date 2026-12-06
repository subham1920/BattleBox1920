package io.github.subham1920.battlebox1920.api.event;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.storage.RoundOutcome;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Fired when a Battle Box round ends via 3x3 capture or timeout majority/draw.
 */
public final class BattleBoxRoundEndEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final ArenaDefinition arena;
    private final int roundNumber;
    private final @Nullable TeamColor winningTeam;
    private final Map<TeamColor, RoundOutcome> teamOutcomes;
    private final boolean fullCapture;

    public BattleBoxRoundEndEvent(
            @NotNull ArenaDefinition arena,
            int roundNumber,
            @Nullable TeamColor winningTeam,
            @NotNull Map<TeamColor, RoundOutcome> teamOutcomes,
            boolean fullCapture
    ) {
        this.arena = Objects.requireNonNull(arena, "arena");
        this.roundNumber = roundNumber;
        this.winningTeam = winningTeam;
        EnumMap<TeamColor, RoundOutcome> copy = new EnumMap<>(TeamColor.class);
        copy.putAll(Objects.requireNonNull(teamOutcomes, "teamOutcomes"));
        this.teamOutcomes = Collections.unmodifiableMap(copy);
        this.fullCapture = fullCapture;
    }

    public @NotNull ArenaDefinition getArena() {
        return arena;
    }

    public int getRoundNumber() {
        return roundNumber;
    }

    public @Nullable TeamColor getWinningTeam() {
        return winningTeam;
    }

    public @NotNull Map<TeamColor, RoundOutcome> getTeamOutcomes() {
        return teamOutcomes;
    }

    public boolean isFullCapture() {
        return fullCapture;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
