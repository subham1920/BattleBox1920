package io.github.subham1920.battlebox1920.arena.reset;

import io.github.subham1920.battlebox1920.config.ArenaResetStrategyType;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.logging.Logger;

/**
 * Factory creating the active {@link ArenaResetStrategy} from {@code config.yml}.
 */
public final class ArenaResetStrategyFactory {

    private ArenaResetStrategyFactory() {
    }

    public static @NotNull ArenaResetStrategy create(
            @NotNull ArenaResetStrategyType type,
            @NotNull FoliaScheduler scheduler,
            @NotNull Logger logger
    ) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(scheduler, "scheduler");
        Objects.requireNonNull(logger, "logger");

        InPlaceArenaResetStrategy inPlace = new InPlaceArenaResetStrategy(scheduler, logger);
        return switch (type) {
            case IN_PLACE -> inPlace;
            case SLIME -> new SlimeArenaResetStrategy(inPlace, logger);
        };
    }
}
