package io.github.subham1920.battlebox1920.kit;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import org.jetbrains.annotations.NotNull;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe per-team kit selection tracker enforcing MCC Island's 1-player-per-kit-per-team exclusivity.
 */
public final class KitSelectionTracker {

    public enum SelectionResult {
        SELECTED,
        ALREADY_SELECTED,
        ALREADY_TAKEN,
        UNKNOWN_KIT
    }

    private final KitManager kitManager;
    private final Object lock = new Object();
    private final EnumMap<TeamColor, Map<String, UUID>> claimedByTeam = new EnumMap<>(TeamColor.class);
    private final ConcurrentHashMap<UUID, String> playerSelections = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, TeamColor> playerTeams = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, String> previousSelections = new ConcurrentHashMap<>();

    public KitSelectionTracker(@NotNull KitManager kitManager) {
        this.kitManager = Objects.requireNonNull(kitManager, "kitManager");
        for (TeamColor color : TeamColor.values()) {
            claimedByTeam.put(color, new HashMap<>());
        }
    }

    /**
     * Attempts to select {@code kitId} for {@code player} on {@code team}.
     * Atomically releases any previous kit owned by {@code player} on that team.
     */
    public @NotNull SelectionResult selectKit(
            @NotNull TeamColor team,
            @NotNull UUID player,
            @NotNull String kitId
    ) {
        Objects.requireNonNull(team, "team");
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(kitId, "kitId");

        String normalized = kitId.trim().toLowerCase(Locale.ROOT);
        if (kitManager.findKit(normalized).isEmpty()) {
            return SelectionResult.UNKNOWN_KIT;
        }

        synchronized (lock) {
            String previousId = playerSelections.get(player);
            TeamColor previousTeam = playerTeams.get(player);
            if (normalized.equals(previousId) && team == previousTeam) {
                return SelectionResult.ALREADY_SELECTED;
            }
            Map<String, UUID> teamMap = claimedByTeam.get(team);
            UUID currentOwner = teamMap.get(normalized);
            if (currentOwner != null && !currentOwner.equals(player)) {
                return SelectionResult.ALREADY_TAKEN;
            }

            releasePreviousLocked(player);
            teamMap.put(normalized, player);
            playerSelections.put(player, normalized);
            playerTeams.put(player, team);
            previousSelections.put(player, normalized);
            return SelectionResult.SELECTED;
        }
    }

    /**
     * Assigns the first unclaimed kit on {@code team} if {@code player} has not yet selected one.
     */
    public @NotNull Optional<KitDefinition> assignDefaultUnclaimedKit(
            @NotNull TeamColor team,
            @NotNull UUID player
    ) {
        Objects.requireNonNull(team, "team");
        Objects.requireNonNull(player, "player");

        synchronized (lock) {
            String existingId = playerSelections.get(player);
            if (existingId != null) {
                Optional<KitDefinition> existing = kitManager.findKit(existingId);
                if (existing.isPresent()) {
                    return existing;
                }
            }

            Map<String, UUID> teamMap = claimedByTeam.get(team);
            for (KitDefinition kit : kitManager.allKits()) {
                if (!teamMap.containsKey(kit.id())) {
                    teamMap.put(kit.id(), player);
                    playerSelections.put(player, kit.id());
                    playerTeams.put(player, team);
                    previousSelections.put(player, kit.id());
                    return Optional.of(kit);
                }
            }
            // Fallback if team size exceeds available kit count
            Optional<KitDefinition> fallback = kitManager.defaultKit();
            fallback.ifPresent(kit -> {
                playerSelections.put(player, kit.id());
                playerTeams.put(player, team);
                previousSelections.put(player, kit.id());
            });
            return fallback;
        }
    }

    /**
     * Pre-assigns an available kit to every player on {@code team} when {@code KIT_SELECTION}
     * begins. Prefers each player's previous-round kit when available, otherwise assigns the
     * first unclaimed kit defined in {@code kits.yml}.
     */
    public void preAssignDefaultKits(@NotNull TeamColor team, @NotNull java.util.Collection<UUID> players) {
        Objects.requireNonNull(team, "team");
        Objects.requireNonNull(players, "players");
        synchronized (lock) {
            Map<String, UUID> teamMap = claimedByTeam.get(team);
            for (UUID owner : teamMap.values()) {
                playerSelections.remove(owner);
                playerTeams.remove(owner);
            }
            teamMap.clear();

            java.util.List<UUID> unassigned = new java.util.ArrayList<>(players.size());
            for (UUID player : players) {
                if (player == null) {
                    continue;
                }
                releasePreviousLocked(player);
                String preferred = previousSelections.get(player);
                if (preferred != null && kitManager.findKit(preferred).isPresent() && !teamMap.containsKey(preferred)) {
                    teamMap.put(preferred, player);
                    playerSelections.put(player, preferred);
                    playerTeams.put(player, team);
                } else {
                    unassigned.add(player);
                }
            }

            for (UUID player : unassigned) {
                boolean assigned = false;
                for (KitDefinition kit : kitManager.allKits()) {
                    if (!teamMap.containsKey(kit.id())) {
                        teamMap.put(kit.id(), player);
                        playerSelections.put(player, kit.id());
                        playerTeams.put(player, team);
                        previousSelections.put(player, kit.id());
                        assigned = true;
                        break;
                    }
                }
                if (!assigned) {
                    kitManager.defaultKit().ifPresent(kit -> {
                        playerSelections.put(player, kit.id());
                        playerTeams.put(player, team);
                    });
                }
            }
        }
    }

    public @NotNull Optional<String> getSelectedKitId(@NotNull UUID player) {
        return Optional.ofNullable(playerSelections.get(Objects.requireNonNull(player, "player")));
    }

    public @NotNull Optional<UUID> getKitOwner(@NotNull TeamColor team, @NotNull String kitId) {
        Objects.requireNonNull(team, "team");
        Objects.requireNonNull(kitId, "kitId");
        String normalized = kitId.trim().toLowerCase(Locale.ROOT);
        synchronized (lock) {
            return Optional.ofNullable(claimedByTeam.get(team).get(normalized));
        }
    }

    public void releasePlayer(@NotNull UUID player) {
        Objects.requireNonNull(player, "player");
        synchronized (lock) {
            releasePreviousLocked(player);
        }
    }

    public void clearTeam(@NotNull TeamColor team) {
        Objects.requireNonNull(team, "team");
        synchronized (lock) {
            Map<String, UUID> teamMap = claimedByTeam.get(team);
            for (UUID owner : teamMap.values()) {
                playerSelections.remove(owner);
                playerTeams.remove(owner);
            }
            teamMap.clear();
        }
    }

    public void clearAll() {
        synchronized (lock) {
            for (TeamColor color : TeamColor.values()) {
                claimedByTeam.get(color).clear();
            }
            playerSelections.clear();
            playerTeams.clear();
            previousSelections.clear();
        }
    }

    private void releasePreviousLocked(@NotNull UUID player) {
        String prevKit = playerSelections.remove(player);
        TeamColor prevTeam = playerTeams.remove(player);
        if (prevKit != null && prevTeam != null) {
            Map<String, UUID> prevMap = claimedByTeam.get(prevTeam);
            if (prevMap != null) {
                prevMap.remove(prevKit, player);
            }
        }
    }
}
