# Internal API Contracts

This document defines the internal extension points and public API contracts planned under `io.github.subham1920.battlebox1920.api` and implemented across feature modules.

## 1. `ArenaResetStrategy` (`io.github.subham1920.battlebox1920.arena.reset`)
Responsible for restoring an arena's mutable regions (center capture blocks, team gates, player-placed/broken blocks, dropped items, and projectiles) between rounds and matches.

```java
public interface ArenaResetStrategy {
    @NotNull String id();
    @NotNull CompletableFuture<Void> captureBaseline(@NotNull ArenaDefinition arena);
    void recordBlockChange(@NotNull Location location, @NotNull BlockData originalData);
    @NotNull CompletableFuture<Void> resetArena(@NotNull ArenaDefinition arena);
}
```

### Implementations & Factory
- `InPlaceArenaResetStrategy` (`IN_PLACE`): Captures `BlockData` snapshots for center and gate regions, records runtime block changes, restores blocks, and removes `Item`/`Projectile` entities inside `arenaBounds` (or across loaded chunks in the arena world when `wholeWorld == true` without scanning the entire world's blocks) strictly via `FoliaScheduler#runAtChunk` on the owning region thread.
- `SlimeArenaResetStrategy` (`SLIME`): Optional runtime-detected adapter checking `com.infernalsuite.asp.api.AdvancedSlimePaperAPI` without build-time snapshot dependencies; logs a clear warning and falls back to `InPlaceArenaResetStrategy` when absent.
- `ArenaResetStrategyFactory`: Instantiates the active strategy from `config.yml`'s `arena-reset.strategy`.

### World Import (`io.github.subham1920.battlebox1920.arena.world`)
- `VoidChunkGenerator`: Empty `ChunkGenerator` preventing vanilla terrain generation around imported map worlds.
- `WorldImportManager`: Discovers valid Minecraft world folders (`level.dat`) in `Bukkit.getWorldContainer()` and `plugins/BattleBox1920/worlds/`, strips stale `uid.dat`/`session.lock` locks, copies plugin-staged worlds, loads them cleanly on Paper/Purpur (with a pre-load guard on Folia), configures minigame rules/gamerules (`DO_DAYLIGHT_CYCLE`, `DO_WEATHER_CYCLE`, `DO_MOB_SPAWNING`, `DO_FIRE_TICK`, `ANNOUNCE_ADVANCEMENTS`, `KEEP_INVENTORY`, `autoSave = false`), and initializes whole-world `ArenaDefinition` drafts.

### Arena YAML Schema (`plugins/BattleBox1920/arenas/<id>.yml`)
```yaml
id: example_arena
display-name: Example Arena
world: world
whole-world: false # true when imported or configured as a whole-world arena (arena-bounds optional)
enabled: true
game-mode: ROUND_ROBIN_4X4 # or STANDALONE_4V4
team-pair: RED_VS_BLUE     # STANDALONE_4V4 team pair: RED_VS_BLUE or LIME_VS_YELLOW
center-material: CONCRETE  # or WOOL
rounds: 3                  # Per-arena round override (standalone defaults to 1; 4x4 defaults to 3)
min-players: 2             # Minimum players required to start countdown (overridable per arena)
round-duration-seconds: 60
kit-selection-seconds: 15
lobby-spawn: { x: 0.5, y: 65.0, z: 0.5, yaw: 0.0, pitch: 0.0 }
spectator-spawn: { x: 0.5, y: 78.0, z: 0.5, yaw: 0.0, pitch: 45.0 }
arena-bounds:
  min: { x: -30, y: 50, z: -30 }
  max: { x: 30, y: 90, z: 30 }
center-region:
  min: { x: -1, y: 64, z: -1 }
  max: { x: 1, y: 64, z: 1 }
teams:
  red:
    spawn: { x: -18.5, y: 65.0, z: 0.5, yaw: -90.0, pitch: 0.0 }
    gate:
      min: { x: -15, y: 65, z: -2 }
      max: { x: -15, y: 68, z: 2 }
```

## 2. `StatsRepository` (`io.github.subham1920.battlebox1920.storage`)
Asynchronous persistence contract backed by HikariCP (`SQLITE`, `MYSQL`, `MARIADB`, `POSTGRESQL`) and a dedicated bounded async executor (`SqlStatsRepository` + `LeaderboardCache` with 30s default TTL).

```java
public interface StatsRepository {
    @NotNull CompletableFuture<Void> initialize();
    @NotNull CompletableFuture<PlayerStats> loadOrCreate(@NotNull UUID uuid, @NotNull String playerName);
    @NotNull CompletableFuture<Void> recordRoundResult(
            @NotNull UUID uuid,
            @NotNull String playerName,
            int killsDelta,
            int deathsDelta,
            int woolPlacedDelta,
            int pointsDelta,
            @NotNull RoundOutcome outcome
    );
    @NotNull CompletableFuture<Void> recordMatchResult(@NotNull UUID uuid, @NotNull String playerName, boolean won);
    @NotNull CompletableFuture<Void> updateFavoriteKit(@NotNull UUID uuid, @NotNull String kitId);
    @NotNull CompletableFuture<List<LeaderboardEntry>> getTopPlayers(@NotNull LeaderboardMetric metric, int limit);
    @NotNull CompletableFuture<Integer> getPlayerRank(@NotNull UUID uuid, @NotNull LeaderboardMetric metric);
    void close();
}
```

### Schema (`bb_player_stats`)
- `uuid VARCHAR(36) PRIMARY KEY`
- `last_known_name VARCHAR(16) NOT NULL`
- `kills`, `deaths`, `round_wins`, `round_losses`, `round_draws`, `match_wins`, `matches_played`, `wool_placed`, `points` (`INT NOT NULL DEFAULT 0`)
- `favorite_kit VARCHAR(64)`
- Indexes on `points`, `kills`, `match_wins`, `round_wins`, and `wool_placed` (`DESC`).

- All database I/O runs off tick threads on `SqlStatsRepository`'s bounded executor (`1` thread for SQLite WAL mode, configurable pool threads for remote DBs).
- `recordRoundResult` and `recordMatchResult` invalidate `LeaderboardCache` after atomic SQL upserts (`ON CONFLICT(uuid) DO UPDATE` for SQLite/PostgreSQL, `ON DUPLICATE KEY UPDATE` for MySQL/MariaDB).
- Callers needing to apply loaded stats to players/entities must hop back via `FoliaScheduler#runForEntity` or `runGlobal`.

## 3. Custom Items (`io.github.subham1920.battlebox1920.item`)
- `CustomItemDefinition`: Immutable definition covering `CustomItemType` (`SPARK`, `ORB`, `TIMED_ORB`), `ItemEffectKind` (`POTION_EFFECT`, `INSTANT_DAMAGE`, `INSTANT_HEAL`, `CLEANSE_NEGATIVE`, `EXPLOSIVE_BLAST`), `TargetFilter` (`ALL`, `ALLIES_ONLY`, `ENEMIES_ONLY`), `radius`, `fuseTicks`, and `particleColor`.
- `CustomItemRegistry` & `CustomItemFactory`: Registers all 27 built-in MCC Island Battle Box items using distinct vanilla `Material`s (`createItem` and `Snowball#setItem` projectiles) and `ItemMeta` + `PersistentDataContainer` keys (avoiding version-fragile `DataComponentTypes`).
- `TimedOrbManager`: Tracks active timed orbs and throwable TNT (`TNT_BOMB`) per arena ID on `FoliaScheduler#runAtLocationTimer`, rendering expanding dust rings + escalating note pitches (and `ENTITY_TNT_PRIMED` / smoke cues for `EXPLOSIVE_BLAST`) and guaranteeing clean marker removal on `cancelAllForArena(arenaId)` / `cancelAll()`.
- `ItemEffectExecutor`: Applies potion/heal/cleanse/damage effects and non-griefing `EXPLOSIVE_BLAST` knockback away from the detonation epicenter using valid Paper `DamageSource` direct/causing entities.
- `CombatContext`: Decouples `ALLIES_ONLY` / `ENEMIES_ONLY` filtering and damage attribution from the match engine.

## 4. Kit System (`io.github.subham1920.battlebox1920.kit`)
- `KitManager` & `KitRepository`: Loads `kits.yml` (`base-loadout` + 6 default MCCI kits: `tank`, `sharpshooter`, `scrapper`, `flanker`, `healer`, `gadgeteer`) and validates custom item references against `CustomItemRegistry`.
- `KitSelectionTracker`: Thread-safe per-team tracker enforcing 1-player-per-kit-per-team exclusivity (`selectKit`, `assignDefaultUnclaimedKit`).
- `KitSelectorGui`: Custom `InventoryHolder` GUI displaying real-time availability and refreshing open teammate menus on their owning entity thread.
- `KitLoadoutApplier`: Equips PDC-locked team leather armor, places melee swords cleanly in hotbar slot `0` (held active slot `0`), places the center-breaking tool matched to `CenterMaterialType` (`IRON_PICKAXE` Efficiency II for `CONCRETE`, `SHEARS` Efficiency II for `WOOL`) in slot `1`, places `64x` team center blocks in the **Off-Hand**, and populates kit utility items across remaining slots.

### `kits.yml` Schema
```yaml
base-loadout:
  melee-weapon: STONE_SWORD
  center-blocks-amount: 64
  tool-efficiency-level: 2
  unbreakable: true
kits:
  healer:
    display-name: "<green><bold>Healer</bold></green>"
    description: "<gray>...</gray>"
    icon: GOLDEN_APPLE
    items:
      - material: WOODEN_AXE
        amount: 1
        enchantments:
          knockback: 1
      - custom-item: ORB_REGEN
        amount: 2
```

## 5. Match Engine, Rejoin & Live HUD (`io.github.subham1920.battlebox1920.game`, `ui`)
- `MatchState`: `WAITING` → `STARTING` → `KIT_SELECTION` → `ACTIVE` → `ROUND_END` → `MATCH_END` → `RESETTING`.
- `CenterCaptureTracker`: Tracks 3×3 center block ownership (`checkFullCapture()` triggers instant round win; `resolveTimeoutWinner()` resolves strict majority or draw).
- `ScoreCalculator`: Computes kill points (`points-per-kill`) and team-split round bonuses (`points-round-win-split / teamSize`, `points-round-draw-split / teamSize`).
- `TeamRoster`: Balances players across `RED`/`BLUE` (`STANDALONE_4V4`) or `RED`/`BLUE`/`LIME`/`YELLOW` (`ROUND_ROBIN_4X4`).
- `RejoinRegistry` & `RejoinSession`: Holds time-bounded (`rejoin.grace-seconds`) disconnect tokens preserving team slot, kit selection, and match points while `BattleBoxMatch#isRejoinWindowOpen()` is true (`KIT_SELECTION`, `ACTIVE`, non-final `ROUND_END`, and inter-round `RESETTING`). Once the final round ends (`currentRound >= totalRounds`), `MATCH_END` begins, or post-match `RESETTING` starts, `rejoinRegistry.clearArena(...)` clears pending tokens, disconnects immediately preserve `MULTI_ARENA` snapshots, and `MatchManager` restores `PendingSnapshotStore` entries instead of re-entering a finished arena. Explicit `/bb leave` immediately invalidates rejoin tokens.
- `SpectatorManager`: Implements Adventure-Flight Spectators (`GameMode.ADVENTURE`, `allowFlight=true`, `collidable=false`, `invulnerable=true`, per-player visibility hiding via `hidePlayer`) so `SPECTATE_PLAYER` Compass and `LEAVE_MATCH` Bed hotbar items work cleanly on 26.1+ vanilla clients.
- `BattleBoxMatch` & `MatchManager`: Manages match lifecycles, `MULTI_ARENA` snapshot restore vs. `DEDICATED` continuous cycles, 1-life spectator elimination, gate sealing/clearing, safe admin abort (`abortMatch`), and `CombatContext` team/arena/spectator queries.
- `MatchHudManager`, `MatchSidebarRenderer`, & `MatchTabManager`: Adventure `BossBar` (with dynamic leading-team color + `7/9` & `8/9` capture tension cues), `Title` cues, `scoreboard.yml`-driven Paper sidebars / Folia `ActionBar`, `tab.yml`-driven Tab header/footer/list names/team nametag sorting (`01_red`..`99_spec`), and `UiPlaceholderResolver` + optional PlaceholderAPI parsing.
- `MatchHotbarItems`, `SpectatorTeleporterGui`, `ArenaSelectorGui`, & `SignManager`: PDC-tagged phase hotbar utilities (slot 0 Kit Book / Spectator Compass, slot 8 Leave Bed), Chest GUIs, and `signs.yml`-backed lobby join signs updated safely via `runAtLocation`.

## 6. Public Developer API & Bukkit Events (`io.github.subham1920.battlebox1920.api`)
BattleBox1920 exposes `BattleBoxAPI` via both `BattleBoxAPIProvider.get()` and Bukkit's `ServicesManager`.

### Events (`io.github.subham1920.battlebox1920.api.event`)
- `BattleBoxMatchStartEvent` — Fired when a match transitions into active play (`arena`, `participants`, `gameMode`).
- `BattleBoxRoundStartEvent` — Fired when round gates open (`arena`, `roundNumber`, `totalRounds`).
- `BattleBoxRoundEndEvent` — Fired when a round ends (`arena`, `roundNumber`, `winningTeam`, `teamOutcomes`, `fullCapture`).
- `BattleBoxMatchEndEvent` — Fired once all rounds complete (`arena`, `winningTeam`, `finalPlayerScores`).
- `BattleBoxKitSelectEvent` (`Cancellable`) — Fired when a player clicks a kit inside `KitSelectorGui` (`player`, `arena`, `team`, `kitId`).

### Example: Querying `BattleBoxAPI` & Listening to `BattleBoxRoundEndEvent`
```java
import io.github.subham1920.battlebox1920.api.BattleBoxAPI;
import io.github.subham1920.battlebox1920.api.BattleBoxAPIProvider;
import io.github.subham1920.battlebox1920.api.event.BattleBoxRoundEndEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

public final class MyAddonListener implements Listener {

    public void inspectApi() {
        BattleBoxAPI api = BattleBoxAPIProvider.get();
        api.getArenas().forEach(arena -> {
            // Inspect loaded arena definitions or register custom items/reset strategies
        });
    }

    @EventHandler
    public void onRoundEnd(BattleBoxRoundEndEvent event) {
        String arenaId = event.getArena().id();
        String winner = event.getWinningTeam() != null ? event.getWinningTeam().displayName() : "Draw";
        boolean instantCapture = event.isFullCapture();
    }
}
```
