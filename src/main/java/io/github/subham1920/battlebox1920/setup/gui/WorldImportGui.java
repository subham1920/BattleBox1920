package io.github.subham1920.battlebox1920.setup.gui;

import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.arena.world.WorldImportManager;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import io.github.subham1920.battlebox1920.setup.SetupSessionManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Setup GUI listing discovered world folders ready to import as whole-world arenas.
 */
public final class WorldImportGui implements SetupMenuHolder {

    private static final int SIZE = 54;
    private static final int BACK_SLOT = 45;
    private static final int REFRESH_SLOT = 49;
    private static final int CLOSE_SLOT = 53;

    private final Inventory inventory;
    private final WorldImportManager worldImportManager;
    private final ArenaManager arenaManager;
    private final SetupSessionManager setupManager;
    private final FoliaScheduler scheduler;
    private final Supplier<BattleBoxConfig> configSupplier;
    private final Map<Integer, String> slotToWorldName = new HashMap<>();

    private WorldImportGui(
            @NotNull WorldImportManager worldImportManager,
            @NotNull ArenaManager arenaManager,
            @NotNull SetupSessionManager setupManager,
            @NotNull FoliaScheduler scheduler,
            @NotNull Supplier<BattleBoxConfig> configSupplier
    ) {
        this.worldImportManager = Objects.requireNonNull(worldImportManager, "worldImportManager");
        this.arenaManager = Objects.requireNonNull(arenaManager, "arenaManager");
        this.setupManager = Objects.requireNonNull(setupManager, "setupManager");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.configSupplier = Objects.requireNonNull(configSupplier, "configSupplier");
        this.inventory = Bukkit.createInventory(
                this,
                SIZE,
                SetupMessages.parse("<aqua><bold>Import Battle Box World</bold></aqua>")
        );
        populate();
    }

    public static void open(
            @NotNull Player player,
            @NotNull WorldImportManager worldImportManager,
            @NotNull ArenaManager arenaManager,
            @NotNull SetupSessionManager setupManager,
            @NotNull FoliaScheduler scheduler,
            @NotNull Supplier<BattleBoxConfig> configSupplier
    ) {
        WorldImportGui gui = new WorldImportGui(worldImportManager, arenaManager, setupManager, scheduler, configSupplier);
        player.openInventory(gui.inventory);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    @Override
    public void handleClick(@NotNull InventoryClickEvent event, @NotNull Player player) {
        int slot = event.getRawSlot();
        if (slot == CLOSE_SLOT) {
            player.closeInventory();
            return;
        }
        if (slot == BACK_SLOT) {
            ArenaDashboardGui.open(player, arenaManager, setupManager, scheduler, configSupplier);
            return;
        }
        if (slot == REFRESH_SLOT) {
            open(player, worldImportManager, arenaManager, setupManager, scheduler, configSupplier);
            return;
        }
        String worldName = slotToWorldName.get(slot);
        if (worldName != null) {
            player.closeInventory();
            worldImportManager.importAndEnterSetup(player, worldName, null, setupManager, scheduler);
        }
    }

    private void populate() {
        ItemStack filler = simpleItem(Material.BLACK_STAINED_GLASS_PANE, "<gray> </gray>", List.of());
        for (int slot = 45; slot < SIZE; slot++) {
            inventory.setItem(slot, filler);
        }

        List<WorldImportManager.ImportableWorld> worlds = worldImportManager.discoverImportableWorlds();
        if (worlds.isEmpty()) {
            inventory.setItem(22, simpleItem(
                    Material.BARRIER,
                    "<yellow><bold>No Importable Worlds Found</bold></yellow>",
                    List.of(
                            "<gray>Place a world folder containing</gray>",
                            "<white>level.dat</white> <gray>into your server root</gray>",
                            "<gray>or</gray> <aqua>plugins/BattleBox1920/worlds/</aqua>"
                    )
            ));
        } else {
            int limit = Math.min(worlds.size(), 45);
            for (int i = 0; i < limit; i++) {
                WorldImportManager.ImportableWorld world = worlds.get(i);
                Material icon = world.loaded() ? Material.LIME_CONCRETE : Material.GRASS_BLOCK;
                String statusText = world.loaded()
                        ? "<green>Loaded</green>"
                        : "<yellow>Unloaded (Will load with Void Generator)</yellow>";

                List<Component> lore = new ArrayList<>();
                lore.add(SetupMessages.guiText("<gray>Source:</gray> <white><src></white>",
                        Placeholder.unparsed("src", world.source().label())));
                lore.add(SetupMessages.guiText("<gray>Status:</gray> " + statusText));
                lore.add(Component.empty());
                lore.add(SetupMessages.guiText("<yellow>Click to import as whole-world arena</yellow>"));
                lore.add(SetupMessages.guiText("<gray>and enter setup mode!</gray>"));

                ItemStack stack = new ItemStack(icon);
                ItemMeta meta = stack.getItemMeta();
                meta.displayName(SetupMessages.guiText("<aqua><bold><world></bold></aqua>",
                        Placeholder.unparsed("world", world.name())));
                meta.lore(lore);
                stack.setItemMeta(meta);

                inventory.setItem(i, stack);
                slotToWorldName.put(i, world.name());
            }
        }

        inventory.setItem(BACK_SLOT, simpleItem(Material.ARROW, "<yellow>← Back to Dashboard</yellow>", List.of()));
        inventory.setItem(REFRESH_SLOT, simpleItem(Material.SUNFLOWER, "<aqua>Refresh World List</aqua>", List.of()));
        inventory.setItem(CLOSE_SLOT, simpleItem(Material.BARRIER, "<red>Close</red>", List.of()));
    }

    private static @NotNull ItemStack simpleItem(
            @NotNull Material material,
            @NotNull String name,
            @NotNull List<String> loreLines
    ) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(SetupMessages.guiText(name));
        if (!loreLines.isEmpty()) {
            meta.lore(loreLines.stream().map(SetupMessages::guiText).toList());
        }
        stack.setItemMeta(meta);
        return stack;
    }
}
