package io.github.subham1920.battlebox1920.kit;

import io.github.subham1920.battlebox1920.core.ErrorLogger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Manages loaded {@link KitDefinition}s and {@link BaseLoadoutConfig} from {@code kits.yml}.
 */
public final class KitManager {

    private final KitRepository repository;
    private final Path kitsFile;
    private final Supplier<@Nullable InputStream> defaultStreamSupplier;
    private final @Nullable Logger logger;

    private volatile KitRepository.LoadedKits loaded = new KitRepository.LoadedKits(BaseLoadoutConfig.defaults(), Map.of());

    public KitManager(
            @NotNull KitRepository repository,
            @NotNull Path kitsFile,
            @NotNull Supplier<@Nullable InputStream> defaultStreamSupplier,
            @Nullable Logger logger
    ) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.kitsFile = Objects.requireNonNull(kitsFile, "kitsFile");
        this.defaultStreamSupplier = Objects.requireNonNull(defaultStreamSupplier, "defaultStreamSupplier");
        this.logger = logger;
    }

    public void reload() {
        try (InputStream defaultStream = defaultStreamSupplier.get()) {
            this.loaded = repository.loadFromFile(kitsFile, defaultStream);
        } catch (Exception ex) {
            (logger != null ? new ErrorLogger(logger) : ErrorLogger.global())
                    .log("reloading kits.yml", ex);
        }
        if (logger != null) {
            logger.info("Loaded " + loaded.kits().size() + " kit(s) from kits.yml.");
        }
    }

    public @NotNull BaseLoadoutConfig baseLoadout() {
        return loaded.baseLoadout();
    }

    public @NotNull Collection<KitDefinition> allKits() {
        return loaded.kits().values();
    }

    public @NotNull Optional<KitDefinition> findKit(@Nullable String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(loaded.kits().get(id.trim().toLowerCase()));
    }

    public @NotNull Optional<KitDefinition> defaultKit() {
        return loaded.kits().values().stream().findFirst();
    }
}
