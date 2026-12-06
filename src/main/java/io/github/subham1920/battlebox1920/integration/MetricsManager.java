package io.github.subham1920.battlebox1920.integration;

import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.core.PlatformSupport;
import org.bstats.bukkit.Metrics;
import org.bstats.charts.SimplePie;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Manages bStats metrics and custom {@link SimplePie} charts for BattleBox1920.
 */
public final class MetricsManager {

    /**
     * TODO: replace with real bStats plugin ID before publishing.
     * Metrics remain disabled while this placeholder is {@code <= 0}.
     */
    public static final int BSTATS_PLUGIN_ID = 0;

    private final JavaPlugin plugin;
    private final Supplier<BattleBoxConfig> configSupplier;
    private @Nullable Metrics metrics;

    public MetricsManager(
            @NotNull JavaPlugin plugin,
            @NotNull Supplier<BattleBoxConfig> configSupplier
    ) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.configSupplier = Objects.requireNonNull(configSupplier, "configSupplier");
    }

    public void start() {
        BattleBoxConfig config = configSupplier.get();
        if (!config.bstatsEnabled() || BSTATS_PLUGIN_ID <= 0) {
            return;
        }
        Metrics instance = new Metrics(plugin, BSTATS_PLUGIN_ID);
        instance.addCustomChart(new SimplePie("server_mode", () -> configSupplier.get().serverMode().name()));
        instance.addCustomChart(new SimplePie("game_mode", () -> configSupplier.get().gameMode().name()));
        instance.addCustomChart(new SimplePie("storage_type", () -> configSupplier.get().storage().type().name()));
        instance.addCustomChart(new SimplePie("arena_reset_strategy", () -> configSupplier.get().arenaReset().strategy().name()));
        instance.addCustomChart(new SimplePie("folia_detected", () -> String.valueOf(PlatformSupport.isFolia())));
        this.metrics = instance;
    }

    public void shutdown() {
        if (metrics != null) {
            metrics.shutdown();
            metrics = null;
        }
    }
}
