# Internal API Contracts

This document defines the internal extension points and public API contracts planned under `io.github.subham1920.battlebox1920.api` and implemented across feature modules.

## 1. `ArenaResetStrategy`
Responsible for restoring an arena's mutable region (center capture blocks, placed/broken blocks, dropped items, lingering entities) between rounds and matches.

```java
public interface ArenaResetStrategy {
    @NotNull String id();
    @NotNull CompletableFuture<Void> captureBaseline(@NotNull ArenaBounds bounds);
    @NotNull CompletableFuture<Void> reset(@NotNull ArenaBounds bounds);
}
```

### Implementations
- `InPlaceArenaResetStrategy` (`IN_PLACE`): Captures block-data snapshots and restores changed blocks via `FoliaScheduler#runAtChunk` / `runAtLocation` on the owning region thread. Works on Paper, Purpur, and Folia without extra plugins.
- `SlimeArenaResetStrategy` (`SLIME`): Optional adapter for AdvancedSlimePaper/Purpur template worlds; registered only when the Slime API is detected at runtime.

## 2. `StatsRepository`
Asynchronous persistence contract backed by HikariCP (`SQLITE`, `MYSQL`, `MARIADB`, `POSTGRESQL`).

```java
public interface StatsRepository {
    @NotNull CompletableFuture<Void> initialize();
    @NotNull CompletableFuture<PlayerStats> loadStats(@NotNull UUID playerId);
    @NotNull CompletableFuture<Void> recordMatchResult(@NotNull MatchSummary summary);
    @NotNull CompletableFuture<List<LeaderboardEntry>> topPlayers(@NotNull StatMetric metric, int limit);
    @NotNull CompletableFuture<Void> shutdown();
}
```

- All database I/O runs off tick threads (`FoliaScheduler#runAsync` or dedicated executor).
- Callers needing to apply results to players/entities must hop back via `FoliaScheduler#runForEntity` or `runGlobal`.

## 3. `KitProvider`
Supplies kits for the `kit-selection-seconds` phase and round starts.

```java
public interface KitProvider {
    @NotNull Collection<KitDefinition> allKits();
    @NotNull Optional<KitDefinition> findKit(@NotNull String id);
    @NotNull KitDefinition defaultKit();
}
```

- Kits specify vanilla armor, weapons, center-breaking tool (pickaxe for `CONCRETE`, shears for `WOOL` or map override), and Battle Box special items (`Spark`, `Orb`, `TimedOrb`).

## 4. Planned Bukkit/Paper Events
All custom events live in `io.github.subham1920.battlebox1920.api.event` and are dispatched on the owning region/global thread:
- `MatchStartEvent` — Fired when a `ROUND_ROBIN_4X4` or `STANDALONE_4V4` match transitions from lobby/queue to active play.
- `RoundStartEvent` — Fired at the beginning of each round (after kit selection or countdown).
- `RoundEndEvent` — Fired when a team fills the center capture zone, eliminates the opposing team, or the round timer expires (draw/tiebreak).
- `MatchEndEvent` — Fired once final standings and points are tallied.
- `CenterCaptureEvent` — Fired when a team completes capturing the center zone.
