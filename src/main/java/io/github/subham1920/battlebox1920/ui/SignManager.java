package io.github.subham1920.battlebox1920.ui;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.core.ErrorLogger;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.game.BattleBoxMatch;
import io.github.subham1920.battlebox1920.game.MatchManager;
import io.github.subham1920.battlebox1920.game.MatchState;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * Persists and updates lobby join signs bound to Battle Box arenas using Folia-safe
 * location-region scheduling ({@link FoliaScheduler#runAtLocation}).
 */
public final class SignManager {

    public record SignKey(@NotNull String worldName, int x, int y, int z) {
        public static @NotNull SignKey fromLocation(@NotNull Location loc) {
            World world = Objects.requireNonNull(loc.getWorld(), "world");
            return new SignKey(world.getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        }
    }

    private final Path signsFile;
    private final FoliaScheduler scheduler;
    private final Logger logger;
    private final ConcurrentHashMap<SignKey, String> signToArena = new ConcurrentHashMap<>();

    public SignManager(
            @NotNull Path signsFile,
            @NotNull FoliaScheduler scheduler,
            @NotNull Logger logger
    ) {
        this.signsFile = Objects.requireNonNull(signsFile, "signsFile");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    public void load() {
        signToArena.clear();
        if (Files.notExists(signsFile)) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(signsFile.toFile());
        ConfigurationSection section = yaml.getConfigurationSection("signs");
        if (section == null) {
            return;
        }
        for (String key : section.getKeys(false)) {
            ConfigurationSection entry = section.getConfigurationSection(key);
            if (entry == null) {
                continue;
            }
            String world = entry.getString("world");
            String arenaId = entry.getString("arena");
            if (world == null || world.isBlank() || arenaId == null || arenaId.isBlank()) {
                continue;
            }
            int x = entry.getInt("x");
            int y = entry.getInt("y");
            int z = entry.getInt("z");
            signToArena.put(new SignKey(world, x, y, z), arenaId);
        }
        logger.info("Loaded " + signToArena.size() + " Battle Box join sign(s) from signs.yml.");
    }

    public synchronized void save() {
        try {
            Path parent = signsFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            YamlConfiguration yaml = new YamlConfiguration();
            List<Map.Entry<SignKey, String>> entries = new ArrayList<>(signToArena.entrySet());
            for (int i = 0; i < entries.size(); i++) {
                SignKey key = entries.get(i).getKey();
                String base = "signs.s" + i + ".";
                yaml.set(base + "world", key.worldName());
                yaml.set(base + "x", key.x());
                yaml.set(base + "y", key.y());
                yaml.set(base + "z", key.z());
                yaml.set(base + "arena", entries.get(i).getValue());
            }
            yaml.save(signsFile.toFile());
        } catch (IOException ex) {
            new ErrorLogger(logger).log("saving signs.yml", ex);
        }
    }

    public void bindSign(
            @NotNull Location location,
            @NotNull ArenaDefinition arena,
            @Nullable BattleBoxMatch match,
            int configuredTeamSize
    ) {
        SignKey key = SignKey.fromLocation(location);
        signToArena.put(key, arena.id());
        save();
        updateSingleSign(key, arena.id(), arena, match, configuredTeamSize);
    }

    public @NotNull Optional<String> unbindSign(@NotNull Location location) {
        if (location.getWorld() == null) {
            return Optional.empty();
        }
        String removed = signToArena.remove(SignKey.fromLocation(location));
        if (removed != null) {
            save();
        }
        return Optional.ofNullable(removed);
    }

    public @NotNull Optional<String> findArenaForSign(@NotNull Location location) {
        if (location.getWorld() == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(signToArena.get(SignKey.fromLocation(location)));
    }

    public void updateSignsForArena(
            @NotNull String arenaId,
            @NotNull ArenaManager arenaManager,
            @NotNull MatchManager matchManager
    ) {
        ArenaDefinition arena = arenaManager.find(arenaId).orElse(null);
        BattleBoxMatch match = matchManager.matchForArena(arenaId).orElse(null);
        int teamSize = Math.max(1, matchManager.configSupplier().get().rules().teamSize());
        for (Map.Entry<SignKey, String> entry : signToArena.entrySet()) {
            if (entry.getValue().equals(arenaId)) {
                updateSingleSign(entry.getKey(), arenaId, arena, match, teamSize);
            }
        }
    }

    public void updateAllSigns(
            @NotNull ArenaManager arenaManager,
            @NotNull MatchManager matchManager
    ) {
        int teamSize = Math.max(1, matchManager.configSupplier().get().rules().teamSize());
        for (Map.Entry<SignKey, String> entry : signToArena.entrySet()) {
            String arenaId = entry.getValue();
            ArenaDefinition arena = arenaManager.find(arenaId).orElse(null);
            BattleBoxMatch match = matchManager.matchForArena(arenaId).orElse(null);
            updateSingleSign(entry.getKey(), arenaId, arena, match, teamSize);
        }
    }

    private void updateSingleSign(
            @NotNull SignKey key,
            @NotNull String arenaId,
            @Nullable ArenaDefinition arena,
            @Nullable BattleBoxMatch match,
            int configuredTeamSize
    ) {
        World world = Bukkit.getWorld(key.worldName());
        if (world == null) {
            return;
        }
        int chunkX = key.x() >> 4;
        int chunkZ = key.z() >> 4;
        if (!world.isChunkLoaded(chunkX, chunkZ)) {
            return;
        }

        scheduler.runAtLocation(new Location(world, key.x(), key.y(), key.z()), () -> {
            if (!world.isChunkLoaded(chunkX, chunkZ)) {
                return;
            }
            Block block = world.getBlockAt(key.x(), key.y(), key.z());
            if (!(block.getState() instanceof Sign sign)) {
                return;
            }

            String arenaLabel = arena != null ? arena.displayName() : arenaId;
            String statusLine;
            String countLine;
            if (arena == null || !arena.isReadyAndEnabled()) {
                statusLine = "<dark_gray>Offline</dark_gray>";
                countLine = "<gray>Unavailable</gray>";
            } else {
                int players = match != null ? match.playerCount() : 0;
                int maxPlayers = match != null
                        ? match.maxPlayers()
                        : io.github.subham1920.battlebox1920.arena.TeamColor.requiredTeams(arena.gameMode()).size() * configuredTeamSize;
                MatchState state = match != null ? match.state() : MatchState.WAITING;
                statusLine = switch (state) {
                    case WAITING -> players >= maxPlayers ? "<gold>Full</gold>" : "<green>Waiting</green>";
                    case STARTING -> "<gold>Starting</gold>";
                    case KIT_SELECTION, ACTIVE, ROUND_END -> "<red>In Game</red>";
                    case MATCH_END, RESETTING -> "<yellow>Resetting</yellow>";
                };
                String modeTag = arena.gameMode() == GameModeType.ROUND_ROBIN_4X4 ? "4x4" : "4v4";
                countLine = "<white>" + players + "/" + maxPlayers + "</white> <dark_gray>|</dark_gray> <aqua>" + modeTag + "</aqua>";
            }

            SignSide front = sign.getSide(Side.FRONT);
            front.line(0, SetupMessages.parse("<gradient:#ff5555:#ffaa00><bold>[BattleBox]</bold></gradient>"));
            front.line(1, SetupMessages.parse("<white><name></white>", Placeholder.unparsed("name", arenaLabel)));
            front.line(2, SetupMessages.parse(statusLine));
            front.line(3, SetupMessages.parse(countLine));
            sign.update(false, false);
        });
    }
}
