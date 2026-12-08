package io.github.subham1920.battlebox1920.kit;

import io.github.subham1920.battlebox1920.api.event.BattleBoxKitSelectEvent;
import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.config.MessageManager;
import io.github.subham1920.battlebox1920.item.CustomItemDefinition;
import io.github.subham1920.battlebox1920.item.CustomItemRegistry;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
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
 * Per-team Chest GUI for selecting Battle Box kits with real-time exclusivity indicators.
 */
public final class KitSelectorGui implements InventoryHolder {

    private static final int SIZE = 27;
    private static final int[] KIT_SLOTS = {10, 11, 12, 13, 14, 15, 16};
    private static final long CLICK_COOLDOWN_MS = 500L;
    private static final ConcurrentHashMap<UUID, Long> LAST_CLICK_MS = new ConcurrentHashMap<>();

    private final Inventory inventory;
    private final Player viewer;
    private final @Nullable ArenaDefinition arena;
    private final TeamColor team;
    private final KitManager kitManager;
    private final KitSelectionTracker tracker;
    private final CustomItemRegistry itemRegistry;
    private final Map<Integer, String> slotToKitId = new HashMap<>();

    private KitSelectorGui(
            @NotNull Player viewer,
            @Nullable ArenaDefinition arena,
            @NotNull TeamColor team,
            @NotNull KitManager kitManager,
            @NotNull KitSelectionTracker tracker,
            @NotNull CustomItemRegistry itemRegistry
    ) {
        this.viewer = Objects.requireNonNull(viewer, "viewer");
        this.arena = arena;
        this.team = Objects.requireNonNull(team, "team");
        this.kitManager = Objects.requireNonNull(kitManager, "kitManager");
        this.tracker = Objects.requireNonNull(tracker, "tracker");
        this.itemRegistry = Objects.requireNonNull(itemRegistry, "itemRegistry");
        this.inventory = Bukkit.createInventory(
                this,
                SIZE,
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
        KitSelectorGui gui = new KitSelectorGui(player, arena, team, kitManager, tracker, itemRegistry);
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
                refreshAllViewersForTeam(team);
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

        ItemStack border = new ItemStack(team.glassPaneMaterial());
        ItemMeta borderMeta = border.getItemMeta();
        borderMeta.displayName(SetupMessages.guiText("<gray> </gray>"));
        border.setItemMeta(borderMeta);
        for (int i = 0; i < SIZE; i++) {
            if (i < 9 || i >= 18 || i == 9 || i == 17) {
                inventory.setItem(i, border);
            }
        }

        List<KitDefinition> kits = List.copyOf(kitManager.allKits());
        for (int i = 0; i < Math.min(kits.size(), KIT_SLOTS.length); i++) {
            KitDefinition kit = kits.get(i);
            int slot = KIT_SLOTS[i];
            slotToKitId.put(slot, kit.id());
            inventory.setItem(slot, buildKitIcon(kit));
        }
    }

    private @NotNull ItemStack buildKitIcon(@NotNull KitDefinition kit) {
        Optional<UUID> ownerOpt = tracker.getKitOwner(team, kit.id());
        boolean selectedByViewer = ownerOpt.map(id -> id.equals(viewer.getUniqueId())).orElse(false);
        boolean takenByTeammate = ownerOpt.isPresent() && !selectedByViewer;

        Material iconMat = takenByTeammate ? Material.BARRIER : kit.icon();
        ItemStack stack = new ItemStack(iconMat);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(SetupMessages.guiText(kit.displayName()));

        List<Component> lore = new ArrayList<>();
        if (!kit.description().isBlank()) {
            lore.add(SetupMessages.guiText(kit.description()));
        }
        lore.add(Component.empty());
        for (KitItemEntry entry : kit.items()) {
            if (entry.isCustomItem()) {
                String label = itemRegistry.find(entry.customItemId())
                        .map(CustomItemDefinition::displayName)
                        .orElse(entry.customItemId());
                lore.add(SetupMessages.guiText("<dark_gray>•</dark_gray> <white>" + entry.amount() + "x </white>" + label));
            } else if (entry.material() != null) {
                lore.add(SetupMessages.guiText("<dark_gray>•</dark_gray> <white>" + entry.amount() + "x "
                        + formatMaterialName(entry.material()) + "</white>"));
            }
        }
        lore.add(Component.empty());

        if (selectedByViewer) {
            lore.add(SetupMessages.guiText("<green><bold>✔ Selected by You</bold></green>"));
            meta.setEnchantmentGlintOverride(true);
        } else if (takenByTeammate) {
            String ownerName = resolvePlayerName(ownerOpt.get());
            lore.add(SetupMessages.guiText("<red><bold>✘ Taken by <player></bold></red>",
                    Placeholder.unparsed("player", ownerName)));
        } else {
            lore.add(SetupMessages.guiText("<yellow>Click to select this kit!</yellow>"));
        }

        meta.lore(lore);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        stack.setItemMeta(meta);
        return stack;
    }

    private static void refreshAllViewersForTeam(@NotNull TeamColor team) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getOpenInventory().getTopInventory().getHolder() instanceof KitSelectorGui openGui
                    && openGui.team() == team) {
                openGui.refresh();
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

    private static @NotNull String formatMaterialName(@NotNull Material mat) {
        String lower = mat.name().toLowerCase().replace('_', ' ');
        StringBuilder sb = new StringBuilder(lower.length());
        boolean capNext = true;
        for (char c : lower.toCharArray()) {
            if (c == ' ') {
                sb.append(c);
                capNext = true;
            } else if (capNext) {
                sb.append(Character.toUpperCase(c));
                capNext = false;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
