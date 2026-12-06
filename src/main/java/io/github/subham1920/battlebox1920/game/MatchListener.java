package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.BlockPos;
import io.github.subham1920.battlebox1920.arena.CuboidRegion;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.arena.reset.ArenaResetStrategy;
import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * Match combat, 1-life spectator elimination, block capture/cobweb rules, and join/quit lifecycle listener.
 */
public final class MatchListener implements Listener {

    private final MatchManager matchManager;
    private final ArenaResetStrategy resetStrategy;

    public MatchListener(
            @NotNull MatchManager matchManager,
            @NotNull ArenaResetStrategy resetStrategy
    ) {
        this.matchManager = Objects.requireNonNull(matchManager, "matchManager");
        this.resetStrategy = Objects.requireNonNull(resetStrategy, "resetStrategy");
    }

    @EventHandler
    public void onPlayerJoin(@NotNull PlayerJoinEvent event) {
        matchManager.handleJoin(event.getPlayer());
    }

    @EventHandler
    public void onPlayerQuit(@NotNull PlayerQuitEvent event) {
        matchManager.handleQuit(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamage(@NotNull EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        BattleBoxMatch match = matchManager.matchForPlayer(victim.getUniqueId()).orElse(null);
        if (match == null) {
            return;
        }

        if (match.state() != MatchState.ACTIVE) {
            event.setCancelled(true);
            return;
        }

        MatchPlayerState victimState = match.playerState(victim.getUniqueId()).orElse(null);
        if (victimState == null || !victimState.isAlive()) {
            event.setCancelled(true);
            return;
        }

        UUID attackerUuid = resolveAttackerUuid(event);
        if (attackerUuid != null && !attackerUuid.equals(victim.getUniqueId())) {
            if (match.areTeammates(victim.getUniqueId(), attackerUuid)) {
                event.setCancelled(true);
                return;
            }
            victimState.recordDamageFrom(attackerUuid, System.currentTimeMillis());
        }

        boolean lethal = (victim.getHealth() - event.getFinalDamage()) <= 0.0
                || event.getCause() == EntityDamageEvent.DamageCause.VOID;
        if (lethal) {
            event.setCancelled(true);
            match.handleElimination(victim, attackerUuid);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(@NotNull PlayerDeathEvent event) {
        Player victim = event.getPlayer();
        BattleBoxMatch match = matchManager.matchForPlayer(victim.getUniqueId()).orElse(null);
        if (match == null) {
            return;
        }
        event.setCancelled(true);
        match.handleElimination(victim, null);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(@NotNull BlockBreakEvent event) {
        Player player = event.getPlayer();
        BattleBoxMatch match = matchManager.matchForPlayer(player.getUniqueId()).orElse(null);
        if (match == null) {
            return;
        }

        if (match.state() != MatchState.ACTIVE) {
            event.setCancelled(true);
            return;
        }

        MatchPlayerState mp = match.playerState(player.getUniqueId()).orElse(null);
        if (mp == null || !mp.isAlive()) {
            event.setCancelled(true);
            return;
        }

        Block block = event.getBlock();
        ArenaDefinition arena = match.arena();
        BlockPos pos = BlockPos.fromLocation(block.getLocation());
        CuboidRegion center = arena.centerRegion();

        if (center != null && center.contains(pos)) {
            if (isCenterMaterialBlock(block.getType(), arena.centerMaterial())) {
                resetStrategy.recordBlockChange(block.getLocation(), block.getBlockData());
                event.setDropItems(false);
                match.onCenterBlockBroken(pos);
                return;
            }
        }

        if (block.getType() == Material.COBWEB
                && arena.arenaBounds() != null
                && arena.arenaBounds().contains(pos)) {
            resetStrategy.recordBlockChange(block.getLocation(), block.getBlockData());
            event.setDropItems(false);
            return;
        }

        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlace(@NotNull BlockPlaceEvent event) {
        Player player = event.getPlayer();
        BattleBoxMatch match = matchManager.matchForPlayer(player.getUniqueId()).orElse(null);
        if (match == null) {
            return;
        }

        if (match.state() != MatchState.ACTIVE) {
            event.setCancelled(true);
            return;
        }

        MatchPlayerState mp = match.playerState(player.getUniqueId()).orElse(null);
        if (mp == null || !mp.isAlive()) {
            event.setCancelled(true);
            return;
        }

        Block placed = event.getBlockPlaced();
        ArenaDefinition arena = match.arena();
        BlockPos pos = BlockPos.fromLocation(placed.getLocation());
        CuboidRegion center = arena.centerRegion();

        if (center != null && center.contains(pos)) {
            Material expected = arena.centerMaterial() == CenterMaterialType.WOOL
                    ? mp.team().woolMaterial()
                    : mp.team().concreteMaterial();
            if (placed.getType() == expected) {
                resetStrategy.recordBlockChange(placed.getLocation(), event.getBlockReplacedState().getBlockData());
                match.onCenterBlockPlaced(pos, mp);
                return;
            }
        }

        if (placed.getType() == Material.COBWEB
                && arena.arenaBounds() != null
                && arena.arenaBounds().contains(pos)) {
            resetStrategy.recordBlockChange(placed.getLocation(), event.getBlockReplacedState().getBlockData());
            return;
        }

        event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDropItem(@NotNull PlayerDropItemEvent event) {
        if (matchManager.matchForPlayer(event.getPlayer().getUniqueId()).isPresent()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickupItem(@NotNull EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player
                && matchManager.matchForPlayer(player.getUniqueId()).isPresent()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onProjectileLaunch(@NotNull ProjectileLaunchEvent event) {
        if (event.getEntity() instanceof AbstractArrow arrow
                && arrow.getShooter() instanceof Player shooter
                && matchManager.matchForPlayer(shooter.getUniqueId()).isPresent()) {
            arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFoodLevelChange(@NotNull FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player
                && matchManager.matchForPlayer(player.getUniqueId()).isPresent()) {
            event.setCancelled(true);
            player.setFoodLevel(20);
        }
    }

    private static @Nullable UUID resolveAttackerUuid(@NotNull EntityDamageEvent event) {
        Entity causing = event.getDamageSource().getCausingEntity();
        if (causing instanceof Player player) {
            return player.getUniqueId();
        }
        if (event instanceof EntityDamageByEntityEvent byEntity) {
            Entity damager = byEntity.getDamager();
            if (damager instanceof Player player) {
                return player.getUniqueId();
            }
            if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
                return shooter.getUniqueId();
            }
        }
        return null;
    }

    private static boolean isCenterMaterialBlock(@NotNull Material mat, @NotNull CenterMaterialType type) {
        if (type == CenterMaterialType.WOOL) {
            return mat == Material.WHITE_WOOL || TeamColor.fromBlockMaterial(mat).isPresent()
                    && mat.name().endsWith("_WOOL");
        }
        return mat == Material.WHITE_CONCRETE
                || (TeamColor.fromBlockMaterial(mat).isPresent() && mat.name().endsWith("_CONCRETE"));
    }
}
