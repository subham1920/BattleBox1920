package io.github.subham1920.battlebox1920.setup.gui;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.arena.ArenaValidationResult;
import io.github.subham1920.battlebox1920.arena.SpawnPoint;
import io.github.subham1920.battlebox1920.arena.SpawnProtectionChecker;
import io.github.subham1920.battlebox1920.arena.TeamArenaData;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.core.ErrorLogger;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.setup.ArenaSettingsDialog;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import io.github.subham1920.battlebox1920.setup.SetupSession;
import io.github.subham1920.battlebox1920.setup.SetupSessionManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Arena validation checklist, quick-teleport, settings dialog, enable/disable, and delete menu.
 */
public final class ArenaChecklistGui implements SetupMenuHolder {

    private static final int SIZE = 54;
    private static final int BACK_SLOT = 45;
    private static final int SETUP_TOOLS_SLOT = 47;
    private static final int EDIT_SETTINGS_SLOT = 49;
    private static final int SAVE_AND_TEST_SLOT = 50;
    private static final int TOGGLE_ENABLE_SLOT = 51;
    private static final int DELETE_SLOT = 53;

    private static final int[] CHECKLIST_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25
    };

    private final Inventory inventory;
    private final ArenaDefinition arena;
    private final ArenaManager arenaManager;
    private final SetupSessionManager setupManager;
    private final FoliaScheduler scheduler;
    private final Supplier<BattleBoxConfig> configSupplier;
    private final Map<Integer, SpawnPoint> slotTeleports = new HashMap<>();

    private ArenaChecklistGui(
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
                SIZE,
                SetupMessages.parse("<gold><bold>Checklist:</bold></gold> <yellow><id></yellow>",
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
        ArenaDefinition latest = setupManager.activeSession(player)
                .filter(s -> s.workingArena().id().equals(arena.id()))
                .map(SetupSession::workingArena)
                .orElse(arena);
        ArenaChecklistGui gui = new ArenaChecklistGui(latest, arenaManager, setupManager, scheduler, configSupplier);
        player.openInventory(gui.inventory);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    @Override
    public void handleClick(@NotNull InventoryClickEvent event, @NotNull Player player) {
        int slot = event.getRawSlot();
        SpawnPoint tp = slotTeleports.get(slot);
        if (tp != null) {
            World world = Bukkit.getWorld(arena.worldName());
            if (world == null) {
                SetupMessages.send(player, "<red>World <yellow><world></yellow> is not loaded.</red>",
                        Placeholder.unparsed("world", arena.worldName()));
                return;
            }
            player.closeInventory();
            Location target = tp.toLocation(world);
            ErrorLogger.global().handleFuture(
                    player.teleportAsync(target).thenAccept(success -> {
                        if (success) {
                            scheduler.runForEntity(player,
                                    () -> SetupMessages.send(player, "<green>Teleported to spawn point.</green>"),
                                    null);
                        }
                    }),
                    "teleporting to arena spawn in checklist"
            );
            return;
        }

        switch (slot) {
            case BACK_SLOT -> ArenaDashboardGui.open(player, arenaManager, setupManager, scheduler, configSupplier);
            case SETUP_TOOLS_SLOT -> {
                player.closeInventory();
                setupManager.enterSetup(player, arena);
            }
            case EDIT_SETTINGS_SLOT -> {
                player.closeInventory();
                ArenaSettingsDialog.openEditDialog(player, arena, arenaManager, setupManager, scheduler, configSupplier);
            }
            case SAVE_AND_TEST_SLOT -> saveAndTest(player);
            case TOGGLE_ENABLE_SLOT -> toggleEnable(player);
            case DELETE_SLOT -> DeleteConfirmGui.open(player, arena, arenaManager, setupManager, scheduler, configSupplier);
            default -> {
            }
        }
    }

    private void toggleEnable(@NotNull Player player) {
        boolean nextState = !arena.enabled();
        ArenaValidationResult validation = arena.validate();
        if (nextState && !validation.valid()) {
            SetupMessages.send(player, "<red>Cannot enable <yellow><id></yellow>: <count> check(s) still incomplete.</red>",
                    Placeholder.unparsed("id", arena.id()),
                    Placeholder.unparsed("count", String.valueOf(validation.missingChecks().size())));
            return;
        }
        ArenaDefinition updated = arena.withEnabled(nextState);
        try {
            ArenaDefinition saved = arenaManager.save(updated);
            setupManager.updateWorkingArenaIfActive(player, saved);
            SetupMessages.send(player, nextState
                            ? "<green>Arena <yellow><id></yellow> is now <bold>ENABLED</bold>.</green>"
                            : "<yellow>Arena <gold><id></gold> is now <bold>DISABLED</bold>.</yellow>",
                    Placeholder.unparsed("id", saved.id()));
            if (nextState) {
                SpawnProtectionChecker.warnIfOverlapping(saved, player);
            }
            open(player, saved, arenaManager, setupManager, scheduler, configSupplier);
        } catch (IOException ex) {
            ErrorLogger.global().logAndNotify(
                    player,
                    "toggling arena enabled state for " + arena.id(),
                    "Failed to save arena state.",
                    ex
            );
        }
    }

    private void saveAndTest(@NotNull Player player) {
        ArenaValidationResult validation = arena.validate();
        if (!validation.valid()) {
            return;
        }
        try {
            ArenaDefinition saved = arenaManager.save(arena.withEnabled(true));
            setupManager.updateWorkingArenaIfActive(player, saved);
            SpawnProtectionChecker.warnIfOverlapping(saved, player);
            if (setupManager.isInSetup(player)) {
                setupManager.exitSetup(player, false);
            }
            player.closeInventory();
            setupManager.launchQuickTest(player, saved.id());
        } catch (IOException ex) {
            ErrorLogger.global().logAndNotify(
                    player,
                    "saving and testing arena " + arena.id(),
                    "Failed to save arena " + arena.id() + ".",
                    ex
            );
        }
    }

    private void populate() {
        ItemStack border = simpleItem(Material.GRAY_STAINED_GLASS_PANE, "<gray> </gray>", List.of());
        for (int i = 0; i < SIZE; i++) {
            if (i < 9 || i >= 45 || i % 9 == 0 || i % 9 == 8) {
                inventory.setItem(i, border);
            }
        }

        ArenaValidationResult validation = arena.validate();
        List<ArenaValidationResult.ValidationCheck> checks = validation.checks();
        for (int i = 0; i < Math.min(checks.size(), CHECKLIST_SLOTS.length); i++) {
            ArenaValidationResult.ValidationCheck check = checks.get(i);
            Material mat = check.passed() ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE;
            String colorTag = check.passed() ? "<green>" : "<red>";
            String closeTag = check.passed() ? "</green>" : "</red>";
            String status = check.passed() ? "<green>✔ Ready</green>" : "<red>✘ Missing</red>";
            List<Component> lore = new ArrayList<>();
            lore.add(SetupMessages.guiText("<gray>Status:</gray> " + status));
            if (check.detail() != null) {
                lore.add(SetupMessages.guiText("<gray>Details:</gray> <white><detail></white>",
                        Placeholder.unparsed("detail", check.detail())));
            }
            ItemStack item = new ItemStack(mat);
            ItemMeta meta = item.getItemMeta();
            meta.displayName(SetupMessages.guiText(colorTag + "<bold><label></bold>" + closeTag,
                    Placeholder.unparsed("label", check.label())));
            meta.lore(lore);
            item.setItemMeta(meta);
            inventory.setItem(CHECKLIST_SLOTS[i], item);
        }

        addTeleportItem(28, Material.ENDER_PEARL, "<aqua>Teleport: Waiting Lobby</aqua>", arena.lobbySpawn());
        addTeleportItem(29, Material.ENDER_EYE, "<light_purple>Teleport: Spectator Spawn</light_purple>", arena.spectatorSpawn());

        int teamSlot = 31;
        for (TeamColor color : TeamColor.requiredTeams(arena.gameMode())) {
            TeamArenaData data = arena.teams().get(color);
            SpawnPoint spawn = data != null ? data.spawn() : null;
            addTeleportItem(
                    teamSlot++,
                    color.woolMaterial(),
                    "<" + color.textColor().toString().toLowerCase() + ">Teleport: " + color.displayName() + " Spawn</"
                            + color.textColor().toString().toLowerCase() + ">",
                    spawn
            );
        }

        inventory.setItem(BACK_SLOT, simpleItem(Material.ARROW, "<yellow>← Back to Dashboard</yellow>", List.of()));
        SpawnProtectionChecker.checkArena(arena).ifPresent(report -> inventory.setItem(4, simpleItem(
                Material.ORANGE_STAINED_GLASS_PANE,
                "<gold><bold>⚠ Spawn Protection Overlap</bold></gold>",
                List.of(
                        "<yellow>Region:</yellow> <white>" + report.regionLabel() + "</white>",
                        "<yellow>World:</yellow> <white>" + report.worldName() + " (radius=" + report.spawnRadius() + ")</white>",
                        "<red>Non-OP players cannot break/place blocks!</red>",
                        "<gray>Set spawn-protection=0 in server.properties</gray>",
                        "<gray>or import map with /bb import.</gray>"
                )
        )));
        inventory.setItem(SETUP_TOOLS_SLOT, simpleItem(
                Material.BLAZE_ROD,
                "<gold><bold>Enter Setup Tools</bold></gold>",
                List.of("<gray>Gives PDC setup wands and</gray>", "<gray>enables live particle previews.</gray>")
        ));
        inventory.setItem(EDIT_SETTINGS_SLOT, simpleItem(
                Material.COMPARATOR,
                "<aqua><bold>Edit Arena Settings</bold></aqua>",
                List.of("<gray>Opens Paper native Dialog form</gray>", "<gray>for mode, center, timers, etc.</gray>")
        ));

        if (validation.valid()) {
            inventory.setItem(SAVE_AND_TEST_SLOT, simpleItem(
                    Material.EMERALD_BLOCK,
                    "<green><bold>Save & Test</bold></green>",
                    List.of(
                            "<gray>Saves & enables this arena,</gray>",
                            "<gray>exits setup mode, joins,</gray>",
                            "<gray>and starts a solo test.</gray>"
                    )
            ));
        }

        if (arena.enabled()) {
            inventory.setItem(TOGGLE_ENABLE_SLOT, simpleItem(
                    Material.LIME_DYE,
                    "<green><bold>Status: ENABLED</bold></green>",
                    List.of("<gray>Click to disable this arena.</gray>")
            ));
        } else {
            inventory.setItem(TOGGLE_ENABLE_SLOT, simpleItem(
                    Material.GRAY_DYE,
                    "<gray><bold>Status: DISABLED</bold></gray>",
                    List.of(validation.valid()
                            ? "<green>All checks passed! Click to enable.</green>"
                            : "<red>Complete all checklist items first.</red>")
            ));
        }

        inventory.setItem(DELETE_SLOT, simpleItem(
                Material.TNT,
                "<red><bold>Delete Arena</bold></red>",
                List.of("<gray>Opens deletion confirmation.</gray>")
        ));
    }

    private void addTeleportItem(
            int slot,
            @NotNull Material material,
            @NotNull String title,
            @Nullable SpawnPoint spawn
    ) {
        if (spawn == null) {
            inventory.setItem(slot, simpleItem(
                    Material.BARRIER,
                    "<dark_gray>" + stripMiniMessage(title) + " (Unset)</dark_gray>",
                    List.of("<gray>Set this spawn using setup tools.</gray>")
            ));
            return;
        }
        inventory.setItem(slot, simpleItem(
                material,
                title,
                List.of(String.format("<gray>Coords:</gray> <white>%.1f, %.1f, %.1f</white>", spawn.x(), spawn.y(), spawn.z()),
                        "<yellow>Click to teleport</yellow>")
        ));
        slotTeleports.put(slot, spawn);
    }

    private static @NotNull String stripMiniMessage(@NotNull String raw) {
        return raw.replaceAll("<[^>]+>", "");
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
