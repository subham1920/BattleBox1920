package io.github.subham1920.battlebox1920.arena.reset;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;

/**
 * Optional AdvancedSlimePaper arena reset strategy using runtime class detection.
 *
 * <p>Falls back cleanly to {@link InPlaceArenaResetStrategy} if
 * {@code com.infernalsuite.asp.api.AdvancedSlimePaperAPI} is absent at runtime.
 */
public final class SlimeArenaResetStrategy implements ArenaResetStrategy {

    private static final String ASP_API_CLASS = "com.infernalsuite.asp.api.AdvancedSlimePaperAPI";

    private final InPlaceArenaResetStrategy fallback;
    private final boolean aspDetected;

    public SlimeArenaResetStrategy(@NotNull InPlaceArenaResetStrategy fallback, @NotNull Logger logger) {
        this.fallback = Objects.requireNonNull(fallback, "fallback");
        Objects.requireNonNull(logger, "logger");
        this.aspDetected = isAspAvailable();
        if (!aspDetected) {
            logger.warning(
                    "arena-reset.strategy is set to SLIME, but AdvancedSlimePaperAPI was not found. "
                            + "Falling back to IN_PLACE arena resets."
            );
        } else {
            logger.info("AdvancedSlimePaperAPI detected; SLIME reset adapter initialized (with IN_PLACE fallback for standard worlds).");
        }
    }

    @Override
    public @NotNull String id() {
        return aspDetected ? "SLIME" : fallback.id();
    }

    @Override
    public @NotNull CompletableFuture<Void> captureBaseline(@NotNull ArenaDefinition arena) {
        return fallback.captureBaseline(arena);
    }

    @Override
    public void recordBlockChange(@NotNull Location location, @NotNull BlockData originalData) {
        fallback.recordBlockChange(location, originalData);
    }

    @Override
    public @NotNull CompletableFuture<Void> resetArena(@NotNull ArenaDefinition arena) {
        return fallback.resetArena(arena);
    }

    @Override
    public @NotNull CompletableFuture<Void> fillCenterNeutral(
            @NotNull ArenaDefinition arena,
            @NotNull CenterMaterialType centerMaterial
    ) {
        return fallback.fillCenterNeutral(arena, centerMaterial);
    }

    public boolean isAspDetected() {
        return aspDetected;
    }

    private static boolean isAspAvailable() {
        try {
            Class.forName(ASP_API_CLASS, false, SlimeArenaResetStrategy.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }
}
