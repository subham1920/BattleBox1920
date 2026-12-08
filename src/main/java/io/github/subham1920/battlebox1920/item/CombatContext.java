package io.github.subham1920.battlebox1920.item;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * Team/arena lookup abstraction decoupling custom item combat logic from the match engine.
 */
public interface CombatContext {

    CombatContext DEFAULT = new CombatContext() {
        @Override
        public boolean areTeammates(@NotNull UUID first, @NotNull UUID second) {
            return first.equals(second);
        }

        @Override
        public @Nullable String activeArenaId(@NotNull Location location) {
            return null;
        }
    };

    boolean areTeammates(@NotNull UUID first, @NotNull UUID second);

    @Nullable String activeArenaId(@NotNull Location location);

    default boolean isSpectating(@NotNull UUID playerUuid) {
        return false;
    }

    /**
     * Returns {@code true} if projectile/TimedOrb effects belonging to {@code arenaId} are allowed
     * to trigger right now (always {@code true} outside running matches, and only during
     * {@code ACTIVE} when inside a live match).
     */
    default boolean isArenaCombatActive(@Nullable String arenaId) {
        return true;
    }

    default boolean canUseCustomItems(@NotNull Player player) {
        Objects.requireNonNull(player, "player");
        return player.getGameMode() != GameMode.SPECTATOR && !isSpectating(player.getUniqueId());
    }

    default void recordDamage(@NotNull UUID targetUuid, @Nullable UUID attackerUuid) {
    }

    default boolean canAffect(@Nullable UUID sourceUuid, @NotNull Entity target, @NotNull TargetFilter filter) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(filter, "filter");
        if (target instanceof Player player && isSpectating(player.getUniqueId())) {
            return false;
        }
        return evaluateTargetFilter(sourceUuid, target.getUniqueId(), target instanceof Player, filter, this);
    }

    static boolean evaluateTargetFilter(
            @Nullable UUID sourceUuid,
            @NotNull UUID targetUuid,
            boolean targetIsPlayer,
            @NotNull TargetFilter filter,
            @NotNull CombatContext context
    ) {
        Objects.requireNonNull(targetUuid, "targetUuid");
        Objects.requireNonNull(filter, "filter");
        Objects.requireNonNull(context, "context");
        return switch (filter) {
            case ALL -> true;
            case ALLIES_ONLY -> {
                if (sourceUuid == null || !targetIsPlayer) {
                    yield false;
                }
                yield sourceUuid.equals(targetUuid) || context.areTeammates(sourceUuid, targetUuid);
            }
            case ENEMIES_ONLY -> {
                if (sourceUuid == null) {
                    yield true;
                }
                if (sourceUuid.equals(targetUuid)) {
                    yield false;
                }
                if (targetIsPlayer) {
                    yield !context.areTeammates(sourceUuid, targetUuid);
                }
                yield true;
            }
        };
    }
}
