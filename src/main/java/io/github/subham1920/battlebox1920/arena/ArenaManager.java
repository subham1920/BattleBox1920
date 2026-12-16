package io.github.subham1920.battlebox1920.arena;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Logger;

/**
 * In-memory registry of loaded {@link ArenaDefinition}s backed by {@link ArenaRepository}.
 */
public final class ArenaManager {

    private final ArenaRepository repository;
    private final @Nullable Logger logger;
    private final ConcurrentHashMap<String, ArenaDefinition> arenas = new ConcurrentHashMap<>();
    private volatile @Nullable Consumer<@Nullable String> arenaChangeListener;

    public ArenaManager(@NotNull ArenaRepository repository, @org.jetbrains.annotations.Nullable Logger logger) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.logger = logger;
    }

    /**
     * Registers a callback notified with the affected arena ID on save/delete,
     * or {@code null} when {@link #reloadAll()} reloads all definitions.
     */
    public void setArenaChangeListener(@Nullable Consumer<@Nullable String> arenaChangeListener) {
        this.arenaChangeListener = arenaChangeListener;
    }

    public void reloadAll() {
        arenas.clear();
        for (ArenaDefinition arena : repository.loadAll()) {
            arenas.put(arena.id(), arena);
        }
        if (logger != null) {
            logger.info("Loaded " + arenas.size() + " arena definition(s).");
        }
        notifyArenaChanged(null);
    }

    public @NotNull Optional<ArenaDefinition> find(@NotNull String id) {
        String safeId = ArenaRepository.sanitizeId(id);
        return Optional.ofNullable(arenas.get(safeId));
    }

    public @NotNull List<ArenaDefinition> all() {
        return arenas.values().stream()
                .sorted(Comparator.comparing(ArenaDefinition::id))
                .toList();
    }

    public @NotNull Collection<String> arenaIds() {
        return arenas.keySet().stream().sorted().toList();
    }

    public @NotNull List<ArenaDefinition> readyArenas() {
        return arenas.values().stream()
                .filter(ArenaDefinition::isReadyAndEnabled)
                .sorted(Comparator.comparing(ArenaDefinition::id))
                .toList();
    }

    public @NotNull ArenaDefinition save(@NotNull ArenaDefinition arena) throws IOException {
        Objects.requireNonNull(arena, "arena");
        repository.save(arena);
        String safeId = ArenaRepository.sanitizeId(arena.id());
        ArenaDefinition stored = safeId.equals(arena.id()) ? arena : new ArenaDefinition(
                safeId,
                arena.displayName(),
                arena.worldName(),
                arena.wholeWorld(),
                arena.enabled(),
                arena.gameMode(),
                arena.teamPair(),
                arena.centerMaterial(),
                arena.rounds(),
                arena.minPlayers(),
                arena.roundDurationSeconds(),
                arena.kitSelectionSeconds(),
                arena.lobbySpawn(),
                arena.spectatorSpawn(),
                arena.arenaBounds(),
                arena.centerRegion(),
                arena.teams()
        );
        arenas.put(stored.id(), stored);
        notifyArenaChanged(stored.id());
        return stored;
    }

    public boolean delete(@NotNull String id) throws IOException {
        String safeId = ArenaRepository.sanitizeId(id);
        arenas.remove(safeId);
        boolean deleted = repository.delete(safeId);
        notifyArenaChanged(safeId);
        return deleted;
    }

    private void notifyArenaChanged(@Nullable String arenaId) {
        Consumer<@Nullable String> listener = arenaChangeListener;
        if (listener != null) {
            listener.accept(arenaId);
        }
    }
}
