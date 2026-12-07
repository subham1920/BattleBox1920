package io.github.subham1920.battlebox1920.ui;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.command.BattleBoxCommand;
import io.github.subham1920.battlebox1920.core.ErrorLogger;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.game.BattleBoxMatch;
import io.github.subham1920.battlebox1920.game.MatchManager;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

/**
 * Handles admin sign creation/removal and player right-click joining for lobby Battle Box signs.
 */
public final class SignListener implements Listener {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private final SignManager signManager;
    private final ArenaManager arenaManager;
    private final MatchManager matchManager;
    private final FoliaScheduler scheduler;

    public SignListener(
            @NotNull SignManager signManager,
            @NotNull ArenaManager arenaManager,
            @NotNull MatchManager matchManager,
            @NotNull FoliaScheduler scheduler
    ) {
        this.signManager = Objects.requireNonNull(signManager, "signManager");
        this.arenaManager = Objects.requireNonNull(arenaManager, "arenaManager");
        this.matchManager = Objects.requireNonNull(matchManager, "matchManager");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSignChange(@NotNull SignChangeEvent event) {
        String line0 = event.line(0) != null ? PLAIN.serialize(Objects.requireNonNull(event.line(0))).trim() : "";
        if (!line0.equalsIgnoreCase("[BattleBox]")) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.hasPermission(BattleBoxCommand.ADMIN_PERMISSION)) {
            event.setCancelled(true);
            SetupMessages.send(player, "<red>You need <white>" + BattleBoxCommand.ADMIN_PERMISSION + "</white> to create Battle Box signs.</red>");
            return;
        }

        String arenaId = event.line(1) != null ? PLAIN.serialize(Objects.requireNonNull(event.line(1))).trim() : "";
        ArenaDefinition arena = arenaManager.find(arenaId).orElse(null);
        if (arena == null) {
            event.setCancelled(true);
            SetupMessages.send(player, "<red>Arena <yellow><id></yellow> not found. Put a valid arena ID on line 2.</red>",
                    Placeholder.unparsed("id", arenaId));
            return;
        }

        Block block = event.getBlock();
        BattleBoxMatch match = matchManager.matchForArena(arena.id()).orElse(null);
        int teamSize = Math.max(1, matchManager.configSupplier().get().rules().teamSize());
        scheduler.runAtLocation(block.getLocation(), () -> {
            try {
                signManager.bindSign(block.getLocation(), arena, match, teamSize);
                SetupMessages.send(player, "<green>Bound lobby join sign to arena <yellow><id></yellow>.</green>",
                        Placeholder.unparsed("id", arena.id()));
            } catch (Throwable t) {
                ErrorLogger.global().logAndNotify(
                        player,
                        "binding join sign for arena " + arena.id(),
                        "Failed to bind Battle Box join sign.",
                        t
                );
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSignBreak(@NotNull BlockBreakEvent event) {
        Block block = event.getBlock();
        String arenaId = signManager.findArenaForSign(block.getLocation()).orElse(null);
        if (arenaId == null) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.hasPermission(BattleBoxCommand.ADMIN_PERMISSION)) {
            event.setCancelled(true);
            SetupMessages.send(player, "<red>You do not have permission to break Battle Box join signs.</red>");
            return;
        }
        signManager.unbindSign(block.getLocation());
        SetupMessages.send(player, "<yellow>Removed Battle Box join sign for arena <white><id></white>.</yellow>",
                Placeholder.unparsed("id", arenaId));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSignInteract(@NotNull PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null || !(block.getState() instanceof Sign)) {
            return;
        }
        String arenaId = signManager.findArenaForSign(block.getLocation()).orElse(null);
        if (arenaId == null) {
            return;
        }
        event.setCancelled(true);
        try {
            matchManager.joinArena(event.getPlayer(), arenaId);
        } catch (Throwable t) {
            ErrorLogger.global().logAndNotify(
                    event.getPlayer(),
                    "joining arena via lobby sign " + arenaId,
                    "Failed to join arena " + arenaId + ".",
                    t
            );
        }
    }
}
