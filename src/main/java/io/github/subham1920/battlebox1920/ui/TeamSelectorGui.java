package io.github.subham1920.battlebox1920.ui;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.config.MessageManager;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.game.BattleBoxMatch;
import io.github.subham1920.battlebox1920.game.MatchPlayerState;
import io.github.subham1920.battlebox1920.game.MatchState;
import io.github.subham1920.battlebox1920.game.TeamRoster;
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
import java.util.UUID;

/**
 * Lobby Chest GUI allowing players to choose a team before the match begins
 * or clear their choice for balanced random assignment.
 */
public final class TeamSelectorGui implements InventoryHolder {

    private static final int SIZE = 27;
    private static final int RANDOM_SLOT = 22;
    private static final int CLOSE_SLOT = 26;

    private final Inventory inventory;
    private final Player viewer;
    private final BattleBoxMatch match;
    private final @Nullable FoliaScheduler scheduler;
    private final Map<Integer, TeamColor> slotToTeam = new HashMap<>();

    private TeamSelectorGui(
            @NotNull Player viewer,
            @NotNull BattleBoxMatch match,
            @Nullable FoliaScheduler scheduler
    ) {
        this.viewer = Objects.requireNonNull(viewer, "viewer");
        this.match = Objects.requireNonNull(match, "match");
        this.scheduler = scheduler;
        this.inventory = Bukkit.createInventory(
                this,
                SIZE,
                SetupMessages.parse("<gold><bold>Choose Your Team</bold></gold>")
        );
        refresh();
    }

    public static void open(@NotNull Player player, @NotNull BattleBoxMatch match) {
        open(player, match, null);
    }

    public static void open(
            @NotNull Player player,
            @NotNull BattleBoxMatch match,
            @Nullable FoliaScheduler scheduler
    ) {
        TeamSelectorGui gui = new TeamSelectorGui(player, match, scheduler);
        player.openInventory(gui.inventory);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    public @NotNull BattleBoxMatch match() {
        return match;
    }

    public void handleClick(@NotNull InventoryClickEvent event, @NotNull Player player) {
        if (match.state() != MatchState.WAITING && match.state() != MatchState.STARTING) {
            player.closeInventory();
            return;
        }
        int slot = event.getRawSlot();
        if (slot == CLOSE_SLOT) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.0f);
            player.closeInventory();
            return;
        }
        if (slot == RANDOM_SLOT) {
            boolean cleared = match.clearLobbyTeam(player);
            if (cleared) {
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.9f, 1.0f);
                MessageManager.global().send(player, "team.cleared");
                refreshAllViewersForMatch(match, scheduler);
            }
            return;
        }

        TeamColor chosen = slotToTeam.get(slot);
        if (chosen == null) {
            return;
        }

        TeamRoster.LobbyTeamResult result = match.selectLobbyTeam(player, chosen);
        switch (result) {
            case JOINED -> {
                String mmColor = UiPlaceholderResolver.miniMessageTeamColor(chosen);
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.25f);
                MessageManager.global().send(
                        player,
                        "team.joined",
                        Placeholder.parsed("team_color", "<" + mmColor + ">"),
                        Placeholder.unparsed("team", chosen.displayName())
                );
                refreshAllViewersForMatch(match, scheduler);
            }
            case ALREADY_ON_TEAM -> {
                // Silent no-op to avoid chat spam
            }
            case TEAM_FULL -> {
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.9f, 0.8f);
                MessageManager.global().send(player, "team.full",
                        Placeholder.unparsed("team", chosen.displayName()));
                refresh();
            }
            case INVALID_TEAM -> refresh();
        }
    }

    public void refresh() {
        inventory.clear();
        slotToTeam.clear();

        ItemStack filler = simpleItem(Material.GRAY_STAINED_GLASS_PANE, "<gray> </gray>", List.of());
        for (int i = 0; i < SIZE; i++) {
            if (i < 9 || i >= 18 || i == 9 || i == 17) {
                inventory.setItem(i, filler);
            }
        }

        GameModeType mode = match.arena().gameMode();
        List<TeamColor> validTeams = TeamColor.requiredTeams(mode);
        int[] slots = validTeams.size() == 2 ? new int[]{11, 15} : new int[]{10, 12, 14, 16};
        int teamCap = match.maxTeamSize();
        TeamColor viewerTeam = match.lobbyTeamOf(viewer.getUniqueId());

        for (int i = 0; i < Math.min(validTeams.size(), slots.length); i++) {
            TeamColor color = validTeams.get(i);
            int slot = slots[i];
            slotToTeam.put(slot, color);
            inventory.setItem(slot, buildTeamIcon(color, teamCap, viewerTeam));
        }

        boolean unassigned = viewerTeam == null;
        ItemStack randomItem = new ItemStack(Material.WHITE_WOOL);
        ItemMeta meta = randomItem.getItemMeta();
        meta.displayName(SetupMessages.guiText("<white><bold>Random / Leave Team</bold></white>"));
        List<Component> lore = new ArrayList<>();
        lore.add(SetupMessages.guiText("<gray>Clear your team selection and</gray>"));
        lore.add(SetupMessages.guiText("<gray>auto-balance when the match starts.</gray>"));
        lore.add(Component.empty());
        lore.add(SetupMessages.guiText(unassigned
                ? "<green><bold>✔ Currently Unassigned</bold></green>"
                : "<yellow>Click to clear team choice</yellow>"));
        if (unassigned) {
            meta.setEnchantmentGlintOverride(true);
        }
        meta.lore(lore);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        randomItem.setItemMeta(meta);
        inventory.setItem(RANDOM_SLOT, randomItem);
        inventory.setItem(CLOSE_SLOT, simpleItem(Material.BARRIER, "<red><bold>Close</bold></red>", List.of()));
    }

    private @NotNull ItemStack buildTeamIcon(
            @NotNull TeamColor color,
            int teamCap,
            @Nullable TeamColor viewerTeam
    ) {
        List<UUID> members = match.teamMembers(color);
        boolean isMember = color == viewerTeam;
        boolean full = members.size() >= teamCap;

        String mmColor = UiPlaceholderResolver.miniMessageTeamColor(color);
        ItemStack item = new ItemStack(color.woolMaterial());
        ItemMeta meta = item.getItemMeta();
        meta.displayName(SetupMessages.guiText(
                "<" + mmColor + "><bold>" + color.displayName() + " Team</bold></" + mmColor + "> <gray>("
                        + members.size() + "/" + teamCap + ")</gray>"
        ));

        List<Component> lore = new ArrayList<>();
        if (members.isEmpty()) {
            lore.add(SetupMessages.guiText("<dark_gray>• </dark_gray><gray>No players yet</gray>"));
        } else {
            for (UUID memberId : members) {
                String name = match.playerState(memberId)
                        .map(MatchPlayerState::name)
                        .orElseGet(() -> {
                            Player p = Bukkit.getPlayer(memberId);
                            return p != null ? p.getName() : "Player";
                        });
                lore.add(SetupMessages.guiText("<dark_gray>• </dark_gray><white><player></white>",
                        Placeholder.unparsed("player", name)));
            }
        }
        lore.add(Component.empty());
        if (isMember) {
            lore.add(SetupMessages.guiText("<green><bold>✔ Your Team</bold></green>"));
            meta.setEnchantmentGlintOverride(true);
        } else if (full) {
            lore.add(SetupMessages.guiText("<red><bold>✘ Team Full</bold></red>"));
        } else {
            lore.add(SetupMessages.guiText("<yellow>Click to join this team!</yellow>"));
        }

        meta.lore(lore);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        item.setItemMeta(meta);
        return item;
    }

    private static void refreshAllViewersForMatch(
            @NotNull BattleBoxMatch match,
            @Nullable FoliaScheduler scheduler
    ) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getOpenInventory().getTopInventory().getHolder() instanceof TeamSelectorGui openGui
                    && openGui.match() == match) {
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
