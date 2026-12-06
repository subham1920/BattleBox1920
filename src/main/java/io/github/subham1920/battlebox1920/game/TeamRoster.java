package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.config.GameModeType;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Balanced team roster assignments and per-team player tracking for a Battle Box match.
 */
public final class TeamRoster {

    private final EnumMap<TeamColor, List<UUID>> teams = new EnumMap<>(TeamColor.class);
    private final Map<UUID, TeamColor> playerTeams = new LinkedHashMap<>();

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
        Objects.requireNonNull(players, "players");
        Objects.requireNonNull(gameMode, "gameMode");
        int safeTeamCap = Math.max(1, maxTeamSize);
        List<TeamColor> allowedTeams = TeamColor.requiredTeams(gameMode);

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

    public synchronized void rebalance(@NotNull GameModeType gameMode, int maxTeamSize) {
        List<UUID> currentPlayers = List.copyOf(playerTeams.keySet());
        Map<UUID, TeamColor> next = assignBalanced(currentPlayers, gameMode, maxTeamSize);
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
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(gameMode, "gameMode");
        TeamColor existing = playerTeams.get(player);
        if (existing != null) {
            return existing;
        }
        List<TeamColor> allowed = TeamColor.requiredTeams(gameMode);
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
        TeamColor previous = playerTeams.put(player, team);
        if (previous != null) {
            teams.get(previous).remove(player);
        }
        teams.get(team).add(player);
    }

    public synchronized void remove(@NotNull UUID player) {
        TeamColor previous = playerTeams.remove(player);
        if (previous != null) {
            teams.get(previous).remove(player);
        }
    }

    public synchronized void clear() {
        playerTeams.clear();
        for (TeamColor color : TeamColor.values()) {
            teams.get(color).clear();
        }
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
