package io.github.subham1920.battlebox1920.item;

import org.bukkit.Color;
import org.bukkit.Material;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Immutable definition of a Battle Box custom vanilla item (Spark, Orb, or Timed Orb).
 */
public record CustomItemDefinition(
        @NotNull String id,
        @NotNull CustomItemType type,
        @NotNull Material material,
        @NotNull String displayName,
        @NotNull String description,
        @NotNull ItemEffectKind effectKind,
        @Nullable String effectKey,
        int amplifier,
        int durationTicks,
        double directAmount,
        double radius,
        int fuseTicks,
        @NotNull TargetFilter targetFilter,
        boolean offensiveLeftClick,
        @NotNull Color particleColor
) {
    public CustomItemDefinition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(material, "material");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(effectKind, "effectKind");
        Objects.requireNonNull(targetFilter, "targetFilter");
        Objects.requireNonNull(particleColor, "particleColor");
    }

    public boolean isInstant() {
        return type == CustomItemType.SPARK;
    }

    public boolean isProjectile() {
        return type == CustomItemType.ORB || type == CustomItemType.TIMED_ORB;
    }
}
