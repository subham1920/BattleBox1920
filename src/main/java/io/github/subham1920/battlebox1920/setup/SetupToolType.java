package io.github.subham1920.battlebox1920.setup;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * PDC-tagged hotbar tools used inside an assisted arena setup session.
 */
public enum SetupToolType {
    ARENA_BOUNDS_WAND("bounds_wand", 0),
    CENTER_TOOL("center_tool", 1),
    LOBBY_SPECTATOR_TOOL("lobby_spectator_tool", 2),
    TEAM_SPAWN_TOOL("team_spawn_tool", 3),
    GATE_WAND("gate_wand", 4),
    CHECKLIST_GUI("checklist_gui", 7),
    SAVE_EXIT("save_exit", 8);

    private final String id;
    private final int slot;

    SetupToolType(@NotNull String id, int slot) {
        this.id = id;
        this.slot = slot;
    }

    public @NotNull String id() {
        return id;
    }

    public int slot() {
        return slot;
    }

    public static @Nullable SetupToolType fromId(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (SetupToolType value : values()) {
            if (value.id.equals(normalized)) {
                return value;
            }
        }
        return null;
    }
}
