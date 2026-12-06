package io.github.subham1920.battlebox1920.kit;

import org.bukkit.Material;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

/**
 * Shared base loadout settings applied to all players alongside their chosen kit.
 */
public record BaseLoadoutConfig(
        @NotNull Material meleeWeapon,
        int centerBlocksAmount,
        int toolEfficiencyLevel,
        boolean unbreakable
) {
    public BaseLoadoutConfig {
        Objects.requireNonNull(meleeWeapon, "meleeWeapon");
    }

    public static @NotNull BaseLoadoutConfig defaults() {
        return new BaseLoadoutConfig(Material.STONE_SWORD, 64, 2, true);
    }
}
