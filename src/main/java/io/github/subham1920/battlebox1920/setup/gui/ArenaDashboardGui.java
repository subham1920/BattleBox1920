package io.github.subham1920.battlebox1920.setup.gui;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.arena.ArenaValidationResult;
import io.github.subham1920.battlebox1920.arena.world.WorldImportManager;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.game.BattleBoxMatch;
import io.github.subham1920.battlebox1920.setup.ArenaSettingsDialog;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import io.github.subham1920.battlebox1920.setup.SetupSessionManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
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
 * Chest GUI listing all configured arenas with live status indicators and creation button.
 */
public final class ArenaDashboardGui implements SetupMenuHolder {

    private static final int SIZE = 54;
    private static final int REFRESH_SLOT = 45;
    private static final int IMPORT_SLOT = 48;
    private static final int CREATE_SLOT = 49;
    private static final int CLOSE_SLOT = 53;

    private final Inventory inventory;
    private final ArenaManager arenaManager;
    private final SetupSessionManager setupManager;
    private final FoliaScheduler scheduler;
    private final Supplier<BattleBoxConfig> configSupplier;
    private final Map<Integer, String> slotToArenaId = new HashMap<>();

    private ArenaDashboardGui(
            @NotNull ArenaManager arenaManager,
            @NotNull SetupSessionManager setupManager,
            @NotNull FoliaScheduler scheduler,
            @NotNull Supplier<BattleBoxConfig> configSupplier
    ) {
        this.arenaManager = Objects.requireNonNull(arenaManager, "arenaManager");
        this.setupManager = Objects.requireNonNull(setupManager, "setupManager");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.configSupplier = Objects.requireNonNull(configSupplier, "configSupplier");
        this.inventory = Bukkit.createInventory(this, SIZE, SetupMessages.parse("<gold><bold>BattleBox Arenas</bold></gold>"));
        populate();
    }

    public static void open(
            @NotNull Player player,
            @NotNull ArenaManager arenaManager,
            @NotNull SetupSessionManager setupManager,
            @NotNull FoliaScheduler scheduler,
            @NotNull Supplier<BattleBoxConfig> configSupplier
    ) {
        ArenaDashboardGui gui = new ArenaDashboardGui(arenaManager, setupManager, scheduler, configSupplier);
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
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.0f);
            player.closeInventory();
            return;
        }
        if (slot == REFRESH_SLOT) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
            populate();
            return;
        }
        if (slot == IMPORT_SLOT) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.1f);
            WorldImportManager importManager = setupManager.worldImportManager();
            if (importManager == null) {
                player.closeInventory();
                SetupMessages.send(player, "<red>World importer is unavailable.</red>");
                return;
            }
            WorldImportGui.open(player, importManager, arenaManager, setupManager, scheduler, configSupplier);
            return;
        }
        if (slot == CREATE_SLOT) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.1f);
            player.closeInventory();
            ArenaSettingsDialog.openCreateDialog(
                    player,
                    configSupplier.get(),
                    arenaManager,
                    setupManager,
                    scheduler
            );
            return;
        }
        String arenaId = slotToArenaId.get(slot);
        if (arenaId == null) {
            return;
        }
        arenaManager.find(arenaId).ifPresent(arena -> {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.15f);
            player.closeInventory();
            if (event.isRightClick()) {
                ArenaChecklistGui.open(player, arena, arenaManager, setupManager, scheduler, configSupplier);
            } else if (setupManager.canEnterSetup(player, arena)) {
                setupManager.enterSetup(player, arena);
            }
        });
    }

    private void populate() {
        inventory.clear();
        slotToArenaId.clear();

        ItemStack filler = createItem(Material.BLACK_STAINED_GLASS_PANE, "<gray> </gray>", List.of());
        for (int slot = 45; slot < SIZE; slot++) {
            inventory.setItem(slot, filler);
        }

        List<ArenaDefinition> arenas = arenaManager.all();
        if (arenas.isEmpty()) {
            inventory.setItem(22, createItem(
                    Material.PAPER,
                    "<yellow><bold>No Arenas Configured Yet</bold></yellow>",
                    List.of(
                            "<gray>Click <green>+ Create New Arena</green> below to create</gray>",
                            "<gray>an arena, or <aqua>Import World</aqua> to import an existing map!</gray>"
                    )
            ));
        }
        int maxDisplay = Math.min(arenas.size(), 45);
        for (int i = 0; i < maxDisplay; i++) {
            ArenaDefinition arena = arenas.get(i);
            ArenaValidationResult validation = arena.validate();
            Material icon;
            String statusText;
            if (!validation.valid()) {
                icon = Material.YELLOW_CONCRETE;
                statusText = "<yellow>Incomplete (" + validation.missingChecks().size() + " missing)</yellow>";
            } else if (arena.enabled()) {
                icon = Material.LIME_CONCRETE;
                statusText = "<green>Ready & Enabled</green>";
            } else {
                icon = Material.GRAY_CONCRETE;
                statusText = "<gray>Ready (Disabled)</gray>";
            }

            BattleBoxConfig cfg = configSupplier.get();
            String modeSummary = arena.gameMode() == GameModeType.ROUND_ROBIN_4X4
                    ? "4x4 (All 4 Teams)"
                    : "4v4 (" + arena.teamPair().displayName() + ")";
            int rounds = BattleBoxMatch.resolveRoundCount(arena, cfg);
            int minPlayers = BattleBoxMatch.resolveMinPlayers(arena, cfg);
            List<Component> lore = new ArrayList<>();
            lore.add(SetupMessages.guiText("<gray>ID:</gray> <white><id></white>", Placeholder.unparsed("id", arena.id())));
            lore.add(SetupMessages.guiText("<gray>Status:</gray> " + statusText));
            lore.add(SetupMessages.guiText("<gray>World:</gray> <white><world></white>", Placeholder.unparsed("world", arena.worldName())));
            lore.add(SetupMessages.guiText("<gray>Mode:</gray> <aqua>" + modeSummary + "</aqua>"));
            lore.add(SetupMessages.guiText("<gray>Rounds / Min:</gray> <white>" + rounds + " round(s)</white> <dark_gray>|</dark_gray> <white>min " + minPlayers + "p</white>"));
            lore.add(SetupMessages.guiText("<gray>Center:</gray> <aqua><center></aqua>", Placeholder.unparsed("center", arena.centerMaterial().name())));
            lore.add(Component.empty());
            lore.add(SetupMessages.guiText("<yellow>Left-Click:</yellow> <white>Enter Setup Mode</white>"));
            lore.add(SetupMessages.guiText("<yellow>Right-Click:</yellow> <white>Open Checklist & Settings</white>"));

            ItemStack item = new ItemStack(icon);
            ItemMeta meta = item.getItemMeta();
            meta.displayName(SetupMessages.guiText("<gold><bold><name></bold></gold>", Placeholder.unparsed("name", arena.displayName())));
            meta.lore(lore);
            item.setItemMeta(meta);

            inventory.setItem(i, item);
            slotToArenaId.put(i, arena.id());
        }

        inventory.setItem(REFRESH_SLOT, createItem(
                Material.SUNFLOWER,
                "<aqua><bold>Refresh Dashboard</bold></aqua>",
                List.of("<gray>Click to reload the arena list.</gray>")
        ));
        inventory.setItem(IMPORT_SLOT, createItem(
                Material.GRASS_BLOCK,
                "<aqua><bold>Import World</bold></aqua>",
                List.of(
                        "<gray>Browse and import existing map worlds</gray>",
                        "<gray>as whole-world Battle Box arenas.</gray>"
                )
        ));
        inventory.setItem(CREATE_SLOT, createItem(
                Material.NETHER_STAR,
                "<green><bold>+ Create New Arena</bold></green>",
                List.of(
                        "<gray>Opens a Paper Dialog form to</gray>",
                        "<gray>configure a new arena and start setup.</gray>"
                )
        ));
        inventory.setItem(CLOSE_SLOT, createItem(Material.BARRIER, "<red><bold>Close</bold></red>", List.of()));
    }

    private static @NotNull ItemStack createItem(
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
