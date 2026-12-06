package io.github.subham1920.battlebox1920.ui;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * PDC-tagged phase hotbar items given to players inside Battle Box matches.
 */
public enum MatchHotbarItemType {
    CHOOSE_TEAM("choose_team", 0),
    SELECT_KIT("select_kit", 0),
    SPECTATE_PLAYER("spectate_player", 0),
    LEAVE_MATCH("leave_match", 8);

    private final String id;
    private final int slot;

    MatchHotbarItemType(@NotNull String id, int slot) {
        this.id = id;
        this.slot = slot;
    }

    public @NotNull String id() {
        return id;
    }

    public int slot() {
        return slot;
    }

    public static @Nullable MatchHotbarItemType fromId(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (MatchHotbarItemType type : values()) {
            if (type.id.equals(normalized)) {
                return type;
            }
        }
        return null;
    }
}
