package io.github.subham1920.battlebox1920.ui;

import io.github.subham1920.battlebox1920.config.MessageManager;
import io.github.subham1920.battlebox1920.core.ErrorLogger;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.game.BattleBoxMatch;
import io.github.subham1920.battlebox1920.game.MatchPlayerState;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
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
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Custom Chest GUI allowing eliminated spectators to teleport to alive players.
 */
public final class SpectatorTeleporterGui implements InventoryHolder {

    private static final int SIZE = 27;
    private static final int CLOSE_SLOT = 26;

    private final Inventory inventory;
    private final FoliaScheduler scheduler;
    private final Map<Integer, UUID> slotToTarget = new HashMap<>();

    private SpectatorTeleporterGui(
            @NotNull BattleBoxMatch match,
            @NotNull FoliaScheduler scheduler
    ) {
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.inventory = Bukkit.createInventory(
                this,
                SIZE,
                SetupMessages.parse("<light_purple><bold>Spectate Alive Players</bold></light_purple>")
        );
        populate(match);
    }

    public static void open(
            @NotNull Player spectator,
            @NotNull BattleBoxMatch match,
            @NotNull FoliaScheduler scheduler
    ) {
        SpectatorTeleporterGui gui = new SpectatorTeleporterGui(match, scheduler);
        spectator.openInventory(gui.inventory);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    public void handleClick(@NotNull InventoryClickEvent event, @NotNull Player spectator) {
        int slot = event.getRawSlot();
        if (slot == CLOSE_SLOT) {
            spectator.playSound(spectator.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.0f);
            spectator.closeInventory();
            return;
        }
        UUID targetId = slotToTarget.get(slot);
        if (targetId == null) {
            return;
        }
        Player target = Bukkit.getPlayer(targetId);
        spectator.playSound(spectator.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1.25f);
        spectator.closeInventory();
        if (target == null || !target.isOnline()) {
            MessageManager.global().send(spectator, "spectator.player-offline");
            return;
        }
        ErrorLogger.global().handleFuture(
                spectator.teleportAsync(target.getLocation()).thenAccept(ok -> {
                    if (ok) {
                        scheduler.runForEntity(spectator, () ->
                                        MessageManager.global().send(spectator, "spectator.teleported",
                                                Placeholder.unparsed("player", target.getName())),
                                null);
                    }
                }),
                "teleporting spectator to " + target.getName()
        );
    }

    private void populate(@NotNull BattleBoxMatch match) {
        ItemStack filler = simpleItem(Material.BLACK_STAINED_GLASS_PANE, "<gray> </gray>", List.of());
        for (int i = 18; i < SIZE; i++) {
            inventory.setItem(i, filler);
        }

        int slot = 0;
        for (MatchPlayerState mp : match.alivePlayers()) {
            if (slot >= 18) {
                break;
            }
            Player target = Bukkit.getPlayer(mp.uuid());
            if (target == null || !target.isOnline()) {
                continue;
            }
            ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
            if (skull.getItemMeta() instanceof SkullMeta meta) {
                meta.setOwningPlayer(target);
                String hex = mp.team() != null ? mp.team().textColor().asHexString() : "#FFFFFF";
                String teamName = mp.team() != null ? mp.team().displayName() : "None";
                double hearts = Math.max(0.0, target.getHealth()) / 2.0;
                meta.displayName(SetupMessages.guiText("<color:" + hex + "><bold><name></bold></color>",
                        Placeholder.unparsed("name", target.getName())));
                meta.lore(List.of(
                        SetupMessages.guiText("<gray>Team:</gray> <color:" + hex + ">" + teamName + "</color>"),
                        SetupMessages.guiText("<gray>Health:</gray> <red>" + String.format(Locale.US, "%.1f", hearts) + "❤</red>"),
                        SetupMessages.guiText("<gray>Match Kills:</gray> <white>" + mp.matchKills() + "</white>"),
                        SetupMessages.guiText("<yellow>Click to teleport!</yellow>")
                ));
                skull.setItemMeta(meta);
            }
            inventory.setItem(slot, skull);
            slotToTarget.put(slot, target.getUniqueId());
            slot++;
        }

        if (slotToTarget.isEmpty()) {
            inventory.setItem(13, simpleItem(
                    Material.ENDER_EYE,
                    "<yellow><bold>No Alive Combatants</bold></yellow>",
                    List.of("<gray>The next phase will start momentarily.</gray>")
            ));
        }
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
