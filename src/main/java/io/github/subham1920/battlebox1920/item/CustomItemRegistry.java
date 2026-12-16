package io.github.subham1920.battlebox1920.item;

import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registry of built-in MCC Island Battle Box vanilla-visual custom items.
 */
public final class CustomItemRegistry {

    private final NamespacedKey itemKey;
    private final NamespacedKey throwerKey;
    private final NamespacedKey arenaKey;
    private final Map<String, CustomItemDefinition> definitions;
    private final Map<String, String> aliases = Map.ofEntries(
            Map.entry("ORB_OF_SPEED", "ORB_SPEED"),
            Map.entry("ORB_OF_LEVITATION", "ORB_HOVERING"),
            Map.entry("ORB_LEVITATION", "ORB_HOVERING"),
            Map.entry("ORB_OF_HARMING", "ORB_HARMING"),
            Map.entry("ORB_OF_HEALING", "ORB_HEALING"),
            Map.entry("ORB_OF_REGEN", "ORB_REGEN"),
            Map.entry("ORB_OF_REGENERATION", "ORB_REGEN"),
            Map.entry("ORB_OF_GLOWING", "ORB_GLOWING"),
            Map.entry("ORB_OF_CLEANSING", "ORB_CLEANSING"),
            Map.entry("TIMED_ORB_OF_HARMING", "TIMED_ORB_HARMING"),
            Map.entry("TIMED_ORB_OF_BLINDNESS", "QUICK_TIMED_ORB_BLINDNESS"),
            Map.entry("TIMED_ORB_BLINDNESS", "QUICK_TIMED_ORB_BLINDNESS"),
            Map.entry("TIMED_ORB_OF_HEALING", "TIMED_ORB_HEALING"),
            Map.entry("TIMED_ORB_OF_REGEN", "TIMED_ORB_REGEN"),
            Map.entry("SPARK_OF_SPEED", "SPARK_SPEED"),
            Map.entry("SPARK_OF_REGEN", "SPARK_REGEN"),
            Map.entry("SPARK_OF_LEVITATION", "SPARK_LEVITATION"),
            Map.entry("SPARK_OF_INVISIBILITY", "SPARK_INVISIBILITY")
    );

    public CustomItemRegistry() {
        this(
                new NamespacedKey("battlebox1920", "custom_item_id"),
                new NamespacedKey("battlebox1920", "thrower_uuid"),
                new NamespacedKey("battlebox1920", "arena_id")
        );
    }

    public CustomItemRegistry(@NotNull Plugin plugin) {
        this(
                new NamespacedKey(Objects.requireNonNull(plugin, "plugin"), "custom_item_id"),
                new NamespacedKey(plugin, "thrower_uuid"),
                new NamespacedKey(plugin, "arena_id")
        );
    }

    private CustomItemRegistry(
            @NotNull NamespacedKey itemKey,
            @NotNull NamespacedKey throwerKey,
            @NotNull NamespacedKey arenaKey
    ) {
        this.itemKey = itemKey;
        this.throwerKey = throwerKey;
        this.arenaKey = arenaKey;

        Map<String, CustomItemDefinition> map = new ConcurrentHashMap<>();
        for (CustomItemDefinition def : builtInItems()) {
            map.put(def.id(), def);
        }
        this.definitions = map;
    }

    /**
     * Registers a custom item definition at runtime (used by {@code BattleBoxAPI}).
     */
    public void register(@NotNull CustomItemDefinition definition) {
        Objects.requireNonNull(definition, "definition");
        definitions.put(definition.id().trim().toUpperCase(Locale.ROOT), definition);
    }

    public @NotNull NamespacedKey itemKey() {
        return itemKey;
    }

    public @NotNull NamespacedKey throwerKey() {
        return throwerKey;
    }

    public @NotNull NamespacedKey arenaKey() {
        return arenaKey;
    }

    public @NotNull Optional<CustomItemDefinition> find(@Nullable String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        String normalized = id.trim().toUpperCase(Locale.ROOT);
        String canonical = aliases.getOrDefault(normalized, normalized);
        return Optional.ofNullable(definitions.get(canonical));
    }

    public @NotNull Collection<CustomItemDefinition> all() {
        return Collections.unmodifiableCollection(definitions.values());
    }

    public @NotNull List<String> ids() {
        return definitions.keySet().stream().sorted().toList();
    }

    public @NotNull Optional<CustomItemDefinition> identify(@Nullable ItemStack stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) {
            return Optional.empty();
        }
        String rawId = stack.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING);
        return find(rawId);
    }

    private static @NotNull List<CustomItemDefinition> builtInItems() {
        return List.of(
                // --- Sparks ---
                new CustomItemDefinition(
                        "SPARK_SPEED",
                        CustomItemType.SPARK,
                        Material.LIGHT_BLUE_DYE,
                        "<aqua><bold>Speed Spark</bold></aqua>",
                        "Grants Speed II to the user.",
                        ItemEffectKind.POTION_EFFECT,
                        "speed",
                        1,
                        48,
                        0.0,
                        0.0,
                        0,
                        TargetFilter.ALLIES_ONLY,
                        false,
                        Color.fromRGB(0x55FFFF)
                ),
                new CustomItemDefinition(
                        "SPARK_REGEN",
                        CustomItemType.SPARK,
                        Material.MAGENTA_DYE,
                        "<light_purple><bold>Regeneration Spark</bold></light_purple>",
                        "Grants Regeneration II to the user.",
                        ItemEffectKind.POTION_EFFECT,
                        "regeneration",
                        1,
                        48,
                        0.0,
                        0.0,
                        0,
                        TargetFilter.ALLIES_ONLY,
                        false,
                        Color.fromRGB(0xFF55FF)
                ),
                new CustomItemDefinition(
                        "SPARK_INVISIBILITY",
                        CustomItemType.SPARK,
                        Material.LIGHT_GRAY_DYE,
                        "<gray><bold>Invisibility Spark</bold></gray>",
                        "Grants Invisibility (including hidden armor) to the user.",
                        ItemEffectKind.POTION_EFFECT,
                        "invisibility",
                        0,
                        80,
                        0.0,
                        0.0,
                        0,
                        TargetFilter.ALLIES_ONLY,
                        false,
                        Color.fromRGB(0xCCCCCC)
                ),
                new CustomItemDefinition(
                        "SPARK_HEAL",
                        CustomItemType.SPARK,
                        Material.RED_DYE,
                        "<red><bold>Healing Spark</bold></red>",
                        "Instantly restores 3 hearts of health.",
                        ItemEffectKind.INSTANT_HEAL,
                        null,
                        0,
                        0,
                        6.0,
                        0.0,
                        0,
                        TargetFilter.ALLIES_ONLY,
                        false,
                        Color.fromRGB(0xFF4444)
                ),
                new CustomItemDefinition(
                        "SPARK_SLOWNESS",
                        CustomItemType.SPARK,
                        Material.GRAY_DYE,
                        "<dark_gray><bold>Slowness Spark</bold></dark_gray>",
                        "Left-click an enemy to apply Slowness II.",
                        ItemEffectKind.POTION_EFFECT,
                        "slowness",
                        1,
                        60,
                        0.0,
                        0.0,
                        0,
                        TargetFilter.ENEMIES_ONLY,
                        true,
                        Color.fromRGB(0x5A6C81)
                ),
                new CustomItemDefinition(
                        "SPARK_WEAKNESS",
                        CustomItemType.SPARK,
                        Material.BLAZE_POWDER,
                        "<dark_purple><bold>Weakness Spark</bold></dark_purple>",
                        "Left-click an enemy to apply Weakness.",
                        ItemEffectKind.POTION_EFFECT,
                        "weakness",
                        0,
                        80,
                        0.0,
                        0.0,
                        0,
                        TargetFilter.ENEMIES_ONLY,
                        true,
                        Color.fromRGB(0x484D48)
                ),
                new CustomItemDefinition(
                        "SPARK_LEVITATION",
                        CustomItemType.SPARK,
                        Material.SHULKER_SHELL,
                        "<white><bold>Levitation Spark</bold></white>",
                        "Left-click an enemy to float them upward with Levitation.",
                        ItemEffectKind.POTION_EFFECT,
                        "levitation",
                        1,
                        40,
                        0.0,
                        0.0,
                        0,
                        TargetFilter.ENEMIES_ONLY,
                        true,
                        Color.fromRGB(0xE0FFFF)
                ),

                // --- Orbs ---
                new CustomItemDefinition(
                        "ORB_SPEED",
                        CustomItemType.ORB,
                        Material.SNOWBALL,
                        "<aqua><bold>Speed Orb</bold></aqua>",
                        "Grants Speed II to allies in radius.",
                        ItemEffectKind.POTION_EFFECT,
                        "speed",
                        1,
                        100,
                        0.0,
                        3.5,
                        0,
                        TargetFilter.ALLIES_ONLY,
                        false,
                        Color.fromRGB(0x55FFFF)
                ),
                new CustomItemDefinition(
                        "ORB_HARMING",
                        CustomItemType.ORB,
                        Material.SNOWBALL,
                        "<dark_red><bold>Harming Orb</bold></dark_red>",
                        "Deals instant splash damage to enemies.",
                        ItemEffectKind.INSTANT_DAMAGE,
                        null,
                        0,
                        0,
                        6.0,
                        3.5,
                        0,
                        TargetFilter.ENEMIES_ONLY,
                        false,
                        Color.fromRGB(0xAA0000)
                ),
                new CustomItemDefinition(
                        "ORB_HEALING",
                        CustomItemType.ORB,
                        Material.SNOWBALL,
                        "<red><bold>Healing Orb</bold></red>",
                        "Instantly heals allies in radius.",
                        ItemEffectKind.INSTANT_HEAL,
                        null,
                        0,
                        0,
                        6.0,
                        3.5,
                        0,
                        TargetFilter.ALLIES_ONLY,
                        false,
                        Color.fromRGB(0xFF5555)
                ),
                new CustomItemDefinition(
                        "ORB_REGEN",
                        CustomItemType.ORB,
                        Material.SNOWBALL,
                        "<light_purple><bold>Regeneration Orb</bold></light_purple>",
                        "Grants Regeneration II to allies in radius.",
                        ItemEffectKind.POTION_EFFECT,
                        "regeneration",
                        1,
                        80,
                        0.0,
                        3.5,
                        0,
                        TargetFilter.ALLIES_ONLY,
                        false,
                        Color.fromRGB(0xFF66CC)
                ),
                new CustomItemDefinition(
                        "ORB_GLOWING",
                        CustomItemType.ORB,
                        Material.SNOWBALL,
                        "<yellow><bold>Glowing Orb</bold></yellow>",
                        "Reveals enemies through walls with Glowing.",
                        ItemEffectKind.POTION_EFFECT,
                        "glowing",
                        0,
                        160,
                        0.0,
                        3.5,
                        0,
                        TargetFilter.ENEMIES_ONLY,
                        false,
                        Color.fromRGB(0xFFFF55)
                ),
                new CustomItemDefinition(
                        "ORB_CLEANSING",
                        CustomItemType.ORB,
                        Material.SNOWBALL,
                        "<aqua><bold>Cleansing Orb</bold></aqua>",
                        "Clears negative potion effects from allies.",
                        ItemEffectKind.CLEANSE_NEGATIVE,
                        null,
                        0,
                        0,
                        0.0,
                        3.5,
                        0,
                        TargetFilter.ALLIES_ONLY,
                        false,
                        Color.fromRGB(0x88FFFF)
                ),
                new CustomItemDefinition(
                        "ORB_HOVERING",
                        CustomItemType.ORB,
                        Material.SNOWBALL,
                        "<white><bold>Hovering Orb</bold></white>",
                        "Launches nearby players upward with Levitation.",
                        ItemEffectKind.POTION_EFFECT,
                        "levitation",
                        1,
                        40,
                        0.0,
                        3.5,
                        0,
                        TargetFilter.ALL,
                        false,
                        Color.fromRGB(0xCEFFFF)
                ),

                // --- Timed Orbs ---
                new CustomItemDefinition(
                        "TIMED_ORB_HARMING",
                        CustomItemType.TIMED_ORB,
                        Material.SLIME_BALL,
                        "<dark_red><bold>Timed Harming Orb</bold></dark_red>",
                        "Detonates after 2.2s, dealing 4 hearts to enemies.",
                        ItemEffectKind.INSTANT_DAMAGE,
                        null,
                        0,
                        0,
                        8.0,
                        3.5,
                        44,
                        TargetFilter.ENEMIES_ONLY,
                        false,
                        Color.fromRGB(0xFF2222)
                ),
                new CustomItemDefinition(
                        "QUICK_TIMED_ORB_BLINDNESS",
                        CustomItemType.TIMED_ORB,
                        Material.ENDER_PEARL,
                        "<dark_gray><bold>Quick Blindness Orb</bold></dark_gray>",
                        "Detonates after 1.0s, blinding nearby enemies.",
                        ItemEffectKind.POTION_EFFECT,
                        "blindness",
                        0,
                        60,
                        0.0,
                        3.5,
                        20,
                        TargetFilter.ENEMIES_ONLY,
                        false,
                        Color.fromRGB(0x222233)
                ),
                new CustomItemDefinition(
                        "TIMED_ORB_POISON",
                        CustomItemType.TIMED_ORB,
                        Material.SLIME_BALL,
                        "<dark_green><bold>Timed Poison Orb</bold></dark_green>",
                        "Detonates after 2.2s, poisoning enemies in radius.",
                        ItemEffectKind.POTION_EFFECT,
                        "poison",
                        1,
                        80,
                        0.0,
                        3.5,
                        44,
                        TargetFilter.ENEMIES_ONLY,
                        false,
                        Color.fromRGB(0x55AA22)
                ),
                new CustomItemDefinition(
                        "TIMED_ORB_HEALING",
                        CustomItemType.TIMED_ORB,
                        Material.GLISTERING_MELON_SLICE,
                        "<red><bold>Timed Healing Orb</bold></red>",
                        "Detonates after 2.2s, healing allies by 4 hearts.",
                        ItemEffectKind.INSTANT_HEAL,
                        null,
                        0,
                        0,
                        8.0,
                        3.5,
                        44,
                        TargetFilter.ALLIES_ONLY,
                        false,
                        Color.fromRGB(0xFF5577)
                ),
                new CustomItemDefinition(
                        "TIMED_ORB_REGEN",
                        CustomItemType.TIMED_ORB,
                        Material.PINK_DYE,
                        "<light_purple><bold>Timed Regeneration Orb</bold></light_purple>",
                        "Detonates after 2.2s, granting Regeneration II to allies.",
                        ItemEffectKind.POTION_EFFECT,
                        "regeneration",
                        1,
                        100,
                        0.0,
                        3.5,
                        44,
                        TargetFilter.ALLIES_ONLY,
                        false,
                        Color.fromRGB(0xFF77DD)
                )
        );
    }
}
