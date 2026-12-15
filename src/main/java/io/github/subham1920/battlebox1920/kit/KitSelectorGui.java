package io.github.subham1920.battlebox1920.kit;

import io.github.subham1920.battlebox1920.api.event.BattleBoxKitSelectEvent;
import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.config.MessageManager;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.item.CustomItemFactory;
import io.github.subham1920.battlebox1920.item.CustomItemRegistry;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * MCC Island-style row-per-kit Chest GUI with real-time teammate player-head indicators
 * and hoverable actual loadout item previews.
 */
public final class KitSelectorGui implements InventoryHolder {

    private static final int COLUMNS = 9;
    private static final int PREVIEW_START_COL = 3;
    private static final int PREVIEW_END_COL = 8;
    private static final long CLICK_COOLDOWN_MS = 500L;
    private static final ConcurrentHashMap<UUID, Long> LAST_CLICK_MS = new ConcurrentHashMap<>();

    private final Inventory inventory;
    private final Player viewer;
    private final @Nullable ArenaDefinition arena;
    private final TeamColor team;
    private final KitManager kitManager;
    private final KitSelectionTracker tracker;
    private final KitLoadoutApplier loadoutApplier;
    private final @Nullable FoliaScheduler scheduler;
    private final int rows;
    private final Map<Integer, String> slotToKitId = new HashMap<>();

    private KitSelectorGui(
            @NotNull Player viewer,
            @Nullable ArenaDefinition arena,
            @NotNull TeamColor team,
            @NotNull KitManager kitManager,
            @NotNull KitSelectionTracker tracker,
            @NotNull KitLoadoutApplier loadoutApplier,
            @Nullable FoliaScheduler scheduler
    ) {
        this.viewer = Objects.requireNonNull(viewer, "viewer");
        this.arena = arena;
        this.team = Objects.requireNonNull(team, "team");
        this.kitManager = Objects.requireNonNull(kitManager, "kitManager");
        this.tracker = Objects.requireNonNull(tracker, "tracker");
        this.loadoutApplier = Objects.requireNonNull(loadoutApplier, "loadoutApplier");
        this.scheduler = scheduler;
        this.rows = Math.min(6, Math.max(4, kitManager.allKits().size()));
        this.inventory = Bukkit.createInventory(
                this,
                rows * COLUMNS,
                SetupMessages.parse("<gold><bold>Select Kit</bold></gold> <dark_gray>("
                        + team.displayName() + ")</dark_gray>")
        );
        refresh();
    }

    public static void open(
            @NotNull Player player,
            @NotNull TeamColor team,
            @NotNull KitManager kitManager,
            @NotNull KitSelectionTracker tracker,
            @NotNull CustomItemRegistry itemRegistry
    ) {
        open(player, null, team, kitManager, tracker, itemRegistry);
    }

    public static void open(
            @NotNull Player player,
            @Nullable ArenaDefinition arena,
            @NotNull TeamColor team,
            @NotNull KitManager kitManager,
            @NotNull KitSelectionTracker tracker,
            @NotNull CustomItemRegistry itemRegistry
    ) {
        Objects.requireNonNull(itemRegistry, "itemRegistry");
        KitLoadoutApplier applier = new KitLoadoutApplier(
                new NamespacedKey("battlebox1920", "locked_armor"),
                itemRegistry,
                new CustomItemFactory(itemRegistry)
        );
        open(player, arena, team, kitManager, tracker, applier);
    }

    public static void open(
            @NotNull Player player,
            @Nullable ArenaDefinition arena,
            @NotNull TeamColor team,
            @NotNull KitManager kitManager,
            @NotNull KitSelectionTracker tracker,
            @NotNull KitLoadoutApplier loadoutApplier
    ) {
        open(player, arena, team, kitManager, tracker, loadoutApplier, null);
    }

    public static void open(
            @NotNull Player player,
            @Nullable ArenaDefinition arena,
            @NotNull TeamColor team,
            @NotNull KitManager kitManager,
            @NotNull KitSelectionTracker tracker,
            @NotNull KitLoadoutApplier loadoutApplier,
            @Nullable FoliaScheduler scheduler
    ) {
        KitSelectorGui gui = new KitSelectorGui(player, arena, team, kitManager, tracker, loadoutApplier, scheduler);
        player.openInventory(gui.inventory);
    }

    public static void clearPlayerState(@NotNull UUID playerId) {
        LAST_CLICK_MS.remove(Objects.requireNonNull(playerId, "playerId"));
    }

    public static void clearAllCooldowns() {
        LAST_CLICK_MS.clear();
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    public @NotNull TeamColor team() {
        return team;
    }

    public @NotNull KitSelectionTracker tracker() {
        return tracker;
    }

    public void handleClick(@NotNull InventoryClickEvent event, @NotNull Player player) {
        String kitId = slotToKitId.get(event.getRawSlot());
        if (kitId == null) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = LAST_CLICK_MS.get(player.getUniqueId());
        if (last != null && (now - last) < CLICK_COOLDOWN_MS) {
            return;
        }
        LAST_CLICK_MS.put(player.getUniqueId(), now);

        if (kitId.equalsIgnoreCase(tracker.getSelectedKitId(player.getUniqueId()).orElse(null))) {
            return;
        }

        BattleBoxKitSelectEvent selectEvent = new BattleBoxKitSelectEvent(player, arena, team, kitId);
        Bukkit.getPluginManager().callEvent(selectEvent);
        if (selectEvent.isCancelled()) {
            return;
        }
        KitSelectionTracker.SelectionResult result = tracker.selectKit(team, player.getUniqueId(), kitId);
        switch (result) {
            case SELECTED -> {
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.3f);
                kitManager.findKit(kitId).ifPresent(kit ->
                        MessageManager.global().send(player, "kit.switched",
                                net.kyori.adventure.text.minimessage.tag.resolver.TagResolver.resolver(
                                        Placeholder.parsed("kit", kit.displayName())
                                ))
                );
                refreshAllViewersForTeam(team, tracker, scheduler);
            }
            case ALREADY_SELECTED -> {
                // Silent no-op
            }
            case ALREADY_TAKEN -> {
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.9f, 0.8f);
                MessageManager.global().send(player, "kit.already-taken");
                refresh();
            }
            case UNKNOWN_KIT -> {
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.9f, 0.8f);
                refresh();
            }
        }
    }

    public void refresh() {
        inventory.clear();
        slotToKitId.clear();

        List<KitDefinition> kits = List.copyOf(kitManager.allKits());
        BaseLoadoutConfig baseLoadout = kitManager.baseLoadout();
        int visibleRows = Math.min(rows, kits.size());

        for (int row = 0; row < visibleRows; row++) {
            KitDefinition kit = kits.get(row);
            int base = row * COLUMNS;
            for (int col = 0; col < COLUMNS; col++) {
                slotToKitId.put(base + col, kit.id());
            }

            Optional<UUID> ownerOpt = tracker.getKitOwner(team, kit.id());
            boolean selectedByViewer = ownerOpt.map(id -> id.equals(viewer.getUniqueId())).orElse(false);

            inventory.setItem(base, buildStatusHead(ownerOpt, selectedByViewer));
            inventory.setItem(base + 1, buildKitIcon(kit, ownerOpt, selectedByViewer));
            inventory.setItem(base + 2, buildDividerPane(selectedByViewer));

            List<KitItemEntry> entries = kit.items();
            int previewSlotCount = (PREVIEW_END_COL - PREVIEW_START_COL) + 1;
            for (int i = 0; i < Math.min(entries.size(), previewSlotCount); i++) {
                ItemStack preview = loadoutApplier.createKitItemStack(entries.get(i), baseLoadout);
                if (!preview.isEmpty()) {
                    inventory.setItem(base + PREVIEW_START_COL + i, preview);
                }
            }
        }

        if (visibleRows < rows) {
            ItemStack filler = createPane(Material.BLACK_STAINED_GLASS_PANE, "<dark_gray> </dark_gray>", List.of());
            for (int row = visibleRows; row < rows; row++) {
                int base = row * COLUMNS;
                for (int col = 0; col < COLUMNS; col++) {
                    inventory.setItem(base + col, filler);
                }
            }
        }
    }

    private @NotNull ItemStack buildStatusHead(@NotNull Optional<UUID> ownerOpt, boolean selectedByViewer) {
        if (ownerOpt.isEmpty()) {
            return createPane(
                    Material.GRAY_STAINED_GLASS_PANE,
                    "<gray>Unclaimed</gray>",
                    List.of(SetupMessages.guiText("<yellow>Click anywhere on this row to select</yellow>"))
            );
        }
        UUID ownerId = ownerOpt.get();
        String ownerName = resolvePlayerName(ownerId);
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (head.getItemMeta() instanceof SkullMeta meta) {
            meta.setOwningPlayer(Bukkit.getOfflinePlayer(ownerId));
            if (selectedByViewer) {
                meta.displayName(SetupMessages.guiText("<green>Selected by <player></green>",
                        Placeholder.unparsed("player", ownerName)));
                meta.lore(List.of(SetupMessages.guiText("<gray>Your active kit for this round</gray>")));
            } else {
                meta.displayName(SetupMessages.guiText("<yellow>Taken by <player></yellow>",
                        Placeholder.unparsed("player", ownerName)));
                meta.lore(List.of(SetupMessages.guiText("<gray>Claimed by a teammate</gray>")));
            }
            head.setItemMeta(meta);
        }
        return head;
    }

    private @NotNull ItemStack buildDividerPane(boolean selectedByViewer) {
        return createPane(
                selectedByViewer ? Material.LIME_STAINED_GLASS_PANE : Material.BLACK_STAINED_GLASS_PANE,
                "<dark_gray> </dark_gray>",
                List.of()
        );
    }

    private static @NotNull ItemStack createPane(
            @NotNull Material material,
            @NotNull String name,
            @NotNull List<Component> lore
    ) {
        ItemStack pane = new ItemStack(material);
        ItemMeta meta = pane.getItemMeta();
        if (meta != null) {
            meta.displayName(SetupMessages.guiText(name));
            if (!lore.isEmpty()) {
                meta.lore(lore);
            }
            pane.setItemMeta(meta);
        }
        return pane;
    }

    private @NotNull ItemStack buildKitIcon(
            @NotNull KitDefinition kit,
            @NotNull Optional<UUID> ownerOpt,
            boolean selectedByViewer
    ) {
        boolean takenByTeammate = ownerOpt.isPresent() && !selectedByViewer;
        ItemStack stack = new ItemStack(kit.icon());
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(SetupMessages.guiText(kit.displayName()));

        List<Component> lore = new ArrayList<>();
        if (!kit.description().isBlank()) {
            lore.add(SetupMessages.guiText(kit.description()));
        }
        lore.add(Component.empty());

        if (selectedByViewer) {
            lore.add(SetupMessages.guiText("<green><bold>Selected</bold></green>"));
            meta.setEnchantmentGlintOverride(true);
        } else if (takenByTeammate) {
            String ownerName = resolvePlayerName(ownerOpt.get());
            lore.add(SetupMessages.guiText("<red><bold>Taken</bold></red> <dark_gray>(</dark_gray><yellow><player></yellow><dark_gray>)</dark_gray>",
                    Placeholder.unparsed("player", ownerName)));
        } else {
            lore.add(SetupMessages.guiText("<yellow>Click to Select</yellow>"));
        }

        meta.lore(lore);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        stack.setItemMeta(meta);
        return stack;
    }

    public static void refreshAllViewersForTeam(@NotNull TeamColor team) {
        refreshAllViewersForTeam(team, null, null);
    }

    public static void refreshAllViewersForTeam(
            @NotNull TeamColor team,
            @Nullable KitSelectionTracker tracker,
            @Nullable FoliaScheduler scheduler
    ) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getOpenInventory().getTopInventory().getHolder() instanceof KitSelectorGui openGui
                    && openGui.team() == team
                    && (tracker == null || openGui.tracker() == tracker)) {
                FoliaScheduler targetScheduler = scheduler != null ? scheduler : openGui.scheduler;
                if (targetScheduler != null) {
                    if (targetScheduler.isPluginEnabled()) {
                        targetScheduler.runForEntity(online, () -> {
                            if (online.isOnline() && online.getOpenInventory().getTopInventory().getHolder() == openGui) {
                                openGui.refresh();
                            }
                        }, null);
                    }
                } else if (online.getUniqueId().equals(openGui.viewer.getUniqueId())) {
                    openGui.refresh();
                }
            }
        }
    }

    private static @NotNull String resolvePlayerName(@NotNull UUID uuid) {
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) {
            return online.getName();
        }
        String offlineName = Bukkit.getOfflinePlayer(uuid).getName();
        return offlineName != null ? offlineName : "Teammate";
    }
}
