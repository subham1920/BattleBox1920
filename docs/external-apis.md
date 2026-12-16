# External APIs & Dependencies

## 1. Paper API (`26.1.1.build.+`)
- **Repository:** `https://repo.papermc.io/repository/maven-public/`
- **Scope:** `compileOnly` (plus `testImplementation` for unit tests)
- **Manifest:** `src/main/resources/paper-plugin.yml` (`api-version: '26.1'`, `folia-supported: true`).
- **Bootstrap:** `BattleBox1920Loader` implements `io.papermc.paper.plugin.loader.PluginLoader` and uses `MavenLibraryResolver` to load runtime Maven Central artifacts (e.g., HikariCP and JDBC drivers in future milestones).
- **Platform Inspection:** `io.papermc.paper.ServerBuildInfo.buildInfo().isBrandCompatible(Key.key("papermc", "folia"))`.

## 2. Folia Regionized Schedulers
Paper exposes Folia's scheduler contracts in standard Paper API, allowing identical source code across Paper, Purpur, and Folia:
- `Server#getGlobalRegionScheduler()` — Global game orchestration, queue matching, non-world state.
- `Server#getRegionScheduler()` — Chunk/location block resets, particle/sound pulses, dropped item cleanup.
- `Entity#getScheduler()` — Per-player timers, kit application, scoreboard/action-bar updates, health/effect resets.
- `Server#getAsyncScheduler()` — JDBC persistence, stats queries, config/file I/O.
- `Entity#teleportAsync(Location)` — Required for all player/entity teleports.

## 3. Adventure & MiniMessage
Bundled with Paper API (`net.kyori.adventure.*`):
- Use `MiniMessage.miniMessage().deserialize(...)` and `TagResolver` placeholders for all messages, titles, boss bars, item names, and lore.
- Legacy `§` formatting codes and `ChatColor` are disallowed.

## 4. bStats (`org.bstats:bstats-bukkit:3.2.1`)
- Shaded via `com.gradleup.shadow` and relocated to `io.github.subham1920.battlebox1920.libs.bstats`.
- Managed by `MetricsManager` behind `bstats-enabled: true` (`MetricsManager.BSTATS_PLUGIN_ID = 35914`).
- Custom `SimplePie` charts: `server_mode`, `game_mode`, `storage_type`, `arena_reset_strategy`, `folia_detected`.

## 5. Runtime-Loaded Storage Libraries (`BattleBox1920Loader`)
Resolved at startup from `MavenLibraryResolver.MAVEN_CENTRAL_DEFAULT_MIRROR` (`compileOnly` in Gradle so the shaded JAR stays thin):
- `com.zaxxer:HikariCP:7.1.0` — JDBC connection pooling (pool size `1` with WAL + `busy_timeout=5000` for SQLite; configurable pool size for remote DBs).
- `org.xerial:sqlite-jdbc:3.54.1.0` — Local file database (`<dataFolder>/battlebox1920.db`).
- `com.mysql:mysql-connector-j:26.10.0` (excluding `com.google.protobuf:protobuf-java`) — MySQL JDBC driver.
- `org.mariadb.jdbc:mariadb-java-client:4.0.0` — MariaDB JDBC driver.
- `org.postgresql:postgresql:42.7.15` — PostgreSQL JDBC driver.

## 6. Paper 26.1 Native Dialog API (`io.papermc.paper.dialog`)
Used by `ArenaSettingsDialog` for native client settings forms without chat prompts:
- Built via `Dialog.create(factory -> factory.empty().base(DialogBase...).type(DialogType.confirmation(...)))`.
- Inputs: `DialogInput.text`, `DialogInput.singleOption` (`SingleOptionDialogInput.OptionEntry`), `DialogInput.numberRange`, and `DialogInput.bool`.
- **Reserved Key Note:** Paper's `DialogAction.customClick` reserves the NBT key `"id"` internally for its callback UUID; all `DialogInput` keys must avoid `"id"` (we use `"arena_id"`).
- Submissions use `DialogAction.customClick((DialogResponseView response, Audience viewer) -> ..., ClickCallback.Options.builder().uses(1).build())` and are shown via `Player#showDialog(DialogLike)`.

## 7. Paper Brigadier Commands (`LifecycleEvents.COMMANDS`)
- `BattleBoxCommand` registers `/bb` (alias `/battlebox`) in `onEnable()` via `getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, ...)`.
- Player subcommands: `/bb help [player|admin|setup|all]`, `/bb play [4v4|4x4]` (`/bb gui`), `/bb list` (`/bb arenas`), `/bb join [arenaId|random [4v4|4x4]]`, `/bb leave`, `/bb rejoin`, `/bb kit`, `/bb stats [player]`, `/bb top [points|kills|wins|round_wins|wool]`.
- Admin subcommands (`battlebox1920.admin`): `/bb setup [arenaId|save|exit]`, `/bb import <worldFolder|archive.zip> [arenaId]`, `/bb edit <arenaId>`, `/bb enable <arenaId>`, `/bb disable <arenaId>`, `/bb stop <arenaId>`, `/bb forcestart [arenaId]`, `/bb giveitem <itemId> [amount]`, `/bb reload`.

## 8. Paper ItemMeta, PDC & RegistryAccess (26.1–26.3 Compatibility)
- Custom items and locked armor use `ItemMeta` (`setUnbreakable`, `setEnchantmentGlintOverride`, `LeatherArmorMeta`) and `PersistentDataContainer` keys rather than `DataComponentTypes` for cross-version binary compatibility across `26.1`–`26.3`.
- Runtime enchantments and potion effect types are resolved lazily from `RegistryAccess.registryAccess()` (`RegistryKey.ENCHANTMENT` and `RegistryKey.MOB_EFFECT`), keeping data definitions unit-testable offline.
- Timed orb markers use non-pickupable, glowing `ItemDisplay` entities + `DamageSource.builder(DamageType.MAGIC)` for proper thrower attribution.

## 9. Paper Scoreboard & Folia HUD Strategy
- On Paper/Purpur (`!PlatformSupport.isFolia()`), `MatchSidebarRenderer` uses per-player `Scoreboard`s with `Criteria.DUMMY`, `Score#customName(Component)`, and `NumberFormat.blank()` for flicker-free Adventure sidebars.
- On Folia (`PlatformSupport.isFolia()`), `Bukkit.getScoreboardManager()` is bypassed in favor of `EntityScheduler`-dispatched Adventure `ActionBar` + `BossBar` updates.

## 10. Optional Soft Dependencies
- **PlaceholderAPI (`me.clip:placeholderapi:2.11.6`):** `compileOnly` from `https://repo.extendedclip.com/releases/`, declared optional (`required: false`, `load: BEFORE`) in `paper-plugin.yml`. Loaded only via `PlaceholderHook` when enabled; `BattleBoxPlaceholderExpansion` reads exclusively from `PlayerStatsCache`, `MatchManager`, and `LeaderboardCache` so `onRequest` never blocks.
- **AdvancedSlimePaper / Purpur Slime Adapter:** Optional `SLIME` `ArenaResetStrategy` detected via `Class.forName("com.infernalsuite.asp.api.AdvancedSlimePaperAPI")` at runtime (with automatic `IN_PLACE` fallback).
