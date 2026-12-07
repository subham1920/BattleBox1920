package io.github.subham1920.battlebox1920.setup.gui;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.core.ErrorLogger;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import io.github.subham1920.battlebox1920.setup.SetupSessionManager;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Confirmation menu before permanently deleting an arena YAML file.
 */
public final class DeleteConfirmGui implements SetupMenuHolder {

    private static final int CONFIRM_SLOT = 11;
    private static final int CANCEL_SLOT = 15;

    private final Inventory inventory;
    private final ArenaDefinition arena;
    private final ArenaManager arenaManager;
    private final SetupSessionManager setupManager;
    private final FoliaScheduler scheduler;
    private final Supplier<BattleBoxConfig> configSupplier;

    private DeleteConfirmGui(
            @NotNull ArenaDefinition arena,
            @NotNull ArenaManager arenaManager,
            @NotNull SetupSessionManager setupManager,
            @NotNull FoliaScheduler scheduler,
            @NotNull Supplier<BattleBoxConfig> configSupplier
    ) {
        this.arena = Objects.requireNonNull(arena, "arena");
        this.arenaManager = Objects.requireNonNull(arenaManager, "arenaManager");
        this.setupManager = Objects.requireNonNull(setupManager, "setupManager");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.configSupplier = Objects.requireNonNull(configSupplier, "configSupplier");
        this.inventory = Bukkit.createInventory(
                this,
                27,
                SetupMessages.parse("<red><bold>Delete Arena <id>?</bold></red>",
                        Placeholder.unparsed("id", arena.id()))
        );
        populate();
    }

    public static void open(
            @NotNull Player player,
            @NotNull ArenaDefinition arena,
            @NotNull ArenaManager arenaManager,
            @NotNull SetupSessionManager setupManager,
            @NotNull FoliaScheduler scheduler,
            @NotNull Supplier<BattleBoxConfig> configSupplier
    ) {
        DeleteConfirmGui gui = new DeleteConfirmGui(arena, arenaManager, setupManager, scheduler, configSupplier);
        player.openInventory(gui.inventory);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    @Override
    public void handleClick(@NotNull InventoryClickEvent event, @NotNull Player player) {
        int slot = event.getRawSlot();
        if (slot == CANCEL_SLOT) {
            ArenaChecklistGui.open(player, arena, arenaManager, setupManager, scheduler, configSupplier);
            return;
        }
        if (slot == CONFIRM_SLOT) {
            try {
                setupManager.activeSession(player)
                        .filter(s -> s.workingArena().id().equals(arena.id()))
                        .ifPresent(ignored -> setupManager.exitSetup(player, false));
                arenaManager.delete(arena.id());
                SetupMessages.send(player, "<red>Deleted arena <yellow><id></yellow>.</red>",
                        Placeholder.unparsed("id", arena.id()));
                ArenaDashboardGui.open(player, arenaManager, setupManager, scheduler, configSupplier);
            } catch (IOException ex) {
                ErrorLogger.global().logAndNotify(
                        player,
                        "deleting arena " + arena.id(),
                        "Failed to delete arena.",
                        ex
                );
            }
        }
    }

    private void populate() {
        ItemStack confirm = new ItemStack(Material.RED_CONCRETE);
        ItemMeta confirmMeta = confirm.getItemMeta();
        confirmMeta.displayName(SetupMessages.guiText("<red><bold>Confirm Delete</bold></red>"));
        confirmMeta.lore(List.of(
                SetupMessages.guiText("<gray>Permanently deletes <yellow><id>.yml</yellow></gray>",
                        Placeholder.unparsed("id", arena.id()))
        ));
        confirm.setItemMeta(confirmMeta);

        ItemStack cancel = new ItemStack(Material.GRAY_CONCRETE);
        ItemMeta cancelMeta = cancel.getItemMeta();
        cancelMeta.displayName(SetupMessages.guiText("<gray><bold>Cancel</bold></gray>"));
        cancelMeta.lore(List.of(SetupMessages.guiText("<gray>Return to arena checklist.</gray>")));
        cancel.setItemMeta(cancelMeta);

        inventory.setItem(CONFIRM_SLOT, confirm);
        inventory.setItem(CANCEL_SLOT, cancel);
    }
}
