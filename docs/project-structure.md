# Project Structure

```text
BattleBox1920/
├── .github/workflows/
│   ├── ci.yml                      # GitHub Actions CI (Java 25, ./gradlew clean build test)
│   └── release.yml                 # Tag/manual release workflow (mc-publish: GitHub, Modrinth, CurseForge)
├── docs/
│   ├── project-structure.md        # Repository & package map
│   ├── internal-api.md             # Internal SPI/API contracts & public event examples
│   └── external-apis.md            # External platform & library references
├── src/
│   ├── main/
│   │   ├── java/io/github/subham1920/battlebox1920/
│   │   │   ├── BattleBox1920Loader.java   # Paper PluginLoader (runtime Maven Central deps)
│   │   │   ├── BattleBox1920Plugin.java   # JavaPlugin lifecycle, ServicesManager & listeners
│   │   │   ├── api/
│   │   │   │   ├── BattleBoxAPI.java
│   │   │   │   ├── BattleBoxAPIImpl.java
│   │   │   │   ├── BattleBoxAPIProvider.java
│   │   │   │   └── event/
│   │   │   │       ├── BattleBoxKitSelectEvent.java
│   │   │   │       ├── BattleBoxMatchEndEvent.java
│   │   │   │       ├── BattleBoxMatchStartEvent.java
│   │   │   │       ├── BattleBoxRoundEndEvent.java
│   │   │   │       └── BattleBoxRoundStartEvent.java
│   │   │   ├── core/
│   │   │   │   ├── ErrorLogger.java       # Centralized SEVERE console logging & future watchdog
│   │   │   │   ├── FoliaScheduler.java    # Global/Region/Entity/Async scheduler facade
│   │   │   │   └── PlatformSupport.java   # Folia & ServerBuildInfo detection
│   │   │   ├── arena/
│   │   │   │   ├── ArenaDefinition.java
│   │   │   │   ├── ArenaManager.java
│   │   │   │   ├── ArenaRepository.java
│   │   │   │   ├── ArenaValidationResult.java
│   │   │   │   ├── BlockPos.java
│   │   │   │   ├── CuboidRegion.java
│   │   │   │   ├── SpawnPoint.java
│   │   │   │   ├── TeamArenaData.java
│   │   │   │   ├── TeamColor.java
│   │   │   │   ├── reset/
│   │   │   │   │   ├── ArenaResetStrategy.java
│   │   │   │   │   ├── ArenaResetStrategyFactory.java
│   │   │   │   │   ├── InPlaceArenaResetStrategy.java
│   │   │   │   │   └── SlimeArenaResetStrategy.java
│   │   │   │   └── world/
│   │   │   │       ├── VoidChunkGenerator.java  # Empty chunk generator for imported maps
│   │   │   │       └── WorldImportManager.java  # Discovery, import & startup arena world loading
│   │   │   ├── command/
│   │   │   │   └── BattleBoxCommand.java  # Brigadier /bb (/battlebox) admin command
│   │   │   ├── config/
│   │   │   │   ├── ArenaResetStrategyType.java
│   │   │   │   ├── BattleBoxConfig.java   # Typed immutable config record
│   │   │   │   ├── CenterMaterialType.java
│   │   │   │   ├── ConfigLoader.java      # YAML -> BattleBoxConfig parser & validator
│   │   │   │   ├── GameModeType.java
│   │   │   │   ├── MessageManager.java    # Configurable messages.yml & auto-default merger
│   │   │   │   ├── ScoreboardConfig.java  # Typed scoreboard.yml configuration
│   │   │   │   ├── ServerMode.java
│   │   │   │   ├── StorageType.java
│   │   │   │   └── TabConfig.java         # Typed tab.yml configuration
│   │   │   ├── game/
│   │   │   │   ├── BattleBoxMatch.java    # Match state machine & round loop
│   │   │   │   ├── CenterCaptureTracker.java
│   │   │   │   ├── MatchListener.java     # 1-life combat, arrow HP feedback, hotbar/GUI, join/quit
│   │   │   │   ├── MatchManager.java      # Multi-arena/dedicated, rejoin, snapshots & CombatContext
│   │   │   │   ├── MatchPlayerState.java  # Pre-match snapshot, disconnect flag & 10s damager window
│   │   │   │   ├── MatchState.java
│   │   │   │   ├── PendingSnapshotStore.java # Thread-safe store for expired-rejoin MULTI_ARENA snapshots
│   │   │   │   ├── RejoinRegistry.java    # Thread-safe grace-window token store
│   │   │   │   ├── RejoinSession.java     # Disconnect grace session record
│   │   │   │   ├── ScoreCalculator.java
│   │   │   │   ├── SpectatorManager.java  # Adventure-Flight spectators & per-player visibility
│   │   │   │   └── TeamRoster.java        # Balanced team assignment
│   │   │   ├── integration/
│   │   │   │   ├── BattleBoxPlaceholderExpansion.java
│   │   │   │   ├── BattleBoxPlaceholderParser.java
│   │   │   │   ├── MetricsManager.java
│   │   │   │   ├── OptionalPlaceholderApiBridge.java
│   │   │   │   ├── PlaceholderHook.java
│   │   │   │   ├── PlayerStatsCache.java
│   │   │   │   └── UpdateChecker.java     # Non-blocking Modrinth release update checker
│   │   │   ├── item/
│   │   │   │   ├── CombatContext.java
│   │   │   │   ├── CustomItemDefinition.java
│   │   │   │   ├── CustomItemFactory.java
│   │   │   │   ├── CustomItemListener.java
│   │   │   │   ├── CustomItemRegistry.java
│   │   │   │   ├── CustomItemType.java
│   │   │   │   ├── ItemEffectExecutor.java
│   │   │   │   ├── ItemEffectKind.java
│   │   │   │   ├── TargetFilter.java
│   │   │   │   └── TimedOrbManager.java
│   │   │   ├── kit/
│   │   │   │   ├── BaseLoadoutConfig.java
│   │   │   │   ├── KitDefinition.java
│   │   │   │   ├── KitGuiListener.java
│   │   │   │   ├── KitItemEntry.java
│   │   │   │   ├── KitLoadoutApplier.java
│   │   │   │   ├── KitManager.java
│   │   │   │   ├── KitRepository.java
│   │   │   │   ├── KitSelectionTracker.java
│   │   │   │   └── KitSelectorGui.java
│   │   │   ├── setup/
│   │   │   │   ├── ArenaSettingsDialog.java # Paper 26.1 native Dialog forms
│   │   │   │   ├── SetupMessages.java
│   │   │   │   ├── SetupSession.java
│   │   │   │   ├── SetupSessionListener.java
│   │   │   │   ├── SetupSessionManager.java # PDC hotbar tools & EntityScheduler previews
│   │   │   │   ├── SetupToolType.java
│   │   │   │   └── gui/
│   │   │   │       ├── ArenaChecklistGui.java
│   │   │   │       ├── ArenaDashboardGui.java
│   │   │   │       ├── DeleteConfirmGui.java
│   │   │   │       ├── SetupGuiListener.java
│   │   │   │       ├── SetupMenuHolder.java
│   │   │   │       └── WorldImportGui.java      # Import discoverable worlds & whole-world arenas
│   │   │   ├── storage/
│   │   │   │   ├── LeaderboardCache.java  # TTL cache for top-N & player ranks
│   │   │   │   ├── LeaderboardEntry.java
│   │   │   │   ├── LeaderboardMetric.java
│   │   │   │   ├── PlayerStats.java
│   │   │   │   ├── RoundOutcome.java
│   │   │   │   ├── SqlDialect.java        # SQLITE, MYSQL, MARIADB, POSTGRESQL strategies
│   │   │   │   ├── SqlStatsRepository.java # HikariCP + bounded async executor
│   │   │   │   ├── StatsRepository.java
│   │   │   │   └── StorageManager.java    # Plugin lifecycle wrapper
│   │   │   └── ui/
│   │   │       ├── ArenaSelectorGui.java     # /bb play & /bb gui arena picker
│   │   │       ├── MatchHotbarItemType.java  # PDC hotbar item type enum
│   │   │       ├── MatchHotbarItems.java     # Kit Book, Spectator Compass & Leave Bed items
│   │   │       ├── MatchHudManager.java      # Adventure BossBar, capture tension & Title cues
│   │   │       ├── MatchSidebarRenderer.java # Configurable Paper Sidebar / Folia ActionBar
│   │   │       ├── MatchTabManager.java      # Configurable Tab header/footer & team sorting
│   │   │       ├── SignListener.java         # Lobby join sign placement/click/break listener
│   │   │       ├── SignManager.java          # signs.yml repository & Folia-safe sign updater
│   │   │       ├── SpectatorTeleporterGui.java # Alive-player spectator head selector
│   │   │       ├── StatsGui.java            # Non-blocking 27-slot /bb stats chest GUI
│   │   │       ├── TeamSelectorGui.java     # Waiting/starting team picker GUI
│   │   │       └── UiPlaceholderResolver.java # Pure scoreboard/tab placeholder engine
│   │   └── resources/
│   │   │       ├── config.yml                 # Default configuration
│   │   │       ├── kits.yml                   # Base loadout & 5 default MCCI kits
│   │   │       ├── messages.yml               # Configurable MiniMessage localization
│   │   │       ├── paper-plugin.yml           # Paper plugin manifest (folia-supported: true)
│   │   │       ├── scoreboard.yml             # Configurable scoreboard & Folia ActionBar templates
│   │   │       └── tab.yml                    # Configurable Tab header/footer, list format & nametags
│   └── test/
│       └── java/io/github/subham1920/battlebox1920/
│           ├── api/event/BattleBoxEventsTest.java
│           ├── arena/
│           │   ├── ArenaDefinitionTest.java
│           │   ├── ArenaRepositoryTest.java
│           │   └── world/
│           │       └── WorldImportManagerTest.java
│           ├── config/
│           │   ├── ConfigLoaderTest.java
│           │   ├── MessageManagerTest.java
│           │   └── ScoreboardAndTabConfigTest.java
│           ├── core/
│           │   └── ErrorLoggerTest.java
│           ├── game/
│           │   ├── CenterCaptureTrackerTest.java
│           │   ├── MatchPlayerStateTest.java
│           │   ├── PendingSnapshotRestoreTest.java
│           │   ├── RejoinSessionTest.java
│           │   ├── ScoreCalculatorTest.java
│           │   └── TeamRosterTest.java
│           ├── integration/BattleBoxPlaceholderParserTest.java
│           ├── item/CustomItemRegistryTest.java
│           ├── kit/
│           │   ├── KitRepositoryTest.java
│           │   └── KitSelectionTrackerTest.java
│           ├── storage/SqlStatsRepositoryTest.java
│           └── ui/UiPlaceholderResolverTest.java
├── ARCHITECTURE.md                 # Strict architecture & coding contract
├── build.gradle.kts                # Gradle Kotlin DSL build (Shadow + Run-Paper + JUnit 5)
├── CHANGELOG.md
├── CONTRIBUTING.md
├── gradle.properties
├── LICENSE                         # MIT (Copyright 2026 subham1920)
├── README.md
└── settings.gradle.kts
```
