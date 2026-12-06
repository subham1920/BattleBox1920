package io.github.subham1920.battlebox1920.setup.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

/**
 * Marker {@link InventoryHolder} contract for BattleBox1920 Chest GUIs.
 * Menus are always identified via {@code holder instanceof SetupMenuHolder}, never by title.
 */
public interface SetupMenuHolder extends InventoryHolder {

    void handleClick(@NotNull InventoryClickEvent event, @NotNull Player player);
}
