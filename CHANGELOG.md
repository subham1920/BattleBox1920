# Changelog

All notable changes to **BattleBox1920** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

> Found a bug or have a feature suggestion? Open an issue at **https://github.com/subham1920/BattleBox1920/issues/new/choose**.

## [1.1.0] - 2026-12-16
### Added
- **Expanded MCC Island Custom Item Arsenal (27 Items, Zero Shared Vanilla Icons):**
  - Assigned distinct, intuitive vanilla `Material` icons across every built-in Spark, Instant Orb, Timed Orb, and Throwable Bomb (reflected in both inventories and thrown `Snowball#setItem` projectiles):
    - New **Sparks**: `SPARK_ABSORPTION` (`HONEYCOMB`).
    - New **Instant Orbs**: `ORB_POISON` (`SPIDER_EYE`), `ORB_BLINDNESS` (`INK_SAC`), `ORB_SLOWNESS` (`CLAY_BALL`), and `ORB_HOVERING` (`WIND_CHARGE`).
    - New **Timed Orbs & Explosives**: `TIMED_ORB_BLINDNESS` (`COAL`), `TIMED_ORB_HOVERING` (`SHULKER_SHELL`), `TIMED_ORB_GLOWING` (`GLOW_INK_SAC`), and non-griefing `TNT_BOMB` (`TNT`, powered by `ItemEffectKind.EXPLOSIVE_BLAST` with area damage, outward velocity knockback, TNT fuse sound/smoke cues, and zero block destruction).
- **Updated Default MCCI Kits (`kits.yml`) & Golden Apple Regen Fix:**
  - Updated all 6 one-per-team default kits (`tank`, `sharpshooter`, `scrapper`, `flanker`, `healer`, `gadgeteer`) to match MCC Island Battle Box loadouts showcasing `ORB_HOVERING`, `TIMED_ORB_POISON`, `QUICK_TIMED_ORB_BLINDNESS`, `SPARK_ABSORPTION`, `GOLDEN_APPLE`, and `TNT_BOMB`.
  - Removed `RegainReason.EATING` cancellation from `MatchListener.shouldCancelNaturalRegen` so Golden Apples heal cleanly while natural saturation/hunger regeneration stays off.
- **Public Release Setup & Documentation:**
  - Added GitHub Issue form templates (`.github/ISSUE_TEMPLATE/bug_report.yml`, `feature_suggestion.yml`, `config.yml`), PR template, 5 in-game gallery screenshots under `assets/gallery/`, updated `README.md` and `docs/`, and Partner hosting integration via **[RealisticNode](https://realisticnode.com)** (promo code `AFK`).

### Fixed
- **Rejoin Window & Ending-Match Snapshot Protection (`BattleBoxMatch`, `MatchManager`):**
  - Added `BattleBoxMatch#isRejoinWindowOpen()` rejecting rejoins once the match is ending or post-match (`ROUND_END` on the final round, `MATCH_END`, or post-match `RESETTING`).
  - Cleared `RejoinSession`s when final-round `endRound` fires, flushed disconnected players' `preMatchSnapshot` into `PendingSnapshotStore` once (`mp.setPreMatchSnapshot(null)`), and ensured `MatchManager#rejoinMatch` / `handleJoin` still restore pre-match inventories cleanly when an auto-rejoin task loses a race against match completion.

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
- **Combat, Kit Balance, Hunger, Visuals & Multi-Map Setup:**
  - Fixed `TimedOrbManager` / `ItemEffectExecutor` throwing `IllegalArgumentException: Direct entity must be set if causing entity is set` on Paper 26.3 when ticking `TIMED_ORB_HARMING`.
  - Fixed literal `</team_color>`, `</victim_color>`, and `</killer_color>` tags printing in round/match/kill/team-join chat messages by switching to Adventure `Placeholder.styling(...)`.
  - Hid player nametags on per-player scoreboard teams while affected by `BLINDNESS`, and hid worn armor (`HEAD`, `CHEST`, `LEGS`, `FEET`) via `Player#sendEquipmentChange` while `INVISIBILITY` is active (`ArmorVisibilityManager`).
  - Added per-arena **Match Rounds**, **Min Players to Start**, and **Standalone Team Pair** (`ArenaTeamPair`: `RED_VS_BLUE` vs `LIME_VS_YELLOW`) editable inside `ArenaChecklistGui` and `ArenaSettingsDialog`, plus bounded Team Spawn Tool cycling with `LIME_*` & `GREEN_*` floor auto-detection.
  - Placed melee swords in hotbar slot `0` (held active slot `0`), center Pickaxe/Shears in slot `1`, and `64x` team Concrete/Wool in the **Off-Hand** (`KitLoadoutApplier`).

### Added
- **Configurable `messages.yml` (`MessageManager`):** Full MiniMessage template localization with automatic missing-key merging on load/reload (`/bb reload`).
- **BedWars1058-Style World Import & Async `.zip` Support (`WorldImportManager`, `VoidChunkGenerator`, `WorldImportGui`):** Whole-world arena mode, async `.zip` extraction, Zip-Slip & zip-bomb protection, smart wrapper unwrapping, and Bedrock `.mcworld` detection linking to `chunker.app`.
- **Day-1 UX Features:** `/bb join random [4v4|4x4]`, 27-slot `/bb stats [player]` GUI (`StatsGui`), Lobby Team Selector (`TeamSelectorGui`), `/bb list`, and non-blocking Modrinth `UpdateChecker`.
- **Centralized Console Logging & 3×3 Neutral Center Fill (`ErrorLogger`, `InPlaceArenaResetStrategy`):** Automatic neutral 3×3 pit filling, custom items, and bStats plugin ID `35914`.
- **Adventure-Flight Spectators (`SpectatorManager`), `PendingSnapshotStore`, Configurable `scoreboard.yml` & `tab.yml`, Lobby Signs (`signs.yml`), and Public API (`BattleBoxAPI`).**

## [0.1.0] - 2026-12-06
### Added
- Initial architecture: Paper/Purpur/Folia `26.1`–`26.3` plugin bootstrap (`folia-supported: true`, zero NMS, `FoliaScheduler`), HikariCP multi-DB storage, `InPlaceArenaResetStrategy` & optional Slime bridge, setup wizard with Paper Dialogs & PDC tools, initial custom Sparks/Orbs/Timed Orbs, 1-per-team kits, match state machine, PlaceholderAPI, bStats, and `mc-publish` release workflow.
