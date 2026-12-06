package io.github.subham1920.battlebox1920;

import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.config.ConfigLoader;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.core.PlatformSupport;
import io.github.subham1920.battlebox1920.storage.StatsRepository;
import io.github.subham1920.battlebox1920.storage.StorageManager;
import org.bstats.bukkit.Metrics;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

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
    private @Nullable Metrics metrics;

    @Override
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

    private void initMetrics() {
        if (!battleBoxConfig.bstatsEnabled() || BSTATS_PLUGIN_ID <= 0) {
            return;
        }
        this.metrics = new Metrics(this, BSTATS_PLUGIN_ID);
    }
}
