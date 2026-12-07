package io.github.subham1920.battlebox1920.core;

import io.papermc.paper.ServerBuildInfo;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.jetbrains.annotations.NotNull;

/**
 * Runtime platform detection helpers for Paper, Purpur, and Folia.
 */
public final class PlatformSupport {

    private static final Key FOLIA_BRAND_KEY = Key.key("papermc", "folia");

    private PlatformSupport() {
    }

    /**
     * Checks whether the running server is Folia or brand-compatible with Folia's
     * regionized multithreading scheduler model.
     *
     * @return {@code true} if running on a Folia-compatible server brand
     */
    public static boolean isFoliaCompatible() {
        return Bukkit.getServer() != null
                && ServerBuildInfo.buildInfo().isBrandCompatible(FOLIA_BRAND_KEY);
    }

    /**
     * Alias for {@link #isFoliaCompatible()}.
     */
    public static boolean isFolia() {
        return isFoliaCompatible();
    }

    /**
     * Returns the human-readable server brand name reported by Paper's {@link ServerBuildInfo}.
     *
     * @return server brand name
     */
    public static @NotNull String serverBrandName() {
        return ServerBuildInfo.buildInfo().brandName();
    }

    /**
     * Returns the Minecraft version string reported by {@link ServerBuildInfo}.
     *
     * @return Minecraft version id (e.g. {@code 26.1.1})
     */
    public static @NotNull String minecraftVersionId() {
        return ServerBuildInfo.buildInfo().minecraftVersionId();
    }
}
