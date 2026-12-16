package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.config.GameModeType;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Balanced team roster assignments, lobby team pre-selection, and per-team player tracking for a Battle Box match.
 */
public final class TeamRoster {

    public enum LobbyTeamResult {
        JOINED,
        ALREADY_ON_TEAM,
        TEAM_FULL,
        INVALID_TEAM
    }

    private final EnumMap<TeamColor, List<UUID>> teams = new EnumMap<>(TeamColor.class);
    private final Map<UUID, TeamColor> playerTeams = new LinkedHashMap<>();
    private final Set<UUID> unassignedPlayers = new LinkedHashSet<>();

    public TeamRoster() {
        for (TeamColor color : TeamColor.values()) {
            teams.put(color, new ArrayList<>());
        }
    }

    /**
     * Pure balanced team assignment helper distributing {@code players} across the teams
     * required by {@code gameMode} up to {@code maxTeamSize} per team.
     */
    public static @NotNull Map<UUID, TeamColor> assignBalanced(
            @NotNull List<UUID> players,
            @NotNull GameModeType gameMode,
            int maxTeamSize
    ) {
        return assignBalanced(players, TeamColor.requiredTeams(Objects.requireNonNull(gameMode, "gameMode")), maxTeamSize);
    }

    public static @NotNull Map<UUID, TeamColor> assignBalanced(
            @NotNull List<UUID> players,
            @NotNull List<TeamColor> allowedTeams,
            int maxTeamSize
    ) {
        Objects.requireNonNull(players, "players");
        Objects.requireNonNull(allowedTeams, "allowedTeams");
        if (allowedTeams.isEmpty()) {
            throw new IllegalArgumentException("allowedTeams must not be empty");
        }
        int safeTeamCap = Math.max(1, maxTeamSize);

        Map<UUID, TeamColor> assignments = new LinkedHashMap<>();
        int[] counts = new int[allowedTeams.size()];

        for (int i = 0; i < players.size(); i++) {
            UUID player = players.get(i);
            int targetIdx = findSmallestAvailableTeam(counts, safeTeamCap, i % allowedTeams.size());
            if (targetIdx < 0) {
                break;
            }
            counts[targetIdx]++;
            assignments.put(player, allowedTeams.get(targetIdx));
        }
        return Collections.unmodifiableMap(assignments);
    }

    public synchronized void addUnassigned(@NotNull UUID player) {
        Objects.requireNonNull(player, "player");
        removeFromTeamsOnly(player);
        unassignedPlayers.add(player);
    }

    public synchronized boolean leaveLobbyTeam(@NotNull UUID player) {
        Objects.requireNonNull(player, "player");
        boolean hadTeam = playerTeams.containsKey(player);
        removeFromTeamsOnly(player);
        unassignedPlayers.add(player);
        return hadTeam;
    }

    public synchronized @NotNull LobbyTeamResult selectLobbyTeam(
            @NotNull UUID player,
            @NotNull TeamColor team,
            @NotNull GameModeType gameMode,
            int maxTeamSize
    ) {
        return selectLobbyTeam(player, team, TeamColor.requiredTeams(Objects.requireNonNull(gameMode, "gameMode")), maxTeamSize);
    }

    public synchronized @NotNull LobbyTeamResult selectLobbyTeam(
            @NotNull UUID player,
            @NotNull TeamColor team,
            @NotNull List<TeamColor> allowedTeams,
            int maxTeamSize
    ) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(team, "team");
        Objects.requireNonNull(allowedTeams, "allowedTeams");

        if (!allowedTeams.contains(team)) {
            return LobbyTeamResult.INVALID_TEAM;
        }
        if (team.equals(playerTeams.get(player))) {
            return LobbyTeamResult.ALREADY_ON_TEAM;
        }
        int cap = Math.max(1, maxTeamSize);
        if (teams.get(team).size() >= cap) {
            return LobbyTeamResult.TEAM_FULL;
        }
        unassignedPlayers.remove(player);
        put(player, team);
        return LobbyTeamResult.JOINED;
    }

    /**
     * Preserves all valid pre-selected lobby team assignments and distributes unassigned
     * players into the smallest available teams for balance.
     */
    public synchronized void assignFinalTeams(@NotNull GameModeType gameMode, int maxTeamSize) {
        assignFinalTeams(TeamColor.requiredTeams(Objects.requireNonNull(gameMode, "gameMode")), maxTeamSize);
    }

    public synchronized void assignFinalTeams(@NotNull List<TeamColor> allowed, int maxTeamSize) {
        Objects.requireNonNull(allowed, "allowed");
        if (allowed.isEmpty()) {
            throw new IllegalArgumentException("allowedTeams must not be empty");
        }
        int cap = Math.max(1, maxTeamSize);
        Set<TeamColor> allowedSet = new LinkedHashSet<>(allowed);

        List<UUID> toAssign = new ArrayList<>();
        for (Map.Entry<UUID, TeamColor> entry : List.copyOf(playerTeams.entrySet())) {
            TeamColor chosen = entry.getValue();
            if (!allowedSet.contains(chosen) || teams.get(chosen).indexOf(entry.getKey()) >= cap) {
                removeFromTeamsOnly(entry.getKey());
                toAssign.add(entry.getKey());
            }
        }
        toAssign.addAll(unassignedPlayers);
        unassignedPlayers.clear();

        for (UUID player : toAssign) {
            TeamColor target = findSmallestAllowedTeam(allowed, cap);
            if (target != null) {
                put(player, target);
            }
        }
    }

    public synchronized void rebalance(@NotNull GameModeType gameMode, int maxTeamSize) {
        rebalance(TeamColor.requiredTeams(Objects.requireNonNull(gameMode, "gameMode")), maxTeamSize);
    }

    public synchronized void rebalance(@NotNull List<TeamColor> allowedTeams, int maxTeamSize) {
        List<UUID> currentPlayers = new ArrayList<>(playerTeams.keySet());
        currentPlayers.addAll(unassignedPlayers);
        Map<UUID, TeamColor> next = assignBalanced(currentPlayers, allowedTeams, maxTeamSize);
        clear();
        for (Map.Entry<UUID, TeamColor> entry : next.entrySet()) {
            put(entry.getKey(), entry.getValue());
        }
    }

    public synchronized @NotNull TeamColor assignSmallestTeam(
            @NotNull UUID player,
            @NotNull GameModeType gameMode,
            int maxTeamSize
    ) {
        return assignSmallestTeam(player, TeamColor.requiredTeams(Objects.requireNonNull(gameMode, "gameMode")), maxTeamSize);
    }

    public synchronized @NotNull TeamColor assignSmallestTeam(
            @NotNull UUID player,
            @NotNull List<TeamColor> allowed,
            int maxTeamSize
    ) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(allowed, "allowed");
        TeamColor existing = playerTeams.get(player);
        if (existing != null) {
            return existing;
        }
        TeamColor best = allowed.getFirst();
        int bestSize = Integer.MAX_VALUE;
        for (TeamColor candidate : allowed) {
            int size = teams.get(candidate).size();
            if (size < bestSize && size < Math.max(1, maxTeamSize)) {
                bestSize = size;
                best = candidate;
            }
        }
        put(player, best);
        return best;
    }

    public synchronized void put(@NotNull UUID player, @NotNull TeamColor team) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(team, "team");
        unassignedPlayers.remove(player);
        TeamColor previous = playerTeams.put(player, team);
        if (previous != null) {
            teams.get(previous).remove(player);
        }
        teams.get(team).add(player);
    }

    public synchronized void remove(@NotNull UUID player) {
        unassignedPlayers.remove(player);
        removeFromTeamsOnly(player);
    }

    public synchronized void clear() {
        playerTeams.clear();
        unassignedPlayers.clear();
        for (TeamColor color : TeamColor.values()) {
            teams.get(color).clear();
        }
    }

    private void removeFromTeamsOnly(@NotNull UUID player) {
        TeamColor previous = playerTeams.remove(player);
        if (previous != null) {
            teams.get(previous).remove(player);
        }
    }

    private @org.jetbrains.annotations.Nullable TeamColor findSmallestAllowedTeam(
            @NotNull List<TeamColor> allowed,
            int cap
    ) {
        TeamColor best = null;
        int bestSize = Integer.MAX_VALUE;
        for (TeamColor candidate : allowed) {
            int size = teams.get(candidate).size();
            if (size < cap && size < bestSize) {
                bestSize = size;
                best = candidate;
            }
        }
        if (best != null) {
            return best;
        }
        // Overflow fallback if total players exceeded cap * teams
        for (TeamColor candidate : allowed) {
            int size = teams.get(candidate).size();
            if (size < bestSize) {
                bestSize = size;
                best = candidate;
            }
        }
        return best;
    }

    public synchronized @NotNull Optional<TeamColor> teamOf(@NotNull UUID player) {
        return Optional.ofNullable(playerTeams.get(player));
    }

    public synchronized @NotNull List<UUID> membersOf(@NotNull TeamColor team) {
        return List.copyOf(teams.get(team));
    }

    public synchronized int teamSize(@NotNull TeamColor team) {
        return teams.get(team).size();
    }

    public synchronized int totalPlayers() {
        return playerTeams.size();
    }

    public synchronized @NotNull Collection<TeamColor> activeTeams() {
        List<TeamColor> active = new ArrayList<>();
        for (TeamColor color : TeamColor.values()) {
            if (!teams.get(color).isEmpty()) {
                active.add(color);
            }
        }
        return List.copyOf(active);
    }

    private static int findSmallestAvailableTeam(int[] counts, int cap, int startHint) {
        int bestIdx = -1;
        int bestCount = Integer.MAX_VALUE;
        for (int offset = 0; offset < counts.length; offset++) {
            int idx = (startHint + offset) % counts.length;
            if (counts[idx] < cap && counts[idx] < bestCount) {
                bestCount = counts[idx];
                bestIdx = idx;
            }
        }
        return bestIdx;
    }
}
