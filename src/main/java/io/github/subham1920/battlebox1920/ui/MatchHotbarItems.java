package io.github.subham1920.battlebox1920.ui;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Builds and identifies PDC-tagged phase hotbar items for waiting, kit selection, and spectators.
 */
public final class MatchHotbarItems {

    private final NamespacedKey itemKey;

    public MatchHotbarItems(@NotNull Plugin plugin) {
        this.itemKey = new NamespacedKey(Objects.requireNonNull(plugin, "plugin"), "match_hotbar_item");
    }

    public @NotNull Optional<MatchHotbarItemType> identify(@Nullable ItemStack stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) {
            return Optional.empty();
        }
        String id = stack.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING);
        return Optional.ofNullable(MatchHotbarItemType.fromId(id));
    }

    public void giveWaitingHotbar(@NotNull Player player) {
        giveWaitingHotbar(player, null);
    }

    public void giveWaitingHotbar(@NotNull Player player, @Nullable TeamColor chosenTeam) {
        player.getInventory().clear();
        player.getInventory().setItem(MatchHotbarItemType.CHOOSE_TEAM.slot(), buildChooseTeamItem(chosenTeam));
        player.getInventory().setItem(MatchHotbarItemType.LEAVE_MATCH.slot(), buildLeaveItem());
        player.updateInventory();
    }

    public void updateWaitingTeamItem(@NotNull Player player, @Nullable TeamColor chosenTeam) {
        player.getInventory().setItem(MatchHotbarItemType.CHOOSE_TEAM.slot(), buildChooseTeamItem(chosenTeam));
        player.updateInventory();
    }

    public void giveKitSelectionHotbar(@NotNull Player player) {
        player.getInventory().clear();
        player.getInventory().setItem(MatchHotbarItemType.SELECT_KIT.slot(), buildSelectKitItem());
        player.getInventory().setItem(MatchHotbarItemType.LEAVE_MATCH.slot(), buildLeaveItem());
        player.updateInventory();
    }

    public void giveSpectatorHotbar(@NotNull Player player) {
        player.getInventory().clear();
        player.getInventory().setItem(MatchHotbarItemType.SPECTATE_PLAYER.slot(), buildSpectateItem());
        player.getInventory().setItem(MatchHotbarItemType.LEAVE_MATCH.slot(), buildLeaveItem());
        player.updateInventory();
    }

    private @NotNull ItemStack buildChooseTeamItem(@Nullable TeamColor chosenTeam) {
        if (chosenTeam == null) {
            return create(
                    MatchHotbarItemType.CHOOSE_TEAM,
                    Material.WHITE_WOOL,
                    "<white><bold>Choose Team</bold></white> <gray>(Random)</gray>",
                    List.of("<gray>Click to pick a team before</gray>", "<gray>the match begins.</gray>")
            );
        }
        String mmColor = UiPlaceholderResolver.miniMessageTeamColor(chosenTeam);
        return create(
                MatchHotbarItemType.CHOOSE_TEAM,
                chosenTeam.woolMaterial(),
                "<" + mmColor + "><bold>Team: " + chosenTeam.displayName() + "</bold></" + mmColor + ">",
                List.of("<gray>Click to switch teams or</gray>", "<gray>select random assignment.</gray>")
        );
    }

    private @NotNull ItemStack buildSelectKitItem() {
        return create(
                MatchHotbarItemType.SELECT_KIT,
                Material.ENCHANTED_BOOK,
                "<aqua><bold>Select Kit</bold></aqua>",
                List.of("<gray>Right-click to choose or</gray>", "<gray>change your kit for this round.</gray>")
        );
    }

    private @NotNull ItemStack buildSpectateItem() {
        return create(
                MatchHotbarItemType.SPECTATE_PLAYER,
                Material.COMPASS,
                "<light_purple><bold>Spectate Player</bold></light_purple>",
                List.of("<gray>Click to teleport to an</gray>", "<gray>alive player in the match.</gray>")
        );
    }

    private @NotNull ItemStack buildLeaveItem() {
        return create(
                MatchHotbarItemType.LEAVE_MATCH,
                Material.RED_BED,
                "<red><bold>Leave Match</bold></red>",
                List.of("<gray>Click to leave this match.</gray>")
        );
    }

    private @NotNull ItemStack create(
            @NotNull MatchHotbarItemType type,
            @NotNull Material material,
            @NotNull String name,
            @NotNull List<String> loreLines
    ) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(SetupMessages.guiText(name));
        meta.lore(loreLines.stream().map(SetupMessages::guiText).toList());
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, type.id());
        stack.setItemMeta(meta);
        return stack;
    }
}
