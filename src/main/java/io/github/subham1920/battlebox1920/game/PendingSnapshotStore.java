package io.github.subham1920.battlebox1920.game;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe pending snapshot store used to restore {@code MULTI_ARENA} players
 * who disconnect mid-match and reconnect after their rejoin grace window expires
 * or after the match has already ended.
 */
public final class PendingSnapshotStore<T> {

    private final ConcurrentHashMap<UUID, T> pending = new ConcurrentHashMap<>();

    public void store(@NotNull UUID playerId, @NotNull T snapshot) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(snapshot, "snapshot");
        pending.put(playerId, snapshot);
    }

    public @NotNull Optional<T> peek(@NotNull UUID playerId) {
        return Optional.ofNullable(pending.get(Objects.requireNonNull(playerId, "playerId")));
    }

    public @Nullable T consume(@NotNull UUID playerId) {
        return pending.remove(Objects.requireNonNull(playerId, "playerId"));
    }

    public void remove(@NotNull UUID playerId) {
        pending.remove(Objects.requireNonNull(playerId, "playerId"));
    }

    public void clear() {
        pending.clear();
    }

    public int size() {
        return pending.size();
    }
}
