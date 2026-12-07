package io.github.subham1920.battlebox1920.setup.gui;

import io.github.subham1920.battlebox1920.core.ErrorLogger;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.jetbrains.annotations.NotNull;

/**
 * Routes clicks inside custom {@link SetupMenuHolder} inventories without relying on titles.
 */
public final class SetupGuiListener implements Listener {

    @EventHandler
    public void onInventoryClick(@NotNull InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof SetupMenuHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getInventory()) {
            return;
        }
        if (event.getWhoClicked() instanceof Player player) {
            try {
                holder.handleClick(event, player);
            } catch (Throwable t) {
                ErrorLogger.global().logAndNotify(
                        player,
                        "handling setup GUI click in " + holder.getClass().getSimpleName(),
                        "An unexpected error occurred in the setup menu.",
                        t
                );
            }
        }
    }

    @EventHandler
    public void onInventoryDrag(@NotNull InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof SetupMenuHolder) {
            event.setCancelled(true);
        }
    }
}
