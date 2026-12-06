package io.github.subham1920.battlebox1920.kit;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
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
                gui.handleClick(event, player);
            }
            return;
        }

        if (loadoutApplier.isLockedArmor(event.getCurrentItem())
                || loadoutApplier.isLockedArmor(event.getCursor())) {
            event.setCancelled(true);
        }
    }
}
