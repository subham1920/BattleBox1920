package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.api.event.BattleBoxMatchEndEvent;
import io.github.subham1920.battlebox1920.api.event.BattleBoxMatchStartEvent;
import io.github.subham1920.battlebox1920.api.event.BattleBoxRoundEndEvent;
import io.github.subham1920.battlebox1920.api.event.BattleBoxRoundStartEvent;
import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.BlockPos;
import io.github.subham1920.battlebox1920.arena.CuboidRegion;
import io.github.subham1920.battlebox1920.arena.SpawnPoint;
import io.github.subham1920.battlebox1920.arena.TeamArenaData;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.config.MessageManager;
import io.github.subham1920.battlebox1920.config.ServerMode;
import io.github.subham1920.battlebox1920.core.ErrorLogger;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.core.PlatformSupport;
import io.github.subham1920.battlebox1920.item.TimedOrbManager;
import io.github.subham1920.battlebox1920.kit.BaseLoadoutConfig;
import io.github.subham1920.battlebox1920.kit.KitDefinition;
import io.github.subham1920.battlebox1920.kit.KitLoadoutApplier;
import io.github.subham1920.battlebox1920.kit.KitManager;
import io.github.subham1920.battlebox1920.kit.KitSelectionTracker;
import io.github.subham1920.battlebox1920.kit.KitSelectorGui;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import io.github.subham1920.battlebox1920.storage.RoundOutcome;
import io.github.subham1920.battlebox1920.ui.MatchHotbarItems;
import io.github.subham1920.battlebox1920.ui.MatchHudManager;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Paper/Folia implementation of {@link MatchPlatform}.
 */
final class BukkitMatchPlatform implements MatchPlatform {

    private final Plugin plugin;
    private final FoliaScheduler scheduler;
    private final TimedOrbManager timedOrbManager;
    private final MatchHotbarItems hotbarItems;
    private final SpectatorManager spectatorManager;
    private final MatchHudManager hudManager;
    private final ArmorVisibilityManager armorVisibility;
    private volatile @Nullable ScheduledTask tickTask;

    BukkitMatchPlatform(
            @NotNull Plugin plugin,
            @NotNull FoliaScheduler scheduler,
            @NotNull TimedOrbManager timedOrbManager,
            @NotNull MatchHotbarItems hotbarItems,
            @NotNull SpectatorManager spectatorManager,
            @NotNull MatchHudManager hudManager
    ) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.timedOrbManager = Objects.requireNonNull(timedOrbManager, "timedOrbManager");
        this.hotbarItems = Objects.requireNonNull(hotbarItems, "hotbarItems");
        this.spectatorManager = Objects.requireNonNull(spectatorManager, "spectatorManager");
        this.hudManager = Objects.requireNonNull(hudManager, "hudManager");
        this.armorVisibility = new ArmorVisibilityManager(this.plugin, this.scheduler);
    }

    @Override
    public long currentTimeMillis() {
        return System.currentTimeMillis();
    }

    @Override
    public boolean isArenaWorldLoaded(@NotNull ArenaDefinition arena) {
        return Bukkit.getWorld(arena.worldName()) != null;
    }

    @Override
    public boolean isPlayerOnline(@NotNull UUID playerId) {
        Player p = Bukkit.getPlayer(playerId);
        return p != null && p.isOnline();
    }

    @Override
    public @Nullable MatchPlayerState.PlayerSnapshot capturePreMatchSnapshot(
            @NotNull UUID playerId,
            @NotNull ServerMode serverMode
    ) {
        if (serverMode != ServerMode.MULTI_ARENA) {
            return null;
        }
        Player p = Bukkit.getPlayer(playerId);
        return (p != null && p.isOnline()) ? MatchPlayerState.PlayerSnapshot.capture(p) : null;
    }

    @Override
    public synchronized void startTickerIfNeeded(@NotNull Runnable tickAction) {
        if (tickTask != null && !tickTask.isCancelled()) {
            return;
        }
        tickTask = scheduler.runGlobalTimer(ignored -> tickAction.run(), 20L, 20L);
    }

    @Override
    public synchronized void cancelTicker() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
    }

    @Override
    public void runGlobal(@NotNull Runnable action) {
        if (plugin.isEnabled()) {
            scheduler.runGlobal(action);
        }
    }

    @Override
    public void runGlobalDelayed(@NotNull Runnable action, long delayTicks) {
        if (plugin.isEnabled()) {
            scheduler.runGlobalDelayed(action, delayTicks);
        }
    }

    @Override
    public void prepareJoiningPlayer(
            @NotNull UUID playerId,
            @NotNull ArenaDefinition arena,
            @Nullable TeamColor chosenTeam
    ) {
        Player player = Bukkit.getPlayer(playerId);
        World world = Bukkit.getWorld(arena.worldName());
        if (player == null || world == null || arena.lobbySpawn() == null) {
            return;
        }
        Location lobbyLoc = arena.lobbySpawn().toLocation(world);
        MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
        ErrorLogger.global().handleFuture(
                player.teleportAsync(lobbyLoc).thenRun(() -> scheduler.runForEntity(player, () -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
                    resetPlayerVitals(player, GameMode.ADVENTURE);
                    player.setInvulnerable(false);
                    player.getInventory().setArmorContents(new ItemStack[4]);
                    player.getInventory().setItemInOffHand(ItemStack.empty());
                    hotbarItems.giveWaitingHotbar(player, chosenTeam);
                    hudManager.attachPlayer(player);
                }, null)),
                "teleporting joining player " + player.getName() + " to lobby in " + arena.id()
        );
    }

    @Override
    public void updateWaitingTeamItem(@NotNull UUID playerId, @Nullable TeamColor chosenTeam) {
        Player player = Bukkit.getPlayer(playerId);
        if (player != null && player.isOnline()) {
            hotbarItems.updateWaitingTeamItem(player, chosenTeam);
        }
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
        Player player = Bukkit.getPlayer(playerId);
        if (player == null || !player.isOnline()) {
            return;
        }
        World world = Bukkit.getWorld(arena.worldName());
        TeamArenaData teamData = arena.teams().get(team);
        List<UUID> snapshot = List.copyOf(participants);
        Runnable prepare = () -> {
            if (!player.isOnline()) {
                return;
            }
            spectatorManager.restoreCombatOrLobbyState(player, snapshot, GameMode.ADVENTURE);
            resetPlayerVitals(player, GameMode.ADVENTURE);
            armorVisibility.restoreArmor(player);
            hotbarItems.giveKitSelectionHotbar(player);
            KitSelectorGui.open(player, arena, team, kitManager, kitTracker, loadoutApplier, scheduler);
        };
        if (world != null && teamData != null && teamData.spawn() != null) {
            ErrorLogger.global().handleFuture(
                    player.teleportAsync(teamData.spawn().toLocation(world))
                            .thenRun(() -> scheduler.runForEntity(player, prepare, null)),
                    "teleporting player " + player.getName() + " to round spawn in " + arena.id()
            );
        } else {
            scheduler.runForEntity(player, prepare, null);
        }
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
        Player player = Bukkit.getPlayer(playerId);
        if (player != null && player.isOnline()) {
            KitSelectorGui.open(player, arena, team, kitManager, kitTracker, loadoutApplier, scheduler);
        }
    }

    @Override
    public void refreshKitSelectorForTeam(@NotNull TeamColor team) {
        KitSelectorGui.refreshAllViewersForTeam(team, null, scheduler);
    }

    @Override
    public void refreshKitSelectorForTeam(@NotNull TeamColor team, @NotNull KitSelectionTracker kitTracker) {
        KitSelectorGui.refreshAllViewersForTeam(team, kitTracker, scheduler);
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
        Player player = Bukkit.getPlayer(playerId);
        if (player == null || !player.isOnline()) {
            return;
        }
        List<UUID> snapshot = List.copyOf(participants);
        scheduler.runForEntity(player, () -> {
            if (!player.isOnline()) {
                return;
            }
            player.closeInventory();
            player.setItemOnCursor(ItemStack.empty());
            spectatorManager.syncVisibilityForAlivePlayer(player, snapshot);
            resetPlayerVitals(player, GameMode.SURVIVAL);
            if (kit != null) {
                loadoutApplier.applyLoadout(player, team, arena.centerMaterial(), baseLoadout, kit);
            }
        }, null);
    }

    @Override
    public void eliminateToSpectator(
            @NotNull UUID victimId,
            @NotNull ArenaDefinition arena,
            @NotNull Collection<UUID> participants
    ) {
        Player victim = Bukkit.getPlayer(victimId);
        if (victim == null || !victim.isOnline()) {
            return;
        }
        World world = Bukkit.getWorld(arena.worldName());
        SpawnPoint specSpawn = arena.spectatorSpawn();
        List<UUID> snapshot = List.copyOf(participants);
        Runnable eliminateOnEntity = () -> {
            if (!victim.isOnline()) {
                return;
            }
            armorVisibility.restoreArmor(victim);
            spectatorManager.applySpectatorState(victim, snapshot, true);
            victim.playSound(victim.getLocation(), Sound.ENTITY_PLAYER_DEATH, 0.8f, 1.0f);
        };
        if (world != null && specSpawn != null) {
            MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(victim);
            ErrorLogger.global().handleFuture(
                    victim.teleportAsync(specSpawn.toLocation(world))
                            .thenRun(() -> scheduler.runForEntity(victim, eliminateOnEntity, null)),
                    "teleporting eliminated player " + victim.getName() + " in " + arena.id()
            );
        } else {
            scheduler.runForEntity(victim, eliminateOnEntity, null);
        }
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
        Player player = Bukkit.getPlayer(playerId);
        World world = Bukkit.getWorld(arena.worldName());
        if (player == null || !player.isOnline() || world == null) {
            return;
        }
        List<UUID> snapshot = List.copyOf(participants);
        if (state == MatchState.ACTIVE) {
            SpawnPoint spec = arena.spectatorSpawn();
            Location target = spec != null ? spec.toLocation(world) : player.getLocation();
            ErrorLogger.global().handleFuture(
                    player.teleportAsync(target).thenRun(() -> scheduler.runForEntity(player, () -> {
                        if (!player.isOnline()) {
                            return;
                        }
                        spectatorManager.applySpectatorState(player, snapshot, true);
                        hudManager.attachPlayer(player);
                        MessageManager.global().send(player, "match.reconnected-spectator");
                    }, null)),
                    "teleporting rejoining spectator in " + arena.id()
            );
        } else if (state == MatchState.KIT_SELECTION && team != null) {
            TeamArenaData teamData = arena.teams().get(team);
            Location target = (teamData != null && teamData.spawn() != null)
                    ? teamData.spawn().toLocation(world)
                    : (arena.lobbySpawn() != null ? arena.lobbySpawn().toLocation(world) : player.getLocation());
            ErrorLogger.global().handleFuture(
                    player.teleportAsync(target).thenRun(() -> scheduler.runForEntity(player, () -> {
                        if (!player.isOnline()) {
                            return;
                        }
                        spectatorManager.restoreCombatOrLobbyState(player, snapshot, GameMode.ADVENTURE);
                        resetPlayerVitals(player, GameMode.ADVENTURE);
                        hotbarItems.giveKitSelectionHotbar(player);
                        hudManager.attachPlayer(player);
                        KitSelectorGui.open(player, arena, team, kitManager, kitTracker, loadoutApplier, scheduler);
                        MessageManager.global().send(player, "match.reconnected-kit");
                    }, null)),
                    "teleporting rejoining kit-selection player in " + arena.id()
            );
        } else {
            SpawnPoint spec = arena.spectatorSpawn();
            Location target = spec != null ? spec.toLocation(world) : player.getLocation();
            ErrorLogger.global().handleFuture(
                    player.teleportAsync(target).thenRun(() -> scheduler.runForEntity(player, () -> {
                        if (!player.isOnline()) {
                            return;
                        }
                        spectatorManager.applySpectatorState(player, snapshot, false);
                        hudManager.attachPlayer(player);
                        MessageManager.global().send(player, "match.reconnected-waiting");
                    }, null)),
                    "teleporting rejoining waiting player in " + arena.id()
            );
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
        Player player = Bukkit.getPlayer(playerId);
        if (player == null || !player.isOnline()) {
            return;
        }
        List<UUID> participantSnapshot = List.copyOf(participants);
        boolean syncShutdown = synchronousShutdown || !plugin.isEnabled();
        if (syncShutdown) {
            hudManager.detachPlayer(player, serverMode, true);
            armorVisibility.removeTracking(playerId);
            if (snapshot != null && serverMode == ServerMode.MULTI_ARENA) {
                MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
                spectatorManager.restoreCombatOrLobbyState(player, participantSnapshot, snapshot.gameMode());
                snapshot.restoreTo(player);
                if (!PlatformSupport.isFolia()) {
                    player.teleport(snapshot.location());
                } else {
                    player.teleportAsync(snapshot.location());
                }
            } else {
                MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
                spectatorManager.restoreCombatOrLobbyState(player, participantSnapshot, GameMode.ADVENTURE);
            }
            return;
        }

        hudManager.detachPlayer(player, serverMode, false);
        scheduler.runForEntity(player, () -> {
            if (player.isOnline()) {
                armorVisibility.restoreArmor(player);
            }
        }, null);
        if (snapshot != null && serverMode == ServerMode.MULTI_ARENA) {
            safeTeleportToSnapshot(player, snapshot, participantSnapshot);
        } else if (serverMode == ServerMode.DEDICATED) {
            World world = Bukkit.getWorld(arena.worldName());
            SpawnPoint lobby = arena.lobbySpawn();
            Runnable resetEntity = () -> {
                if (player.isOnline()) {
                    MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
                    spectatorManager.restoreCombatOrLobbyState(player, participantSnapshot, GameMode.ADVENTURE);
                    resetPlayerVitals(player, GameMode.ADVENTURE);
                    player.setInvulnerable(false);
                    player.getInventory().clear();
                    player.getInventory().setArmorContents(new ItemStack[4]);
                }
            };
            if (world != null && lobby != null) {
                MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
                ErrorLogger.global().handleFuture(
                        player.teleportAsync(lobby.toLocation(world))
                                .thenRun(() -> scheduler.runForEntity(player, resetEntity, null)),
                        "teleporting dedicated match player to lobby"
                );
            } else {
                scheduler.runForEntity(player, resetEntity, null);
            }
        } else {
            scheduler.runForEntity(player, () -> {
                if (player.isOnline()) {
                    spectatorManager.restoreCombatOrLobbyState(player, participantSnapshot, GameMode.ADVENTURE);
                }
            }, null);
        }
    }

    @Override
    public void resetDedicatedPlayerToLobby(
            @NotNull UUID playerId,
            @NotNull ArenaDefinition arena,
            @NotNull Collection<UUID> participants
    ) {
        Player player = Bukkit.getPlayer(playerId);
        if (player == null || !player.isOnline()) {
            return;
        }
        List<UUID> participantSnapshot = List.copyOf(participants);
        World world = Bukkit.getWorld(arena.worldName());
        SpawnPoint lobby = arena.lobbySpawn();
        Runnable resetLobbyEntity = () -> {
            if (!player.isOnline()) {
                return;
            }
            MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
            spectatorManager.restoreCombatOrLobbyState(player, participantSnapshot, GameMode.ADVENTURE);
            resetPlayerVitals(player, GameMode.ADVENTURE);
            armorVisibility.restoreArmor(player);
            player.setInvulnerable(false);
            player.getInventory().setArmorContents(new ItemStack[4]);
            hotbarItems.giveWaitingHotbar(player, null);
            hudManager.attachPlayer(player);
        };
        if (world != null && lobby != null) {
            MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
            ErrorLogger.global().handleFuture(
                    player.teleportAsync(lobby.toLocation(world))
                            .thenRun(() -> scheduler.runForEntity(player, resetLobbyEntity, null)),
                    "teleporting dedicated match winner to lobby"
            );
        } else {
            scheduler.runForEntity(player, resetLobbyEntity, null);
        }
    }

    @Override
    public void sendMessageKey(@NotNull UUID playerId, @NotNull String key, @NotNull TagResolver... resolvers) {
        Player player = Bukkit.getPlayer(playerId);
        if (player != null && player.isOnline()) {
            MessageManager.global().send(player, key, resolvers);
        }
    }

    @Override
    public void sendRawMessageKey(@NotNull UUID playerId, @NotNull String key, @NotNull TagResolver... resolvers) {
        Player player = Bukkit.getPlayer(playerId);
        if (player != null && player.isOnline()) {
            MessageManager.global().sendRaw(player, key, resolvers);
        }
    }

    @Override
    public void sendMiniMessage(@NotNull UUID playerId, @NotNull String miniMessage, @NotNull TagResolver... resolvers) {
        Player player = Bukkit.getPlayer(playerId);
        if (player != null && player.isOnline()) {
            SetupMessages.send(player, miniMessage, resolvers);
        }
    }

    @Override
    public void notifyKillerElimination(@NotNull UUID killerId, @NotNull String victimName, int pointsAwarded) {
        Player killerPlayer = Bukkit.getPlayer(killerId);
        if (killerPlayer == null || !killerPlayer.isOnline()) {
            return;
        }
        scheduler.runForEntity(killerPlayer, () -> {
            if (killerPlayer.isOnline()) {
                killerPlayer.playSound(killerPlayer.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.25f);
                killerPlayer.sendActionBar(MessageManager.global().formatRaw(
                        "match.kill-actionbar",
                        Placeholder.unparsed("points", String.valueOf(pointsAwarded)),
                        Placeholder.unparsed("victim", victimName)
                ));
            }
        }, null);
    }

    @Override
    public void sealGates(@NotNull ArenaDefinition arena, boolean seal) {
        World world = Bukkit.getWorld(arena.worldName());
        if (world == null) {
            return;
        }
        for (Map.Entry<TeamColor, TeamArenaData> entry : arena.teams().entrySet()) {
            CuboidRegion gate = entry.getValue().gateRegion();
            if (gate == null) {
                continue;
            }
            Material mat = seal ? entry.getKey().glassMaterial() : Material.AIR;
            Map<Long, List<BlockPos>> byChunk = new HashMap<>();
            gate.forEachBlock(pos -> {
                long key = CuboidRegion.packChunkKey(pos.chunkX(), pos.chunkZ());
                byChunk.computeIfAbsent(key, ignored -> new ArrayList<>()).add(pos);
            });
            for (Map.Entry<Long, List<BlockPos>> chunkEntry : byChunk.entrySet()) {
                int cx = CuboidRegion.unpackChunkX(chunkEntry.getKey());
                int cz = CuboidRegion.unpackChunkZ(chunkEntry.getKey());
                List<BlockPos> positions = chunkEntry.getValue();
                scheduler.runAtChunk(world, cx, cz, () -> {
                    for (BlockPos pos : positions) {
                        world.getBlockAt(pos.x(), pos.y(), pos.z()).setType(mat, false);
                    }
                });
            }
        }
    }

    @Override
    public void cancelTimedOrbs(@NotNull String arenaId) {
        timedOrbManager.cancelAllForArena(arenaId);
    }

    @Override
    public boolean isSpectating(@NotNull UUID playerId) {
        return spectatorManager.isSpectating(playerId);
    }

    @Override
    public void clearSpectators() {
        spectatorManager.clearTracking();
        armorVisibility.clearAll();
    }

    @Override
    public void clearHud() {
        hudManager.clearAll();
    }

    @Override
    public void cleanupOnDisconnect(@NotNull UUID playerId, @NotNull ServerMode serverMode) {
        spectatorManager.removeSpectator(playerId);
        armorVisibility.removeTracking(playerId);
        Player player = Bukkit.getPlayer(playerId);
        if (player != null) {
            hudManager.detachPlayer(player, serverMode, true);
        }
    }

    @Override
    public void detachHud(@NotNull UUID playerId, @NotNull ServerMode serverMode) {
        Player player = Bukkit.getPlayer(playerId);
        if (player != null) {
            hudManager.detachPlayer(player, serverMode, !plugin.isEnabled());
        }
    }

    @Override
    public void attachHud(@NotNull UUID playerId) {
        Player player = Bukkit.getPlayer(playerId);
        if (player != null) {
            hudManager.attachPlayer(player);
        }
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
        hudManager.updateAll(
                arenaDisplayName, state, currentRound, totalRounds, secondsLeft, totalPhaseSeconds,
                maxPlayers, states, teamScores, centerCounts, centerTotal, spectatorIds
        );
        if (plugin.isEnabled()) {
            for (MatchPlayerState entry : states) {
                if (!entry.isDisconnected() && armorVisibility.isArmorHidden(entry.uuid())) {
                    Player p = Bukkit.getPlayer(entry.uuid());
                    if (p != null && p.isOnline()) {
                        scheduler.runForEntity(p, () -> armorVisibility.syncForPlayer(p), null);
                    }
                }
            }
        }
    }

    @Override
    public void syncBlindnessNametags(@NotNull UUID playerId, boolean blinded) {
        Player player = Bukkit.getPlayer(playerId);
        if (player == null || !player.isOnline() || !plugin.isEnabled()) {
            return;
        }
        scheduler.runForEntity(player, () -> hudManager.syncNametagVisibility(player, blinded), null);
    }

    @Override
    public void syncArmorVisibility(@NotNull UUID playerId) {
        Player player = Bukkit.getPlayer(playerId);
        if (player == null || !player.isOnline() || !plugin.isEnabled()) {
            return;
        }
        scheduler.runForEntity(player, () -> armorVisibility.syncForPlayer(player), null);
    }

    @Override
    public void showTitleAndSound(
            @NotNull Collection<MatchPlayerState> recipients,
            @NotNull String titleMiniMessage,
            @NotNull String subtitleMiniMessage,
            @NotNull TitleCue cue
    ) {
        Sound sound = switch (cue) {
            case COUNTDOWN -> Sound.BLOCK_NOTE_BLOCK_PLING;
            case KIT_COUNTDOWN -> Sound.BLOCK_NOTE_BLOCK_HAT;
            case ROUND_START -> Sound.ENTITY_ENDER_DRAGON_GROWL;
            case ROUND_WIN, MATCH_VICTORY -> Sound.UI_TOAST_CHALLENGE_COMPLETE;
            case ROUND_DRAW -> Sound.BLOCK_NOTE_BLOCK_BASS;
            case MATCH_TIE, OPPONENTS_WIPED -> Sound.BLOCK_NOTE_BLOCK_CHIME;
        };
        float pitch = switch (cue) {
            case COUNTDOWN, ROUND_DRAW, MATCH_VICTORY -> 1.0f;
            case KIT_COUNTDOWN, ROUND_START, OPPONENTS_WIPED -> 1.2f;
            case ROUND_WIN, MATCH_TIE -> 1.1f;
        };
        hudManager.showTitleAndSound(recipients, titleMiniMessage, subtitleMiniMessage, sound, pitch);
    }

    @Override
    public void playCaptureTensionCue(
            @NotNull Collection<MatchPlayerState> recipients,
            @NotNull TeamColor team,
            int ownedCount,
            int totalBlocks
    ) {
        hudManager.playCaptureTensionCue(recipients, team, ownedCount, totalBlocks);
    }

    @Override
    public void fireMatchStart(@NotNull ArenaDefinition arena, @NotNull Set<UUID> players, @NotNull GameModeType mode) {
        if (plugin.isEnabled()) {
            scheduler.runGlobal(() -> Bukkit.getPluginManager().callEvent(
                    new BattleBoxMatchStartEvent(arena, players, mode)));
        }
    }

    @Override
    public void fireRoundStart(@NotNull ArenaDefinition arena, int round, int totalRounds) {
        if (plugin.isEnabled()) {
            Bukkit.getPluginManager().callEvent(new BattleBoxRoundStartEvent(arena, round, totalRounds));
        }
    }

    @Override
    public void fireRoundEnd(
            @NotNull ArenaDefinition arena,
            int round,
            @Nullable TeamColor winningTeam,
            @NotNull Map<TeamColor, RoundOutcome> teamOutcomes,
            boolean fullCapture
    ) {
        if (plugin.isEnabled()) {
            Bukkit.getPluginManager().callEvent(new BattleBoxRoundEndEvent(
                    arena, round, winningTeam, teamOutcomes, fullCapture));
        }
    }

    @Override
    public void fireMatchEnd(
            @NotNull ArenaDefinition arena,
            @Nullable TeamColor winningTeam,
            @NotNull Map<UUID, Integer> finalScores
    ) {
        if (plugin.isEnabled()) {
            Bukkit.getPluginManager().callEvent(new BattleBoxMatchEndEvent(arena, winningTeam, finalScores));
        }
    }

    private void safeTeleportToSnapshot(
            @NotNull Player player,
            @NotNull MatchPlayerState.PlayerSnapshot snapshot,
            @NotNull Collection<UUID> participantsSnapshot
    ) {
        MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
        ErrorLogger.global().handleFuture(
                player.teleportAsync(snapshot.location()).thenRun(() -> scheduler.runForEntity(player, () -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    MatchPlayerState.PlayerSnapshot.prepareForSafeTeleport(player);
                    spectatorManager.restoreCombatOrLobbyState(player, participantsSnapshot, snapshot.gameMode());
                    snapshot.restoreTo(player);
                }, null)),
                "restoring snapshot teleport for " + player.getName()
        );
    }

    private static void resetPlayerVitals(@NotNull Player player, @NotNull GameMode mode) {
        player.setGameMode(mode);
        AttributeInstance maxAttr = player.getAttribute(Attribute.MAX_HEALTH);
        double maxHealth = maxAttr != null ? maxAttr.getValue() : 20.0;
        player.setHealth(maxHealth);
        player.setFoodLevel(20);
        player.setSaturation(0.0f);
        player.setExhaustion(0.0f);
        player.setVelocity(new Vector(0.0, 0.0, 0.0));
        player.setNoDamageTicks(10);
        MatchPlayerState.PlayerSnapshot.clearTransientEffects(player);
    }
}
