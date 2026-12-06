package io.github.subham1920.battlebox1920.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.github.subham1920.battlebox1920.BattleBox1920Plugin;
import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import io.github.subham1920.battlebox1920.setup.SetupSessionManager;
import io.github.subham1920.battlebox1920.setup.gui.ArenaDashboardGui;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

/**
 * Brigadier {@code /bb} ({@code /battlebox}) administrative command tree.
 */
@SuppressWarnings("UnstableApiUsage")
public final class BattleBoxCommand {

    public static final String ADMIN_PERMISSION = "battlebox1920.admin";

    private final BattleBox1920Plugin plugin;
    private final ArenaManager arenaManager;
    private final SetupSessionManager setupManager;

    public BattleBoxCommand(
            @NotNull BattleBox1920Plugin plugin,
            @NotNull ArenaManager arenaManager,
            @NotNull SetupSessionManager setupManager
    ) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.arenaManager = Objects.requireNonNull(arenaManager, "arenaManager");
        this.setupManager = Objects.requireNonNull(setupManager, "setupManager");
    }

    public @NotNull LiteralCommandNode<CommandSourceStack> buildNode() {
        return Commands.literal("bb")
                .requires(source -> source.getSender().hasPermission(ADMIN_PERMISSION))
                .then(Commands.literal("setup")
                        .executes(ctx -> {
                            Player player = requirePlayer(ctx.getSource().getSender());
                            if (player == null) {
                                return Command.SINGLE_SUCCESS;
                            }
                            ArenaDashboardGui.open(
                                    player,
                                    arenaManager,
                                    setupManager,
                                    plugin.getFoliaScheduler(),
                                    plugin::getBattleBoxConfig
                            );
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(Commands.literal("save")
                                .executes(ctx -> {
                                    Player player = requirePlayer(ctx.getSource().getSender());
                                    if (player == null) {
                                        return Command.SINGLE_SUCCESS;
                                    }
                                    if (!setupManager.saveSession(player)) {
                                        SetupMessages.send(player, "<red>You are not in an active setup session.</red>");
                                    }
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(Commands.literal("exit")
                                .executes(ctx -> {
                                    Player player = requirePlayer(ctx.getSource().getSender());
                                    if (player == null) {
                                        return Command.SINGLE_SUCCESS;
                                    }
                                    if (!setupManager.isInSetup(player)) {
                                        SetupMessages.send(player, "<red>You are not in an active setup session.</red>");
                                        return Command.SINGLE_SUCCESS;
                                    }
                                    setupManager.exitSetup(player, false);
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(Commands.argument("arenaId", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    String remaining = builder.getRemainingLowerCase();
                                    for (String id : arenaManager.arenaIds()) {
                                        if (id.startsWith(remaining)) {
                                            builder.suggest(id);
                                        }
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> {
                                    Player player = requirePlayer(ctx.getSource().getSender());
                                    if (player == null) {
                                        return Command.SINGLE_SUCCESS;
                                    }
                                    String arenaId = StringArgumentType.getString(ctx, "arenaId");
                                    ArenaDefinition arena = arenaManager.find(arenaId).orElse(null);
                                    if (arena == null) {
                                        SetupMessages.send(player, "<red>Arena <yellow><id></yellow> not found. Use <white>/bb setup</white> to create one.</red>",
                                                Placeholder.unparsed("id", arenaId));
                                        return Command.SINGLE_SUCCESS;
                                    }
                                    setupManager.enterSetup(player, arena);
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(Commands.literal("reload")
                        .executes(ctx -> {
                            CommandSender sender = ctx.getSource().getSender();
                            plugin.reloadPluginConfig();
                            arenaManager.reloadAll();
                            SetupMessages.send(sender,
                                    "<green>Reloaded configuration and <yellow><count></yellow> arena(s).</green>",
                                    Placeholder.unparsed("count", String.valueOf(arenaManager.all().size())));
                            return Command.SINGLE_SUCCESS;
                        }))
                .build();
    }

    private static @org.jetbrains.annotations.Nullable Player requirePlayer(@NotNull CommandSender sender) {
        if (sender instanceof Player player) {
            return player;
        }
        SetupMessages.send(sender, "<red>This command can only be executed by a player.</red>");
        return null;
    }
}
