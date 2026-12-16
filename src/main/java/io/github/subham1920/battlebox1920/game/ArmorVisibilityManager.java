package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hides worn armor packets via {@link Player#sendEquipmentChange} while a match player
 * has invisibility, and restores real armor equipment packets once the effect ends.
 */
public final class ArmorVisibilityManager {

    private final Plugin plugin;
    private final FoliaScheduler scheduler;
    private final Set<UUID> hiddenArmorPlayers = ConcurrentHashMap.newKeySet();

    public ArmorVisibilityManager(@NotNull Plugin plugin, @NotNull FoliaScheduler scheduler) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
    }

    public boolean isArmorHidden(@NotNull UUID playerId) {
        return hiddenArmorPlayers.contains(Objects.requireNonNull(playerId, "playerId"));
    }

    public void clearAll() {
        hiddenArmorPlayers.clear();
    }

    public void removeTracking(@NotNull UUID playerId) {
        hiddenArmorPlayers.remove(Objects.requireNonNull(playerId, "playerId"));
    }

    /**
     * Marks {@code target}'s armor hidden and sends empty armor equipment packets to all
     * other online viewers in {@code target}'s world.
     */
    public void hideArmor(@NotNull Player target) {
        Objects.requireNonNull(target, "target");
        UUID targetId = target.getUniqueId();
        hiddenArmorPlayers.add(targetId);
        broadcastArmorMap(target, createEmptyArmorMap(), true);
    }

    /**
     * Clears hidden tracking and restores {@code target}'s actual equipped armor to all
     * other online viewers in {@code target}'s world. Must read {@code target}'s inventory on its entity thread.
     */
    public void restoreArmor(@NotNull Player target) {
        Objects.requireNonNull(target, "target");
        hiddenArmorPlayers.remove(target.getUniqueId());
        Map<EquipmentSlot, ItemStack> realArmor = captureArmor(target);
        broadcastArmorMap(target, realArmor, false);
    }

    public static boolean hasInvisibility(@NotNull Player player) {
        for (PotionEffect effect : player.getActivePotionEffects()) {
            if (effect != null && effect.getType() != null
                    && "invisibility".equals(effect.getType().getKey().getKey())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Reconciles armor packet visibility with whether {@code target} currently holds
     * invisibility. Must run on {@code target}'s entity thread.
     */
    public void syncForPlayer(@NotNull Player target) {
        Objects.requireNonNull(target, "target");
        if (!target.isOnline()) {
            hiddenArmorPlayers.remove(target.getUniqueId());
            return;
        }
        if (hasInvisibility(target)) {
            hideArmor(target);
        } else if (hiddenArmorPlayers.contains(target.getUniqueId())) {
            restoreArmor(target);
        }
    }

    public static @NotNull Map<EquipmentSlot, ItemStack> captureArmor(@NotNull Player target) {
        PlayerInventory inv = target.getInventory();
        EnumMap<EquipmentSlot, ItemStack> map = new EnumMap<>(EquipmentSlot.class);
        map.put(EquipmentSlot.HEAD, cloneOrEmpty(inv.getHelmet()));
        map.put(EquipmentSlot.CHEST, cloneOrEmpty(inv.getChestplate()));
        map.put(EquipmentSlot.LEGS, cloneOrEmpty(inv.getLeggings()));
        map.put(EquipmentSlot.FEET, cloneOrEmpty(inv.getBoots()));
        return Collections.unmodifiableMap(map);
    }

    private void broadcastArmorMap(
            @NotNull Player target,
            @NotNull Map<EquipmentSlot, ItemStack> armorMap,
            boolean expectHidden
    ) {
        UUID targetId = target.getUniqueId();
        String worldName = target.getWorld().getName();
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (viewer.getUniqueId().equals(targetId) || !viewer.isOnline()) {
                continue;
            }
            if (!viewer.getWorld().getName().equals(worldName)) {
                continue;
            }
            if (plugin.isEnabled()) {
                scheduler.runForEntity(viewer, () -> {
                    if (viewer.isOnline()
                            && target.isOnline()
                            && hiddenArmorPlayers.contains(targetId) == expectHidden) {
                        viewer.sendEquipmentChange(target, armorMap);
                    }
                }, null);
            } else {
                viewer.sendEquipmentChange(target, armorMap);
            }
        }
    }

    private static @NotNull Map<EquipmentSlot, ItemStack> createEmptyArmorMap() {
        EnumMap<EquipmentSlot, ItemStack> map = new EnumMap<>(EquipmentSlot.class);
        map.put(EquipmentSlot.HEAD, ItemStack.empty());
        map.put(EquipmentSlot.CHEST, ItemStack.empty());
        map.put(EquipmentSlot.LEGS, ItemStack.empty());
        map.put(EquipmentSlot.FEET, ItemStack.empty());
        return Collections.unmodifiableMap(map);
    }

    private static @NotNull ItemStack cloneOrEmpty(@org.jetbrains.annotations.Nullable ItemStack item) {
        return item == null || item.isEmpty() ? ItemStack.empty() : item.clone();
    }
}
