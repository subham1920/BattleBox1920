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
- Guarded in `BattleBox1920Plugin` behind `bstats-enabled: true` and `BSTATS_PLUGIN_ID > 0` (`0` placeholder until registered on bstats.org).

## 5. Optional Soft Dependencies (Future Milestones)
- **AdvancedSlimePaper / Purpur Slime Adapter:** Optional `SLIME` `ArenaResetStrategy` loaded reflectively or via isolated adapter package only if present on the server classpath.
- **PlaceholderAPI:** Optional `PlaceholderExpansion` exposing Battle Box player stats (wins, kills, captures, points) to external scoreboards/tabs.
