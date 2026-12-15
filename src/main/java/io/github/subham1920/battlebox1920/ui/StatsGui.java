package io.github.subham1920.battlebox1920.ui;

import io.github.subham1920.battlebox1920.setup.SetupMessages;
import io.github.subham1920.battlebox1920.storage.PlayerStats;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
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

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * 27-slot Chest GUI displaying a player's lifetime Battle Box statistics.
 */
public final class StatsGui implements InventoryHolder {

    private static final int SIZE = 27;
    private static final int PROFILE_SLOT = 4;
    private static final int WINS_SLOT = 10;
    private static final int KILLS_SLOT = 12;
    private static final int POINTS_SLOT = 14;
    private static final int CENTER_SLOT = 16;
    private static final int TOP_LEADERBOARD_SLOT = 20;
    private static final int CLOSE_SLOT = 22;

    private final Inventory inventory;
    private final PlayerStats stats;

    private StatsGui(@NotNull PlayerStats stats) {
        this.stats = Objects.requireNonNull(stats, "stats");
        this.inventory = Bukkit.createInventory(
                this,
                SIZE,
                SetupMessages.parse("<gold><bold>Battle Box Stats: <yellow><player></yellow></bold></gold>",
                        Placeholder.unparsed("player", stats.lastKnownName()))
        );
        populate();
    }

    public static void open(@NotNull Player viewer, @NotNull PlayerStats stats) {
        StatsGui gui = new StatsGui(stats);
        viewer.openInventory(gui.inventory);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    public void handleClick(@NotNull InventoryClickEvent event, @NotNull Player player) {
        int slot = event.getRawSlot();
        if (slot == TOP_LEADERBOARD_SLOT) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.15f);
            player.closeInventory();
            player.performCommand("bb top");
            return;
        }
        if (slot == CLOSE_SLOT) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.0f);
            player.closeInventory();
        }
    }

    private void populate() {
        ItemStack border = simpleItem(Material.GRAY_STAINED_GLASS_PANE, "<gray> </gray>", List.of());
        for (int i = 0; i < SIZE; i++) {
            if (i < 9 || i >= 18 || i == 9 || i == 17) {
                inventory.setItem(i, border);
            }
        }

        double winRate = stats.winRatePercent();
        double kdRatio = stats.kdRatio();
        String favKit = (stats.favoriteKit() != null && !stats.favoriteKit().isBlank())
                ? stats.favoriteKit()
                : "None";

        // Profile Head
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta skullMeta = (SkullMeta) head.getItemMeta();
        OfflinePlayer owner = Bukkit.getOfflinePlayer(stats.uuid());
        skullMeta.setOwningPlayer(owner);
        skullMeta.displayName(SetupMessages.guiText("<gold><bold><name></bold></gold>",
                Placeholder.unparsed("name", stats.lastKnownName())));
        skullMeta.lore(List.of(
                SetupMessages.guiText("<gray>Total Points:</gray> <gold>" + stats.points() + "</gold>"),
                SetupMessages.guiText("<gray>Matches Played:</gray> <white>" + stats.matchesPlayed() + "</white>")
        ));
        head.setItemMeta(skullMeta);
        inventory.setItem(PROFILE_SLOT, head);

        inventory.setItem(WINS_SLOT, simpleItem(
                Material.GOLD_INGOT,
                "<yellow><bold>Match Wins & Win Rate</bold></yellow>",
                List.of(
                        "<gray>Match Wins:</gray> <green>" + stats.matchWins() + "</green>",
                        "<gray>Matches Played:</gray> <white>" + stats.matchesPlayed() + "</white>",
                        "<gray>Win Rate:</gray> <aqua>" + String.format(Locale.US, "%.1f%%", winRate) + "</aqua>"
                )
        ));

        inventory.setItem(KILLS_SLOT, simpleItem(
                Material.IRON_SWORD,
                "<red><bold>Combat & K/D Ratio</bold></red>",
                List.of(
                        "<gray>Kills:</gray> <green>" + stats.kills() + "</green>",
                        "<gray>Deaths:</gray> <red>" + stats.deaths() + "</red>",
                        "<gray>K/D Ratio:</gray> <gold>" + String.format(Locale.US, "%.2f", kdRatio) + "</gold>"
                )
        ));

        inventory.setItem(POINTS_SLOT, simpleItem(
                Material.EMERALD,
                "<green><bold>Points & Round Record</bold></green>",
                List.of(
                        "<gray>Total Points:</gray> <gold>" + stats.points() + "</gold>",
                        "<gray>Round Wins:</gray> <green>" + stats.roundWins() + "</green>",
                        "<gray>Round Losses / Draws:</gray> <red>" + stats.roundLosses()
                                + "</red> <gray>/</gray> <yellow>" + stats.roundDraws() + "</yellow>"
                )
        ));

        inventory.setItem(CENTER_SLOT, simpleItem(
                Material.WHITE_WOOL,
                "<aqua><bold>Center Captures & Kit</bold></aqua>",
                List.of(
                        "<gray>Center Blocks Placed:</gray> <aqua>" + stats.woolPlaced() + "</aqua>",
                        "<gray>Favorite Kit:</gray> <light_purple>" + favKit + "</light_purple>"
                )
        ));

        inventory.setItem(TOP_LEADERBOARD_SLOT, simpleItem(
                Material.NETHER_STAR,
                "<gold><bold>View Top 10 Leaderboard</bold></gold>",
                List.of("<gray>Click to display the server</gray>", "<gray>Top 10 leaderboard in chat.</gray>")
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
            List<Component> lore = loreLines.stream().map(SetupMessages::guiText).toList();
            meta.lore(lore);
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        stack.setItemMeta(meta);
        return stack;
    }
}
