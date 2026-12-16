package io.github.subham1920.battlebox1920.arena;

import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import io.github.subham1920.battlebox1920.config.GameModeType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Complete definition of a Battle Box arena and its regions, spawns, and rules.
 */
public record ArenaDefinition(
        @NotNull String id,
        @NotNull String displayName,
        @NotNull String worldName,
        boolean wholeWorld,
        boolean enabled,
        @NotNull GameModeType gameMode,
        @NotNull ArenaTeamPair teamPair,
        @NotNull CenterMaterialType centerMaterial,
        int rounds,
        int minPlayers,
        int roundDurationSeconds,
        int kitSelectionSeconds,
        @Nullable SpawnPoint lobbySpawn,
        @Nullable SpawnPoint spectatorSpawn,
        @Nullable CuboidRegion arenaBounds,
        @Nullable CuboidRegion centerRegion,
        @NotNull Map<TeamColor, TeamArenaData> teams
) {
    public ArenaDefinition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(worldName, "worldName");
        Objects.requireNonNull(gameMode, "gameMode");
        Objects.requireNonNull(teamPair, "teamPair");
        Objects.requireNonNull(centerMaterial, "centerMaterial");
        Objects.requireNonNull(teams, "teams");
        rounds = Math.max(0, rounds);
        minPlayers = Math.max(0, minPlayers);
        EnumMap<TeamColor, TeamArenaData> copy = new EnumMap<>(TeamColor.class);
        copy.putAll(teams);
        teams = Collections.unmodifiableMap(copy);
    }

    public ArenaDefinition(
            @NotNull String id,
            @NotNull String displayName,
            @NotNull String worldName,
            boolean wholeWorld,
            boolean enabled,
            @NotNull GameModeType gameMode,
            @NotNull CenterMaterialType centerMaterial,
            int roundDurationSeconds,
            int kitSelectionSeconds,
            @Nullable SpawnPoint lobbySpawn,
            @Nullable SpawnPoint spectatorSpawn,
            @Nullable CuboidRegion arenaBounds,
            @Nullable CuboidRegion centerRegion,
            @NotNull Map<TeamColor, TeamArenaData> teams
    ) {
        this(
                id,
                displayName,
                worldName,
                wholeWorld,
                enabled,
                gameMode,
                ArenaTeamPair.RED_VS_BLUE,
                centerMaterial,
                0,
                0,
                roundDurationSeconds,
                kitSelectionSeconds,
                lobbySpawn,
                spectatorSpawn,
                arenaBounds,
                centerRegion,
                teams
        );
    }

    public ArenaDefinition(
            @NotNull String id,
            @NotNull String displayName,
            @NotNull String worldName,
            boolean enabled,
            @NotNull GameModeType gameMode,
            @NotNull CenterMaterialType centerMaterial,
            int roundDurationSeconds,
            int kitSelectionSeconds,
            @Nullable SpawnPoint lobbySpawn,
            @Nullable SpawnPoint spectatorSpawn,
            @Nullable CuboidRegion arenaBounds,
            @Nullable CuboidRegion centerRegion,
            @NotNull Map<TeamColor, TeamArenaData> teams
    ) {
        this(
                id,
                displayName,
                worldName,
                false,
                enabled,
                gameMode,
                ArenaTeamPair.RED_VS_BLUE,
                centerMaterial,
                0,
                0,
                roundDurationSeconds,
                kitSelectionSeconds,
                lobbySpawn,
                spectatorSpawn,
                arenaBounds,
                centerRegion,
                teams
        );
    }

    /**
     * Creates a blank draft arena for interactive setup.
     */
    public static @NotNull ArenaDefinition createDraft(
            @NotNull String id,
            @NotNull String displayName,
            @NotNull String worldName,
            @NotNull GameModeType gameMode,
            @NotNull CenterMaterialType centerMaterial,
            int roundDurationSeconds,
            int kitSelectionSeconds,
            boolean enabled
    ) {
        return createDraft(id, displayName, worldName, gameMode, centerMaterial, roundDurationSeconds, kitSelectionSeconds, enabled, false);
    }

    public static @NotNull ArenaDefinition createDraft(
            @NotNull String id,
            @NotNull String displayName,
            @NotNull String worldName,
            @NotNull GameModeType gameMode,
            @NotNull CenterMaterialType centerMaterial,
            int roundDurationSeconds,
            int kitSelectionSeconds,
            boolean enabled,
            boolean wholeWorld
    ) {
        return createDraft(id, displayName, worldName, gameMode, ArenaTeamPair.RED_VS_BLUE, centerMaterial,
                0, 0, roundDurationSeconds, kitSelectionSeconds, enabled, wholeWorld);
    }

    public static @NotNull ArenaDefinition createDraft(
            @NotNull String id,
            @NotNull String displayName,
            @NotNull String worldName,
            @NotNull GameModeType gameMode,
            @NotNull ArenaTeamPair teamPair,
            @NotNull CenterMaterialType centerMaterial,
            int rounds,
            int minPlayers,
            int roundDurationSeconds,
            int kitSelectionSeconds,
            boolean enabled,
            boolean wholeWorld
    ) {
        return new ArenaDefinition(
                id,
                displayName,
                worldName,
                wholeWorld,
                enabled,
                gameMode,
                teamPair,
                centerMaterial,
                Math.max(0, rounds),
                Math.max(0, minPlayers),
                Math.max(10, roundDurationSeconds),
                Math.max(5, kitSelectionSeconds),
                null,
                null,
                null,
                null,
                Map.of()
        );
    }

    public @NotNull List<TeamColor> requiredTeams() {
        return teamPair.teamsFor(gameMode);
    }

    /**
     * Validates all arena requirements and returns structured checklist items.
     */
    public @NotNull ArenaValidationResult validate() {
        List<ArenaValidationResult.ValidationCheck> checks = new ArrayList<>();

        boolean hasWorld = !worldName.isBlank();
        checks.add(new ArenaValidationResult.ValidationCheck(
                "world",
                "World Name",
                hasWorld,
                hasWorld ? worldName : "World name is blank"
        ));

        boolean hasBounds = wholeWorld || (arenaBounds != null && arenaBounds.volume() > 0);
        String boundsDetail = wholeWorld
                ? "Whole-world arena"
                : (arenaBounds != null && arenaBounds.volume() > 0 ? arenaBounds.volume() + " blocks" : "Not set");
        checks.add(new ArenaValidationResult.ValidationCheck(
                "arena_bounds",
                "Arena Bounds",
                hasBounds,
                boundsDetail
        ));

        boolean hasLobby = lobbySpawn != null;
        checks.add(new ArenaValidationResult.ValidationCheck(
                "lobby_spawn",
                "Waiting Lobby Spawn",
                hasLobby,
                hasLobby ? formatPos(lobbySpawn) : "Not set"
        ));

        boolean hasSpectator = spectatorSpawn != null;
        checks.add(new ArenaValidationResult.ValidationCheck(
                "spectator_spawn",
                "Spectator Spawn",
                hasSpectator,
                hasSpectator ? formatPos(spectatorSpawn) : "Not set"
        ));

        boolean centerValid = false;
        String centerDetail = "Not set";
        if (centerRegion != null) {
            boolean flatValid = centerRegion.isFlat3x3()
                    || (centerRegion.sizeY() == 1 && centerRegion.volume() > 0);
            boolean insideBounds = wholeWorld || arenaBounds == null || arenaBounds.containsRegion(centerRegion);
            centerValid = flatValid && insideBounds;
            if (!flatValid) {
                centerDetail = "Must be flat 1-block-tall region (e.g. 3x3)";
            } else if (!insideBounds) {
                centerDetail = "Must be inside Arena Bounds";
            } else {
                centerDetail = centerRegion.sizeX() + "x" + centerRegion.sizeZ() + " @ y=" + centerRegion.min().y();
            }
        }
        checks.add(new ArenaValidationResult.ValidationCheck(
                "center_region",
                "Center Capture Region",
                centerValid,
                centerDetail
        ));

        for (TeamColor color : requiredTeams()) {
            TeamArenaData data = teams.get(color);
            boolean hasSpawn = data != null && data.spawn() != null;
            String detail = hasSpawn ? formatPos(data.spawn()) : "Spawn not set";
            if (hasSpawn && data.gateRegion() != null) {
                detail += " (Gate " + data.gateRegion().volume() + " blocks)";
            }
            checks.add(new ArenaValidationResult.ValidationCheck(
                    "team_" + color.name().toLowerCase(),
                    color.displayName() + " Team Spawn",
                    hasSpawn,
                    detail
            ));
        }

        boolean allPassed = checks.stream().allMatch(ArenaValidationResult.ValidationCheck::passed);
        return new ArenaValidationResult(allPassed, checks);
    }

    public boolean isReadyAndEnabled() {
        return enabled && validate().valid();
    }

    public boolean containsBlock(@Nullable String blockWorldName, @NotNull BlockPos pos) {
        if (!worldName.equals(blockWorldName)) {
            return false;
        }
        if (wholeWorld) {
            return true;
        }
        return arenaBounds != null && arenaBounds.contains(pos);
    }

    public boolean containsLocation(@NotNull org.bukkit.Location location) {
        if (location.getWorld() == null || !worldName.equals(location.getWorld().getName())) {
            return false;
        }
        if (wholeWorld || arenaBounds == null) {
            return true;
        }
        return arenaBounds.contains(location);
    }

    public @NotNull ArenaDefinition withSettings(
            @NotNull String displayName,
            @NotNull GameModeType gameMode,
            @NotNull CenterMaterialType centerMaterial,
            int roundDurationSeconds,
            int kitSelectionSeconds,
            boolean enabled
    ) {
        return withSettings(
                displayName,
                gameMode,
                teamPair,
                centerMaterial,
                rounds,
                minPlayers,
                roundDurationSeconds,
                kitSelectionSeconds,
                enabled
        );
    }

    public @NotNull ArenaDefinition withSettings(
            @NotNull String displayName,
            @NotNull GameModeType gameMode,
            @NotNull ArenaTeamPair teamPair,
            @NotNull CenterMaterialType centerMaterial,
            int rounds,
            int minPlayers,
            int roundDurationSeconds,
            int kitSelectionSeconds,
            boolean enabled
    ) {
        return new ArenaDefinition(
                id,
                displayName,
                worldName,
                wholeWorld,
                enabled,
                gameMode,
                teamPair,
                centerMaterial,
                rounds,
                minPlayers,
                roundDurationSeconds,
                kitSelectionSeconds,
                lobbySpawn,
                spectatorSpawn,
                arenaBounds,
                centerRegion,
                teams
        );
    }

    public @NotNull ArenaDefinition withTeamPair(@NotNull ArenaTeamPair teamPair) {
        return new ArenaDefinition(
                id, displayName, worldName, wholeWorld, enabled, gameMode, teamPair, centerMaterial,
                rounds, minPlayers, roundDurationSeconds, kitSelectionSeconds, lobbySpawn, spectatorSpawn,
                arenaBounds, centerRegion, teams
        );
    }

    public @NotNull ArenaDefinition withRounds(int rounds) {
        return new ArenaDefinition(
                id, displayName, worldName, wholeWorld, enabled, gameMode, teamPair, centerMaterial,
                rounds, minPlayers, roundDurationSeconds, kitSelectionSeconds, lobbySpawn, spectatorSpawn,
                arenaBounds, centerRegion, teams
        );
    }

    public @NotNull ArenaDefinition withMinPlayers(int minPlayers) {
        return new ArenaDefinition(
                id, displayName, worldName, wholeWorld, enabled, gameMode, teamPair, centerMaterial,
                rounds, minPlayers, roundDurationSeconds, kitSelectionSeconds, lobbySpawn, spectatorSpawn,
                arenaBounds, centerRegion, teams
        );
    }

    public @NotNull ArenaDefinition withWholeWorld(boolean wholeWorld) {
        return new ArenaDefinition(
                id, displayName, worldName, wholeWorld, enabled, gameMode, teamPair, centerMaterial,
                rounds, minPlayers, roundDurationSeconds, kitSelectionSeconds, lobbySpawn, spectatorSpawn,
                arenaBounds, centerRegion, teams
        );
    }

    public @NotNull ArenaDefinition withWorldName(@NotNull String worldName) {
        return new ArenaDefinition(
                id, displayName, worldName, wholeWorld, enabled, gameMode, teamPair, centerMaterial,
                rounds, minPlayers, roundDurationSeconds, kitSelectionSeconds, lobbySpawn, spectatorSpawn,
                arenaBounds, centerRegion, teams
        );
    }

    public @NotNull ArenaDefinition withEnabled(boolean enabled) {
        return new ArenaDefinition(
                id, displayName, worldName, wholeWorld, enabled, gameMode, teamPair, centerMaterial,
                rounds, minPlayers, roundDurationSeconds, kitSelectionSeconds, lobbySpawn, spectatorSpawn,
                arenaBounds, centerRegion, teams
        );
    }

    public @NotNull ArenaDefinition withLobbySpawn(@Nullable SpawnPoint lobbySpawn) {
        return new ArenaDefinition(
                id, displayName, worldName, wholeWorld, enabled, gameMode, teamPair, centerMaterial,
                rounds, minPlayers, roundDurationSeconds, kitSelectionSeconds, lobbySpawn, spectatorSpawn,
                arenaBounds, centerRegion, teams
        );
    }

    public @NotNull ArenaDefinition withSpectatorSpawn(@Nullable SpawnPoint spectatorSpawn) {
        return new ArenaDefinition(
                id, displayName, worldName, wholeWorld, enabled, gameMode, teamPair, centerMaterial,
                rounds, minPlayers, roundDurationSeconds, kitSelectionSeconds, lobbySpawn, spectatorSpawn,
                arenaBounds, centerRegion, teams
        );
    }

    public @NotNull ArenaDefinition withArenaBounds(@Nullable CuboidRegion arenaBounds) {
        return new ArenaDefinition(
                id, displayName, worldName, wholeWorld, enabled, gameMode, teamPair, centerMaterial,
                rounds, minPlayers, roundDurationSeconds, kitSelectionSeconds, lobbySpawn, spectatorSpawn,
                arenaBounds, centerRegion, teams
        );
    }

    public @NotNull ArenaDefinition withCenterRegion(@Nullable CuboidRegion centerRegion) {
        return new ArenaDefinition(
                id, displayName, worldName, wholeWorld, enabled, gameMode, teamPair, centerMaterial,
                rounds, minPlayers, roundDurationSeconds, kitSelectionSeconds, lobbySpawn, spectatorSpawn,
                arenaBounds, centerRegion, teams
        );
    }

    public @NotNull ArenaDefinition withTeamSpawn(@NotNull TeamColor color, @NotNull SpawnPoint spawn) {
        EnumMap<TeamColor, TeamArenaData> updated = new EnumMap<>(TeamColor.class);
        updated.putAll(teams);
        TeamArenaData existing = updated.getOrDefault(color, new TeamArenaData(null, null));
        updated.put(color, existing.withSpawn(spawn));
        return new ArenaDefinition(
                id, displayName, worldName, wholeWorld, enabled, gameMode, teamPair, centerMaterial,
                rounds, minPlayers, roundDurationSeconds, kitSelectionSeconds, lobbySpawn, spectatorSpawn,
                arenaBounds, centerRegion, updated
        );
    }

    public @NotNull ArenaDefinition withTeamGate(@NotNull TeamColor color, @NotNull CuboidRegion gateRegion) {
        EnumMap<TeamColor, TeamArenaData> updated = new EnumMap<>(TeamColor.class);
        updated.putAll(teams);
        TeamArenaData existing = updated.getOrDefault(color, new TeamArenaData(null, null));
        updated.put(color, existing.withGateRegion(gateRegion));
        return new ArenaDefinition(
                id, displayName, worldName, wholeWorld, enabled, gameMode, teamPair, centerMaterial,
                rounds, minPlayers, roundDurationSeconds, kitSelectionSeconds, lobbySpawn, spectatorSpawn,
                arenaBounds, centerRegion, updated
        );
    }

    private static @NotNull String formatPos(@NotNull SpawnPoint sp) {
        return String.format("(%.1f, %.1f, %.1f)", sp.x(), sp.y(), sp.z());
    }
}
