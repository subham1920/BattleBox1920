package io.github.subham1920.battlebox1920.kit;

import io.github.subham1920.battlebox1920.core.ErrorLogger;
import io.github.subham1920.battlebox1920.item.CustomItemRegistry;
import org.bukkit.Material;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Logger;

/**
 * Parses {@code kits.yml} into {@link BaseLoadoutConfig} and {@link KitDefinition}s.
 */
public final class KitRepository {

    public record LoadedKits(
            @NotNull BaseLoadoutConfig baseLoadout,
            @NotNull Map<String, KitDefinition> kits
    ) {
        public LoadedKits {
            Objects.requireNonNull(baseLoadout, "baseLoadout");
            kits = Collections.unmodifiableMap(new LinkedHashMap<>(Objects.requireNonNull(kits, "kits")));
        }
    }

    private final CustomItemRegistry customItemRegistry;
    private final @Nullable Logger logger;

    public KitRepository(@NotNull CustomItemRegistry customItemRegistry, @Nullable Logger logger) {
        this.customItemRegistry = Objects.requireNonNull(customItemRegistry, "customItemRegistry");
        this.logger = logger;
    }

    public @NotNull LoadedKits loadFromFile(@NotNull Path kitsFile, @Nullable InputStream defaultSupplier) {
        Objects.requireNonNull(kitsFile, "kitsFile");
        if (!Files.exists(kitsFile) && defaultSupplier != null) {
            try {
                Files.createDirectories(kitsFile.getParent());
                Files.copy(defaultSupplier, kitsFile);
            } catch (IOException ex) {
                (logger != null ? new ErrorLogger(logger) : ErrorLogger.global())
                        .log("saving default kits.yml", ex);
            }
        }
        if (Files.exists(kitsFile)) {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(kitsFile.toFile());
            return load(yaml);
        }
        return new LoadedKits(BaseLoadoutConfig.defaults(), Map.of());
    }

    public @NotNull LoadedKits load(@NotNull InputStream stream) {
        Objects.requireNonNull(stream, "stream");
        try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return load(YamlConfiguration.loadConfiguration(reader));
        } catch (IOException ex) {
            (logger != null ? new ErrorLogger(logger) : ErrorLogger.global())
                    .log("reading kits stream", ex);
            return new LoadedKits(BaseLoadoutConfig.defaults(), Map.of());
        }
    }

    public @NotNull LoadedKits load(@NotNull ConfigurationSection root) {
        Objects.requireNonNull(root, "root");
        BaseLoadoutConfig baseLoadout = parseBaseLoadout(root.getConfigurationSection("base-loadout"));
        Map<String, KitDefinition> kits = new LinkedHashMap<>();

        ConfigurationSection kitsSection = root.getConfigurationSection("kits");
        if (kitsSection != null) {
            for (String rawId : kitsSection.getKeys(false)) {
                ConfigurationSection kitSec = kitsSection.getConfigurationSection(rawId);
                if (kitSec == null) {
                    continue;
                }
                String id = rawId.trim().toLowerCase(Locale.ROOT);
                String displayName = kitSec.getString("display-name", id);
                String description = kitSec.getString("description", "");
                Material icon = parseMaterial(kitSec.getString("icon"), Material.CHEST, "kits." + id + ".icon");
                List<KitItemEntry> items = parseItems(id, kitSec.getMapList("items"));
                kits.put(id, new KitDefinition(id, displayName, description, icon, items));
            }
        }

        return new LoadedKits(baseLoadout, kits);
    }

    private @NotNull BaseLoadoutConfig parseBaseLoadout(@Nullable ConfigurationSection section) {
        BaseLoadoutConfig defaults = BaseLoadoutConfig.defaults();
        if (section == null) {
            return defaults;
        }
        Material melee = parseMaterial(section.getString("melee-weapon"), defaults.meleeWeapon(), "base-loadout.melee-weapon");
        int blocks = Math.clamp(section.getInt("center-blocks-amount", defaults.centerBlocksAmount()), 1, 64);
        int eff = Math.clamp(section.getInt("tool-efficiency-level", defaults.toolEfficiencyLevel()), 0, 10);
        boolean unbreakable = section.getBoolean("unbreakable", defaults.unbreakable());
        return new BaseLoadoutConfig(melee, blocks, eff, unbreakable);
    }

    private @NotNull List<KitItemEntry> parseItems(@NotNull String kitId, @NotNull List<Map<?, ?>> rawList) {
        List<KitItemEntry> entries = new ArrayList<>();
        for (Map<?, ?> raw : rawList) {
            String customItem = raw.get("custom-item") != null ? String.valueOf(raw.get("custom-item")).trim() : null;
            String rawMat = raw.get("material") != null ? String.valueOf(raw.get("material")).trim() : null;
            int amount = parseInt(raw.get("amount"), 1);
            String displayName = raw.get("display-name") != null ? String.valueOf(raw.get("display-name")) : null;

            Map<String, Integer> enchants = new LinkedHashMap<>();
            Object rawEnchants = raw.get("enchantments");
            if (rawEnchants instanceof Map<?, ?> enchantMap) {
                for (Map.Entry<?, ?> entry : enchantMap.entrySet()) {
                    String key = String.valueOf(entry.getKey()).trim().toLowerCase(Locale.ROOT);
                    int level = Math.max(1, parseInt(entry.getValue(), 1));
                    enchants.put(key, level);
                }
            }

            if (customItem != null && !customItem.isBlank()) {
                String normalizedCustom = customItem.toUpperCase(Locale.ROOT);
                if (customItemRegistry.find(normalizedCustom).isEmpty()) {
                    if (logger != null) {
                        logger.warning("Kit '" + kitId + "' references unknown custom-item '" + normalizedCustom + "'; skipping entry.");
                    }
                    continue;
                }
                entries.add(new KitItemEntry(null, normalizedCustom, amount, displayName, enchants));
                continue;
            }

            if (rawMat != null && !rawMat.isBlank()) {
                Material mat = Material.matchMaterial(rawMat.toUpperCase(Locale.ROOT));
                if (mat == null) {
                    if (logger != null) {
                        logger.warning("Kit '" + kitId + "' references unknown material '" + rawMat + "'; skipping entry.");
                    }
                    continue;
                }
                entries.add(new KitItemEntry(mat, null, amount, displayName, enchants));
            }
        }
        return entries;
    }

    private @NotNull Material parseMaterial(@Nullable String raw, @NotNull Material fallback, @NotNull String path) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        Material matched = Material.matchMaterial(raw.trim().toUpperCase(Locale.ROOT));
        if (matched == null) {
            if (logger != null) {
                logger.warning("Unknown material '" + raw + "' at '" + path + "'; using " + fallback.name());
            }
            return fallback;
        }
        return matched;
    }

    private static int parseInt(@Nullable Object value, int fallback) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String str) {
            try {
                return Integer.parseInt(str.trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }
}
