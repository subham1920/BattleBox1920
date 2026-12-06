package io.github.subham1920.battlebox1920.kit;

import org.bukkit.Material;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Objects;

/**
 * Immutable Battle Box kit definition loaded from {@code kits.yml}.
 */
public record KitDefinition(
        @NotNull String id,
        @NotNull String displayName,
        @NotNull String description,
        @NotNull Material icon,
        @NotNull List<KitItemEntry> items
) {
    public KitDefinition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(icon, "icon");
        items = List.copyOf(Objects.requireNonNull(items, "items"));
    }
}
