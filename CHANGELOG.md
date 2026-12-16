# Changelog

All notable changes to **BattleBox1920** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.0] - 2026-12-08
### Fixed & Polished
- **Bug Fixes (`#1`–`#11`) & Post-Match Scoreboard Cleanup:**
  - Fixed match sidebar scoreboard (`bb1920_hud`) and `DEDICATED` tab visuals remaining stuck after match completion, `/bb leave`, `/bb stop`, and entity-task races (`MatchHudManager`, `MatchSidebarRenderer`, `MatchTabManager`, `BattleBoxMatch`).
  - Fixed `onDisable()` throwing scheduler exceptions via `MatchHudManager.detachPlayer` when `plugin.isEnabled()` is `false`, ensuring safe shutdown restoration and `StorageManager` cleanup.
  - Preserved pre-match `PendingSnapshotStore` snapshots on unexpected disconnects outside rejoinable states or with `rejoin.enabled: false`, and safely returned reconnecting players out of live arenas when `auto-rejoin-on-connect: false`.
  - Allowed seamless reconnection during inter-round `MatchState.RESETTING` without burning `RejoinSession` grace tokens.
  - Added failure recovery (`whenComplete`) across all `BattleBoxMatch` `RESETTING` pipelines so arenas never stay wedged in `RESETTING`.
  - Invalidated idle `MatchManager` cached `BattleBoxMatch` / `ArenaDefinition` instances across arena edits, reloads, and deletes.
  - Prevented `PlayerStatsCache.onMatchEnd` from overwriting disconnected players' usernames with `"Unknown"` and prevented multi-threaded `SqlStatsRepository` / `LeaderboardCache` TOCTOU races from caching stale leaderboard rows.
  - Allowed already-fired indirect custom orbs and projectiles from eliminated players to finish dealing damage while still blocking direct spectator attacks.
  - Fixed `./` zip path normalization in `WorldImportManager` so `./wrapper/level.dat` and mixed `./level.dat` archives import cleanly.
  - Scoped `KitSelectorGui` team refreshes by `KitSelectionTracker` and dispatched `KitSelectorGui` / `TeamSelectorGui` refreshes strictly on each viewer's owning entity thread (`FoliaScheduler`).
- **`/bb help` & UI/UX Improvements:** Added `/bb` and `/bb help [player|admin|setup|all]` with permission-aware clickable/hoverable commands, `/bb edit` dashboard fallback, `/bb forcestart [arenaId]`, `/bb import` GUI shortcut, clickable `/bb list` footer actions, **Refresh** / **Mode Filter** & empty states in `ArenaSelectorGui` and `ArenaDashboardGui`, target health & kills in `SpectatorTeleporterGui`, **Top 10 Leaderboard** shortcut in `StatsGui`, **Close** button in `TeamSelectorGui`, and fixed 4-team MiniMessage colors in `ArenaChecklistGui`.
- **Combat, Kit Balance, Hunger, Visuals & Multi-Map Setup (Post-Playtest Fixes):**
  - Fixed `TimedOrbManager` / `ItemEffectExecutor` throwing `IllegalArgumentException: Direct entity must be set if causing entity is set` on Paper 26.3 when ticking `TIMED_ORB_HARMING` (now populates `directEntity` and keeps the orb marker as direct source).
  - Fixed literal `</team_color>`, `</victim_color>`, and `</killer_color>` tags printing in round/match/kill/team-join chat messages by switching to Adventure `Placeholder.styling(...)`.
  - Hid player nametags on per-player scoreboard teams while affected by `BLINDNESS` (`MatchTabManager`, `MatchHudManager`, `MatchListener`), restoring them cleanly when blindness ends or is cleansed.
  - Hid worn armor (`HEAD`, `CHEST`, `LEGS`, `FEET`) from other players via `Player#sendEquipmentChange` while `INVISIBILITY` is active (`ArmorVisibilityManager`), cleanly restoring real armor on expiry, cleanse, elimination, reset, or disconnect.
  - Added per-arena **Match Rounds**, **Min Players to Start** (`rules.min-players` default + per-arena override), and **Standalone Team Pair** (`ArenaTeamPair`: `RED_VS_BLUE` vs `LIME_VS_YELLOW`) editable directly inside `ArenaChecklistGui` and `ArenaSettingsDialog` — enabling multi-map same-world setups (e.g. a Red vs Blue map alongside a bounded Green/Lime vs Yellow map in the same world).
  - Restricted Setup Team Spawn Tool (`Shift+Right-Click`) and floor auto-detection (supporting both `LIME_*` and `GREEN_*` blocks) strictly to the arena's active team pair.
  - Placed melee swords reliably in hotbar slot `0` (held active slot `0`), center Pickaxe/Shears in slot `1`, and `64x` team Concrete/Wool in the **Off-Hand** (`KitLoadoutApplier`).
  - Matched MCC Battle Box hunger rules (`foodLevel = 20`, `saturation = 0.0f`, `rules.natural-regeneration: false`) while keeping `RegainReason.EATING` enabled so Golden Apples work cleanly alongside balanced kits.
  - **MCC Island Custom Items, Distinct Materials & Default Kit Update:**
    - Assigned 27 distinct vanilla `Material`s across all Sparks, Instant Orbs, Timed Orbs, and Bombs (and updated flying projectile visuals via `Snowball#setItem`) so items never look identical in hotbars or GUIs.
    - Added `SPARK_ABSORPTION` (`HONEYCOMB`), `ORB_POISON` (`SPIDER_EYE`), `ORB_BLINDNESS` (`INK_SAC`), `ORB_SLOWNESS` (`CLAY_BALL`), `TIMED_ORB_BLINDNESS` (`COAL`), `TIMED_ORB_HOVERING` (`SHULKER_SHELL`), `TIMED_ORB_GLOWING` (`GLOW_INK_SAC`), and non-griefing `TNT_BOMB` (`TNT` with `ItemEffectKind.EXPLOSIVE_BLAST` blast damage + outward knockback).
    - Updated default `kits.yml` loadouts (`tank`, `sharpshooter`, `scrapper`, `flanker`, `healer`, `gadgeteer`) to match MCC Island Battle Box loadouts featuring Hovering Orbs, Timed Poison Orbs, Quick Blindness Orbs, Golden Apples, Absorption Sparks, and Throwable TNT.
  - **Rejoin Window & Ending-Match Restoration Guard (`BattleBoxMatch`, `MatchManager`):**
    - Added `BattleBoxMatch#isRejoinWindowOpen` rejecting rejoins once a match is ending (`ROUND_END` on the final round, `MATCH_END`, or post-match `RESETTING`), clearing pending `RejoinSession`s at final-round end, flushing disconnected players' `preMatchSnapshot` into `PendingSnapshotStore` once, and restoring snapshots even if an auto-rejoin task loses a race against match completion.

### Added
- **Configurable `messages.yml` (`MessageManager`):** Full MiniMessage template localization with automatic missing-key merging on load/reload (`/bb reload`), migrating all match, command, kit, team, sign, and spectator messages cleanly.
- **BedWars1058-Style World Import & Async `.zip` Support (`WorldImportManager`, `VoidChunkGenerator`, `WorldImportGui`):** Whole-world arena mode (`whole-world: true`, optional manual bounds), `/bb import <worldFolder|archive.zip> [arenaId]` with async `.zip` extraction, Zip-Slip & zip-bomb protection, smart wrapper unwrapping, and Bedrock `.mcworld` / uncompressed Bedrock folder detection linking to `chunker.app`.
- **Day-1 UX Features:** `/bb join random [4v4|4x4]` best-fit quick join, non-blocking 27-slot `/bb stats [player]` Chest GUI (`StatsGui`), Lobby Team Selector (`TeamSelectorGui` + `CHOOSE_TEAM` hotbar wool), `/bb list` (`/bb arenas`) clickable arena listing, and non-blocking Modrinth `UpdateChecker` (`update-checker.enabled: true`).
- **Centralized Console Logging & 3×3 Neutral Center Fill (`ErrorLogger`, `InPlaceArenaResetStrategy`):** Zero swallowed exceptions across sync/async pipelines, automatic neutral `WHITE_CONCRETE` / `WHITE_WOOL` 3×3 pit filling at round start and arena reset, complete custom item suite (Sparks, Instant Orbs, Timed Orbs with hit-face offset & kill attribution), and bStats plugin ID `35914`.
- **v1.0.0 Audit & Memory Hygiene:** Cleaned up per-player cooldown/HUD/tab/scoreboard tracking on quit and disable, hardened GUI click/offhand-swap protections, declared `battlebox1920.play` / `battlebox1920.admin` in `paper-plugin.yml`, and deduplicated `ErrorLogger` console prefixes.

### Previous Milestones
- **Adventure-Flight Spectators (`SpectatorManager`):** Replaced vanilla `GameMode.SPECTATOR` with `GameMode.ADVENTURE` flight spectators hidden from alive players (`hidePlayer`), keeping Spectator Teleporter Compass & Leave Bed hotbar items responsive across Paper, Purpur, and Folia while blocking spectator combat, hand-swaps, drops, and world interactions.
- **Expired-Rejoin Snapshot Safety (`PendingSnapshotStore`):** `MULTI_ARENA` players who disconnect mid-match and reconnect after grace expiry or match end automatically receive their saved location, inventory, armor, health/food, and flight snapshot upon joining.
- **Configurable Scoreboard & Tablist (`scoreboard.yml`, `tab.yml`):** Added toggleable per-phase MiniMessage sidebars, Folia ActionBars, Tab header/footer, player/spectator/lobby formats, team-sorted Tab groups (`01_red`..`99_spec`), colored above-head nametags, and optional PlaceholderAPI interpolation.
- **Game Feel, Clickable Prompts, Lobby Signs (`signs.yml`), & One-Click Save & Test:** Added dynamic center-leader BossBar colors, `7/9` & `8/9` capture note-block cues, bow/crossbow hit HP ActionBar, kill XP-orb ding + `+pts` ActionBar, clickable `/bb rejoin` & `[Click to Re-open Kit Menu]` chat prompts, auto-updating `[BattleBox]` join signs, and **Save & Test** in `ArenaChecklistGui`.
- **Rejoin & Safe Admin UX:** Added `rejoin` grace config, `/bb rejoin`, `/bb play` / `/bb gui`, `/bb enable`, `/bb disable`, `/bb edit`, `/bb stop`, setup-during-match guards, and read-only `StatsRepository#findByUuid`.

## [0.1.0] - 2026-12-06
### Added
- **Core & Folia Threading:** Paper `26.1`–`26.3` plugin bootstrap with `paper-plugin.yml` (`folia-supported: true`), runtime `MavenLibraryResolver`, `PlatformSupport`, and `FoliaScheduler` (zero NMS, zero `Bukkit.getScheduler()`).
- **Multi-Database Storage:** HikariCP + bounded async `SqlStatsRepository` supporting `SQLITE`, `MYSQL`, `MARIADB`, and `POSTGRESQL` with `LeaderboardCache`.
- **Arena Engine & Pluggable Reset:** `ArenaDefinition` validation, per-arena YAML repository (`arenas/<id>.yml`), `InPlaceArenaResetStrategy` (region-thread chunk resets), and optional `SlimeArenaResetStrategy` runtime bridge.
- **Assisted Setup Wizard:** Paper `26.1` native `Dialog` forms (`ArenaSettingsDialog`), `InventoryHolder` Chest GUIs (`ArenaDashboardGui`, `ArenaChecklistGui`, `DeleteConfirmGui`), PDC hotbar tools, and `EntityScheduler` particle previews.
- **MCCI Custom Vanilla Items:** PDC-backed Sparks (`SPARK_SPEED`, `SPARK_REGEN`, `SPARK_INVISIBILITY`, `SPARK_HEAL`, `SPARK_SLOWNESS`, `SPARK_WEAKNESS`), Orbs (`ORB_HARMING`, `ORB_HEALING`, `ORB_REGEN`, `ORB_GLOWING`, `ORB_CLEANSING`, `ORB_HOVERING`), and Timed Orbs (`TIMED_ORB_HARMING`, `QUICK_TIMED_ORB_BLINDNESS`, `TIMED_ORB_POISON`).
- **Configurable Kits:** `kits.yml` with shared base loadout and 5 default kits (`healer`, `sharpshooter`, `gadgeteer`, `flanker`, `scrapper`), 1-per-team exclusivity (`KitSelectionTracker`), `KitSelectorGui`, and PDC-locked armor.
- **Match Engine & Live HUD:** `ROUND_ROBIN_4X4` and `STANDALONE_4V4` modes, `MULTI_ARENA` snapshot restore and `DEDICATED` auto-join loops, 3×3 capture tracking, 1-life spectator elimination, Adventure `BossBar`/`Title`, flicker-free Paper sidebars, and Folia `ActionBar` fallback.
- **Public API & Integrations:** `BattleBoxAPI` / `BattleBoxAPIProvider` + Bukkit `ServicesManager`, 5 custom Bukkit events, non-blocking PlaceholderAPI expansion (`%battlebox1920_*%`), bStats `SimplePie` charts, and `mc-publish` release workflow.
