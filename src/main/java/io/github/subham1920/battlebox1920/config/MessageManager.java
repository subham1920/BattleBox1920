package io.github.subham1920.battlebox1920.config;

import io.github.subham1920.battlebox1920.core.ErrorLogger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Loads, merges defaults for, and formats configurable MiniMessage templates from {@code messages.yml}.
 */
public final class MessageManager {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final String FALLBACK_PREFIX = "<gradient:#ff5555:#ffaa00><bold>BattleBox</bold></gradient> <dark_gray>»</dark_gray> ";

    private static volatile MessageManager globalInstance = loadFromBundledResource();

    private final YamlConfiguration messages;
    private final YamlConfiguration defaults;

    public MessageManager(@NotNull YamlConfiguration messages, @NotNull YamlConfiguration defaults) {
        this.messages = Objects.requireNonNull(messages, "messages");
        this.defaults = Objects.requireNonNull(defaults, "defaults");
    }

    public static void setGlobal(@NotNull MessageManager manager) {
        globalInstance = Objects.requireNonNull(manager, "manager");
    }

    public static @NotNull MessageManager global() {
        return globalInstance;
    }

    /**
     * Loads {@code messages.yml} from disk, creates it from the bundled resource if absent,
     * and automatically appends any missing default keys so upgrades never break templates.
     */
    public static @NotNull MessageManager loadFromFile(
            @NotNull Path targetFile,
            @NotNull Supplier<@Nullable InputStream> defaultStreamSupplier,
            @Nullable Logger logger
    ) {
        Objects.requireNonNull(targetFile, "targetFile");
        Objects.requireNonNull(defaultStreamSupplier, "defaultStreamSupplier");

        YamlConfiguration defaultYaml = loadBundledDefaults(defaultStreamSupplier, logger);

        if (!Files.exists(targetFile)) {
            try (InputStream copyStream = defaultStreamSupplier.get()) {
                if (copyStream != null) {
                    Path parent = targetFile.getParent();
                    if (parent != null) {
                        Files.createDirectories(parent);
                    }
                    Files.copy(copyStream, targetFile);
                }
            } catch (IOException ex) {
                (logger != null ? new ErrorLogger(logger) : ErrorLogger.global())
                        .log("saving default messages.yml", ex);
            }
        }

        if (!Files.exists(targetFile)) {
            return new MessageManager(defaultYaml, defaultYaml);
        }

        YamlConfiguration loaded = new YamlConfiguration();
        try {
            loaded.load(targetFile.toFile());
        } catch (IOException | org.bukkit.configuration.InvalidConfigurationException ex) {
            (logger != null ? new ErrorLogger(logger) : ErrorLogger.global())
                    .log("loading messages.yml (falling back to defaults)", ex);
        }
        boolean addedMissing = mergeMissingDefaults(loaded, defaultYaml);
        if (addedMissing) {
            try {
                loaded.save(targetFile.toFile());
            } catch (IOException ex) {
                (logger != null ? new ErrorLogger(logger) : ErrorLogger.global())
                        .log("saving merged default keys to messages.yml", ex);
            }
        }
        return new MessageManager(loaded, defaultYaml);
    }

    public static @NotNull MessageManager loadFromStream(
            @NotNull InputStream stream,
            @Nullable InputStream defaultStream
    ) {
        YamlConfiguration loaded = loadYaml(stream);
        YamlConfiguration defaults = defaultStream != null ? loadYaml(defaultStream) : loaded;
        mergeMissingDefaults(loaded, defaults);
        return new MessageManager(loaded, defaults);
    }

    public @NotNull String raw(@NotNull String key) {
        Objects.requireNonNull(key, "key");
        String configured = messages.getString(key);
        if (configured != null) {
            return configured;
        }
        String fallback = defaults.getString(key);
        return fallback != null ? fallback : key;
    }

    public @NotNull String prefix() {
        String configured = messages.getString("prefix");
        if (configured != null) {
            return configured;
        }
        String fallback = defaults.getString("prefix");
        return fallback != null ? fallback : FALLBACK_PREFIX;
    }

    public @NotNull Component format(@NotNull String key, TagResolver... resolvers) {
        return MINI_MESSAGE.deserialize(prefix() + raw(key), resolvers);
    }

    public @NotNull Component formatRaw(@NotNull String key, TagResolver... resolvers) {
        return MINI_MESSAGE.deserialize(raw(key), resolvers);
    }

    public @NotNull Component parse(@NotNull String miniMessage, TagResolver... resolvers) {
        return MINI_MESSAGE.deserialize(miniMessage, resolvers);
    }

    public void send(@NotNull CommandSender sender, @NotNull String key, TagResolver... resolvers) {
        sender.sendMessage(format(key, resolvers));
    }

    public void sendRaw(@NotNull CommandSender sender, @NotNull String key, TagResolver... resolvers) {
        sender.sendMessage(formatRaw(key, resolvers));
    }

    public boolean hasKey(@NotNull String key) {
        return messages.contains(key);
    }

    private static boolean mergeMissingDefaults(
            @NotNull ConfigurationSection target,
            @NotNull ConfigurationSection defaults
    ) {
        boolean changed = false;
        for (String key : defaults.getKeys(true)) {
            if (!defaults.isConfigurationSection(key) && !target.contains(key)) {
                target.set(key, defaults.get(key));
                changed = true;
            }
        }
        return changed;
    }

    private static @NotNull MessageManager loadFromBundledResource() {
        try (InputStream stream = MessageManager.class.getClassLoader().getResourceAsStream("messages.yml")) {
            if (stream != null) {
                YamlConfiguration yaml = loadYaml(stream);
                return new MessageManager(yaml, yaml);
            }
        } catch (IOException ignored) {
        }
        YamlConfiguration empty = new YamlConfiguration();
        return new MessageManager(empty, empty);
    }

    private static @NotNull YamlConfiguration loadBundledDefaults(
            @NotNull Supplier<@Nullable InputStream> supplier,
            @Nullable Logger logger
    ) {
        try (InputStream stream = supplier.get()) {
            if (stream != null) {
                return loadYaml(stream);
            }
        } catch (IOException ex) {
            (logger != null ? new ErrorLogger(logger) : ErrorLogger.global())
                    .log("loading bundled default messages.yml", ex);
        }
        return new YamlConfiguration();
    }

    private static @NotNull YamlConfiguration loadYaml(@Nullable InputStream stream) {
        if (stream == null) {
            return new YamlConfiguration();
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            yaml.load(reader);
        } catch (IOException | org.bukkit.configuration.InvalidConfigurationException ex) {
            ErrorLogger.global().log("parsing YAML stream (using empty fallback)", ex);
            return new YamlConfiguration();
        }
        return yaml;
    }
}
