package io.github.subham1920.battlebox1920.item;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Handles right-click Spark activation, left-click offensive Spark hits,
 * and Snowball projectile launches/impacts for Orbs and Timed Orbs.
 */
public final class CustomItemListener implements Listener {

    private static final long INTERACT_COOLDOWN_MS = 150L;

    private final CustomItemRegistry registry;
    private final CustomItemFactory factory;
    private final TimedOrbManager timedOrbManager;
    private final Supplier<CombatContext> combatContextSupplier;
    private final ConcurrentHashMap<UUID, Long> lastTriggerMillis = new ConcurrentHashMap<>();

    public CustomItemListener(
            @NotNull CustomItemRegistry registry,
            @NotNull CustomItemFactory factory,
            @NotNull TimedOrbManager timedOrbManager,
            @NotNull Supplier<CombatContext> combatContextSupplier
    ) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.factory = Objects.requireNonNull(factory, "factory");
        this.timedOrbManager = Objects.requireNonNull(timedOrbManager, "timedOrbManager");
        this.combatContextSupplier = Objects.requireNonNull(combatContextSupplier, "combatContextSupplier");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteract(@NotNull PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        ItemStack held = event.getItem();
        CustomItemDefinition def = registry.identify(held).orElse(null);
        if (def == null) {
            // If triggering a Spark/Orb in the main hand while center Concrete/Wool is in off-hand,
            // suppress the secondary off-hand block placement event too.
            if (event.getHand() == EquipmentSlot.OFF_HAND
                    && registry.identify(event.getPlayer().getInventory().getItemInMainHand()).isPresent()) {
                event.setCancelled(true);
            }
            return;
        }

        // Prevent vanilla off-hand throws/use of custom Orbs or Sparks
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player player = event.getPlayer();
        CombatContext context = combatContextSupplier.get();
        if (!context.canUseCustomItems(player)) {
            return;
        }

        if (def.type() == CustomItemType.SPARK) {
            if (def.offensiveLeftClick()) {
                return;
            }
            if (!consumeCooldown(player.getUniqueId())) {
                return;
            }
            consumeOneFromMainHand(player);
            ItemEffectExecutor.applySingleTarget(def, player, player.getUniqueId(), player, context);
            ItemEffectExecutor.spawnBurstVisuals(def, player.getLocation());
            return;
        }

        if (!consumeCooldown(player.getUniqueId())) {
            return;
        }
        consumeOneFromMainHand(player);
        String arenaId = context.activeArenaId(player.getLocation());
        player.launchProjectile(Snowball.class, player.getLocation().getDirection().multiply(1.45), snowball ->
                factory.tagProjectile(snowball, def, player.getUniqueId(), arenaId)
        );
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 0.9f, 1.15f);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamageByEntity(@NotNull EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker) || !(event.getEntity() instanceof LivingEntity target)) {
            return;
        }
        ItemStack held = attacker.getInventory().getItemInMainHand();
        CustomItemDefinition def = registry.identify(held).orElse(null);
        if (def == null || def.type() != CustomItemType.SPARK || !def.offensiveLeftClick()) {
            return;
        }

        CombatContext context = combatContextSupplier.get();
        if (!context.canUseCustomItems(attacker)
                || !context.canAffect(attacker.getUniqueId(), target, def.targetFilter())) {
            return;
        }
        if (!consumeCooldown(attacker.getUniqueId())) {
            return;
        }

        consumeOneFromMainHand(attacker);
        context.recordDamage(target.getUniqueId(), attacker.getUniqueId());
        ItemEffectExecutor.applySingleTarget(def, target, attacker.getUniqueId(), attacker, context);
        ItemEffectExecutor.spawnBurstVisuals(def, target.getLocation());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onProjectileHit(@NotNull ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Snowball snowball)) {
            return;
        }
        String rawId = snowball.getPersistentDataContainer().get(registry.itemKey(), PersistentDataType.STRING);
        CustomItemDefinition def = registry.find(rawId).orElse(null);
        if (def == null) {
            return;
        }

        String rawThrower = snowball.getPersistentDataContainer().get(registry.throwerKey(), PersistentDataType.STRING);
        UUID throwerUuid = parseUuid(rawThrower);
        String arenaId = snowball.getPersistentDataContainer().get(registry.arenaKey(), PersistentDataType.STRING);
        Location impact = snowball.getLocation();
        BlockFace hitFace = event.getHitBlockFace();
        CombatContext context = combatContextSupplier.get();

        if (!context.isArenaCombatActive(arenaId)) {
            snowball.remove();
            return;
        }

        if (def.type() == CustomItemType.ORB) {
            ItemEffectExecutor.triggerAreaOfEffect(def, impact, throwerUuid, snowball, context);
        } else if (def.type() == CustomItemType.TIMED_ORB) {
            timedOrbManager.spawnTimedOrb(def, impact, hitFace, throwerUuid, arenaId, context);
        }
    }

    @EventHandler
    public void onPlayerQuit(@NotNull PlayerQuitEvent event) {
        lastTriggerMillis.remove(event.getPlayer().getUniqueId());
    }

    private boolean consumeCooldown(@NotNull UUID playerId) {
        long now = System.currentTimeMillis();
        Long previous = lastTriggerMillis.get(playerId);
        if (previous != null && (now - previous) < INTERACT_COOLDOWN_MS) {
            return false;
        }
        lastTriggerMillis.put(playerId, now);
        return true;
    }

    private static void consumeOneFromMainHand(@NotNull Player player) {
        if (player.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getAmount() <= 1) {
            player.getInventory().setItemInMainHand(ItemStack.empty());
        } else {
            hand.setAmount(hand.getAmount() - 1);
        }
    }

    private static @org.jetbrains.annotations.Nullable UUID parseUuid(@org.jetbrains.annotations.Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
