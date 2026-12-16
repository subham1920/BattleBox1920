package io.github.subham1920.battlebox1920.setup;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.BlockPos;
import io.github.subham1920.battlebox1920.arena.CuboidRegion;
import io.github.subham1920.battlebox1920.arena.SpawnPoint;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.setup.gui.ArenaChecklistGui;
import io.github.subham1920.battlebox1920.setup.gui.SetupMenuHolder;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

/**
 * Handles setup wand interactions, inventory protection, and disconnect cleanup.
 */
public final class SetupSessionListener implements Listener {

    private final SetupSessionManager sessionManager;

    public SetupSessionListener(@NotNull SetupSessionManager sessionManager) {
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager");
    }

    @EventHandler
    public void onPlayerInteract(@NotNull PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player player = event.getPlayer();
        SetupSession session = sessionManager.activeSession(player).orElse(null);
        if (session == null) {
            return;
        }
        SetupToolType tool = sessionManager.identifyTool(event.getItem());
        if (tool == null) {
            return;
        }

        event.setCancelled(true);
        Action action = event.getAction();
        boolean left = action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK;
        boolean right = action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK;
        if (!left && !right) {
            return;
        }

        Block clickedBlock = event.getClickedBlock();
        switch (tool) {
            case ARENA_BOUNDS_WAND -> handleBoundsWand(player, session, clickedBlock, left);
            case CENTER_TOOL -> handleCenterTool(player, session, clickedBlock, left, right);
            case LOBBY_SPECTATOR_TOOL -> handleLobbySpectatorTool(player, session, left);
            case TEAM_SPAWN_TOOL -> handleTeamSpawnTool(player, session, right);
            case GATE_WAND -> handleGateWand(player, session, clickedBlock, left);
            case CHECKLIST_GUI -> {
                if (right) {
                    ArenaChecklistGui.open(
                            player,
                            session.workingArena(),
                            sessionManager.arenaManager(),
                            sessionManager,
                            sessionManager.scheduler(),
                            sessionManager.configSupplier()
                    );
                }
            }
            case SAVE_EXIT -> {
                if (right) {
                    sessionManager.exitSetup(player, true);
                }
            }
        }
    }

    @EventHandler
    public void onDropItem(@NotNull PlayerDropItemEvent event) {
        if (sessionManager.isInSetup(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClick(@NotNull InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player
                && sessionManager.isInSetup(player)
                && !(event.getInventory().getHolder() instanceof SetupMenuHolder)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryDrag(@NotNull InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player
                && sessionManager.isInSetup(player)
                && !(event.getInventory().getHolder() instanceof SetupMenuHolder)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerQuit(@NotNull PlayerQuitEvent event) {
        sessionManager.exitSetup(event.getPlayer(), false);
    }

    private void handleBoundsWand(
            @NotNull Player player,
            @NotNull SetupSession session,
            @org.jetbrains.annotations.Nullable Block block,
            boolean left
    ) {
        if (block == null) {
            SetupMessages.send(player, "<yellow>Click a block to select Arena Bounds corners.</yellow>");
            return;
        }
        BlockPos pos = BlockPos.fromLocation(block.getLocation());
        if (left) {
            session.setBoundsPos1(pos);
            SetupMessages.send(player, "<aqua>Arena Bounds Pos1</aqua> set to <white>" + formatBlock(pos) + "</white>.");
        } else {
            session.setBoundsPos2(pos);
            SetupMessages.send(player, "<aqua>Arena Bounds Pos2</aqua> set to <white>" + formatBlock(pos) + "</white>.");
        }
        if (session.boundsPos1() != null && session.boundsPos2() != null) {
            CuboidRegion bounds = new CuboidRegion(session.boundsPos1(), session.boundsPos2());
            ArenaDefinition updated = session.workingArena()
                    .withWorldName(block.getWorld().getName())
                    .withArenaBounds(bounds);
            session.setWorkingArena(updated);
            SetupMessages.send(player, "<green>Arena Bounds updated</green> (<white>" + bounds.volume() + " blocks</white>).");
        }
    }

    private void handleCenterTool(
            @NotNull Player player,
            @NotNull SetupSession session,
            @org.jetbrains.annotations.Nullable Block block,
            boolean left,
            boolean right
    ) {
        if (right && player.isSneaking()) {
            session.toggleCenterManualCornerMode();
            String modeText = session.isCenterManualCornerMode()
                    ? "<gold>Manual Corner Mode</gold> (Left=Pos1, Right=Pos2)"
                    : "<green>Auto 3x3 Mode</green> (Right-Click center block)";
            SetupMessages.send(player, "Center tool switched to " + modeText + ".");
            return;
        }

        if (block == null) {
            SetupMessages.send(player, "<yellow>Click a block to set the capture center.</yellow>");
            return;
        }

        BlockPos pos = BlockPos.fromLocation(block.getLocation());
        if (!session.isCenterManualCornerMode()) {
            if (!right) {
                return;
            }
            CuboidRegion center3x3 = CuboidRegion.fromCenter3x3(pos);
            session.setWorkingArena(session.workingArena()
                    .withWorldName(block.getWorld().getName())
                    .withCenterRegion(center3x3));
            SetupMessages.send(player, "<gold>3x3 Center Region</gold> set around <white>" + formatBlock(pos) + "</white>.");
            return;
        }

        if (left) {
            session.setCenterPos1(pos);
            SetupMessages.send(player, "<gold>Center Pos1</gold> set to <white>" + formatBlock(pos) + "</white>.");
        } else {
            session.setCenterPos2(pos);
            SetupMessages.send(player, "<gold>Center Pos2</gold> set to <white>" + formatBlock(pos) + "</white>.");
        }
        if (session.centerPos1() != null && session.centerPos2() != null) {
            CuboidRegion region = new CuboidRegion(session.centerPos1(), session.centerPos2());
            session.setWorkingArena(session.workingArena()
                    .withWorldName(block.getWorld().getName())
                    .withCenterRegion(region));
            SetupMessages.send(player, "<green>Center Region updated</green> (<white>"
                    + region.sizeX() + "x" + region.sizeY() + "x" + region.sizeZ() + "</white>).");
        }
    }

    private void handleLobbySpectatorTool(
            @NotNull Player player,
            @NotNull SetupSession session,
            boolean left
    ) {
        SpawnPoint spawn = SpawnPoint.fromLocation(player.getLocation());
        if (left) {
            session.setWorkingArena(session.workingArena()
                    .withWorldName(player.getWorld().getName())
                    .withLobbySpawn(spawn));
            SetupMessages.send(player, "<aqua>Waiting Lobby Spawn</aqua> set at your position.");
        } else {
            session.setWorkingArena(session.workingArena()
                    .withWorldName(player.getWorld().getName())
                    .withSpectatorSpawn(spawn));
            SetupMessages.send(player, "<light_purple>Spectator Spawn</light_purple> set at your position.");
        }
    }

    private void handleTeamSpawnTool(
            @NotNull Player player,
            @NotNull SetupSession session,
            boolean right
    ) {
        if (!right) {
            return;
        }
        java.util.List<TeamColor> allowedTeams = session.workingArena().requiredTeams();
        if (player.isSneaking()) {
            TeamColor next = session.activeTeam().next(allowedTeams);
            session.setActiveTeam(next);
            sessionManager.refreshTeamSpawnTool(player, session);
            SetupMessages.send(player, "Active team switched to <color:" + next.textColor().asHexString() + "><bold><team></bold></color>.",
                    Placeholder.unparsed("team", next.displayName()));
            return;
        }

        Block blockBelow = player.getLocation().clone().subtract(0, 0.25, 0).getBlock();
        TeamColor.fromBlockMaterial(blockBelow.getType())
                .filter(allowedTeams::contains)
                .ifPresent(detected -> {
                    if (detected != session.activeTeam()) {
                        session.setActiveTeam(detected);
                        sessionManager.refreshTeamSpawnTool(player, session);
                        SetupMessages.send(player, "<gray>Auto-detected team</gray> <color:" + detected.textColor().asHexString()
                                        + "><bold><team></bold></color> <gray>from floor block.</gray>",
                                Placeholder.unparsed("team", detected.displayName()));
                    }
                });

        TeamColor active = allowedTeams.contains(session.activeTeam())
                ? session.activeTeam()
                : allowedTeams.getFirst();
        if (active != session.activeTeam()) {
            session.setActiveTeam(active);
            sessionManager.refreshTeamSpawnTool(player, session);
        }
        SpawnPoint spawn = SpawnPoint.fromLocation(player.getLocation());
        session.setWorkingArena(session.workingArena()
                .withWorldName(player.getWorld().getName())
                .withTeamSpawn(active, spawn));
        SetupMessages.send(player, "<color:" + active.textColor().asHexString() + "><bold><team></bold></color> spawn set at your position.",
                Placeholder.unparsed("team", active.displayName()));
    }

    private void handleGateWand(
            @NotNull Player player,
            @NotNull SetupSession session,
            @org.jetbrains.annotations.Nullable Block block,
            boolean left
    ) {
        if (block == null) {
            SetupMessages.send(player, "<yellow>Click a block to select Starting Gate corners.</yellow>");
            return;
        }
        BlockPos pos = BlockPos.fromLocation(block.getLocation());
        if (left) {
            session.setGatePos1(pos);
            SetupMessages.send(player, "<green>Gate Pos1</green> set to <white>" + formatBlock(pos) + "</white>.");
        } else {
            session.setGatePos2(pos);
            SetupMessages.send(player, "<green>Gate Pos2</green> set to <white>" + formatBlock(pos) + "</white>.");
        }
        if (session.gatePos1() != null && session.gatePos2() != null) {
            java.util.List<TeamColor> allowedTeams = session.workingArena().requiredTeams();
            TeamColor active = allowedTeams.contains(session.activeTeam())
                    ? session.activeTeam()
                    : allowedTeams.getFirst();
            CuboidRegion gate = new CuboidRegion(session.gatePos1(), session.gatePos2());
            session.setWorkingArena(session.workingArena()
                    .withWorldName(block.getWorld().getName())
                    .withTeamGate(active, gate));
            SetupMessages.send(player, "<color:" + active.textColor().asHexString() + "><bold><team></bold></color> starting gate updated (<white>"
                            + gate.volume() + " blocks</white>).",
                    Placeholder.unparsed("team", active.displayName()));
        }
    }

    private static @NotNull String formatBlock(@NotNull BlockPos pos) {
        return pos.x() + ", " + pos.y() + ", " + pos.z();
    }
}
