package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.ui.MatchHotbarItems;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages Adventure-Flight spectators inside a {@link BattleBoxMatch} so hotbar items remain usable
 * across Paper, Purpur, and Folia while hiding spectators from alive combatants.
 */
public final class SpectatorManager {

    private final Plugin plugin;
    private final FoliaScheduler scheduler;
    private final MatchHotbarItems hotbarItems;
    private final Set<UUID> spectators = ConcurrentHashMap.newKeySet();

    public SpectatorManager(
            @NotNull Plugin plugin,
            @NotNull FoliaScheduler scheduler,
            @NotNull MatchHotbarItems hotbarItems
    ) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.hotbarItems = Objects.requireNonNull(hotbarItems, "hotbarItems");
    }

    public boolean isSpectating(@NotNull UUID playerId) {
        return spectators.contains(playerId);
    }

    public void clearTracking() {
        spectators.clear();
    }

    public void removeSpectator(@NotNull UUID playerId) {
        spectators.remove(Objects.requireNonNull(playerId, "playerId"));
    }

    /**
     * Places {@code spectator} into Adventure-Flight spectator mode and hides them from all alive
     * match participants while keeping spectators mutually visible.
     * Must be invoked on {@code spectator}'s owning entity thread (for entity state edits).
     */
    public void applySpectatorState(
            @NotNull Player spectator,
            @NotNull Collection<UUID> participantIds,
            boolean equipSpectatorHotbar
    ) {
        Objects.requireNonNull(spectator, "spectator");
        Objects.requireNonNull(participantIds, "participantIds");

        spectators.add(spectator.getUniqueId());

        spectator.setGameMode(GameMode.ADVENTURE);
        spectator.setAllowFlight(true);
        spectator.setFlying(true);
        spectator.setCollidable(false);
        spectator.setInvulnerable(true);

        AttributeInstance maxAttr = spectator.getAttribute(Attribute.MAX_HEALTH);
        double maxHealth = maxAttr != null ? maxAttr.getValue() : 20.0;
        spectator.setHealth(maxHealth);
        spectator.setFoodLevel(20);
        spectator.setSaturation(0.0f);
        spectator.setExhaustion(0.0f);
        spectator.setAbsorptionAmount(0.0);
        spectator.setArrowsInBody(0);
        spectator.setGlowing(false);
        spectator.setFreezeTicks(0);
        spectator.setVisualFire(false);
        spectator.setFireTicks(0);
        spectator.getActivePotionEffects().forEach(effect -> spectator.removePotionEffect(effect.getType()));

        spectator.getInventory().clear();
        spectator.getInventory().setArmorContents(new ItemStack[4]);
        spectator.getInventory().setItemInOffHand(ItemStack.empty());
        if (equipSpectatorHotbar) {
            hotbarItems.giveSpectatorHotbar(spectator);
        } else {
            hotbarItems.giveWaitingHotbar(spectator);
        }

        for (UUID otherId : participantIds) {
            if (otherId.equals(spectator.getUniqueId())) {
                continue;
            }
            Player other = Bukkit.getPlayer(otherId);
            if (other == null || !other.isOnline()) {
                continue;
            }
            boolean otherSpectating = spectators.contains(otherId);
            spectator.showPlayer(plugin, other);
            if (plugin.isEnabled()) {
                scheduler.runForEntity(other, () -> {
                    if (!other.isOnline() || !spectator.isOnline()) {
                        return;
                    }
                    if (otherSpectating) {
                        other.showPlayer(plugin, spectator);
                    } else {
                        other.hidePlayer(plugin, spectator);
                    }
                }, null);
            }
        }
    }

    /**
     * Hides all currently active spectators from {@code alivePlayer} (e.g. when a round begins).
     * Must be invoked on {@code alivePlayer}'s owning entity thread.
     */
    public void syncVisibilityForAlivePlayer(@NotNull Player alivePlayer, @NotNull Collection<UUID> participantIds) {
        if (!alivePlayer.isOnline()) {
            return;
        }
        for (UUID otherId : participantIds) {
            if (otherId.equals(alivePlayer.getUniqueId())) {
                continue;
            }
            Player other = Bukkit.getPlayer(otherId);
            if (other == null || !other.isOnline()) {
                continue;
            }
            if (spectators.contains(otherId)) {
                alivePlayer.hidePlayer(plugin, other);
            } else {
                alivePlayer.showPlayer(plugin, other);
            }
        }
    }

    /**
     * Exits spectator state for {@code player}, restores visibility to all participants, and sets
     * collidability, invulnerability, flight, and target {@link GameMode}.
     * Must be invoked on {@code player}'s owning entity thread.
     */
    public void restoreCombatOrLobbyState(
            @NotNull Player player,
            @NotNull Collection<UUID> participantIds,
            @NotNull GameMode targetMode
    ) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(participantIds, "participantIds");
        Objects.requireNonNull(targetMode, "targetMode");

        spectators.remove(player.getUniqueId());
        player.setFallDistance(0.0f);
        player.setFireTicks(0);
        player.setVelocity(new Vector(0.0, 0.0, 0.0));
        if (targetMode != GameMode.CREATIVE && targetMode != GameMode.SPECTATOR) {
            player.setFlying(false);
            player.setAllowFlight(false);
        }
        player.setGameMode(targetMode);
        player.setNoDamageTicks(20);
        player.setCollidable(true);
        player.setInvulnerable(false);

        for (UUID otherId : participantIds) {
            if (otherId.equals(player.getUniqueId())) {
                continue;
            }
            Player other = Bukkit.getPlayer(otherId);
            if (other == null || !other.isOnline()) {
                continue;
            }
            player.showPlayer(plugin, other);
            if (plugin.isEnabled()) {
                scheduler.runForEntity(other, () -> {
                    if (other.isOnline() && player.isOnline()) {
                        other.showPlayer(plugin, player);
                    }
                }, null);
            } else if (!io.github.subham1920.battlebox1920.core.PlatformSupport.isFolia()) {
                other.showPlayer(plugin, player);
            }
        }
    }
}
