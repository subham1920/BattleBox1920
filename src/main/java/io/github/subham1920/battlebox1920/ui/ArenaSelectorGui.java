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
import org.bukkit.Sound;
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
    private static final int REFRESH_SLOT = 45;
    private static final int FILTER_SLOT = 47;
    private static final int QUICK_JOIN_SLOT = 49;
    private static final int CLOSE_SLOT = 53;

    private final Inventory inventory;
    private final ArenaManager arenaManager;
    private final MatchManager matchManager;
    private final Supplier<BattleBoxConfig> configSupplier;
    private @Nullable GameModeType modeFilter;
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
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.0f);
            player.closeInventory();
            return;
        }
        if (slot == REFRESH_SLOT) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
            populate();
            return;
        }
        if (slot == FILTER_SLOT) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.15f);
            modeFilter = nextModeFilter(modeFilter);
            populate();
            return;
        }
        if (slot == QUICK_JOIN_SLOT) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.1f);
            player.closeInventory();
            matchManager.joinBestArena(player, modeFilter);
            return;
        }
        String arenaId = slotToArenaId.get(slot);
        if (arenaId != null) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.1f);
            player.closeInventory();
            matchManager.joinArena(player, arenaId);
        }
    }

    private static @Nullable GameModeType nextModeFilter(@Nullable GameModeType current) {
        if (current == null) {
            return GameModeType.STANDALONE_4V4;
        }
        return current == GameModeType.STANDALONE_4V4 ? GameModeType.ROUND_ROBIN_4X4 : null;
    }

    private void populate() {
        inventory.clear();
        slotToArenaId.clear();

        ItemStack filler = simpleItem(Material.BLACK_STAINED_GLASS_PANE, "<gray> </gray>", List.of());
        for (int slot = 45; slot < SIZE; slot++) {
            inventory.setItem(slot, filler);
        }

        List<ArenaDefinition> ready = arenaManager.readyArenas().stream()
                .filter(arena -> modeFilter == null || arena.gameMode() == modeFilter)
                .toList();
        if (ready.isEmpty()) {
            inventory.setItem(22, simpleItem(
                    Material.BARRIER,
                    "<yellow><bold>No Joinable Arenas Found</bold></yellow>",
                    modeFilter == null
                            ? List.of(
                                    "<gray>No enabled Battle Box arenas are ready.</gray>",
                                    "<gray>Use <white>/bb setup</white> if you are an admin.</gray>")
                            : List.of(
                                    "<gray>No arenas match the current mode filter.</gray>",
                                    "<yellow>Click the Mode Filter below to switch.</yellow>")
            ));
        }
        BattleBoxConfig config = configSupplier.get();
        int teamCap = Math.max(1, config.rules().teamSize());
        int limit = Math.min(ready.size(), 45);

        for (int i = 0; i < limit; i++) {
            ArenaDefinition arena = ready.get(i);
            BattleBoxMatch match = matchManager.matchForArena(arena.id()).orElse(null);
            MatchState state = match != null ? match.state() : MatchState.WAITING;
            int currentPlayers = match != null ? match.playerCount() : 0;
            int maxPlayers = match != null
                    ? match.maxPlayers()
                    : arena.requiredTeams().size() * teamCap;
            int rounds = match != null
                    ? match.totalRounds()
                    : BattleBoxMatch.resolveRoundCount(arena, config);
            int minPlayers = match != null
                    ? match.minPlayersToStart()
                    : BattleBoxMatch.resolveMinPlayers(arena, config);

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

            String modeLabel = arena.gameMode() == GameModeType.STANDALONE_4V4
                    ? "4v4 (" + arena.teamPair().displayName() + ")"
                    : "4x4 (4 Teams)";
            List<Component> lore = new ArrayList<>();
            lore.add(SetupMessages.guiText("<gray>Status:</gray> " + stateLabel));
            lore.add(SetupMessages.guiText("<gray>Players:</gray> <white>" + currentPlayers + "/" + maxPlayers
                    + "</white> <dark_gray>(min " + minPlayers + ")</dark_gray>"));
            lore.add(SetupMessages.guiText("<gray>Mode:</gray> <aqua>" + modeLabel + "</aqua>"));
            lore.add(SetupMessages.guiText("<gray>Rounds:</gray> <white>" + rounds + "</white>"));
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

        String filterLabel = modeFilter == null
                ? "All Modes"
                : (modeFilter == GameModeType.STANDALONE_4V4 ? "4v4 Standalone" : "4x4 Round-Robin");
        inventory.setItem(REFRESH_SLOT, simpleItem(
                Material.SUNFLOWER,
                "<aqua><bold>Refresh Arenas</bold></aqua>",
                List.of("<gray>Click to update live player</gray>", "<gray>counts and match statuses.</gray>")
        ));
        inventory.setItem(FILTER_SLOT, simpleItem(
                Material.HOPPER,
                "<yellow><bold>Filter:</bold></yellow> <aqua>" + filterLabel + "</aqua>",
                List.of("<gray>Click to cycle between All,</gray>", "<gray>4v4, and 4x4 arenas.</gray>")
        ));
        inventory.setItem(QUICK_JOIN_SLOT, simpleItem(
                Material.NETHER_STAR,
                "<green><bold>⚡ Quick Join</bold></green>",
                List.of("<gray>Automatically joins the fullest</gray>", "<gray>waiting or starting arena.</gray>")
        ));
        inventory.setItem(CLOSE_SLOT, simpleItem(Material.BARRIER, "<red><bold>Close</bold></red>", List.of()));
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
