package io.github.subham1920.battlebox1920.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.github.subham1920.battlebox1920.BattleBox1920Plugin;
import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.item.CustomItemDefinition;
import io.github.subham1920.battlebox1920.item.CustomItemFactory;
import io.github.subham1920.battlebox1920.item.CustomItemRegistry;
import io.github.subham1920.battlebox1920.kit.KitManager;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import io.github.subham1920.battlebox1920.setup.SetupSessionManager;
import io.github.subham1920.battlebox1920.setup.gui.ArenaDashboardGui;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;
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
    private final CustomItemRegistry itemRegistry;
    private final CustomItemFactory itemFactory;
    private final KitManager kitManager;

    public BattleBoxCommand(
            @NotNull BattleBox1920Plugin plugin,
            @NotNull ArenaManager arenaManager,
            @NotNull SetupSessionManager setupManager,
            @NotNull CustomItemRegistry itemRegistry,
            @NotNull CustomItemFactory itemFactory,
            @NotNull KitManager kitManager
    ) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.arenaManager = Objects.requireNonNull(arenaManager, "arenaManager");
        this.setupManager = Objects.requireNonNull(setupManager, "setupManager");
        this.itemRegistry = Objects.requireNonNull(itemRegistry, "itemRegistry");
        this.itemFactory = Objects.requireNonNull(itemFactory, "itemFactory");
        this.kitManager = Objects.requireNonNull(kitManager, "kitManager");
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
                .then(Commands.literal("giveitem")
                        .then(Commands.argument("itemId", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    String remaining = builder.getRemaining().toUpperCase(Locale.ROOT);
                                    for (String id : itemRegistry.ids()) {
                                        if (id.startsWith(remaining)) {
                                            builder.suggest(id);
                                        }
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> giveCustomItem(
                                        ctx.getSource().getSender(),
                                        StringArgumentType.getString(ctx, "itemId"),
                                        1
                                ))
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1, 64))
                                        .executes(ctx -> giveCustomItem(
                                                ctx.getSource().getSender(),
                                                StringArgumentType.getString(ctx, "itemId"),
                                                IntegerArgumentType.getInteger(ctx, "amount")
                                        )))))
                .then(Commands.literal("reload")
                        .executes(ctx -> {
                            CommandSender sender = ctx.getSource().getSender();
                            plugin.reloadPluginConfig();
                            arenaManager.reloadAll();
                            kitManager.reload();
                            SetupMessages.send(sender,
                                    "<green>Reloaded config, <yellow><arenas></yellow> arena(s), and <yellow><kits></yellow> kit(s).</green>",
                                    Placeholder.unparsed("arenas", String.valueOf(arenaManager.all().size())),
                                    Placeholder.unparsed("kits", String.valueOf(kitManager.allKits().size())));
                            return Command.SINGLE_SUCCESS;
                        }))
                .build();
    }

    private int giveCustomItem(@NotNull CommandSender sender, @NotNull String itemId, int amount) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return Command.SINGLE_SUCCESS;
        }
        CustomItemDefinition def = itemRegistry.find(itemId).orElse(null);
        if (def == null) {
            SetupMessages.send(player, "<red>Unknown custom item <yellow><id></yellow>.</red>",
                    Placeholder.unparsed("id", itemId));
            return Command.SINGLE_SUCCESS;
        }
        player.getInventory().addItem(itemFactory.createItem(def, amount));
        SetupMessages.send(player, "<green>Gave <yellow><amount>x</yellow> </green>" + def.displayName(),
                Placeholder.unparsed("amount", String.valueOf(amount)));
        return Command.SINGLE_SUCCESS;
    }

    private static @org.jetbrains.annotations.Nullable Player requirePlayer(@NotNull CommandSender sender) {
        if (sender instanceof Player player) {
            return player;
        }
        SetupMessages.send(sender, "<red>This command can only be executed by a player.</red>");
        return null;
    }
}
