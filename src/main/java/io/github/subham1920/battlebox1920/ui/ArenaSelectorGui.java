package io.github.subham1920.battlebox1920.ui;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.game.BattleBoxMatch;
import io.github.subham1920.battlebox1920.game.MatchManager;
import io.github.subham1920.battlebox1920.game.MatchState;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Player-facing Arena Selector Chest GUI opened via {@code /bb play} or {@code /bb gui}.
 */
public final class ArenaSelectorGui implements InventoryHolder {

    private static final int SIZE = 54;
    private static final int QUICK_JOIN_SLOT = 49;
    private static final int CLOSE_SLOT = 53;

    private final Inventory inventory;
    private final ArenaManager arenaManager;
    private final MatchManager matchManager;
    private final Supplier<BattleBoxConfig> configSupplier;
    private final @Nullable GameModeType modeFilter;
    private final Map<Integer, String> slotToArenaId = new HashMap<>();

    private ArenaSelectorGui(
            @NotNull ArenaManager arenaManager,
            @NotNull MatchManager matchManager,
            @NotNull Supplier<BattleBoxConfig> configSupplier,
            @Nullable GameModeType modeFilter
    ) {
        this.arenaManager = Objects.requireNonNull(arenaManager, "arenaManager");
        this.matchManager = Objects.requireNonNull(matchManager, "matchManager");
        this.configSupplier = Objects.requireNonNull(configSupplier, "configSupplier");
        this.modeFilter = modeFilter;
        String suffix = modeFilter == null ? "" : " (" + (modeFilter == GameModeType.STANDALONE_4V4 ? "4v4" : "4x4") + ")";
        this.inventory = Bukkit.createInventory(
                this,
                SIZE,
                SetupMessages.parse("<gradient:#ff5555:#ffaa00><bold>Play Battle Box</bold></gradient><gray>" + suffix + "</gray>")
        );
        populate();
    }

    public static void open(
            @NotNull Player player,
            @NotNull ArenaManager arenaManager,
            @NotNull MatchManager matchManager,
            @NotNull Supplier<BattleBoxConfig> configSupplier
    ) {
        open(player, arenaManager, matchManager, configSupplier, null);
    }

    public static void open(
            @NotNull Player player,
            @NotNull ArenaManager arenaManager,
            @NotNull MatchManager matchManager,
            @NotNull Supplier<BattleBoxConfig> configSupplier,
            @Nullable GameModeType modeFilter
    ) {
        ArenaSelectorGui gui = new ArenaSelectorGui(arenaManager, matchManager, configSupplier, modeFilter);
        player.openInventory(gui.inventory);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    public void handleClick(@NotNull InventoryClickEvent event, @NotNull Player player) {
        int slot = event.getRawSlot();
        if (slot == CLOSE_SLOT) {
            player.closeInventory();
            return;
        }
        if (slot == QUICK_JOIN_SLOT) {
            player.closeInventory();
            if (modeFilter == null) {
                matchManager.joinArena(player, null);
                return;
            }
            String bestId = arenaManager.readyArenas().stream()
                    .filter(a -> a.gameMode() == modeFilter)
                    .filter(a -> matchManager.matchForArena(a.id()).map(BattleBoxMatch::canJoin).orElse(true))
                    .max(Comparator.comparingInt(a -> matchManager.matchForArena(a.id()).map(BattleBoxMatch::playerCount).orElse(0)))
                    .map(ArenaDefinition::id)
                    .orElse(null);
            if (bestId == null) {
                SetupMessages.send(player, "<red>No joinable <yellow><mode></yellow> arenas are available right now.</red>",
                        Placeholder.unparsed("mode", modeFilter == GameModeType.STANDALONE_4V4 ? "4v4" : "4x4"));
            } else {
                matchManager.joinArena(player, bestId);
            }
            return;
        }
        String arenaId = slotToArenaId.get(slot);
        if (arenaId != null) {
            player.closeInventory();
            matchManager.joinArena(player, arenaId);
        }
    }

    private void populate() {
        ItemStack filler = simpleItem(Material.BLACK_STAINED_GLASS_PANE, "<gray> </gray>", List.of());
        for (int slot = 45; slot < SIZE; slot++) {
            inventory.setItem(slot, filler);
        }

        List<ArenaDefinition> ready = arenaManager.readyArenas().stream()
                .filter(arena -> modeFilter == null || arena.gameMode() == modeFilter)
                .toList();
        int teamCap = Math.max(1, configSupplier.get().rules().teamSize());
        int limit = Math.min(ready.size(), 45);

        for (int i = 0; i < limit; i++) {
            ArenaDefinition arena = ready.get(i);
            BattleBoxMatch match = matchManager.matchForArena(arena.id()).orElse(null);
            MatchState state = match != null ? match.state() : MatchState.WAITING;
            int currentPlayers = match != null ? match.playerCount() : 0;
            int maxPlayers = match != null
                    ? match.maxPlayers()
                    : TeamColor.requiredTeams(arena.gameMode()).size() * teamCap;

            Material icon;
            String stateLabel;
            switch (state) {
                case WAITING -> {
                    icon = Material.LIME_CONCRETE;
                    stateLabel = "<green>Waiting</green>";
                }
                case STARTING -> {
                    icon = Material.YELLOW_CONCRETE;
                    stateLabel = "<yellow>Starting</yellow>";
                }
                default -> {
                    icon = Material.RED_CONCRETE;
                    stateLabel = "<red>In Game</red>";
                }
            }

            String modeLabel = arena.gameMode() == GameModeType.STANDALONE_4V4 ? "4v4" : "4x4";
            List<Component> lore = new ArrayList<>();
            lore.add(SetupMessages.guiText("<gray>Status:</gray> " + stateLabel));
            lore.add(SetupMessages.guiText("<gray>Players:</gray> <white>" + currentPlayers + "/" + maxPlayers + "</white>"));
            lore.add(SetupMessages.guiText("<gray>Mode:</gray> <aqua>" + modeLabel + "</aqua>"));
            lore.add(Component.empty());
            lore.add(SetupMessages.guiText(
                    (state == MatchState.WAITING || state == MatchState.STARTING) && currentPlayers < maxPlayers
                            ? "<yellow>Click to join!</yellow>"
                            : "<red>Match unavailable</red>"
            ));

            ItemStack item = new ItemStack(icon);
            ItemMeta meta = item.getItemMeta();
            meta.displayName(SetupMessages.guiText("<gold><bold><name></bold></gold>",
                    Placeholder.unparsed("name", arena.displayName())));
            meta.lore(lore);
            item.setItemMeta(meta);

            inventory.setItem(i, item);
            slotToArenaId.put(i, arena.id());
        }

        inventory.setItem(QUICK_JOIN_SLOT, simpleItem(
                Material.NETHER_STAR,
                "<green><bold>⚡ Quick Join</bold></green>",
                List.of("<gray>Automatically joins the fullest</gray>", "<gray>waiting or starting arena.</gray>")
        ));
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
