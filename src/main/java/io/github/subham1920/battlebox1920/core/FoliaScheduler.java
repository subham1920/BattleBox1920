package io.github.subham1920.battlebox1920.core;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Folia-safe scheduler facade wrapping Paper's {@code GlobalRegionScheduler},
 * {@code RegionScheduler}, {@code EntityScheduler}, and {@code AsyncScheduler}.
 *
 * <p>Legacy {@code Bukkit.getScheduler()} is strictly forbidden across the codebase.
 */
public final class FoliaScheduler {

    private final Plugin plugin;

    public FoliaScheduler(@NotNull Plugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    public boolean isPluginEnabled() {
        return plugin.isEnabled();
    }

    // --- Global region ---

    public @NotNull ScheduledTask runGlobal(@NotNull Runnable task) {
        Objects.requireNonNull(task, "task");
        return plugin.getServer().getGlobalRegionScheduler().run(plugin, ignored -> task.run());
    }

    public @NotNull ScheduledTask runGlobalDelayed(@NotNull Runnable task, long delayTicks) {
        Objects.requireNonNull(task, "task");
        long safeDelay = Math.max(1L, delayTicks);
        return plugin.getServer().getGlobalRegionScheduler().runDelayed(plugin, ignored -> task.run(), safeDelay);
    }

    public @NotNull ScheduledTask runGlobalTimer(
            @NotNull Consumer<ScheduledTask> task,
            long initialDelayTicks,
            long periodTicks
    ) {
        Objects.requireNonNull(task, "task");
        long safeDelay = Math.max(1L, initialDelayTicks);
        long safePeriod = Math.max(1L, periodTicks);
        return plugin.getServer().getGlobalRegionScheduler().runAtFixedRate(plugin, task, safeDelay, safePeriod);
    }

    // --- Region (location / chunk) ---

    public @NotNull ScheduledTask runAtLocation(@NotNull Location location, @NotNull Runnable task) {
        Objects.requireNonNull(location, "location");
        Objects.requireNonNull(task, "task");
        return plugin.getServer().getRegionScheduler().run(plugin, location, ignored -> task.run());
    }

    public @NotNull ScheduledTask runAtLocationDelayed(
            @NotNull Location location,
            @NotNull Runnable task,
            long delayTicks
    ) {
        Objects.requireNonNull(location, "location");
        Objects.requireNonNull(task, "task");
        long safeDelay = Math.max(1L, delayTicks);
        return plugin.getServer().getRegionScheduler().runDelayed(plugin, location, ignored -> task.run(), safeDelay);
    }

    public @NotNull ScheduledTask runAtChunk(
            @NotNull World world,
            int chunkX,
            int chunkZ,
            @NotNull Runnable task
    ) {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(task, "task");
        return plugin.getServer().getRegionScheduler().run(plugin, world, chunkX, chunkZ, ignored -> task.run());
    }

    public @NotNull ScheduledTask runAtLocationTimer(
            @NotNull Location location,
            @NotNull Consumer<ScheduledTask> task,
            long initialDelayTicks,
            long periodTicks
    ) {
        Objects.requireNonNull(location, "location");
        Objects.requireNonNull(task, "task");
        long safeDelay = Math.max(1L, initialDelayTicks);
        long safePeriod = Math.max(1L, periodTicks);
        return plugin.getServer().getRegionScheduler().runAtFixedRate(plugin, location, task, safeDelay, safePeriod);
    }

    // --- Entity ---

    public @Nullable ScheduledTask runForEntity(
            @NotNull Entity entity,
            @NotNull Runnable task,
            @Nullable Runnable retiredCallback
    ) {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(task, "task");
        return entity.getScheduler().run(plugin, ignored -> task.run(), retiredCallback);
    }

    public @Nullable ScheduledTask runForEntityDelayed(
            @NotNull Entity entity,
            @NotNull Runnable task,
            @Nullable Runnable retiredCallback,
            long delayTicks
    ) {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(task, "task");
        long safeDelay = Math.max(1L, delayTicks);
        return entity.getScheduler().runDelayed(plugin, ignored -> task.run(), retiredCallback, safeDelay);
    }

    public @Nullable ScheduledTask runForEntityTimer(
            @NotNull Entity entity,
            @NotNull Consumer<ScheduledTask> task,
            @Nullable Runnable retiredCallback,
            long initialDelayTicks,
            long periodTicks
    ) {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(task, "task");
        long safeDelay = Math.max(1L, initialDelayTicks);
        long safePeriod = Math.max(1L, periodTicks);
        return entity.getScheduler().runAtFixedRate(plugin, task, retiredCallback, safeDelay, safePeriod);
    }

    // --- Async ---

    public @NotNull ScheduledTask runAsync(@NotNull Runnable task) {
        Objects.requireNonNull(task, "task");
        return plugin.getServer().getAsyncScheduler().runNow(plugin, ignored -> task.run());
    }

    public @NotNull ScheduledTask runAsyncDelayed(@NotNull Runnable task, long delay, @NotNull TimeUnit unit) {
        Objects.requireNonNull(task, "task");
        Objects.requireNonNull(unit, "unit");
        return plugin.getServer().getAsyncScheduler().runDelayed(plugin, ignored -> task.run(), Math.max(0L, delay), unit);
    }

    public @NotNull ScheduledTask runAsyncTimer(
            @NotNull Consumer<ScheduledTask> task,
            long initialDelay,
            long period,
            @NotNull TimeUnit unit
    ) {
        Objects.requireNonNull(task, "task");
        Objects.requireNonNull(unit, "unit");
        return plugin.getServer().getAsyncScheduler().runAtFixedRate(
                plugin,
                task,
                Math.max(0L, initialDelay),
                Math.max(1L, period),
                unit
        );
    }

    /**
     * Cancels all scheduled tasks owned by this plugin across global, region, and async schedulers.
     */
    public void cancelAll() {
        plugin.getServer().getGlobalRegionScheduler().cancelTasks(plugin);
        plugin.getServer().getAsyncScheduler().cancelTasks(plugin);
    }
}
