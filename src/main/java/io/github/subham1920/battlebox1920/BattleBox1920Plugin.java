package io.github.subham1920.battlebox1920;

import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.arena.ArenaRepository;
import io.github.subham1920.battlebox1920.arena.reset.ArenaResetStrategy;
import io.github.subham1920.battlebox1920.arena.reset.ArenaResetStrategyFactory;
import io.github.subham1920.battlebox1920.command.BattleBoxCommand;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.config.ConfigLoader;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.core.PlatformSupport;
import io.github.subham1920.battlebox1920.setup.SetupSessionListener;
import io.github.subham1920.battlebox1920.setup.SetupSessionManager;
import io.github.subham1920.battlebox1920.setup.gui.SetupGuiListener;
import io.github.subham1920.battlebox1920.storage.StatsRepository;
import io.github.subham1920.battlebox1920.storage.StorageManager;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bstats.bukkit.Metrics;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Main Paper/Folia plugin entrypoint for BattleBox1920.
 */
public final class BattleBox1920Plugin extends JavaPlugin {

    /**
     * TODO: replace with real bStats plugin ID before release.
     * Metrics stay disabled while this placeholder remains {@code <= 0}.
     */
    private static final int BSTATS_PLUGIN_ID = 0;

    private FoliaScheduler scheduler;
    private BattleBoxConfig battleBoxConfig;
    private StorageManager storageManager;
    private ArenaManager arenaManager;
    private ArenaResetStrategy arenaResetStrategy;
    private SetupSessionManager setupSessionManager;
    private @Nullable Metrics metrics;

    @Override
    @SuppressWarnings("UnstableApiUsage")
    public void onEnable() {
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

        getServer().getPluginManager().registerEvents(new SetupGuiListener(), this);
        getServer().getPluginManager().registerEvents(new SetupSessionListener(setupSessionManager), this);

        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
                event.registrar().register(
                        new BattleBoxCommand(this, arenaManager, setupSessionManager).buildNode(),
                        "BattleBox1920 administrative commands",
                        List.of("battlebox")
                )
        );

        initMetrics();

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
        if (setupSessionManager != null) {
            setupSessionManager.exitAll();
        }
        if (scheduler != null) {
            scheduler.cancelAll();
        }
        if (storageManager != null) {
            storageManager.stop();
        }
        if (metrics != null) {
            metrics.shutdown();
            metrics = null;
        }
        getLogger().info("BattleBox1920 disabled cleanly.");
    }

    /**
     * Reloads {@code config.yml} into the typed {@link BattleBoxConfig} snapshot.
     */
    public void reloadPluginConfig() {
        reloadConfig();
        this.battleBoxConfig = new ConfigLoader(getLogger()).load(getConfig());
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

    private void initMetrics() {
        if (!battleBoxConfig.bstatsEnabled() || BSTATS_PLUGIN_ID <= 0) {
            return;
        }
        this.metrics = new Metrics(this, BSTATS_PLUGIN_ID);
    }
}
