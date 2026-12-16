package io.github.subham1920.battlebox1920.item;

import io.github.subham1920.battlebox1920.setup.SetupMessages;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Snowball;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Builds PDC-tagged {@link ItemStack}s and projectiles from {@link CustomItemDefinition}s
 * using stable {@link ItemMeta} + {@code PersistentDataContainer} APIs.
 */
public final class CustomItemFactory {

    private final CustomItemRegistry registry;

    public CustomItemFactory(@NotNull CustomItemRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public @NotNull ItemStack createItem(@NotNull CustomItemDefinition def, int amount) {
        Objects.requireNonNull(def, "def");
        int clampedAmount = Math.clamp(amount, 1, 64);

        ItemStack stack = new ItemStack(def.material(), clampedAmount);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(SetupMessages.guiText(def.displayName()));
        meta.lore(buildLore(def));
        meta.setUnbreakable(true);
        meta.setEnchantmentGlintOverride(true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_ATTRIBUTES);
        meta.getPersistentDataContainer().set(registry.itemKey(), PersistentDataType.STRING, def.id());
        stack.setItemMeta(meta);
        return stack;
    }

    public void tagProjectile(
            @NotNull Snowball snowball,
            @NotNull CustomItemDefinition def,
            @NotNull UUID throwerUuid,
            @Nullable String arenaId
    ) {
        Objects.requireNonNull(snowball, "snowball");
        Objects.requireNonNull(def, "def");
        Objects.requireNonNull(throwerUuid, "throwerUuid");

        snowball.setItem(createItem(def, 1));
        snowball.getPersistentDataContainer().set(registry.itemKey(), PersistentDataType.STRING, def.id());
        snowball.getPersistentDataContainer().set(registry.throwerKey(), PersistentDataType.STRING, throwerUuid.toString());
        if (arenaId != null && !arenaId.isBlank()) {
            snowball.getPersistentDataContainer().set(registry.arenaKey(), PersistentDataType.STRING, arenaId);
        }
    }

    private static @NotNull List<Component> buildLore(@NotNull CustomItemDefinition def) {
        List<Component> lore = new ArrayList<>();
        lore.add(SetupMessages.guiText("<gray>" + def.description() + "</gray>"));
        lore.add(Component.empty());
        lore.add(SetupMessages.guiText("<dark_gray>•</dark_gray> <gray>Type:</gray> <white>" + formatType(def) + "</white>"));

        if (def.effectKind() == ItemEffectKind.POTION_EFFECT && def.effectKey() != null) {
            String lvl = def.amplifier() > 0 ? " " + romanNumeral(def.amplifier() + 1) : "";
            String sec = String.format(Locale.ROOT, "%.1fs", def.durationTicks() / 20.0);
            lore.add(SetupMessages.guiText("<dark_gray>•</dark_gray> <gray>Effect:</gray> <aqua>"
                    + capitalize(def.effectKey()) + lvl + "</aqua> <gray>(" + sec + ")</gray>"));
        } else if (def.effectKind() == ItemEffectKind.INSTANT_DAMAGE) {
            lore.add(SetupMessages.guiText("<dark_gray>•</dark_gray> <gray>Damage:</gray> <red>"
                    + formatHearts(def.directAmount()) + "</red>"));
        } else if (def.effectKind() == ItemEffectKind.INSTANT_HEAL) {
            lore.add(SetupMessages.guiText("<dark_gray>•</dark_gray> <gray>Heal:</gray> <green>"
                    + formatHearts(def.directAmount()) + "</green>"));
        } else if (def.effectKind() == ItemEffectKind.CLEANSE_NEGATIVE) {
            lore.add(SetupMessages.guiText("<dark_gray>•</dark_gray> <gray>Effect:</gray> <aqua>Removes negative effects</aqua>"));
        } else if (def.effectKind() == ItemEffectKind.EXPLOSIVE_BLAST) {
            lore.add(SetupMessages.guiText("<dark_gray>•</dark_gray> <gray>Blast Damage:</gray> <red>"
                    + formatHearts(def.directAmount()) + "</red> <gray>+ Knockback</gray>"));
        }

        if (def.radius() > 0.0) {
            lore.add(SetupMessages.guiText("<dark_gray>•</dark_gray> <gray>Radius:</gray> <yellow>"
                    + String.format(Locale.ROOT, "%.1f blocks", def.radius()) + "</yellow>"));
        }
        if (def.fuseTicks() > 0) {
            lore.add(SetupMessages.guiText("<dark_gray>•</dark_gray> <gray>Fuse:</gray> <gold>"
                    + String.format(Locale.ROOT, "%.1fs", def.fuseTicks() / 20.0) + "</gold>"));
        }
        lore.add(SetupMessages.guiText("<dark_gray>•</dark_gray> <gray>Targets:</gray> <white>"
                + formatTarget(def.targetFilter()) + "</white>"));
        return lore;
    }

    private static @NotNull String formatType(@NotNull CustomItemDefinition def) {
        return switch (def.type()) {
            case SPARK -> def.offensiveLeftClick() ? "Spark (Left-Click Enemy)" : "Spark (Right-Click Self)";
            case ORB -> "Thrown Orb";
            case TIMED_ORB -> def.effectKind() == ItemEffectKind.EXPLOSIVE_BLAST ? "Timed Explosive" : "Timed Orb";
        };
    }

    private static @NotNull String formatTarget(@NotNull TargetFilter filter) {
        return switch (filter) {
            case ALL -> "All Players";
            case ALLIES_ONLY -> "Allies Only";
            case ENEMIES_ONLY -> "Enemies Only";
        };
    }

    private static @NotNull String formatHearts(double hp) {
        double hearts = hp / 2.0;
        return String.format(Locale.ROOT, "%.1f♥ (%.0f HP)", hearts, hp);
    }

    private static @NotNull String capitalize(@NotNull String key) {
        if (key.isEmpty()) {
            return key;
        }
        return Character.toUpperCase(key.charAt(0)) + key.substring(1).replace('_', ' ');
    }

    private static @NotNull String romanNumeral(int n) {
        return switch (n) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            default -> String.valueOf(n);
        };
    }
}
