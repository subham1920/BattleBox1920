package io.github.subham1920.battlebox1920.integration;

import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * Isolated soft-dependency helper for applying PlaceholderAPI placeholders to UI strings
 * without triggering classloading errors when PlaceholderAPI is absent.
 */
public final class OptionalPlaceholderApiBridge {

    private OptionalPlaceholderApiBridge() {
    }

    public static @NotNull String applyPlaceholders(@NotNull Player player, @NotNull String text) {
        if (text.isEmpty() || !text.contains("%")) {
            return text;
        }
        if (!Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            return text;
        }
        return PlaceholderAPI.setPlaceholders(player, text);
    }
}
