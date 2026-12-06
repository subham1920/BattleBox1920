package io.github.subham1920.battlebox1920.api;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;

/**
 * Static singleton accessor for {@link BattleBoxAPI}.
 * Plugins may also obtain {@link BattleBoxAPI} via Bukkit's {@code ServicesManager}.
 */
public final class BattleBoxAPIProvider {

    private static volatile @Nullable BattleBoxAPI instance;

    private BattleBoxAPIProvider() {
    }

    public static @NotNull BattleBoxAPI get() {
        BattleBoxAPI api = instance;
        if (api == null) {
            throw new IllegalStateException("BattleBoxAPI is not initialized yet.");
        }
        return api;
    }

    public static @NotNull Optional<BattleBoxAPI> find() {
        return Optional.ofNullable(instance);
    }

    public static void register(@NotNull BattleBoxAPI api) {
        instance = Objects.requireNonNull(api, "api");
    }

    public static void unregister() {
        instance = null;
    }
}
