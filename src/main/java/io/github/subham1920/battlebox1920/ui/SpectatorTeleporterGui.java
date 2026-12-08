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
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Custom Chest GUI allowing eliminated spectators to teleport to alive players.
 */
public final class SpectatorTeleporterGui implements InventoryHolder {

    private static final int SIZE = 27;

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
        UUID targetId = slotToTarget.get(event.getRawSlot());
        if (targetId == null) {
            return;
        }
        Player target = Bukkit.getPlayer(targetId);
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
        List<MatchPlayerState> alive = match.alivePlayers();
        int limit = Math.min(alive.size(), SIZE);
        for (int i = 0; i < limit; i++) {
            MatchPlayerState mp = alive.get(i);
            Player target = Bukkit.getPlayer(mp.uuid());
            if (target == null || !target.isOnline()) {
                continue;
            }
            ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
            if (skull.getItemMeta() instanceof SkullMeta meta) {
                meta.setOwningPlayer(target);
                String hex = mp.team().textColor().asHexString();
                meta.displayName(SetupMessages.guiText("<color:" + hex + "><bold><name></bold></color>",
                        Placeholder.unparsed("name", target.getName())));
                meta.lore(List.of(
                        SetupMessages.guiText("<gray>Team:</gray> <color:" + hex + ">" + mp.team().displayName() + "</color>"),
                        SetupMessages.guiText("<yellow>Click to teleport!</yellow>")
                ));
                skull.setItemMeta(meta);
            }
            inventory.setItem(i, skull);
            slotToTarget.put(i, target.getUniqueId());
        }
    }
}
