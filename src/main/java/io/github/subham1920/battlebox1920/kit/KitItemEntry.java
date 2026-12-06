package io.github.subham1920.battlebox1920.kit;

import org.bukkit.Material;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Single item entry in a {@link KitDefinition}, referencing either a vanilla {@link Material}
 * or a registered custom item ID.
 */
public record KitItemEntry(
        @Nullable Material material,
        @Nullable String customItemId,
        int amount,
        @Nullable String displayName,
        @NotNull Map<String, Integer> enchantments
) {
    public KitItemEntry {
        if (material == null && (customItemId == null || customItemId.isBlank())) {
            throw new IllegalArgumentException("KitItemEntry requires either material or customItemId");
        }
        amount = Math.clamp(amount, 1, 64);
        Objects.requireNonNull(enchantments, "enchantments");
        enchantments = Collections.unmodifiableMap(new LinkedHashMap<>(enchantments));
    }

    public boolean isCustomItem() {
        return customItemId != null && !customItemId.isBlank();
    }
}
