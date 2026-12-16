# BattleBox1920 Architecture Contract

This document is the binding engineering contract for all contributors and future modules in **BattleBox1920**.

## 1. Target Platforms & Runtime Model
- **Minecraft:** `26.1` – `26.3`
- **API Target:** `io.papermc.paper:paper-api:26.1.1.build.+` (`api-version: '26.1'`)
- **Server Software:** Paper, Purpur, and Folia (`folia-supported: true`)
- **Java Toolchain:** Java 25

## 2. Package Layout (`io.github.subham1920.battlebox1920`)
- `core` — Plugin lifecycle support, `PlatformSupport`, `FoliaScheduler`, service registry, and common utilities.
- `config` — Immutable typed configuration records (`BattleBoxConfig`), enums, and YAML validation (`ConfigLoader`).
- `arena` — Arena definitions, region bounds, center capture zones, spawn points, and `ArenaResetStrategy` implementations (`IN_PLACE`, `SLIME`).
- `game` — Match orchestration, round-robin (`ROUND_ROBIN_4X4`) and standalone (`STANDALONE_4V4`) state machines, round timer, sudden-death/tie-break evaluation, armor visibility hiding, adventure-flight spectators, rejoin window & `PendingSnapshotStore` restoration, and scoring.
- `kit` — `KitProvider` contracts, built-in and configurable kits (`kits.yml`), kit selection phase state, and round-reset slot-0 sword + off-hand block inventory application.
- `item` — Vanilla-only custom ability items replicating MCC Island Battle Box mechanics across 27 distinct vanilla `Material`s:
  - **Sparks** (instant right-click self buffs & left-click offensive debuffs including Absorption & Invisibility)
  - **Orbs** (throwable instant splash orbs: Hovering, Poison, Blindness, Slowness, Harming, Healing, Regen, Glowing, Cleansing)
  - **Timed Orbs & Explosives** (delayed-detonation zones and non-griefing `EXPLOSIVE_BLAST` Throwable TNT with vanilla particle + sound telegraphs)
- `storage` — Async-only `StatsRepository` interface, HikariCP pool lifecycle (loaded via `BattleBox1920Loader`), and SQL dialects (`SQLITE`, `MYSQL`, `MARIADB`, `POSTGRESQL`).
- `command` — Modern Paper Brigadier commands (`Commands` / `LifecycleEvents.COMMANDS`) for player queue/leave/stats/help and admin arena setup/import/control.
- `setup` — Interactive Chest GUIs (`setup.gui`), Paper Native `Dialog` forms, live particle previews, and PDC hotbar tools.
- `ui` — Adventure/MiniMessage scoreboards, boss bars, action bars, titles, `tab.yml` nametag visibility/sorting, `[BattleBox]` lobby signs, stats/selector GUIs, and kit/team menus.
- `integration` — Optional soft-dependency hooks (PlaceholderAPI, AdvancedSlimePaper/Purpur, bStats `35914`, Modrinth `UpdateChecker`).
- `api` — Public events, read-only snapshots, and extension interfaces (`ArenaResetStrategy`, `StatsRepository`, `KitProvider`).

## 3. Hard Engineering Rules
1. **Zero NMS:** Never depend on `net.minecraft.*`, CraftBukkit internals, or `paperweight-userdev`. Use only Paper API (`26.1+`) and standard Java/Adventure APIs.
2. **Zero `Bukkit.getScheduler()`:** All scheduled work MUST route through `FoliaScheduler` (`GlobalRegionScheduler`, `RegionScheduler`, `EntityScheduler`, `AsyncScheduler`).
3. **Folia-Safe Teleportation & World Access:**
   - Always use `Entity#teleportAsync(Location, ...)` instead of synchronous `Entity#teleport(Location)`.
   - Never mutate blocks or entities from async threads or off-region threads; dispatch block edits to `FoliaScheduler#runAtLocation` / `runAtChunk` and entity state mutations to `FoliaScheduler#runForEntity`.
   - Never block region/global tick threads with JDBC/IO; all `StatsRepository` calls must return `CompletableFuture` executed on async/executor threads.
4. **Adventure & MiniMessage Only:**
   - Legacy `§` color codes and `ChatColor` are strictly forbidden.
   - All player-facing text, item lore/names, scoreboards, boss bars, and chat output must use Adventure `Component` and `MiniMessage`.
5. **Vanilla-Only Visuals:**
   - No mandatory resource packs or custom entity models.
   - All Battle Box mechanics (Sparks, Orbs, Timed Orbs, center capture progress, barriers, team glow/armor) must use vanilla items, PersistentDataContainer (PDC) tags, vanilla particles, sounds, boss bars, and block displays/text displays where supported.
6. **Pluggable Abstractions:**
   - Arena restoration MUST go through `ArenaResetStrategy` (`InPlaceArenaResetStrategy` default; optional `SlimeArenaResetStrategy`).
   - Player statistics and match history MUST go through `StatsRepository`.
   - Kit definitions MUST go through `KitProvider`.
7. **Thin Shaded JAR:**
   - Only `bstats-bukkit` (relocated to `io.github.subham1920.battlebox1920.libs.bstats`) is shaded into the JAR.
   - Heavy runtime dependencies (HikariCP, JDBC drivers) are resolved at startup by `BattleBox1920Loader` via Paper's `MavenLibraryResolver`.
