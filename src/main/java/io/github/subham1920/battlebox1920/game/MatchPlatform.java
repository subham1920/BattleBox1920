package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.config.ServerMode;
import io.github.subham1920.battlebox1920.kit.BaseLoadoutConfig;
import io.github.subham1920.battlebox1920.kit.KitDefinition;
import io.github.subham1920.battlebox1920.kit.KitLoadoutApplier;
import io.github.subham1920.battlebox1920.kit.KitManager;
import io.github.subham1920.battlebox1920.kit.KitSelectionTracker;
import io.github.subham1920.battlebox1920.storage.RoundOutcome;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Platform and Bukkit entity/scheduler boundary used by {@link BattleBoxMatch} so the live
 * state machine runs identically on Paper/Folia servers and in deterministic JUnit 5 simulations.
 */
public interface MatchPlatform {

    enum TitleCue {
        COUNTDOWN,
        KIT_COUNTDOWN,
        ROUND_START,
        ROUND_WIN,
        ROUND_DRAW,
        MATCH_VICTORY,
        MATCH_TIE,
        OPPONENTS_WIPED
    }

    long currentTimeMillis();

    boolean isArenaWorldLoaded(@NotNull ArenaDefinition arena);

    boolean isPlayerOnline(@NotNull UUID playerId);

    @Nullable MatchPlayerState.PlayerSnapshot capturePreMatchSnapshot(@NotNull UUID playerId, @NotNull ServerMode serverMode);

    void startTickerIfNeeded(@NotNull Runnable tickAction);

    void cancelTicker();

    void runGlobal(@NotNull Runnable action);

    void runGlobalDelayed(@NotNull Runnable action, long delayTicks);

    void prepareJoiningPlayer(@NotNull UUID playerId, @NotNull ArenaDefinition arena, @Nullable TeamColor chosenTeam);

    void updateWaitingTeamItem(@NotNull UUID playerId, @Nullable TeamColor chosenTeam);

    void teleportAndPrepareKitSelection(
            @NotNull UUID playerId,
            @NotNull ArenaDefinition arena,
            @NotNull TeamColor team,
            @NotNull Collection<UUID> participants,
            @NotNull KitManager kitManager,
            @NotNull KitSelectionTracker kitTracker,
            @NotNull KitLoadoutApplier loadoutApplier
    );

    void openKitSelector(
            @NotNull UUID playerId,
            @NotNull ArenaDefinition arena,
            @NotNull TeamColor team,
            @NotNull KitManager kitManager,
            @NotNull KitSelectionTracker kitTracker,
            @NotNull KitLoadoutApplier loadoutApplier
    );

    void refreshKitSelectorForTeam(@NotNull TeamColor team);

    default void refreshKitSelectorForTeam(@NotNull TeamColor team, @NotNull KitSelectionTracker kitTracker) {
        refreshKitSelectorForTeam(team);
    }

    void prepareActiveCombatant(
            @NotNull UUID playerId,
            @NotNull ArenaDefinition arena,
            @NotNull TeamColor team,
            @NotNull Collection<UUID> participants,
            @NotNull BaseLoadoutConfig baseLoadout,
            @NotNull KitLoadoutApplier loadoutApplier,
            @Nullable KitDefinition kit
    );

    void eliminateToSpectator(
            @NotNull UUID victimId,
            @NotNull ArenaDefinition arena,
            @NotNull Collection<UUID> participants
    );

    void rejoinPlayerState(
            @NotNull UUID playerId,
            @NotNull ArenaDefinition arena,
            @NotNull MatchState state,
            @Nullable TeamColor team,
            @NotNull Collection<UUID> participants,
            @NotNull KitManager kitManager,
            @NotNull KitSelectionTracker kitTracker,
            @NotNull KitLoadoutApplier loadoutApplier
    );

    void restoreOnLeaveOrReset(
            @NotNull UUID playerId,
            @NotNull ArenaDefinition arena,
            @Nullable MatchPlayerState.PlayerSnapshot snapshot,
            @NotNull ServerMode serverMode,
            @NotNull Collection<UUID> participants,
            boolean synchronousShutdown
    );

    default void cleanupOnDisconnect(@NotNull UUID playerId, @NotNull ServerMode serverMode) {
        detachHud(playerId, serverMode);
    }

    void resetDedicatedPlayerToLobby(
            @NotNull UUID playerId,
            @NotNull ArenaDefinition arena,
            @NotNull Collection<UUID> participants
    );

    void sendMessageKey(@NotNull UUID playerId, @NotNull String key, @NotNull TagResolver... resolvers);

    void sendRawMessageKey(@NotNull UUID playerId, @NotNull String key, @NotNull TagResolver... resolvers);

    void sendMiniMessage(@NotNull UUID playerId, @NotNull String miniMessage, @NotNull TagResolver... resolvers);

    void notifyKillerElimination(@NotNull UUID killerId, @NotNull String victimName, int pointsAwarded);

    void sealGates(@NotNull ArenaDefinition arena, boolean seal);

    void cancelTimedOrbs(@NotNull String arenaId);

    boolean isSpectating(@NotNull UUID playerId);

    void clearSpectators();

    void clearHud();

    void detachHud(@NotNull UUID playerId, @NotNull ServerMode serverMode);

    void attachHud(@NotNull UUID playerId);

    void updateHud(
            @NotNull String arenaDisplayName,
            @NotNull MatchState state,
            int currentRound,
            int totalRounds,
            int secondsLeft,
            int totalPhaseSeconds,
            int maxPlayers,
            @NotNull Collection<MatchPlayerState> states,
            @NotNull Map<TeamColor, Integer> teamScores,
            @NotNull Map<TeamColor, Integer> centerCounts,
            int centerTotal,
            @NotNull Set<UUID> spectatorIds
    );

    default void syncBlindnessNametags(@NotNull UUID playerId, boolean blinded) {
    }

    default void syncArmorVisibility(@NotNull UUID playerId) {
    }

    void showTitleAndSound(
            @NotNull Collection<MatchPlayerState> recipients,
            @NotNull String titleMiniMessage,
            @NotNull String subtitleMiniMessage,
            @NotNull TitleCue cue
    );

    void playCaptureTensionCue(
            @NotNull Collection<MatchPlayerState> recipients,
            @NotNull TeamColor team,
            int ownedCount,
            int totalBlocks
    );

    void fireMatchStart(@NotNull ArenaDefinition arena, @NotNull Set<UUID> players, @NotNull GameModeType mode);

    void fireRoundStart(@NotNull ArenaDefinition arena, int round, int totalRounds);

    void fireRoundEnd(
            @NotNull ArenaDefinition arena,
            int round,
            @Nullable TeamColor winningTeam,
            @NotNull Map<TeamColor, RoundOutcome> teamOutcomes,
            boolean fullCapture
    );

    void fireMatchEnd(
            @NotNull ArenaDefinition arena,
            @Nullable TeamColor winningTeam,
            @NotNull Map<UUID, Integer> finalScores
    );
}
