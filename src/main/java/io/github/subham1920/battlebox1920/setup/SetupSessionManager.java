package io.github.subham1920.battlebox1920.setup;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.arena.ArenaValidationResult;
import io.github.subham1920.battlebox1920.arena.BlockPos;
import io.github.subham1920.battlebox1920.arena.CuboidRegion;
import io.github.subham1920.battlebox1920.arena.SpawnPoint;
import io.github.subham1920.battlebox1920.arena.SpawnProtectionChecker;
import io.github.subham1920.battlebox1920.arena.TeamArenaData;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.arena.world.WorldImportManager;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.core.ErrorLogger;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.core.PlatformSupport;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Manages assisted arena setup sessions, PDC hotbar tools, inventory snapshots,
 * and Folia-safe {@code EntityScheduler} particle previews.
 */
public final class SetupSessionManager {

    private static final Color BOUNDS_COLOR = Color.fromRGB(0x55FFFF);
    private static final Color CENTER_COLOR = Color.fromRGB(0xFFAA00);
    private static final Color LOBBY_COLOR = Color.fromRGB(0xFFFFFF);
    private static final Color SPECTATOR_COLOR = Color.fromRGB(0xAA55FF);

    private final ArenaManager arenaManager;
    private final FoliaScheduler scheduler;
    private final Supplier<BattleBoxConfig> configSupplier;
    private final NamespacedKey toolKey;
    private final ConcurrentHashMap<UUID, SetupSession> sessions = new ConcurrentHashMap<>();
    private volatile Predicate<UUID> inMatchCheck = uuid -> false;
    private volatile Predicate<String> arenaBusyCheck = arenaId -> false;
    private volatile BiConsumer<Player, String> quickTestCallback = (p, arenaId) -> { };
    private volatile @Nullable WorldImportManager worldImportManager;

    public SetupSessionManager(
            @NotNull Plugin plugin,
            @NotNull ArenaManager arenaManager,
            @NotNull FoliaScheduler scheduler,
            @NotNull Supplier<BattleBoxConfig> configSupplier
    ) {
        Objects.requireNonNull(plugin, "plugin");
        this.arenaManager = Objects.requireNonNull(arenaManager, "arenaManager");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.configSupplier = Objects.requireNonNull(configSupplier, "configSupplier");
        this.toolKey = new NamespacedKey(plugin, "setup_tool");
    }

    public void setMatchGuards(
            @NotNull Predicate<UUID> inMatchCheck,
            @NotNull Predicate<String> arenaBusyCheck
    ) {
        this.inMatchCheck = Objects.requireNonNull(inMatchCheck, "inMatchCheck");
        this.arenaBusyCheck = Objects.requireNonNull(arenaBusyCheck, "arenaBusyCheck");
    }

    public void setQuickTestCallback(@NotNull BiConsumer<Player, String> quickTestCallback) {
        this.quickTestCallback = Objects.requireNonNull(quickTestCallback, "quickTestCallback");
    }

    public void launchQuickTest(@NotNull Player player, @NotNull String arenaId) {
        quickTestCallback.accept(player, arenaId);
    }

    public void setWorldImportManager(@NotNull WorldImportManager worldImportManager) {
        this.worldImportManager = Objects.requireNonNull(worldImportManager, "worldImportManager");
    }

    public @Nullable WorldImportManager worldImportManager() {
        return worldImportManager;
    }

    public boolean canEnterSetup(@NotNull Player player, @NotNull ArenaDefinition arena) {
        if (inMatchCheck.test(player.getUniqueId())) {
            SetupMessages.send(player, "<red>Leave your current match (<white>/bb leave</white>) before entering setup mode.</red>");
            return false;
        }
        if (arenaBusyCheck.test(arena.id())) {
            SetupMessages.send(
                    player,
                    "<red>Arena <yellow><id></yellow> currently has a live match! Run <white>/bb disable <id></white> or <white>/bb stop <id></white> first.</red>",
                    Placeholder.unparsed("id", arena.id())
            );
            return false;
        }
        return true;
    }

    public @NotNull Optional<SetupSession> activeSession(@NotNull Player player) {
        return Optional.ofNullable(sessions.get(player.getUniqueId()));
    }

    public boolean isInSetup(@NotNull Player player) {
        return sessions.containsKey(player.getUniqueId());
    }

    public @Nullable SetupToolType identifyTool(@Nullable ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return null;
        }
        String value = item.getItemMeta().getPersistentDataContainer().get(toolKey, PersistentDataType.STRING);
        return SetupToolType.fromId(value);
    }

    public void enterSetup(@NotNull Player player, @NotNull ArenaDefinition arena) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(arena, "arena");

        if (!canEnterSetup(player, arena)) {
            return;
        }

        if (sessions.containsKey(player.getUniqueId())) {
            exitSetup(player, false);
        }

        ItemStack[] storage = cloneArray(player.getInventory().getStorageContents());
        ItemStack[] armor = cloneArray(player.getInventory().getArmorContents());
        ItemStack offhand = player.getInventory().getItemInOffHand().clone();
        GameMode previousMode = player.getGameMode();
        boolean allowFlight = player.getAllowFlight();
        boolean flying = player.isFlying();

        ArenaDefinition working = arena.worldName().isBlank()
                ? arena.withWorldName(player.getWorld().getName())
                : arena;

        SetupSession session = new SetupSession(
                player.getUniqueId(),
                working,
                storage,
                armor,
                offhand,
                previousMode,
                allowFlight,
                flying
        );
        List<TeamColor> allowedTeams = working.requiredTeams();
        if (!allowedTeams.isEmpty()) {
            session.setActiveTeam(allowedTeams.getFirst());
        }
        sessions.put(player.getUniqueId(), session);

        player.getInventory().clear();
        player.getInventory().setArmorContents(new ItemStack[4]);
        player.getInventory().setItemInOffHand(ItemStack.empty());
        if (player.getGameMode() != GameMode.CREATIVE) {
            player.setGameMode(GameMode.CREATIVE);
        }
        player.setAllowFlight(true);
        player.setFlying(true);

        giveTools(player, session);

        ScheduledTask particleTask = scheduler.runForEntityTimer(
                player,
                ignored -> renderParticles(player, session),
                null,
                5L,
                10L
        );
        session.setParticleTask(particleTask);

        SetupMessages.send(player, "<green>Entered setup mode for arena <yellow><id></yellow>.</green>",
                Placeholder.unparsed("id", working.id()));
        SetupMessages.sendRaw(player, "<gray>Use the hotbar tools to configure bounds, 3x3 center, spawns, and gates.</gray>");
    }

    public boolean saveSession(@NotNull Player player) {
        SetupSession session = sessions.get(player.getUniqueId());
        if (session == null) {
            return false;
        }
        try {
            ArenaDefinition saved = arenaManager.save(session.workingArena());
            session.setWorkingArena(saved);
            saveWholeWorldIfNeeded(saved);
            printValidationSummary(player, saved);
            return true;
        } catch (IOException ex) {
            ErrorLogger.global().logAndNotify(
                    player,
                    "saving arena " + session.workingArena().id() + " during setup",
                    "Failed to save arena " + session.workingArena().id() + ".",
                    ex
            );
            return false;
        }
    }

    public void exitSetup(@NotNull Player player, boolean saveBeforeExit) {
        SetupSession session = sessions.remove(player.getUniqueId());
        if (session == null) {
            return;
        }
        session.cancelParticleTask();

        if (saveBeforeExit) {
            try {
                ArenaDefinition saved = arenaManager.save(session.workingArena());
                saveWholeWorldIfNeeded(saved);
                printValidationSummary(player, saved);
            } catch (IOException ex) {
                ErrorLogger.global().logAndNotify(
                        player,
                        "saving arena " + session.workingArena().id() + " on setup exit",
                        "Failed to save arena " + session.workingArena().id() + ".",
                        ex
                );
            }
        } else {
            SetupMessages.send(player, "<yellow>Exited setup mode for <gold><id></gold>.</yellow>",
                    Placeholder.unparsed("id", session.workingArena().id()));
        }

        restorePlayerState(player, session);
    }

    /**
     * Restores all active setup sessions synchronously during plugin disable.
     */
    public void exitAll() {
        for (UUID uuid : List.copyOf(sessions.keySet())) {
            SetupSession session = sessions.remove(uuid);
            if (session == null) {
                continue;
            }
            session.cancelParticleTask();
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                restorePlayerState(player, session);
            }
        }
    }

    public void updateWorkingArenaIfActive(@NotNull Player player, @NotNull ArenaDefinition updated) {
        SetupSession session = sessions.get(player.getUniqueId());
        if (session != null && session.workingArena().id().equals(updated.id())) {
            session.setWorkingArena(updated);
            List<TeamColor> allowed = updated.requiredTeams();
            if (!allowed.isEmpty() && !allowed.contains(session.activeTeam())) {
                session.setActiveTeam(allowed.getFirst());
                if (player.isOnline()) {
                    refreshTeamSpawnTool(player, session);
                }
            }
        }
    }

    public void refreshTeamSpawnTool(@NotNull Player player, @NotNull SetupSession session) {
        player.getInventory().setItem(SetupToolType.TEAM_SPAWN_TOOL.slot(), buildTeamSpawnTool(session.activeTeam()));
    }

    public @NotNull ArenaManager arenaManager() {
        return arenaManager;
    }

    public @NotNull FoliaScheduler scheduler() {
        return scheduler;
    }

    public @NotNull Supplier<BattleBoxConfig> configSupplier() {
        return configSupplier;
    }

    private static void saveWholeWorldIfNeeded(@NotNull ArenaDefinition arena) {
        if (!arena.wholeWorld() || PlatformSupport.isFolia()) {
            return;
        }
        World world = Bukkit.getWorld(arena.worldName());
        if (world != null) {
            world.save();
        }
    }

    private void giveTools(@NotNull Player player, @NotNull SetupSession session) {
        player.getInventory().setItem(SetupToolType.ARENA_BOUNDS_WAND.slot(), createTool(
                SetupToolType.ARENA_BOUNDS_WAND,
                Material.BLAZE_ROD,
                "<aqua><bold>Arena Bounds Wand</bold></aqua>",
                List.of(
                        "<yellow>Left-Click Block:</yellow> <white>Set Pos 1</white>",
                        "<yellow>Right-Click Block:</yellow> <white>Set Pos 2</white>"
                )
        ));
        player.getInventory().setItem(SetupToolType.CENTER_TOOL.slot(), createTool(
                SetupToolType.CENTER_TOOL,
                Material.GOLDEN_SHOVEL,
                "<gold><bold>3x3 Center Tool</bold></gold>",
                List.of(
                        "<yellow>Right-Click Block:</yellow> <white>Auto 3x3 Center</white>",
                        "<yellow>Shift+Right-Click:</yellow> <white>Toggle Manual Corners</white>"
                )
        ));
        player.getInventory().setItem(SetupToolType.LOBBY_SPECTATOR_TOOL.slot(), createTool(
                SetupToolType.LOBBY_SPECTATOR_TOOL,
                Material.COMPASS,
                "<light_purple><bold>Lobby & Spectator Tool</bold></light_purple>",
                List.of(
                        "<yellow>Left-Click:</yellow> <white>Set Waiting Lobby</white>",
                        "<yellow>Right-Click:</yellow> <white>Set Spectator Spawn</white>"
                )
        ));
        player.getInventory().setItem(SetupToolType.TEAM_SPAWN_TOOL.slot(), buildTeamSpawnTool(session.activeTeam()));
        player.getInventory().setItem(SetupToolType.GATE_WAND.slot(), createTool(
                SetupToolType.GATE_WAND,
                Material.STICK,
                "<green><bold>Starting Gate Wand</bold></green>",
                List.of(
                        "<yellow>Left-Click Block:</yellow> <white>Gate Pos 1 (Active Team)</white>",
                        "<yellow>Right-Click Block:</yellow> <white>Gate Pos 2 (Active Team)</white>"
                )
        ));
        player.getInventory().setItem(SetupToolType.CHECKLIST_GUI.slot(), createTool(
                SetupToolType.CHECKLIST_GUI,
                Material.NETHER_STAR,
                "<aqua><bold>Setup Checklist & Settings</bold></aqua>",
                List.of("<yellow>Right-Click:</yellow> <white>Open Checklist & Dialog</white>")
        ));
        player.getInventory().setItem(SetupToolType.SAVE_EXIT.slot(), createTool(
                SetupToolType.SAVE_EXIT,
                Material.EMERALD,
                "<green><bold>Save & Exit Setup</bold></green>",
                List.of("<yellow>Right-Click:</yellow> <white>Save YAML & Restore Inventory</white>")
        ));
    }

    private @NotNull ItemStack buildTeamSpawnTool(@NotNull TeamColor team) {
        String tag = team.textColor().toString().toLowerCase();
        return createTool(
                SetupToolType.TEAM_SPAWN_TOOL,
                team.woolMaterial(),
                "<" + tag + "><bold>Team Spawn Tool (" + team.displayName() + ")</bold></" + tag + ">",
                List.of(
                        "<yellow>Right-Click:</yellow> <white>Set Team Spawn (auto-detects floor block)</white>",
                        "<yellow>Shift+Right-Click:</yellow> <white>Cycle Active Team</white>"
                )
        );
    }

    private @NotNull ItemStack createTool(
            @NotNull SetupToolType type,
            @NotNull Material material,
            @NotNull String name,
            @NotNull List<String> loreLines
    ) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(SetupMessages.guiText(name));
        meta.lore(loreLines.stream().map(SetupMessages::guiText).toList());
        meta.getPersistentDataContainer().set(toolKey, PersistentDataType.STRING, type.id());
        stack.setItemMeta(meta);
        return stack;
    }

    private void renderParticles(@NotNull Player player, @NotNull SetupSession session) {
        ArenaDefinition arena = session.workingArena();
        if (!player.isOnline() || !player.getWorld().getName().equals(arena.worldName())) {
            return;
        }
        if (arena.arenaBounds() != null) {
            drawRegionOutline(player, arena.arenaBounds(), BOUNDS_COLOR, true);
        }
        if (arena.centerRegion() != null) {
            drawRegionOutline(player, arena.centerRegion(), CENTER_COLOR, false);
        }
        TeamArenaData activeData = arena.teams().get(session.activeTeam());
        if (activeData != null && activeData.gateRegion() != null) {
            drawRegionOutline(player, activeData.gateRegion(), session.activeTeam().dustColor(), false);
        }
        if (arena.lobbySpawn() != null) {
            drawSpawnMarker(player, arena.lobbySpawn(), LOBBY_COLOR);
        }
        if (arena.spectatorSpawn() != null) {
            drawSpawnMarker(player, arena.spectatorSpawn(), SPECTATOR_COLOR);
        }
        for (TeamColor color : arena.requiredTeams()) {
            TeamArenaData data = arena.teams().get(color);
            if (data != null && data.spawn() != null) {
                drawSpawnMarker(player, data.spawn(), color.dustColor());
            }
        }
    }

    private static void drawRegionOutline(
            @NotNull Player player,
            @NotNull CuboidRegion region,
            @NotNull Color color,
            boolean coarse
    ) {
        Particle.DustOptions dust = new Particle.DustOptions(color, 1.0f);
        double minX = region.min().x();
        double minY = region.min().y();
        double minZ = region.min().z();
        double maxX = region.max().x() + 1.0;
        double maxY = region.max().y() + 1.0;
        double maxZ = region.max().z() + 1.0;

        int maxSpan = Math.max(region.sizeX(), Math.max(region.sizeY(), region.sizeZ()));
        double step = coarse ? Math.max(1.0, maxSpan / 12.0) : 0.75;

        for (double x = minX; x <= maxX; x += step) {
            spawnDust(player, x, minY, minZ, dust);
            spawnDust(player, x, minY, maxZ, dust);
            spawnDust(player, x, maxY, minZ, dust);
            spawnDust(player, x, maxY, maxZ, dust);
        }
        for (double z = minZ; z <= maxZ; z += step) {
            spawnDust(player, minX, minY, z, dust);
            spawnDust(player, maxX, minY, z, dust);
            spawnDust(player, minX, maxY, z, dust);
            spawnDust(player, maxX, maxY, z, dust);
        }
        for (double y = minY; y <= maxY; y += step) {
            spawnDust(player, minX, y, minZ, dust);
            spawnDust(player, maxX, y, minZ, dust);
            spawnDust(player, minX, y, maxZ, dust);
            spawnDust(player, maxX, y, maxZ, dust);
        }
    }

    private static void drawSpawnMarker(@NotNull Player player, @NotNull SpawnPoint spawn, @NotNull Color color) {
        Particle.DustOptions dust = new Particle.DustOptions(color, 1.2f);
        for (double dy = 0.2; dy <= 1.8; dy += 0.4) {
            spawnDust(player, spawn.x(), spawn.y() + dy, spawn.z(), dust);
        }
    }

    private static void spawnDust(
            @NotNull Player player,
            double x,
            double y,
            double z,
            @NotNull Particle.DustOptions dust
    ) {
        if (player.getLocation().distanceSquared(new org.bukkit.Location(player.getWorld(), x, y, z)) <= 64.0 * 64.0) {
            player.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, dust);
        }
    }

    private static void printValidationSummary(@NotNull Player player, @NotNull ArenaDefinition arena) {
        ArenaValidationResult result = arena.validate();
        SetupMessages.send(player, "<green>Saved arena <yellow><id></yellow>.</green>",
                Placeholder.unparsed("id", arena.id()));
        for (ArenaValidationResult.ValidationCheck check : result.checks()) {
            String icon = check.passed() ? "<green>✔</green>" : "<red>✘</red>";
            String detail = check.detail() != null ? " <gray>(" + check.detail() + ")</gray>" : "";
            SetupMessages.sendRaw(player, "  " + icon + " <white>" + check.label() + "</white>" + detail);
        }
        if (result.valid()) {
            SetupMessages.sendRaw(player, "<green><bold>Arena is complete and ready to enable!</bold></green>");
        } else {
            SetupMessages.sendRaw(player, "<yellow>" + result.missingChecks().size() + " requirement(s) remaining.</yellow>");
        }
        SpawnProtectionChecker.warnIfOverlapping(arena, player);
    }

    private static void restorePlayerState(@NotNull Player player, @NotNull SetupSession session) {
        player.getInventory().clear();
        player.getInventory().setStorageContents(session.savedStorage());
        player.getInventory().setArmorContents(session.savedArmor());
        player.getInventory().setItemInOffHand(session.savedOffhand());
        player.setGameMode(session.savedGameMode());
        player.setAllowFlight(session.savedAllowFlight());
        if (session.savedAllowFlight()) {
            player.setFlying(session.savedFlying());
        }
    }

    private static @NotNull ItemStack[] cloneArray(@NotNull ItemStack[] items) {
        ItemStack[] copy = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) {
            copy[i] = items[i] != null ? items[i].clone() : null;
        }
        return copy;
    }
}
