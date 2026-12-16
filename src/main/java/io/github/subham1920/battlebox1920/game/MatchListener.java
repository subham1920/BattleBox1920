package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.BlockPos;
import io.github.subham1920.battlebox1920.arena.CuboidRegion;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.arena.reset.ArenaResetStrategy;
import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import io.github.subham1920.battlebox1920.config.MessageManager;
import io.github.subham1920.battlebox1920.core.ErrorLogger;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import io.github.subham1920.battlebox1920.ui.ArenaSelectorGui;
import io.github.subham1920.battlebox1920.ui.MatchHotbarItemType;
import io.github.subham1920.battlebox1920.ui.MatchHotbarItems;
import io.github.subham1920.battlebox1920.ui.MatchTabManager;
import io.github.subham1920.battlebox1920.ui.SpectatorTeleporterGui;
import io.github.subham1920.battlebox1920.ui.StatsGui;
import io.github.subham1920.battlebox1920.ui.TeamSelectorGui;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.potion.PotionEffectType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Match combat, 1-life spectator elimination, block capture/cobweb rules, and join/quit lifecycle listener.
 */
public final class MatchListener implements Listener {

    private final MatchManager matchManager;
    private final ArenaResetStrategy resetStrategy;
    private final MatchHotbarItems hotbarItems;
    private final FoliaScheduler scheduler;

    public MatchListener(
            @NotNull MatchManager matchManager,
            @NotNull ArenaResetStrategy resetStrategy,
            @NotNull MatchHotbarItems hotbarItems,
            @NotNull FoliaScheduler scheduler
    ) {
        this.matchManager = Objects.requireNonNull(matchManager, "matchManager");
        this.resetStrategy = Objects.requireNonNull(resetStrategy, "resetStrategy");
        this.hotbarItems = Objects.requireNonNull(hotbarItems, "hotbarItems");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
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

        if (event.getCause() == EntityDamageEvent.DamageCause.FALL) {
            if (match.state() != MatchState.ACTIVE
                    || match.isSpectating(victim.getUniqueId())
                    || !matchManager.configSupplier().get().rules().fallDamage()) {
                event.setCancelled(true);
                return;
            }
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
        if (attackerUuid != null && match.isSpectating(attackerUuid) && isDirectSpectatorHit(event)) {
            event.setCancelled(true);
            return;
        }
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
            return;
        }

        if (event instanceof EntityDamageByEntityEvent byEntity
                && byEntity.getDamager() instanceof AbstractArrow arrow
                && arrow.getShooter() instanceof Player shooter
                && !shooter.getUniqueId().equals(victim.getUniqueId())) {
            double remainingHearts = Math.max(0.0, victim.getHealth() - event.getFinalDamage()) / 2.0;
            String formatted = String.format(Locale.US, "%.1f", remainingHearts);
            scheduler.runForEntity(shooter, () -> {
                if (shooter.isOnline()) {
                    shooter.sendActionBar(MessageManager.global().formatRaw(
                            "match.hit-actionbar",
                            Placeholder.unparsed("victim", victim.getName()),
                            Placeholder.unparsed("hearts", formatted)
                    ));
                }
            }, null);
        }

        if (ArmorVisibilityManager.hasInvisibility(victim)) {
            scheduler.runForEntityDelayed(victim, () -> {
                if (victim.isOnline()) {
                    match.syncArmorVisibility(victim.getUniqueId());
                }
            }, null, 1L);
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
        Player killer = victim.getKiller();
        match.handleElimination(victim, killer != null ? killer.getUniqueId() : null);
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
                && arena.containsBlock(block.getWorld().getName(), pos)) {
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
                && arena.containsBlock(placed.getWorld().getName(), pos)) {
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
            player.setSaturation(0.0f);
            player.setExhaustion(0.0f);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityRegainHealth(@NotNull EntityRegainHealthEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (matchManager.matchForPlayer(player.getUniqueId()).isEmpty()) {
            return;
        }
        if (shouldCancelNaturalRegen(
                event.getRegainReason(),
                matchManager.configSupplier().get().rules().naturalRegeneration())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityPotionEffect(@NotNull EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        BattleBoxMatch match = matchManager.matchForPlayer(player.getUniqueId()).orElse(null);
        if (match == null) {
            return;
        }
        PotionEffectType modified = event.getModifiedType();
        String effectKey = modified.getKey().getKey();
        EntityPotionEffectEvent.Action action = event.getAction();
        boolean addedOrUpdated = action == EntityPotionEffectEvent.Action.ADDED
                || action == EntityPotionEffectEvent.Action.CHANGED;

        if ("blindness".equals(effectKey)) {
            match.syncBlindnessNametags(player.getUniqueId(), addedOrUpdated);
            scheduler.runForEntityDelayed(player, () -> {
                if (player.isOnline()) {
                    match.syncBlindnessNametags(player.getUniqueId(), MatchTabManager.hasBlindness(player));
                }
            }, null, 1L);
        } else if ("invisibility".equals(effectKey)) {
            if (addedOrUpdated) {
                match.syncArmorVisibility(player.getUniqueId());
            }
            scheduler.runForEntityDelayed(player, () -> {
                if (player.isOnline()) {
                    match.syncArmorVisibility(player.getUniqueId());
                }
            }, null, 1L);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerItemHeld(@NotNull PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        BattleBoxMatch match = matchManager.matchForPlayer(player.getUniqueId()).orElse(null);
        if (match != null && ArmorVisibilityManager.hasInvisibility(player)) {
            scheduler.runForEntityDelayed(player, () -> {
                if (player.isOnline()) {
                    match.syncArmorVisibility(player.getUniqueId());
                }
            }, null, 1L);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onHotbarInteract(@NotNull PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player player = event.getPlayer();
        BattleBoxMatch match = matchManager.matchForPlayer(player.getUniqueId()).orElse(null);
        if (match == null) {
            return;
        }
        MatchHotbarItemType type = hotbarItems.identify(event.getItem()).orElse(null);
        Action action = event.getAction();
        if (type != null && (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK)) {
            event.setCancelled(true);
            triggerHotbarAction(player, match, type);
            return;
        }
        if (match.isSpectating(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpectatorInteractEntity(@NotNull PlayerInteractEntityEvent event) {
        BattleBoxMatch match = matchManager.matchForPlayer(event.getPlayer().getUniqueId()).orElse(null);
        if (match != null && match.isSpectating(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpectatorInteractAtEntity(@NotNull PlayerInteractAtEntityEvent event) {
        BattleBoxMatch match = matchManager.matchForPlayer(event.getPlayer().getUniqueId()).orElse(null);
        if (match != null && match.isSpectating(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwapHandItems(@NotNull PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        BattleBoxMatch match = matchManager.matchForPlayer(player.getUniqueId()).orElse(null);
        if (match == null) {
            return;
        }
        if (match.isSpectating(player.getUniqueId()) || match.state() != MatchState.ACTIVE) {
            event.setCancelled(true);
            return;
        }
        if (ArmorVisibilityManager.hasInvisibility(player)) {
            scheduler.runForEntityDelayed(player, () -> {
                if (player.isOnline()) {
                    match.syncArmorVisibility(player.getUniqueId());
                }
            }, null, 1L);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerAdvancement(@NotNull PlayerAdvancementDoneEvent event) {
        if (matchManager.isInMatch(event.getPlayer().getUniqueId())) {
            event.message(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCraftItem(@NotNull CraftItemEvent event) {
        if (event.getWhoClicked() instanceof Player player
                && matchManager.isInMatch(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(@NotNull InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        Inventory top = event.getView().getTopInventory();
        InventoryHolder holder = top.getHolder();
        if (holder instanceof SpectatorTeleporterGui gui) {
            event.setCancelled(true);
            if (event.getClickedInventory() != null && event.getClickedInventory().equals(top)) {
                gui.handleClick(event, player);
            }
            return;
        }
        if (holder instanceof ArenaSelectorGui gui) {
            event.setCancelled(true);
            if (event.getClickedInventory() != null && event.getClickedInventory().equals(top)) {
                gui.handleClick(event, player);
            }
            return;
        }
        if (holder instanceof TeamSelectorGui gui) {
            event.setCancelled(true);
            if (event.getClickedInventory() != null && event.getClickedInventory().equals(top)) {
                gui.handleClick(event, player);
            }
            return;
        }
        if (holder instanceof StatsGui gui) {
            event.setCancelled(true);
            if (event.getClickedInventory() != null && event.getClickedInventory().equals(top)) {
                gui.handleClick(event, player);
            }
            return;
        }

        BattleBoxMatch match = matchManager.matchForPlayer(player.getUniqueId()).orElse(null);
        if (match == null) {
            return;
        }
        if (event.getSlotType() == InventoryType.SlotType.CRAFTING) {
            event.setCancelled(true);
            return;
        }
        MatchHotbarItemType clickedType = hotbarItems.identify(event.getCurrentItem()).orElse(null);
        MatchHotbarItemType hotbarSwapType = event.getHotbarButton() >= 0
                ? hotbarItems.identify(player.getInventory().getItem(event.getHotbarButton())).orElse(null)
                : null;
        if (clickedType != null || hotbarSwapType != null || match.state() != MatchState.ACTIVE) {
            if (holder != null && !(holder instanceof Player)) {
                if (clickedType != null || hotbarSwapType != null) {
                    event.setCancelled(true);
                }
                return;
            }
            event.setCancelled(true);
            if (clickedType != null
                    && event.getClickedInventory() != null
                    && event.getClickedInventory().equals(player.getInventory())) {
                triggerHotbarAction(player, match, clickedType);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryDrag(@NotNull InventoryDragEvent event) {
        InventoryHolder holder = event.getView().getTopInventory().getHolder();
        if (holder instanceof SpectatorTeleporterGui
                || holder instanceof ArenaSelectorGui
                || holder instanceof TeamSelectorGui
                || holder instanceof StatsGui) {
            event.setCancelled(true);
            return;
        }
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (hotbarItems.identify(event.getOldCursor()).isPresent()) {
            event.setCancelled(true);
            return;
        }
        BattleBoxMatch match = matchManager.matchForPlayer(player.getUniqueId()).orElse(null);
        if (match != null && match.state() != MatchState.ACTIVE) {
            event.setCancelled(true);
        }
    }

    private void triggerHotbarAction(
            @NotNull Player player,
            @NotNull BattleBoxMatch match,
            @NotNull MatchHotbarItemType type
    ) {
        try {
            switch (type) {
                case CHOOSE_TEAM -> TeamSelectorGui.open(player, match, scheduler);
                case SELECT_KIT -> match.openKitSelector(player);
                case SPECTATE_PLAYER -> SpectatorTeleporterGui.open(player, match, scheduler);
                case LEAVE_MATCH -> matchManager.leaveMatch(player);
            }
        } catch (Throwable t) {
            ErrorLogger.global().logAndNotify(
                    player,
                    "handling match hotbar item " + type.name(),
                    "An unexpected error occurred handling that item.",
                    t
            );
        }
    }

    static boolean shouldCancelNaturalRegen(
            @NotNull EntityRegainHealthEvent.RegainReason reason,
            boolean naturalRegenerationAllowed
    ) {
        if (naturalRegenerationAllowed) {
            return false;
        }
        return reason == EntityRegainHealthEvent.RegainReason.SATIATED
                || reason == EntityRegainHealthEvent.RegainReason.REGEN
                || reason == EntityRegainHealthEvent.RegainReason.EATING;
    }

    private static boolean isDirectSpectatorHit(@NotNull EntityDamageEvent event) {
        if (event.getDamageSource().getDamageType() == DamageType.MAGIC
                || event.getCause() == EntityDamageEvent.DamageCause.MAGIC) {
            return false;
        }
        if (event instanceof EntityDamageByEntityEvent byEntity) {
            return byEntity.getDamager() instanceof Player;
        }
        return !event.getDamageSource().isIndirect();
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
