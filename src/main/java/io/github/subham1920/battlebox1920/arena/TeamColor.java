package io.github.subham1920.battlebox1920.arena;

import io.github.subham1920.battlebox1920.config.GameModeType;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Team colors supported in Battle Box matches.
 */
public enum TeamColor {
    RED(
            "Red",
            NamedTextColor.RED,
            Color.fromRGB(0xFF5555),
            Material.RED_CONCRETE,
            Material.RED_WOOL,
            Material.RED_STAINED_GLASS,
            Material.RED_STAINED_GLASS_PANE
    ),
    BLUE(
            "Blue",
            NamedTextColor.BLUE,
            Color.fromRGB(0x5555FF),
            Material.BLUE_CONCRETE,
            Material.BLUE_WOOL,
            Material.BLUE_STAINED_GLASS,
            Material.BLUE_STAINED_GLASS_PANE
    ),
    LIME(
            "Lime",
            NamedTextColor.GREEN,
            Color.fromRGB(0x55FF55),
            Material.LIME_CONCRETE,
            Material.LIME_WOOL,
            Material.LIME_STAINED_GLASS,
            Material.LIME_STAINED_GLASS_PANE
    ),
    YELLOW(
            "Yellow",
            NamedTextColor.YELLOW,
            Color.fromRGB(0xFFFF55),
            Material.YELLOW_CONCRETE,
            Material.YELLOW_WOOL,
            Material.YELLOW_STAINED_GLASS,
            Material.YELLOW_STAINED_GLASS_PANE
    );

    private final String displayName;
    private final NamedTextColor textColor;
    private final Color dustColor;
    private final Material concreteMaterial;
    private final Material woolMaterial;
    private final Material glassMaterial;
    private final Material glassPaneMaterial;

    TeamColor(
            @NotNull String displayName,
            @NotNull NamedTextColor textColor,
            @NotNull Color dustColor,
            @NotNull Material concreteMaterial,
            @NotNull Material woolMaterial,
            @NotNull Material glassMaterial,
            @NotNull Material glassPaneMaterial
    ) {
        this.displayName = displayName;
        this.textColor = textColor;
        this.dustColor = dustColor;
        this.concreteMaterial = concreteMaterial;
        this.woolMaterial = woolMaterial;
        this.glassMaterial = glassMaterial;
        this.glassPaneMaterial = glassPaneMaterial;
    }

    public @NotNull String displayName() {
        return displayName;
    }

    public @NotNull NamedTextColor textColor() {
        return textColor;
    }

    public @NotNull Color dustColor() {
        return dustColor;
    }

    public @NotNull Material concreteMaterial() {
        return concreteMaterial;
    }

    public @NotNull Material woolMaterial() {
        return woolMaterial;
    }

    public @NotNull Material glassMaterial() {
        return glassMaterial;
    }

    public @NotNull Material glassPaneMaterial() {
        return glassPaneMaterial;
    }

    public @NotNull TeamColor next() {
        TeamColor[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    /**
     * Cycles to the next team color within {@code allowedTeams}, falling back to its first
     * element if the current color is not permitted for the arena's mode/pair.
     */
    public @NotNull TeamColor next(@NotNull List<TeamColor> allowedTeams) {
        Objects.requireNonNull(allowedTeams, "allowedTeams");
        if (allowedTeams.isEmpty()) {
            return next();
        }
        int idx = allowedTeams.indexOf(this);
        if (idx < 0) {
            return allowedTeams.getFirst();
        }
        return allowedTeams.get((idx + 1) % allowedTeams.size());
    }

    /**
     * Returns the required teams for the given {@link GameModeType}.
     */
    public static @NotNull List<TeamColor> requiredTeams(@NotNull GameModeType gameMode) {
        Objects.requireNonNull(gameMode, "gameMode");
        return switch (gameMode) {
            case STANDALONE_4V4 -> List.of(RED, BLUE);
            case ROUND_ROBIN_4X4 -> List.of(RED, BLUE, LIME, YELLOW);
        };
    }

    /**
     * Detects a matching team color from a colored block material (wool, concrete, stained glass, etc.).
     */
    public static @NotNull Optional<TeamColor> fromBlockMaterial(@NotNull Material material) {
        Objects.requireNonNull(material, "material");
        return switch (material) {
            case RED_WOOL, RED_CONCRETE, RED_CONCRETE_POWDER, RED_STAINED_GLASS,
                    RED_STAINED_GLASS_PANE, RED_TERRACOTTA, RED_CARPET -> Optional.of(RED);
            case BLUE_WOOL, BLUE_CONCRETE, BLUE_CONCRETE_POWDER, BLUE_STAINED_GLASS,
                    BLUE_STAINED_GLASS_PANE, BLUE_TERRACOTTA, BLUE_CARPET -> Optional.of(BLUE);
            case LIME_WOOL, LIME_CONCRETE, LIME_CONCRETE_POWDER, LIME_STAINED_GLASS,
                    LIME_STAINED_GLASS_PANE, LIME_TERRACOTTA, LIME_CARPET,
                    GREEN_WOOL, GREEN_CONCRETE, GREEN_CONCRETE_POWDER, GREEN_STAINED_GLASS,
                    GREEN_STAINED_GLASS_PANE, GREEN_TERRACOTTA, GREEN_CARPET -> Optional.of(LIME);
            case YELLOW_WOOL, YELLOW_CONCRETE, YELLOW_CONCRETE_POWDER, YELLOW_STAINED_GLASS,
                    YELLOW_STAINED_GLASS_PANE, YELLOW_TERRACOTTA, YELLOW_CARPET -> Optional.of(YELLOW);
            default -> Optional.empty();
        };
    }
}
