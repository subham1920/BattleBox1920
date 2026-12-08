package io.github.subham1920.battlebox1920.kit;

import io.github.subham1920.battlebox1920.core.ErrorLogger;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

/**
 * Handles {@link KitSelectorGui} clicks and prevents removing PDC-locked match armor.
 */
public final class KitGuiListener implements Listener {

    private final KitLoadoutApplier loadoutApplier;

    public KitGuiListener(@NotNull KitLoadoutApplier loadoutApplier) {
        this.loadoutApplier = Objects.requireNonNull(loadoutApplier, "loadoutApplier");
    }

    @EventHandler
    public void onInventoryClick(@NotNull InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof KitSelectorGui gui) {
            event.setCancelled(true);
            if (event.getClickedInventory() == event.getInventory()
                    && event.getWhoClicked() instanceof Player player) {
                try {
                    gui.handleClick(event, player);
                } catch (Throwable t) {
                    ErrorLogger.global().logAndNotify(
                            player,
                            "handling kit selector GUI click",
                            "Failed to select kit.",
                            t
                    );
                }
            }
            return;
        }

        if (loadoutApplier.isLockedArmor(event.getCurrentItem())
                || loadoutApplier.isLockedArmor(event.getCursor())) {
            event.setCancelled(true);
            return;
        }

        if (event.getClick() == ClickType.NUMBER_KEY && event.getWhoClicked() instanceof Player player) {
            int button = event.getHotbarButton();
            if (button >= 0 && loadoutApplier.isLockedArmor(player.getInventory().getItem(button))) {
                event.setCancelled(true);
            }
        }
        if (event.getClick() == ClickType.SWAP_OFFHAND && event.getWhoClicked() instanceof Player player) {
            if (loadoutApplier.isLockedArmor(player.getInventory().getItemInOffHand())
                    || loadoutApplier.isLockedArmor(event.getCurrentItem())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onInventoryDrag(@NotNull InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof KitSelectorGui
                || loadoutApplier.isLockedArmor(event.getOldCursor())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwapHandItems(@NotNull PlayerSwapHandItemsEvent event) {
        if (loadoutApplier.isLockedArmor(event.getMainHandItem())
                || loadoutApplier.isLockedArmor(event.getOffHandItem())) {
            event.setCancelled(true);
        }
    }
}
