package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.BlockPos;
import io.github.subham1920.battlebox1920.arena.CuboidRegion;
import io.github.subham1920.battlebox1920.arena.SpawnPoint;
import io.github.subham1920.battlebox1920.arena.TeamArenaData;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.arena.reset.ArenaResetStrategy;
import io.github.subham1920.battlebox1920.config.ArenaResetStrategyType;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.config.MessageManager;
import io.github.subham1920.battlebox1920.config.ServerMode;
import io.github.subham1920.battlebox1920.config.StorageType;
import io.github.subham1920.battlebox1920.item.CustomItemFactory;
import io.github.subham1920.battlebox1920.item.CustomItemRegistry;
import io.github.subham1920.battlebox1920.kit.BaseLoadoutConfig;
import io.github.subham1920.battlebox1920.kit.KitDefinition;
import io.github.subham1920.battlebox1920.kit.KitLoadoutApplier;
import io.github.subham1920.battlebox1920.kit.KitManager;
import io.github.subham1920.battlebox1920.kit.KitRepository;
import io.github.subham1920.battlebox1920.kit.KitSelectionTracker;
import io.github.subham1920.battlebox1920.storage.LeaderboardEntry;
import io.github.subham1920.battlebox1920.storage.LeaderboardMetric;
import io.github.subham1920.battlebox1920.storage.PlayerStats;
import io.github.subham1920.battlebox1920.storage.RoundOutcome;
import io.github.subham1920.battlebox1920.storage.StatsRepository;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.data.BlockData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

/**
 * Pure server-independent simulation harness driving real {@link BattleBoxMatch} lifecycles in JUnit 5.
 */
final class MatchTestHarness {

    static final class MutableClock extends Clock {
        private Instant current = Instant.parse("2026-06-01T12:00:00Z");

        void advance(Duration delta) {
            this.current = this.current.plus(delta);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }

    static final class RecordingResetStrategy implements ArenaResetStrategy {
        final AtomicInteger baselineCalls = new AtomicInteger();
        final AtomicInteger resetCalls = new AtomicInteger();
        final AtomicInteger fillCenterCalls = new AtomicInteger();

        @Override
        public @NotNull String id() {
            return "TEST_IN_PLACE";
        }

        @Override
        public @NotNull CompletableFuture<Void> captureBaseline(@NotNull ArenaDefinition arena) {
            baselineCalls.incrementAndGet();
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void recordBlockChange(@NotNull Location location, @NotNull BlockData originalData) {
        }

        @Override
        public @NotNull CompletableFuture<Void> resetArena(@NotNull ArenaDefinition arena) {
            resetCalls.incrementAndGet();
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public @NotNull CompletableFuture<Void> fillCenterNeutral(
                @NotNull ArenaDefinition arena,
                @NotNull CenterMaterialType centerMaterial
        ) {
            fillCenterCalls.incrementAndGet();
            return CompletableFuture.completedFuture(null);
        }
    }

    record RecordedRoundResult(UUID uuid, int kills, int deaths, int woolPlaced, int points, RoundOutcome outcome) {
    }

    record RecordedMatchResult(UUID uuid, boolean won) {
    }

    static final class RecordingStatsRepository implements StatsRepository {
        final List<RecordedRoundResult> roundResults = Collections.synchronizedList(new ArrayList<>());
        final List<RecordedMatchResult> matchResults = Collections.synchronizedList(new ArrayList<>());
        final Map<UUID, String> favoriteKits = new HashMap<>();

        @Override
        public @NotNull CompletableFuture<Void> initialize() {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public @NotNull CompletableFuture<Optional<PlayerStats>> findByUuid(@NotNull UUID uuid) {
            return CompletableFuture.completedFuture(Optional.empty());
        }

        @Override
        public @NotNull CompletableFuture<PlayerStats> loadOrCreate(@NotNull UUID uuid, @NotNull String playerName) {
            return CompletableFuture.completedFuture(new PlayerStats(
                    uuid, playerName, 0, 0, 0, 0, 0, 0, 0, 0, 0, null
            ));
        }

        @Override
        public @NotNull CompletableFuture<Void> recordRoundResult(
                @NotNull UUID uuid,
                @NotNull String playerName,
                int killsDelta,
                int deathsDelta,
                int woolPlacedDelta,
                int pointsDelta,
                @NotNull RoundOutcome outcome
        ) {
            roundResults.add(new RecordedRoundResult(uuid, killsDelta, deathsDelta, woolPlacedDelta, pointsDelta, outcome));
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public @NotNull CompletableFuture<Void> recordMatchResult(
                @NotNull UUID uuid,
                @NotNull String playerName,
                boolean won
        ) {
            matchResults.add(new RecordedMatchResult(uuid, won));
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public @NotNull CompletableFuture<Void> updateFavoriteKit(@NotNull UUID uuid, @NotNull String kitId) {
            favoriteKits.put(uuid, kitId);
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public @NotNull CompletableFuture<List<LeaderboardEntry>> getTopPlayers(@NotNull LeaderboardMetric metric, int limit) {
            return CompletableFuture.completedFuture(List.of());
        }

        @Override
        public @NotNull CompletableFuture<Integer> getPlayerRank(@NotNull UUID uuid, @NotNull LeaderboardMetric metric) {
            return CompletableFuture.completedFuture(-1);
        }

        @Override
        public void close() {
        }
    }

    record RoundEndEventRecord(int round, @Nullable TeamColor winner, Map<TeamColor, RoundOutcome> outcomes, boolean fullCapture) {
    }

    record MatchEndEventRecord(@Nullable TeamColor winner, Map<UUID, Integer> finalScores) {
    }

    static final class RecordingMatchPlatform implements MatchPlatform {
        final MutableClock clock;
        final Set<UUID> onlinePlayers = new HashSet<>();
        final Set<UUID> spectators = new HashSet<>();
        final List<UUID> restoredPlayers = new ArrayList<>();
        final List<UUID> syncShutdownRestored = new ArrayList<>();
        final List<UUID> dedicatedResetPlayers = new ArrayList<>();
        final List<UUID> activeCombatPrepared = new ArrayList<>();
        final List<TeamColor> refreshedKitGuis = new ArrayList<>();
        final List<String> sentMessageKeys = new ArrayList<>();
        final List<String> titles = new ArrayList<>();
        final List<RoundEndEventRecord> roundEndEvents = new ArrayList<>();
        final List<MatchEndEventRecord> matchEndEvents = new ArrayList<>();
        final List<Runnable> delayedTasks = new ArrayList<>();
        int cancelledTimedOrbCount = 0;
        int hudClearedCount = 0;
        boolean gatesSealed = false;

        RecordingMatchPlatform(@NotNull MutableClock clock) {
            this.clock = clock;
        }

        @Override
        public long currentTimeMillis() {
            return clock.millis();
        }

        @Override
        public boolean isArenaWorldLoaded(@NotNull ArenaDefinition arena) {
            return true;
        }

        @Override
        public boolean isPlayerOnline(@NotNull UUID playerId) {
            return onlinePlayers.contains(playerId);
        }

        @Override
        public @Nullable MatchPlayerState.PlayerSnapshot capturePreMatchSnapshot(
                @NotNull UUID playerId,
                @NotNull ServerMode serverMode
        ) {
            if (serverMode != ServerMode.MULTI_ARENA) {
                return null;
            }
            return MatchPlayerState.PlayerSnapshot.symbolic(GameMode.SURVIVAL);
        }

        @Override
        public void startTickerIfNeeded(@NotNull Runnable tickAction) {
        }

        @Override
        public void cancelTicker() {
        }

        @Override
        public void runGlobal(@NotNull Runnable action) {
            action.run();
        }

        @Override
        public void runGlobalDelayed(@NotNull Runnable action, long delayTicks) {
            delayedTasks.add(action);
        }

        void runAllDelayedTasks() {
            List<Runnable> copy = List.copyOf(delayedTasks);
            delayedTasks.clear();
            copy.forEach(Runnable::run);
        }

        @Override
        public void prepareJoiningPlayer(@NotNull UUID playerId, @NotNull ArenaDefinition arena, @Nullable TeamColor chosenTeam) {
            onlinePlayers.add(playerId);
        }

        @Override
        public void updateWaitingTeamItem(@NotNull UUID playerId, @Nullable TeamColor chosenTeam) {
        }

        @Override
        public void teleportAndPrepareKitSelection(
                @NotNull UUID playerId,
                @NotNull ArenaDefinition arena,
                @NotNull TeamColor team,
                @NotNull Collection<UUID> participants,
                @NotNull KitManager kitManager,
                @NotNull KitSelectionTracker kitTracker,
                @NotNull KitLoadoutApplier loadoutApplier
        ) {
            spectators.remove(playerId);
        }

        @Override
        public void openKitSelector(
                @NotNull UUID playerId,
                @NotNull ArenaDefinition arena,
                @NotNull TeamColor team,
                @NotNull KitManager kitManager,
                @NotNull KitSelectionTracker kitTracker,
                @NotNull KitLoadoutApplier loadoutApplier
        ) {
        }

        @Override
        public void refreshKitSelectorForTeam(@NotNull TeamColor team) {
            refreshedKitGuis.add(team);
        }

        @Override
        public void prepareActiveCombatant(
                @NotNull UUID playerId,
                @NotNull ArenaDefinition arena,
                @NotNull TeamColor team,
                @NotNull Collection<UUID> participants,
                @NotNull BaseLoadoutConfig baseLoadout,
                @NotNull KitLoadoutApplier loadoutApplier,
                @Nullable KitDefinition kit
        ) {
            spectators.remove(playerId);
            activeCombatPrepared.add(playerId);
        }

        @Override
        public void eliminateToSpectator(
                @NotNull UUID victimId,
                @NotNull ArenaDefinition arena,
                @NotNull Collection<UUID> participants
        ) {
            spectators.add(victimId);
        }

        @Override
        public void rejoinPlayerState(
                @NotNull UUID playerId,
                @NotNull ArenaDefinition arena,
                @NotNull MatchState state,
                @Nullable TeamColor team,
                @NotNull Collection<UUID> participants,
                @NotNull KitManager kitManager,
                @NotNull KitSelectionTracker kitTracker,
                @NotNull KitLoadoutApplier loadoutApplier
        ) {
            onlinePlayers.add(playerId);
            if (state == MatchState.ACTIVE || state == MatchState.ROUND_END) {
                spectators.add(playerId);
            } else {
                spectators.remove(playerId);
            }
        }

        @Override
        public void restoreOnLeaveOrReset(
                @NotNull UUID playerId,
                @NotNull ArenaDefinition arena,
                @Nullable MatchPlayerState.PlayerSnapshot snapshot,
                @NotNull ServerMode serverMode,
                @NotNull Collection<UUID> participants,
                boolean synchronousShutdown
        ) {
            spectators.remove(playerId);
            restoredPlayers.add(playerId);
            if (synchronousShutdown) {
                syncShutdownRestored.add(playerId);
            }
        }

        @Override
        public void resetDedicatedPlayerToLobby(
                @NotNull UUID playerId,
                @NotNull ArenaDefinition arena,
                @NotNull Collection<UUID> participants
        ) {
            spectators.remove(playerId);
            dedicatedResetPlayers.add(playerId);
        }

        @Override
        public void sendMessageKey(@NotNull UUID playerId, @NotNull String key, @NotNull TagResolver... resolvers) {
            sentMessageKeys.add(key);
        }

        @Override
        public void sendRawMessageKey(@NotNull UUID playerId, @NotNull String key, @NotNull TagResolver... resolvers) {
            sentMessageKeys.add(key);
        }

        @Override
        public void sendMiniMessage(@NotNull UUID playerId, @NotNull String miniMessage, @NotNull TagResolver... resolvers) {
            sentMessageKeys.add(miniMessage);
        }

        @Override
        public void notifyKillerElimination(@NotNull UUID killerId, @NotNull String victimName, int pointsAwarded) {
        }

        @Override
        public void sealGates(@NotNull ArenaDefinition arena, boolean seal) {
            this.gatesSealed = seal;
        }

        @Override
        public void cancelTimedOrbs(@NotNull String arenaId) {
            cancelledTimedOrbCount++;
        }

        @Override
        public boolean isSpectating(@NotNull UUID playerId) {
            return spectators.contains(playerId);
        }

        @Override
        public void clearSpectators() {
            spectators.clear();
        }

        @Override
        public void clearHud() {
            hudClearedCount++;
        }

        @Override
        public void cleanupOnDisconnect(@NotNull UUID playerId, @NotNull ServerMode serverMode) {
            spectators.remove(playerId);
        }

        @Override
        public void detachHud(@NotNull UUID playerId, @NotNull ServerMode serverMode) {
        }

        @Override
        public void attachHud(@NotNull UUID playerId) {
        }

        @Override
        public void updateHud(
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
        ) {
        }

        @Override
        public void showTitleAndSound(
                @NotNull Collection<MatchPlayerState> recipients,
                @NotNull String titleMiniMessage,
                @NotNull String subtitleMiniMessage,
                @NotNull TitleCue cue
        ) {
            titles.add(titleMiniMessage);
        }

        @Override
        public void playCaptureTensionCue(
                @NotNull Collection<MatchPlayerState> recipients,
                @NotNull TeamColor team,
                int ownedCount,
                int totalBlocks
        ) {
        }

        @Override
        public void fireMatchStart(@NotNull ArenaDefinition arena, @NotNull Set<UUID> players, @NotNull GameModeType mode) {
        }

        @Override
        public void fireRoundStart(@NotNull ArenaDefinition arena, int round, int totalRounds) {
        }

        @Override
        public void fireRoundEnd(
                @NotNull ArenaDefinition arena,
                int round,
                @Nullable TeamColor winningTeam,
                @NotNull Map<TeamColor, RoundOutcome> teamOutcomes,
                boolean fullCapture
        ) {
            roundEndEvents.add(new RoundEndEventRecord(round, winningTeam, Map.copyOf(teamOutcomes), fullCapture));
        }

        @Override
        public void fireMatchEnd(
                @NotNull ArenaDefinition arena,
                @Nullable TeamColor winningTeam,
                @NotNull Map<UUID, Integer> finalScores
        ) {
            matchEndEvents.add(new MatchEndEventRecord(winningTeam, Map.copyOf(finalScores)));
        }
    }

    final MutableClock clock = new MutableClock();
    final RecordingResetStrategy resetStrategy = new RecordingResetStrategy();
    final RecordingStatsRepository statsRepository = new RecordingStatsRepository();
    final RejoinRegistry rejoinRegistry = new RejoinRegistry(clock);
    final PendingSnapshotStore<MatchPlayerState.PlayerSnapshot> pendingSnapshots = new PendingSnapshotStore<>();
    final RecordingMatchPlatform platform = new RecordingMatchPlatform(clock);
    final Set<UUID> removedCallbacks = new HashSet<>();
    final KitManager kitManager;
    final BattleBoxMatch match;
    BattleBoxConfig config;

    MatchTestHarness(
            @NotNull Path tempDir,
            @NotNull GameModeType mode,
            @NotNull ServerMode serverMode,
            int teamSize,
            int rounds,
            boolean endRoundOnTeamWipe,
            boolean fallDamage
    ) {
        MessageManager.setGlobal(MessageManager.loadFromStream(
                MatchTestHarness.class.getClassLoader().getResourceAsStream("messages.yml"),
                MatchTestHarness.class.getClassLoader().getResourceAsStream("messages.yml")
        ));

        this.config = new BattleBoxConfig(
                serverMode,
                mode,
                new BattleBoxConfig.RulesConfig(
                        teamSize,
                        rounds,
                        60,
                        15,
                        15,
                        160,
                        60,
                        CenterMaterialType.CONCRETE,
                        endRoundOnTeamWipe,
                        fallDamage
                ),
                new BattleBoxConfig.ArenaResetConfig(ArenaResetStrategyType.IN_PLACE),
                new BattleBoxConfig.StorageConfig(StorageType.SQLITE, "localhost", 3306, "bb", "root", "", 2),
                false,
                new BattleBoxConfig.RejoinConfig(true, 60, true),
                false
        );

        ArenaDefinition arena = createTestArena(mode, rounds);
        CustomItemRegistry itemRegistry = new CustomItemRegistry();
        this.kitManager = new KitManager(
                new KitRepository(itemRegistry, null),
                tempDir.resolve("kits.yml"),
                () -> MatchTestHarness.class.getClassLoader().getResourceAsStream("kits.yml"),
                null
        );
        this.kitManager.reload();
        KitLoadoutApplier applier = new KitLoadoutApplier(
                new NamespacedKey("battlebox1920", "locked_armor"),
                itemRegistry,
                new CustomItemFactory(itemRegistry)
        );

        this.match = new BattleBoxMatch(
                arena,
                () -> config,
                resetStrategy,
                kitManager,
                applier,
                statsRepository,
                rejoinRegistry,
                pendingSnapshots,
                platform,
                Logger.getLogger("MatchTestHarness"),
                removedCallbacks::add,
                ignored -> {
                }
        );
    }

    static @NotNull ArenaDefinition createTestArena(@NotNull GameModeType mode, int rounds) {
        Map<TeamColor, TeamArenaData> teams = new EnumMap<>(TeamColor.class);
        teams.put(TeamColor.RED, new TeamArenaData(new SpawnPoint(-10, 65, 0, 0, 0), null));
        teams.put(TeamColor.BLUE, new TeamArenaData(new SpawnPoint(10, 65, 0, 0, 0), null));
        if (mode == GameModeType.ROUND_ROBIN_4X4) {
            teams.put(TeamColor.LIME, new TeamArenaData(new SpawnPoint(0, 65, -10, 0, 0), null));
            teams.put(TeamColor.YELLOW, new TeamArenaData(new SpawnPoint(0, 65, 10, 0, 0), null));
        }
        return new ArenaDefinition(
                "test_arena",
                "Test Arena",
                "world",
                false,
                true,
                mode,
                CenterMaterialType.CONCRETE,
                60,
                15,
                new SpawnPoint(0, 80, 0, 0, 0),
                new SpawnPoint(0, 82, 0, 0, 0),
                new CuboidRegion(new BlockPos(-40, 40, -40), new BlockPos(40, 100, 40)),
                CuboidRegion.fromCenter3x3(new BlockPos(0, 64, 0)),
                teams
        );
    }

    void joinPlayer(@NotNull UUID id, @NotNull String name) {
        platform.onlinePlayers.add(id);
        match.joinPlayer(id, name);
    }

    void tickSeconds(int count) {
        for (int i = 0; i < count; i++) {
            match.tickSecond();
        }
    }

    void startRoundFromKitSelection() {
        tickSeconds(match.arena().kitSelectionSeconds() + 1);
    }

    void fillAllCenterBlocks(@NotNull UUID placerId) {
        MatchPlayerState placer = match.playerState(placerId).orElseThrow();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                match.onCenterBlockPlaced(new BlockPos(x, 64, z), placer);
            }
        }
    }

    void advancePhaseToNextRoundOrEnd() {
        tickSeconds(6); // INTERMISSION_SECONDS + 1
    }
}
