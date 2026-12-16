# Project Structure

```text
BattleBox1920/
├── .github/
│   ├── ISSUE_TEMPLATE/
│   │   ├── bug_report.yml          # GitHub Bug Report issue form
│   │   ├── config.yml              # Issue chooser external documentation links
│   │   └── feature_suggestion.yml  # GitHub Feature Suggestion issue form
│   ├── PULL_REQUEST_TEMPLATE.md
│   └── workflows/
│       ├── ci.yml                  # GitHub Actions CI (Java 25, ./gradlew clean build test)
│       └── release.yml             # Tag/manual release workflow (mc-publish + PaperMC Hangar)
├── assets/
│   ├── AFK_837x80_completo.webp    # RealisticNode partner banner (wide)
│   ├── AFK.webp                    # RealisticNode partner banner (setup section)
│   ├── logo.png                    # Plugin logo
│   └── gallery/                    # Showcase screenshots used in README, Modrinth & Hangar
│       ├── arena-selector.webp
│       ├── kit-selector.webp
│       ├── pre-round-gates.webp
│       ├── round-win-capture.webp
│       └── team-selector.webp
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
│   │   │   │   ├── ArenaTeamPair.java     # RED_VS_BLUE vs LIME_VS_YELLOW standalone pairs
│   │   │   │   ├── ArenaValidationResult.java
│   │   │   │   ├── BlockPos.java
│   │   │   │   ├── CuboidRegion.java
│   │   │   │   ├── SpawnPoint.java
│   │   │   │   ├── SpawnProtectionChecker.java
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
│   │   │   │   └── BattleBoxCommand.java  # Brigadier /bb (/battlebox) player & admin command tree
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
│   │   │   │   ├── ArmorVisibilityManager.java # Packet armor hiding during Invisibility
│   │   │   │   ├── BattleBoxMatch.java    # Match state machine, round loop & rejoin window guard
│   │   │   │   ├── BukkitMatchPlatform.java # Paper/Folia match platform bridge
│   │   │   │   ├── CenterCaptureTracker.java
│   │   │   │   ├── MatchListener.java     # 1-life combat, hunger/eating rules, blind nametags, hotbar/GUI
│   │   │   │   ├── MatchManager.java      # Multi-arena/dedicated, rejoin, snapshots & CombatContext
│   │   │   │   ├── MatchPlatform.java     # Platform interface for server-independent testing
│   │   │   │   ├── MatchPlayerState.java  # Pre-match snapshot, disconnect flag & 10s damager window
│   │   │   │   ├── MatchState.java
│   │   │   │   ├── PendingSnapshotStore.java # Thread-safe store for expired/ended MULTI_ARENA snapshots
│   │   │   │   ├── RejoinRegistry.java    # Thread-safe grace-window token store
│   │   │   │   ├── RejoinSession.java     # Disconnect grace session record
│   │   │   │   ├── RoundEndEvaluator.java # Wipe vs timer resolution & Sudden Death/tie-break logic
│   │   │   │   ├── ScoreCalculator.java
│   │   │   │   ├── SpectatorManager.java  # Adventure-Flight spectators & per-player visibility
│   │   │   │   └── TeamRoster.java        # Balanced team assignment
│   │   │   ├── integration/
│   │   │   │   ├── BattleBoxPlaceholderExpansion.java
│   │   │   │   ├── BattleBoxPlaceholderParser.java
│   │   │   │   ├── MetricsManager.java    # bStats (plugin ID 35914)
│   │   │   │   ├── OptionalPlaceholderApiBridge.java
│   │   │   │   ├── PlaceholderHook.java
│   │   │   │   ├── PlayerStatsCache.java
│   │   │   │   └── UpdateChecker.java     # Non-blocking Modrinth release update checker
│   │   │   ├── item/
│   │   │   │   ├── CombatContext.java
│   │   │   │   ├── CustomItemDefinition.java
│   │   │   │   ├── CustomItemFactory.java
│   │   │   │   ├── CustomItemListener.java
│   │   │   │   ├── CustomItemRegistry.java # 27 distinct-material Sparks, Orbs, Timed Orbs & TNT Bomb
│   │   │   │   ├── CustomItemType.java
│   │   │   │   ├── ItemEffectExecutor.java # Potion/Heal/Damage/Cleanse/Explosive Blast execution
│   │   │   │   ├── ItemEffectKind.java
│   │   │   │   ├── TargetFilter.java
│   │   │   │   └── TimedOrbManager.java
│   │   │   ├── kit/
│   │   │   │   ├── BaseLoadoutConfig.java
│   │   │   │   ├── KitDefinition.java
│   │   │   │   ├── KitGuiListener.java
│   │   │   │   ├── KitItemEntry.java
│   │   │   │   ├── KitLoadoutApplier.java # Slot 0 melee weapon + off-hand center blocks
│   │   │   │   ├── KitManager.java
│   │   │   │   ├── KitRepository.java
│   │   │   │   ├── KitSelectionTracker.java
│   │   │   │   └── KitSelectorGui.java
│   │   │   ├── setup/
│   │   │   │   ├── ArenaSettingsDialog.java # Paper 26.1+ native Dialog forms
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
│   │   │       ├── MatchTabManager.java      # Configurable Tab header/footer, sorting & blind nametags
│   │   │       ├── SignListener.java         # Lobby join sign placement/click/break listener
│   │   │       ├── SignManager.java          # signs.yml repository & Folia-safe sign updater
│   │   │       ├── SpectatorTeleporterGui.java # Alive-player spectator head selector
│   │   │       ├── StatsGui.java            # Non-blocking 27-slot /bb stats chest GUI
│   │   │       ├── TeamSelectorGui.java     # Waiting/starting team picker GUI
│   │   │       └── UiPlaceholderResolver.java # Pure scoreboard/tab placeholder engine
│   │   └── resources/
│   │       ├── config.yml                 # Default configuration
│   │       ├── kits.yml                   # Base loadout & 6 MCCI default kits
│   │       ├── messages.yml               # Configurable MiniMessage localization
│   │       ├── paper-plugin.yml           # Paper plugin manifest (folia-supported: true)
│   │       ├── scoreboard.yml             # Configurable scoreboard & Folia ActionBar templates
│   │       └── tab.yml                    # Configurable Tab header/footer, list format & nametags
│   └── test/
│       └── java/io/github/subham1920/battlebox1920/
│           ├── api/event/BattleBoxEventsTest.java
│           ├── arena/
│           │   ├── ArenaDefinitionTest.java
│           │   ├── ArenaRepositoryTest.java
│           │   ├── SpawnProtectionCheckerTest.java
│           │   └── world/WorldImportManagerTest.java
│           ├── config/
│           │   ├── ConfigLoaderTest.java
│           │   ├── MessageManagerTest.java
│           │   └── ScoreboardAndTabConfigTest.java
│           ├── core/ErrorLoggerTest.java
│           ├── game/
│           │   ├── BukkitPlatformRegressionTest.java
│           │   ├── CaptureAndRoundEndScenarioTest.java
│           │   ├── CenterCaptureTrackerTest.java
│           │   ├── CombatKitAndItemScenarioTest.java
│           │   ├── DisconnectAndRejoinScenarioTest.java
│           │   ├── MatchLifecycleScenarioTest.java
│           │   ├── MatchPlayerStateTest.java
│           │   ├── MatchTestHarness.java
│           │   ├── PendingSnapshotRestoreTest.java
│           │   ├── RejoinSessionTest.java
│           │   ├── RoundEndEvaluatorTest.java
│           │   ├── ScoreCalculatorTest.java
│           │   └── TeamRosterTest.java
│           ├── integration/BattleBoxPlaceholderParserTest.java
│           ├── item/CustomItemRegistryTest.java
│           ├── kit/
│           │   ├── KitConfigLoaderTest.java
│           │   ├── KitRepositoryTest.java
│           │   └── KitSelectionTrackerTest.java
│           ├── storage/
│           │   ├── SqlStatsRepositoryTest.java
│           │   └── StorageConfigAndImportScenarioTest.java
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
