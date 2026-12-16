package io.github.subham1920.battlebox1920.item;

import io.github.subham1920.battlebox1920.core.ErrorLogger;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Tracks and ticks active Timed Orbs in a Folia-safe manner, ensuring clean cancellation
 * and marker removal on round end or plugin disable.
 */
public final class TimedOrbManager {

    private static final String GLOBAL_ARENA_KEY = "__global__";
    private static final int TICK_PERIOD = 2;

    private final @Nullable FoliaScheduler scheduler;
    private final ConcurrentHashMap<String, Set<ActiveTimedOrb>> activeByArena = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicLong> arenaEpochs = new ConcurrentHashMap<>();

    public TimedOrbManager() {
        this.scheduler = null;
    }

    public TimedOrbManager(@NotNull FoliaScheduler scheduler) {
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
    }

    public void spawnTimedOrb(
            @NotNull CustomItemDefinition def,
            @NotNull Location impactLocation,
            @Nullable UUID throwerUuid,
            @Nullable String arenaId,
            @NotNull CombatContext combatContext
    ) {
        spawnTimedOrb(def, impactLocation, null, throwerUuid, arenaId, combatContext);
    }

    public void spawnTimedOrb(
            @NotNull CustomItemDefinition def,
            @NotNull Location impactLocation,
            @Nullable BlockFace hitFace,
            @Nullable UUID throwerUuid,
            @Nullable String arenaId,
            @NotNull CombatContext combatContext
    ) {
        Objects.requireNonNull(def, "def");
        Objects.requireNonNull(impactLocation, "impactLocation");
        Objects.requireNonNull(combatContext, "combatContext");

        World world = impactLocation.getWorld();
        if (world == null || scheduler == null) {
            return;
        }

        Location anchor = computeAnchoredLocation(impactLocation, hitFace);
        String key = (arenaId == null || arenaId.isBlank()) ? GLOBAL_ARENA_KEY : arenaId;
        long expectedEpoch = epochFor(key).get();
        int fuseTicks = Math.max(TICK_PERIOD, def.fuseTicks());

        scheduler.runAtLocation(anchor, () -> {
            if (epochFor(key).get() != expectedEpoch) {
                return;
            }
            ItemDisplay marker = world.spawn(anchor.clone().add(0, 0.35, 0), ItemDisplay.class, display -> {
                display.setItemStack(new ItemStack(def.material()));
                display.setBillboard(Display.Billboard.CENTER);
                display.setGlowing(true);
                display.setGlowColorOverride(def.particleColor());
                display.setPersistent(false);
            });
            if (def.effectKind() == ItemEffectKind.EXPLOSIVE_BLAST) {
                world.playSound(anchor, Sound.ENTITY_TNT_PRIMED, 1.0f, 1.1f);
            }

            ActiveTimedOrb entry = new ActiveTimedOrb(key, anchor, marker);
            activeByArena.computeIfAbsent(key, ignored -> ConcurrentHashMap.newKeySet()).add(entry);

            AtomicInteger elapsedTicks = new AtomicInteger(0);
            ScheduledTask task = scheduler.runAtLocationTimer(anchor, scheduledTask -> {
                try {
                    if (!shouldExecuteTick(key, expectedEpoch, arenaId, combatContext) || !marker.isValid()) {
                        cleanupEntry(entry);
                        scheduledTask.cancel();
                        return;
                    }

                    int elapsed = elapsedTicks.addAndGet(TICK_PERIOD);
                    double progress = Math.min(1.0, (double) elapsed / fuseTicks);
                    renderTickVisuals(def, anchor, progress);

                    if (elapsed >= fuseTicks) {
                        try {
                            if (shouldExecuteTick(key, expectedEpoch, arenaId, combatContext)) {
                                ItemEffectExecutor.triggerAreaOfEffect(def, anchor, throwerUuid, marker, combatContext);
                            }
                        } finally {
                            cleanupEntry(entry);
                            scheduledTask.cancel();
                        }
                    }
                } catch (Throwable t) {
                    ErrorLogger.global().log("ticking TimedOrb " + def.id() + " in " + key, t);
                    cleanupEntry(entry);
                    scheduledTask.cancel();
                }
            }, 1L, TICK_PERIOD);

            entry.setTask(task);
        });
    }

    /**
     * Offsets the impact point along {@code hitFace} so visuals and markers do not clip into blocks.
     */
    public static @NotNull Location computeAnchoredLocation(
            @NotNull Location impactLocation,
            @Nullable BlockFace hitFace
    ) {
        Location anchor = impactLocation.clone();
        if (hitFace != null) {
            anchor.add(hitFace.getDirection().multiply(0.25));
        }
        return anchor;
    }

    public void cancelAllForArena(@NotNull String arenaId) {
        Objects.requireNonNull(arenaId, "arenaId");
        epochFor(arenaId).incrementAndGet();
        Set<ActiveTimedOrb> set = activeByArena.remove(arenaId);
        if (set == null) {
            return;
        }
        for (ActiveTimedOrb entry : set) {
            entry.cancelTaskOnly();
            if (scheduler != null) {
                scheduler.runAtLocation(entry.anchor, entry::removeMarker);
            } else {
                entry.removeMarker();
            }
        }
    }

    public void cancelAll() {
        for (AtomicLong epoch : arenaEpochs.values()) {
            epoch.incrementAndGet();
        }
        for (String key : Set.copyOf(activeByArena.keySet())) {
            Set<ActiveTimedOrb> set = activeByArena.remove(key);
            if (set == null) {
                continue;
            }
            for (ActiveTimedOrb entry : set) {
                try {
                    entry.cancelTaskOnly();
                    entry.removeMarker();
                } catch (Throwable ignored) {
                    // During Folia/Paper disable, entities may already be torn down.
                }
            }
        }
    }

    private @NotNull AtomicLong epochFor(@NotNull String key) {
        return arenaEpochs.computeIfAbsent(key, ignored -> new AtomicLong(0L));
    }

    /**
     * Checks both epoch continuity (invalidated on round/match end) and combat phase state
     * so Timed Orbs scheduled right before round end cannot detonate afterward.
     */
    public boolean shouldExecuteTick(
            @NotNull String arenaKey,
            long expectedEpoch,
            @Nullable String arenaId,
            @NotNull CombatContext combatContext
    ) {
        if (epochFor(arenaKey).get() != expectedEpoch) {
            return false;
        }
        return arenaId == null || combatContext.isArenaCombatActive(arenaId);
    }

    public long currentEpoch(@NotNull String arenaId) {
        return epochFor(arenaId == null || arenaId.isBlank() ? GLOBAL_ARENA_KEY : arenaId).get();
    }

    private void cleanupEntry(@NotNull ActiveTimedOrb entry) {
        Set<ActiveTimedOrb> set = activeByArena.get(entry.arenaKey);
        if (set != null) {
            set.remove(entry);
        }
        entry.removeMarker();
    }

    private static void renderTickVisuals(
            @NotNull CustomItemDefinition def,
            @NotNull Location center,
            double progress
    ) {
        World world = center.getWorld();
        if (world == null) {
            return;
        }
        float pitch = (float) (0.85 + (progress * 1.15));
        world.playSound(center, Sound.BLOCK_NOTE_BLOCK_HAT, 0.85f, pitch);
        if (def.effectKind() == ItemEffectKind.EXPLOSIVE_BLAST) {
            world.spawnParticle(Particle.SMOKE, center.getX(), center.getY() + 0.65, center.getZ(), 4, 0.1, 0.12, 0.1, 0.02);
        }

        double currentRadius = Math.max(0.4, def.radius() * progress);
        Particle.DustOptions dust = new Particle.DustOptions(def.particleColor(), 1.0f);
        int points = 20;
        for (int i = 0; i < points; i++) {
            double angle = (2.0 * Math.PI * i) / points;
            double x = center.getX() + Math.cos(angle) * currentRadius;
            double z = center.getZ() + Math.sin(angle) * currentRadius;
            world.spawnParticle(Particle.DUST, x, center.getY() + 0.12, z, 1, 0, 0, 0, 0, dust);
        }
    }

    private static final class ActiveTimedOrb {
        private final String arenaKey;
        private final Location anchor;
        private final ItemDisplay marker;
        private volatile @Nullable ScheduledTask task;

        private ActiveTimedOrb(
                @NotNull String arenaKey,
                @NotNull Location anchor,
                @NotNull ItemDisplay marker
        ) {
            this.arenaKey = arenaKey;
            this.anchor = anchor;
            this.marker = marker;
        }

        private void setTask(@NotNull ScheduledTask task) {
            this.task = task;
        }

        private void cancelTaskOnly() {
            if (task != null) {
                task.cancel();
                task = null;
            }
        }

        private void removeMarker() {
            if (marker.isValid()) {
                marker.remove();
            }
        }
    }
}
