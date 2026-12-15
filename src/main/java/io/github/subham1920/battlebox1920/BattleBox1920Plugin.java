package io.github.subham1920.battlebox1920;

import io.github.subham1920.battlebox1920.api.BattleBoxAPI;
import io.github.subham1920.battlebox1920.api.BattleBoxAPIImpl;
import io.github.subham1920.battlebox1920.api.BattleBoxAPIProvider;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.arena.ArenaRepository;
import io.github.subham1920.battlebox1920.arena.SpawnProtectionChecker;
import io.github.subham1920.battlebox1920.arena.reset.ArenaResetStrategy;
import io.github.subham1920.battlebox1920.arena.reset.ArenaResetStrategyFactory;
import io.github.subham1920.battlebox1920.arena.world.WorldImportManager;
import io.github.subham1920.battlebox1920.command.BattleBoxCommand;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.config.ConfigLoader;
import io.github.subham1920.battlebox1920.config.MessageManager;
import io.github.subham1920.battlebox1920.config.ScoreboardConfig;
import io.github.subham1920.battlebox1920.config.TabConfig;
import io.github.subham1920.battlebox1920.core.ErrorLogger;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.core.PlatformSupport;
import io.github.subham1920.battlebox1920.game.BattleBoxMatch;
import io.github.subham1920.battlebox1920.game.MatchListener;
import io.github.subham1920.battlebox1920.game.MatchManager;
import io.github.subham1920.battlebox1920.integration.MetricsManager;
import io.github.subham1920.battlebox1920.integration.PlaceholderHook;
import io.github.subham1920.battlebox1920.integration.PlayerStatsCache;
import io.github.subham1920.battlebox1920.integration.UpdateChecker;
import io.github.subham1920.battlebox1920.item.CustomItemFactory;
import io.github.subham1920.battlebox1920.item.CustomItemListener;
import io.github.subham1920.battlebox1920.item.CustomItemRegistry;
import io.github.subham1920.battlebox1920.item.TimedOrbManager;
import io.github.subham1920.battlebox1920.kit.KitGuiListener;
import io.github.subham1920.battlebox1920.kit.KitLoadoutApplier;
import io.github.subham1920.battlebox1920.kit.KitManager;
import io.github.subham1920.battlebox1920.kit.KitRepository;
import io.github.subham1920.battlebox1920.setup.SetupSessionListener;
import io.github.subham1920.battlebox1920.setup.SetupSessionManager;
import io.github.subham1920.battlebox1920.setup.gui.SetupGuiListener;
import io.github.subham1920.battlebox1920.storage.StatsRepository;
import io.github.subham1920.battlebox1920.storage.StorageManager;
import io.github.subham1920.battlebox1920.ui.MatchHotbarItems;
import io.github.subham1920.battlebox1920.ui.SignListener;
import io.github.subham1920.battlebox1920.ui.SignManager;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Main Paper/Folia plugin entrypoint for BattleBox1920.
 */
public final class BattleBox1920Plugin extends JavaPlugin {

    private ErrorLogger errorLogger;
    private FoliaScheduler scheduler;
    private BattleBoxConfig battleBoxConfig;
    private MessageManager messageManager;
    private ScoreboardConfig scoreboardConfig;
    private TabConfig tabConfig;
    private UpdateChecker updateChecker;
    private StorageManager storageManager;
    private ArenaManager arenaManager;
    private WorldImportManager worldImportManager;
    private ArenaResetStrategy arenaResetStrategy;
    private SetupSessionManager setupSessionManager;
    private CustomItemRegistry customItemRegistry;
    private CustomItemFactory customItemFactory;
    private TimedOrbManager timedOrbManager;
    private KitManager kitManager;
    private KitLoadoutApplier kitLoadoutApplier;
    private MatchHotbarItems matchHotbarItems;
    private SignManager signManager;
    private MatchManager matchManager;
    private PlayerStatsCache playerStatsCache;
    private BattleBoxAPI api;
    private MetricsManager metricsManager;

    @Override
    @SuppressWarnings("UnstableApiUsage")
    public void onEnable() {
        ErrorLogger.initializeGlobal(getLogger());
        this.errorLogger = ErrorLogger.global();
        saveDefaultConfig();
        reloadPluginConfig();

        this.scheduler = new FoliaScheduler(this);
        this.storageManager = new StorageManager(
                battleBoxConfig.storage(),
                getDataPath(),
                getLogger()
        );
        this.storageManager.start();

        this.arenaManager = new ArenaManager(
                new ArenaRepository(getDataPath().resolve("arenas"), getLogger()),
                getLogger()
        );
        this.arenaManager.reloadAll();
        this.worldImportManager = new WorldImportManager(
                this,
                arenaManager,
                this::getBattleBoxConfig,
                getLogger()
        );
        this.worldImportManager.loadArenaWorldsOnStartup();
        SpawnProtectionChecker.warnAllOnStartup(arenaManager.all(), getLogger());

        this.arenaResetStrategy = ArenaResetStrategyFactory.create(
                battleBoxConfig.arenaReset().strategy(),
                scheduler,
                getLogger()
        );
        this.setupSessionManager = new SetupSessionManager(
                this,
                arenaManager,
                scheduler,
                this::getBattleBoxConfig
        );
        this.setupSessionManager.setWorldImportManager(worldImportManager);

        this.customItemRegistry = new CustomItemRegistry(this);
        this.customItemFactory = new CustomItemFactory(customItemRegistry);
        this.timedOrbManager = new TimedOrbManager(scheduler);

        this.kitManager = new KitManager(
                new KitRepository(customItemRegistry, getLogger()),
                getDataPath().resolve("kits.yml"),
                () -> getResource("kits.yml"),
                getLogger()
        );
        this.kitManager.reload();
        this.kitLoadoutApplier = new KitLoadoutApplier(this, customItemRegistry, customItemFactory);
        this.matchHotbarItems = new MatchHotbarItems(this);
        this.signManager = new SignManager(getDataPath().resolve("signs.yml"), scheduler, getLogger());
        this.signManager.load();
        this.matchManager = new MatchManager(
                this,
                arenaManager,
                scheduler,
                this::getBattleBoxConfig,
                this::getScoreboardConfig,
                this::getTabConfig,
                arenaResetStrategy,
                timedOrbManager,
                customItemRegistry,
                kitManager,
                kitLoadoutApplier,
                this::getStatsRepository,
                matchHotbarItems,
                uuid -> {
                    org.bukkit.entity.Player online = getServer().getPlayer(uuid);
                    return online != null && setupSessionManager.isInSetup(online);
                },
                getLogger()
        );
        this.matchManager.setArenaStatusListener(
                arenaId -> signManager.updateSignsForArena(arenaId, arenaManager, matchManager)
        );
        this.arenaManager.setArenaChangeListener(arenaId -> matchManager.invalidateArena(arenaId));
        this.setupSessionManager.setMatchGuards(
                uuid -> matchManager.matchForPlayer(uuid).isPresent(),
                matchManager::isArenaRunningMatch
        );
        this.setupSessionManager.setQuickTestCallback((player, arenaId) -> {
            if (matchManager.joinArena(player, arenaId)) {
                matchManager.matchForPlayer(player.getUniqueId()).ifPresent(BattleBoxMatch::forceStart);
            }
        });

        this.playerStatsCache = new PlayerStatsCache(this::getStatsRepository);

        getServer().getPluginManager().registerEvents(new SetupGuiListener(), this);
        getServer().getPluginManager().registerEvents(new SetupSessionListener(setupSessionManager), this);
        getServer().getPluginManager().registerEvents(
                new CustomItemListener(customItemRegistry, customItemFactory, timedOrbManager, () -> matchManager),
                this
        );
        getServer().getPluginManager().registerEvents(new KitGuiListener(kitLoadoutApplier), this);
        getServer().getPluginManager().registerEvents(
                new MatchListener(matchManager, arenaResetStrategy, matchHotbarItems, scheduler),
                this
        );
        getServer().getPluginManager().registerEvents(
                new SignListener(signManager, arenaManager, matchManager, scheduler),
                this
        );
        getServer().getPluginManager().registerEvents(playerStatsCache, this);
        scheduler.runGlobalDelayed(() -> signManager.updateAllSigns(arenaManager, matchManager), 20L);

        this.api = new BattleBoxAPIImpl(
                arenaManager,
                matchManager,
                this::getStorageManager,
                kitManager,
                customItemRegistry,
                arenaResetStrategy
        );
        BattleBoxAPIProvider.register(api);
        getServer().getServicesManager().register(BattleBoxAPI.class, api, this, ServicePriority.Normal);

        PlaceholderHook.registerIfPresent(
                this,
                playerStatsCache,
                matchManager,
                () -> storageManager.getLeaderboardCache(),
                this::getStatsRepository
        );

        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
                event.registrar().register(
                        new BattleBoxCommand(
                                this,
                                arenaManager,
                                worldImportManager,
                                setupSessionManager,
                                customItemRegistry,
                                customItemFactory,
                                kitManager,
                                matchManager,
                                this::getStatsRepository
                        ).buildNode(),
                        "BattleBox1920 commands",
                        List.of("battlebox")
                )
        );

        this.metricsManager = new MetricsManager(this, this::getBattleBoxConfig);
        this.metricsManager.start();

        this.updateChecker = new UpdateChecker(
                getPluginMeta().getVersion(),
                scheduler,
                this::getBattleBoxConfig,
                getLogger()
        );
        getServer().getPluginManager().registerEvents(updateChecker, this);
        updateChecker.checkAsync();

        getLogger().info(String.format(
                "BattleBox1920 v%s enabled on %s (MC %s, foliaCompatible=%s, serverMode=%s, gameMode=%s, reset=%s, storage=%s)",
                getPluginMeta().getVersion(),
                PlatformSupport.serverBrandName(),
                PlatformSupport.minecraftVersionId(),
                PlatformSupport.isFoliaCompatible(),
                battleBoxConfig.serverMode(),
                battleBoxConfig.gameMode(),
                battleBoxConfig.arenaReset().strategy(),
                battleBoxConfig.storage().type()
        ));
    }

    @Override
    public void onDisable() {
        getServer().getServicesManager().unregisterAll(this);
        BattleBoxAPIProvider.unregister();

        runDisableStep("shutting down matches", () -> {
            if (matchManager != null) {
                matchManager.shutdownAll();
            }
        });
        runDisableStep("exiting setup sessions", () -> {
            if (setupSessionManager != null) {
                setupSessionManager.exitAll();
            }
        });
        runDisableStep("cancelling timed orbs", () -> {
            if (timedOrbManager != null) {
                timedOrbManager.cancelAll();
            }
        });
        runDisableStep("cancelling scheduled tasks", () -> {
            if (scheduler != null) {
                scheduler.cancelAll();
            }
        });
        runDisableStep("stopping storage manager", () -> {
            if (storageManager != null) {
                storageManager.stop();
            }
        });
        runDisableStep("shutting down metrics", () -> {
            if (metricsManager != null) {
                metricsManager.shutdown();
                metricsManager = null;
            }
        });
        getLogger().info("BattleBox1920 disabled cleanly.");
    }

    private void runDisableStep(@NotNull String context, @NotNull Runnable action) {
        try {
            action.run();
        } catch (Throwable t) {
            if (errorLogger != null) {
                errorLogger.log(context + " on plugin disable", t);
            } else {
                getLogger().log(java.util.logging.Level.SEVERE, "Error while " + context + " on disable", t);
            }
        }
    }

    /**
     * Reloads {@code config.yml}, {@code messages.yml}, {@code scoreboard.yml}, and {@code tab.yml}.
     */
    public void reloadPluginConfig() {
        reloadConfig();
        this.battleBoxConfig = new ConfigLoader(getLogger()).load(getConfig());
        this.messageManager = MessageManager.loadFromFile(
                getDataPath().resolve("messages.yml"),
                () -> getResource("messages.yml"),
                getLogger()
        );
        MessageManager.setGlobal(this.messageManager);
        this.scoreboardConfig = ScoreboardConfig.loadFromFile(
                getDataPath().resolve("scoreboard.yml"),
                () -> getResource("scoreboard.yml"),
                getLogger()
        );
        this.tabConfig = TabConfig.loadFromFile(
                getDataPath().resolve("tab.yml"),
                () -> getResource("tab.yml"),
                getLogger()
        );
        if (signManager != null) {
            signManager.load();
        }
    }

    public @NotNull MessageManager getMessageManager() {
        return messageManager != null ? messageManager : MessageManager.global();
    }

    public @NotNull ScoreboardConfig getScoreboardConfig() {
        if (scoreboardConfig == null) {
            return ScoreboardConfig.defaults();
        }
        return scoreboardConfig;
    }

    public @NotNull TabConfig getTabConfig() {
        if (tabConfig == null) {
            return TabConfig.defaults();
        }
        return tabConfig;
    }

    public @NotNull SignManager getSignManager() {
        if (signManager == null) {
            throw new IllegalStateException("SignManager accessed before plugin enable.");
        }
        return signManager;
    }

    public @NotNull FoliaScheduler getFoliaScheduler() {
        if (scheduler == null) {
            throw new IllegalStateException("FoliaScheduler accessed before plugin enable.");
        }
        return scheduler;
    }

    public @NotNull BattleBoxConfig getBattleBoxConfig() {
        if (battleBoxConfig == null) {
            throw new IllegalStateException("BattleBoxConfig accessed before plugin enable.");
        }
        return battleBoxConfig;
    }

    public @NotNull StorageManager getStorageManager() {
        if (storageManager == null) {
            throw new IllegalStateException("StorageManager accessed before plugin enable.");
        }
        return storageManager;
    }

    public @NotNull StatsRepository getStatsRepository() {
        return getStorageManager().getRepository();
    }

    public @NotNull ArenaManager getArenaManager() {
        if (arenaManager == null) {
            throw new IllegalStateException("ArenaManager accessed before plugin enable.");
        }
        return arenaManager;
    }

    public @NotNull WorldImportManager getWorldImportManager() {
        if (worldImportManager == null) {
            throw new IllegalStateException("WorldImportManager accessed before plugin enable.");
        }
        return worldImportManager;
    }

    public @NotNull ArenaResetStrategy getArenaResetStrategy() {
        if (arenaResetStrategy == null) {
            throw new IllegalStateException("ArenaResetStrategy accessed before plugin enable.");
        }
        return arenaResetStrategy;
    }

    public @NotNull SetupSessionManager getSetupSessionManager() {
        if (setupSessionManager == null) {
            throw new IllegalStateException("SetupSessionManager accessed before plugin enable.");
        }
        return setupSessionManager;
    }

    public @NotNull CustomItemRegistry getCustomItemRegistry() {
        if (customItemRegistry == null) {
            throw new IllegalStateException("CustomItemRegistry accessed before plugin enable.");
        }
        return customItemRegistry;
    }

    public @NotNull CustomItemFactory getCustomItemFactory() {
        if (customItemFactory == null) {
            throw new IllegalStateException("CustomItemFactory accessed before plugin enable.");
        }
        return customItemFactory;
    }

    public @NotNull TimedOrbManager getTimedOrbManager() {
        if (timedOrbManager == null) {
            throw new IllegalStateException("TimedOrbManager accessed before plugin enable.");
        }
        return timedOrbManager;
    }

    public @NotNull KitManager getKitManager() {
        if (kitManager == null) {
            throw new IllegalStateException("KitManager accessed before plugin enable.");
        }
        return kitManager;
    }

    public @NotNull KitLoadoutApplier getKitLoadoutApplier() {
        if (kitLoadoutApplier == null) {
            throw new IllegalStateException("KitLoadoutApplier accessed before plugin enable.");
        }
        return kitLoadoutApplier;
    }

    public @NotNull MatchManager getMatchManager() {
        if (matchManager == null) {
            throw new IllegalStateException("MatchManager accessed before plugin enable.");
        }
        return matchManager;
    }

    public @NotNull BattleBoxAPI getBattleBoxAPI() {
        if (api == null) {
            throw new IllegalStateException("BattleBoxAPI accessed before plugin enable.");
        }
        return api;
    }

    public @NotNull ErrorLogger getErrorLogger() {
        if (errorLogger == null) {
            return ErrorLogger.global();
        }
        return errorLogger;
    }
}
