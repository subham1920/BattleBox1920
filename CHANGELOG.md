# Changelog

All notable changes to **BattleBox1920** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]
### Added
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
