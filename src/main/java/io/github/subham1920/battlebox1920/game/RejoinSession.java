package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Temporary reconnect token preserving a disconnected player's team, kit, and match state.
 */
public record RejoinSession(
        @NotNull UUID playerId,
        @NotNull String arenaId,
        @NotNull TeamColor team,
        @Nullable String kitId,
        @NotNull Instant expiresAt
) {
    public RejoinSession {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(arenaId, "arenaId");
        Objects.requireNonNull(team, "team");
        Objects.requireNonNull(expiresAt, "expiresAt");
    }

    public boolean isExpired(@NotNull Instant now) {
        return !Objects.requireNonNull(now, "now").isBefore(expiresAt);
    }
}
