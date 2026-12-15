package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe registry of active {@link RejoinSession} grace tokens.
 */
public final class RejoinRegistry {

    private final Clock clock;
    private final ConcurrentHashMap<UUID, RejoinSession> sessions = new ConcurrentHashMap<>();

    public RejoinRegistry() {
        this(Clock.systemUTC());
    }

    public RejoinRegistry(@NotNull Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public @NotNull RejoinSession store(
            @NotNull UUID playerId,
            @NotNull String arenaId,
            @NotNull TeamColor team,
            @Nullable String kitId,
            @NotNull Duration gracePeriod
    ) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(arenaId, "arenaId");
        Objects.requireNonNull(team, "team");
        Objects.requireNonNull(gracePeriod, "gracePeriod");

        Instant expiresAt = clock.instant().plus(gracePeriod);
        RejoinSession session = new RejoinSession(playerId, arenaId, team, kitId, expiresAt);
        sessions.put(playerId, session);
        return session;
    }

    public @NotNull Optional<RejoinSession> peekValid(@NotNull UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        RejoinSession session = sessions.get(playerId);
        if (session == null) {
            return Optional.empty();
        }
        if (isExpired(session)) {
            sessions.remove(playerId, session);
            return Optional.empty();
        }
        return Optional.of(session);
    }

    public @NotNull Optional<RejoinSession> consumeValid(@NotNull UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        RejoinSession session = sessions.remove(playerId);
        if (session == null || isExpired(session)) {
            return Optional.empty();
        }
        return Optional.of(session);
    }

    public boolean consumeIfMatches(@NotNull UUID playerId, @NotNull RejoinSession expected) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(expected, "expected");
        return sessions.remove(playerId, expected);
    }

    public void clearPlayer(@NotNull UUID playerId) {
        sessions.remove(Objects.requireNonNull(playerId, "playerId"));
    }

    public void clearArena(@NotNull String arenaId) {
        Objects.requireNonNull(arenaId, "arenaId");
        sessions.values().removeIf(session -> session.arenaId().equals(arenaId));
    }

    public void clearAll() {
        sessions.clear();
    }

    public @NotNull List<RejoinSession> purgeExpired() {
        Instant now = clock.instant();
        List<RejoinSession> expired = new ArrayList<>();
        for (RejoinSession session : List.copyOf(sessions.values())) {
            if (!now.isBefore(session.expiresAt()) && sessions.remove(session.playerId(), session)) {
                expired.add(session);
            }
        }
        return expired;
    }

    public boolean hasActiveSessionForTeam(@NotNull String arenaId, @NotNull TeamColor team) {
        Objects.requireNonNull(arenaId, "arenaId");
        Objects.requireNonNull(team, "team");
        Instant now = clock.instant();
        for (RejoinSession session : sessions.values()) {
            if (session.arenaId().equals(arenaId)
                    && session.team() == team
                    && now.isBefore(session.expiresAt())) {
                return true;
            }
        }
        return false;
    }

    private boolean isExpired(@NotNull RejoinSession session) {
        return !clock.instant().isBefore(session.expiresAt());
    }
}
