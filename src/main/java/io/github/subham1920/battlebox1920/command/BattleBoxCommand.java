package io.github.subham1920.battlebox1920.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.github.subham1920.battlebox1920.BattleBox1920Plugin;
import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.arena.ArenaValidationResult;
import io.github.subham1920.battlebox1920.arena.SpawnProtectionChecker;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.arena.world.WorldImportManager;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.config.MessageManager;
import io.github.subham1920.battlebox1920.core.ErrorLogger;
import io.github.subham1920.battlebox1920.game.BattleBoxMatch;
import io.github.subham1920.battlebox1920.game.MatchManager;
import io.github.subham1920.battlebox1920.game.MatchState;
import io.github.subham1920.battlebox1920.item.CustomItemDefinition;
import io.github.subham1920.battlebox1920.item.CustomItemFactory;
import io.github.subham1920.battlebox1920.item.CustomItemRegistry;
import io.github.subham1920.battlebox1920.kit.KitManager;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import io.github.subham1920.battlebox1920.setup.SetupSessionManager;
import io.github.subham1920.battlebox1920.setup.gui.ArenaDashboardGui;
import io.github.subham1920.battlebox1920.setup.gui.WorldImportGui;
import io.github.subham1920.battlebox1920.storage.LeaderboardEntry;
import io.github.subham1920.battlebox1920.storage.LeaderboardMetric;
import io.github.subham1920.battlebox1920.storage.PlayerStats;
import io.github.subham1920.battlebox1920.storage.StatsRepository;
import io.github.subham1920.battlebox1920.ui.ArenaSelectorGui;
import io.github.subham1920.battlebox1920.ui.StatsGui;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Brigadier {@code /bb} ({@code /battlebox}) administrative command tree.
 */
@SuppressWarnings("UnstableApiUsage")
public final class BattleBoxCommand {

    public static final String PLAY_PERMISSION = "battlebox1920.play";
    public static final String ADMIN_PERMISSION = "battlebox1920.admin";

    private final BattleBox1920Plugin plugin;
    private final ArenaManager arenaManager;
    private final WorldImportManager worldImportManager;
    private final SetupSessionManager setupManager;
    private final CustomItemRegistry itemRegistry;
    private final CustomItemFactory itemFactory;
    private final KitManager kitManager;
    private final MatchManager matchManager;
    private final Supplier<StatsRepository> statsRepositorySupplier;

    public BattleBoxCommand(
            @NotNull BattleBox1920Plugin plugin,
            @NotNull ArenaManager arenaManager,
            @NotNull WorldImportManager worldImportManager,
            @NotNull SetupSessionManager setupManager,
            @NotNull CustomItemRegistry itemRegistry,
            @NotNull CustomItemFactory itemFactory,
            @NotNull KitManager kitManager,
            @NotNull MatchManager matchManager,
            @NotNull Supplier<StatsRepository> statsRepositorySupplier
    ) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.arenaManager = Objects.requireNonNull(arenaManager, "arenaManager");
        this.worldImportManager = Objects.requireNonNull(worldImportManager, "worldImportManager");
        this.setupManager = Objects.requireNonNull(setupManager, "setupManager");
        this.itemRegistry = Objects.requireNonNull(itemRegistry, "itemRegistry");
        this.itemFactory = Objects.requireNonNull(itemFactory, "itemFactory");
        this.kitManager = Objects.requireNonNull(kitManager, "kitManager");
        this.matchManager = Objects.requireNonNull(matchManager, "matchManager");
        this.statsRepositorySupplier = Objects.requireNonNull(statsRepositorySupplier, "statsRepositorySupplier");
    }

    public @NotNull LiteralCommandNode<CommandSourceStack> buildNode() {
        return Commands.literal("bb")
                .requires(source -> source.getSender().hasPermission(PLAY_PERMISSION)
                        || source.getSender().hasPermission(ADMIN_PERMISSION))
                .executes(ctx -> showHelp(ctx.getSource().getSender(), null))
                .then(Commands.literal("help")
                        .executes(ctx -> showHelp(ctx.getSource().getSender(), null))
                        .then(Commands.argument("category", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    String remaining = builder.getRemainingLowerCase();
                                    CommandSender sender = ctx.getSource().getSender();
                                    List<String> topics = sender.hasPermission(ADMIN_PERMISSION)
                                            ? List.of("player", "admin", "setup", "all")
                                            : List.of("player");
                                    for (String topic : topics) {
                                        if (topic.startsWith(remaining)) {
                                            builder.suggest(topic);
                                        }
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> showHelp(
                                        ctx.getSource().getSender(),
                                        StringArgumentType.getString(ctx, "category")
                                ))))
                .then(Commands.literal("join")
                        .requires(source -> source.getSender().hasPermission(PLAY_PERMISSION))
                        .executes(ctx -> {
                            Player player = requirePlayer(ctx.getSource().getSender());
                            if (player != null) {
                                matchManager.joinArena(player, null);
                            }
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(Commands.literal("random")
                                .executes(ctx -> {
                                    Player player = requirePlayer(ctx.getSource().getSender());
                                    if (player != null) {
                                        matchManager.joinBestArena(player, null);
                                    }
                                    return Command.SINGLE_SUCCESS;
                                })
                                .then(Commands.argument("mode", StringArgumentType.word())
                                        .suggests((ctx, builder) -> {
                                            String remaining = builder.getRemainingLowerCase();
                                            for (String mode : List.of("4v4", "4x4")) {
                                                if (mode.startsWith(remaining)) {
                                                    builder.suggest(mode);
                                                }
                                            }
                                            return builder.buildFuture();
                                        })
                                        .executes(ctx -> {
                                            Player player = requirePlayer(ctx.getSource().getSender());
                                            if (player != null) {
                                                String modeArg = StringArgumentType.getString(ctx, "mode");
                                                GameModeType filter = parseModeFilter(modeArg);
                                                if (filter == null) {
                                                    SetupMessages.send(player, "<red>Unknown mode <yellow><mode></yellow>. Use <white>4v4</white> or <white>4x4</white>.</red>",
                                                            Placeholder.unparsed("mode", modeArg));
                                                } else {
                                                    matchManager.joinBestArena(player, filter);
                                                }
                                            }
                                            return Command.SINGLE_SUCCESS;
                                        })))
                        .then(Commands.argument("arenaId", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    String remaining = builder.getRemainingLowerCase();
                                    if ("random".startsWith(remaining)) {
                                        builder.suggest("random");
                                    }
                                    for (ArenaDefinition arena : arenaManager.readyArenas()) {
                                        if (arena.id().startsWith(remaining)) {
                                            builder.suggest(arena.id());
                                        }
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> {
                                    Player player = requirePlayer(ctx.getSource().getSender());
                                    if (player != null) {
                                        matchManager.joinArena(player, StringArgumentType.getString(ctx, "arenaId"));
                                    }
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(Commands.literal("leave")
                        .requires(source -> source.getSender().hasPermission(PLAY_PERMISSION))
                        .executes(ctx -> {
                            Player player = requirePlayer(ctx.getSource().getSender());
                            if (player != null) {
                                matchManager.leaveMatch(player);
                            }
                            return Command.SINGLE_SUCCESS;
                        }))
                .then(Commands.literal("rejoin")
                        .requires(source -> source.getSender().hasPermission(PLAY_PERMISSION))
                        .executes(ctx -> {
                            Player player = requirePlayer(ctx.getSource().getSender());
                            if (player != null) {
                                matchManager.rejoinMatch(player, false);
                            }
                            return Command.SINGLE_SUCCESS;
                        }))
                .then(Commands.literal("play")
                        .requires(source -> source.getSender().hasPermission(PLAY_PERMISSION))
                        .executes(ctx -> openPlayGui(ctx.getSource().getSender(), null))
                        .then(Commands.argument("mode", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    String remaining = builder.getRemainingLowerCase();
                                    for (String mode : List.of("4v4", "4x4")) {
                                        if (mode.startsWith(remaining)) {
                                            builder.suggest(mode);
                                        }
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> openPlayGui(
                                        ctx.getSource().getSender(),
                                        StringArgumentType.getString(ctx, "mode")
                                ))))
                .then(Commands.literal("gui")
                        .requires(source -> source.getSender().hasPermission(PLAY_PERMISSION))
                        .executes(ctx -> openPlayGui(ctx.getSource().getSender(), null)))
                .then(Commands.literal("list")
                        .requires(source -> source.getSender().hasPermission(PLAY_PERMISSION))
                        .executes(ctx -> listArenas(ctx.getSource().getSender())))
                .then(Commands.literal("arenas")
                        .requires(source -> source.getSender().hasPermission(PLAY_PERMISSION))
                        .executes(ctx -> listArenas(ctx.getSource().getSender())))
                .then(Commands.literal("kit")
                        .requires(source -> source.getSender().hasPermission(PLAY_PERMISSION))
                        .executes(ctx -> {
                            Player player = requirePlayer(ctx.getSource().getSender());
                            if (player == null) {
                                return Command.SINGLE_SUCCESS;
                            }
                            BattleBoxMatch match = matchManager.matchForPlayer(player.getUniqueId()).orElse(null);
                            if (match == null) {
                                MessageManager.global().send(player, "command.setup-not-in-match");
                                return Command.SINGLE_SUCCESS;
                            }
                            match.openKitSelector(player);
                            return Command.SINGLE_SUCCESS;
                        }))
                .then(Commands.literal("stats")
                        .requires(source -> source.getSender().hasPermission(PLAY_PERMISSION))
                        .executes(ctx -> {
                            Player player = requirePlayer(ctx.getSource().getSender());
                            if (player != null) {
                                showStats(player, player.getUniqueId(), player.getName());
                            }
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(Commands.argument("player", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    String remaining = builder.getRemainingLowerCase();
                                    for (Player online : Bukkit.getOnlinePlayers()) {
                                        if (online.getName().toLowerCase(Locale.ROOT).startsWith(remaining)) {
                                            builder.suggest(online.getName());
                                        }
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> {
                                    CommandSender sender = ctx.getSource().getSender();
                                    String targetName = StringArgumentType.getString(ctx, "player");
                                    Player online = Bukkit.getPlayerExact(targetName);
                                    if (online != null) {
                                        showStats(sender, online.getUniqueId(), online.getName());
                                        return Command.SINGLE_SUCCESS;
                                    }
                                    OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(targetName);
                                    if (cached == null || cached.getName() == null) {
                                        MessageManager.global().send(sender, "command.stats-player-never-joined",
                                                Placeholder.unparsed("name", targetName));
                                        return Command.SINGLE_SUCCESS;
                                    }
                                    showStats(sender, cached.getUniqueId(), cached.getName());
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(Commands.literal("top")
                        .requires(source -> source.getSender().hasPermission(PLAY_PERMISSION))
                        .executes(ctx -> {
                            showTop(ctx.getSource().getSender(), LeaderboardMetric.POINTS);
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(Commands.argument("metric", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    String remaining = builder.getRemainingLowerCase();
                                    for (String key : List.of("points", "kills", "wins", "round_wins", "wool")) {
                                        if (key.startsWith(remaining)) {
                                            builder.suggest(key);
                                        }
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> {
                                    LeaderboardMetric metric = parseMetric(StringArgumentType.getString(ctx, "metric"));
                                    showTop(ctx.getSource().getSender(), metric);
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(Commands.literal("forcestart")
                        .requires(source -> source.getSender().hasPermission(ADMIN_PERMISSION))
                        .executes(ctx -> {
                            Player player = requirePlayer(ctx.getSource().getSender());
                            if (player == null) {
                                return Command.SINGLE_SUCCESS;
                            }
                            BattleBoxMatch match = matchManager.matchForPlayer(player.getUniqueId()).orElse(null);
                            if (match == null) {
                                MessageManager.global().send(player, "command.forcestart-join-first");
                                return Command.SINGLE_SUCCESS;
                            }
                            if (!match.forceStart()) {
                                MessageManager.global().send(player, "command.forcestart-cannot");
                            } else {
                                MessageManager.global().send(player, "command.forcestart-success");
                            }
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(Commands.argument("arenaId", StringArgumentType.word())
                                .suggests(this::suggestAllArenaIds)
                                .executes(ctx -> forceStartArena(
                                        ctx.getSource().getSender(),
                                        StringArgumentType.getString(ctx, "arenaId")
                                ))))
                .then(Commands.literal("setup")
                        .requires(source -> source.getSender().hasPermission(ADMIN_PERMISSION))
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
                                .suggests(this::suggestAllArenaIds)
                                .executes(ctx -> {
                                    Player player = requirePlayer(ctx.getSource().getSender());
                                    if (player != null) {
                                        enterArenaEdit(player, StringArgumentType.getString(ctx, "arenaId"));
                                    }
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(Commands.literal("edit")
                        .requires(source -> source.getSender().hasPermission(ADMIN_PERMISSION))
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
                        .then(Commands.argument("arenaId", StringArgumentType.word())
                                .suggests(this::suggestAllArenaIds)
                                .executes(ctx -> {
                                    Player player = requirePlayer(ctx.getSource().getSender());
                                    if (player != null) {
                                        enterArenaEdit(player, StringArgumentType.getString(ctx, "arenaId"));
                                    }
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(Commands.literal("enable")
                        .requires(source -> source.getSender().hasPermission(ADMIN_PERMISSION))
                        .then(Commands.argument("arenaId", StringArgumentType.word())
                                .suggests(this::suggestAllArenaIds)
                                .executes(ctx -> enableArena(ctx.getSource().getSender(), StringArgumentType.getString(ctx, "arenaId")))))
                .then(Commands.literal("disable")
                        .requires(source -> source.getSender().hasPermission(ADMIN_PERMISSION))
                        .then(Commands.argument("arenaId", StringArgumentType.word())
                                .suggests(this::suggestAllArenaIds)
                                .executes(ctx -> disableArena(ctx.getSource().getSender(), StringArgumentType.getString(ctx, "arenaId")))))
                .then(Commands.literal("stop")
                        .requires(source -> source.getSender().hasPermission(ADMIN_PERMISSION))
                        .then(Commands.argument("arenaId", StringArgumentType.word())
                                .suggests(this::suggestAllArenaIds)
                                .executes(ctx -> stopArenaMatch(ctx.getSource().getSender(), StringArgumentType.getString(ctx, "arenaId")))))
                .then(Commands.literal("import")
                        .requires(source -> source.getSender().hasPermission(ADMIN_PERMISSION))
                        .executes(ctx -> openOrDescribeWorldImport(ctx.getSource().getSender()))
                        .then(Commands.argument("worldFolder", StringArgumentType.string())
                                .suggests(this::suggestImportableWorlds)
                                .executes(ctx -> importWorldCommand(
                                        ctx.getSource().getSender(),
                                        StringArgumentType.getString(ctx, "worldFolder"),
                                        null
                                ))
                                .then(Commands.argument("arenaId", StringArgumentType.word())
                                        .executes(ctx -> importWorldCommand(
                                                ctx.getSource().getSender(),
                                                StringArgumentType.getString(ctx, "worldFolder"),
                                                StringArgumentType.getString(ctx, "arenaId")
                                        )))))
                .then(Commands.literal("giveitem")
                        .requires(source -> source.getSender().hasPermission(ADMIN_PERMISSION))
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
                        .requires(source -> source.getSender().hasPermission(ADMIN_PERMISSION))
                        .executes(ctx -> {
                            CommandSender sender = ctx.getSource().getSender();
                            plugin.reloadPluginConfig();
                            arenaManager.reloadAll();
                            kitManager.reload();
                            plugin.getSignManager().updateAllSigns(arenaManager, matchManager);
                            MessageManager.global().send(sender,
                                    "command.reload-success",
                                    Placeholder.unparsed("arenas", String.valueOf(arenaManager.all().size())),
                                    Placeholder.unparsed("kits", String.valueOf(kitManager.allKits().size())));
                            return Command.SINGLE_SUCCESS;
                        }))
                .build();
    }

    private void showStats(@NotNull CommandSender sender, @NotNull UUID targetUuid, @NotNull String targetName) {
        statsRepositorySupplier.get().findByUuid(targetUuid).whenComplete((optStats, error) -> {
            if (error != null) {
                ErrorLogger.global().log("loading stats for " + targetName + " (" + targetUuid + ")", error);
            }
            Runnable reply = () -> {
                MessageManager msgs = MessageManager.global();
                if (error != null) {
                    msgs.send(sender, "command.stats-loading-failed", Placeholder.unparsed("name", targetName));
                    return;
                }
                if (sender instanceof Player viewer) {
                    PlayerStats stats = (optStats != null && optStats.isPresent())
                            ? optStats.get()
                            : new PlayerStats(targetUuid, targetName, 0, 0, 0, 0, 0, 0, 0, 0, 0, null);
                    StatsGui.open(viewer, stats);
                    return;
                }
                if (optStats == null || optStats.isEmpty()) {
                    msgs.send(sender, "command.stats-none", Placeholder.unparsed("name", targetName));
                    return;
                }
                sendFormattedStats(sender, optStats.get());
            };
            dispatchReply(sender, reply);
        });
    }

    private void showTop(@NotNull CommandSender sender, @NotNull LeaderboardMetric metric) {
        statsRepositorySupplier.get().getTopPlayers(metric, 10).whenComplete((entries, error) -> {
            if (error != null) {
                ErrorLogger.global().log("loading leaderboard " + metric, error);
            }
            Runnable reply = () -> {
                MessageManager msgs = MessageManager.global();
                if (error != null || entries == null) {
                    msgs.send(sender, "command.leaderboard-failed");
                    return;
                }
                msgs.send(sender, "command.leaderboard-header",
                        Placeholder.unparsed("metric", formatMetricLabel(metric)));
                if (entries.isEmpty()) {
                    msgs.sendRaw(sender, "command.leaderboard-empty");
                    return;
                }
                for (LeaderboardEntry entry : entries) {
                    msgs.sendRaw(sender,
                            "command.leaderboard-entry",
                            Placeholder.unparsed("rank", String.valueOf(entry.rank())),
                            Placeholder.unparsed("player", entry.playerName()),
                            Placeholder.unparsed("value", String.valueOf(entry.value())));
                }
            };
            dispatchReply(sender, reply);
        });
    }

    private void dispatchReply(@NotNull CommandSender sender, @NotNull Runnable reply) {
        if (sender instanceof Player player) {
            plugin.getFoliaScheduler().runForEntity(player, () -> {
                if (player.isOnline()) {
                    reply.run();
                }
            }, null);
        } else {
            plugin.getFoliaScheduler().runGlobal(reply);
        }
    }

    private static void sendFormattedStats(@NotNull CommandSender sender, @NotNull PlayerStats stats) {
        MessageManager msgs = MessageManager.global();
        msgs.send(sender, "command.stats-header",
                Placeholder.unparsed("player", stats.lastKnownName()));
        msgs.sendRaw(sender, "command.stats-points",
                Placeholder.unparsed("points", String.valueOf(stats.points())),
                Placeholder.unparsed("wins", String.valueOf(stats.matchWins())),
                Placeholder.unparsed("matches", String.valueOf(stats.matchesPlayed())));
        msgs.sendRaw(sender, "command.stats-kd",
                Placeholder.unparsed("kills", String.valueOf(stats.kills())),
                Placeholder.unparsed("deaths", String.valueOf(stats.deaths())),
                Placeholder.unparsed("round_wins", String.valueOf(stats.roundWins())),
                Placeholder.unparsed("round_losses", String.valueOf(stats.roundLosses())),
                Placeholder.unparsed("round_draws", String.valueOf(stats.roundDraws())));
        String fav = stats.favoriteKit() != null && !stats.favoriteKit().isBlank() ? stats.favoriteKit() : "None";
        msgs.sendRaw(sender, "command.stats-center-kit",
                Placeholder.unparsed("wool", String.valueOf(stats.woolPlaced())),
                Placeholder.unparsed("kit", fav));
    }

    private static @NotNull LeaderboardMetric parseMetric(@NotNull String raw) {
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "kills" -> LeaderboardMetric.KILLS;
            case "wins", "match_wins" -> LeaderboardMetric.MATCH_WINS;
            case "round_wins", "rounds" -> LeaderboardMetric.ROUND_WINS;
            case "wool", "wool_placed", "blocks" -> LeaderboardMetric.WOOL_PLACED;
            default -> LeaderboardMetric.POINTS;
        };
    }

    private static @NotNull String formatMetricLabel(@NotNull LeaderboardMetric metric) {
        return switch (metric) {
            case POINTS -> "Points";
            case KILLS -> "Kills";
            case MATCH_WINS -> "Match Wins";
            case ROUND_WINS -> "Round Wins";
            case WOOL_PLACED -> "Center Blocks Placed";
        };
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

    private int openPlayGui(@NotNull CommandSender sender, @org.jetbrains.annotations.Nullable String modeArg) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return Command.SINGLE_SUCCESS;
        }
        GameModeType filter = null;
        if (modeArg != null && !modeArg.isBlank()) {
            filter = parseModeFilter(modeArg);
            if (filter == null) {
                SetupMessages.send(player, "<red>Unknown mode <yellow><mode></yellow>. Use <white>4v4</white> or <white>4x4</white>.</red>",
                        Placeholder.unparsed("mode", modeArg));
                return Command.SINGLE_SUCCESS;
            }
        }
        ArenaSelectorGui.open(player, arenaManager, matchManager, matchManager.configSupplier(), filter);
        return Command.SINGLE_SUCCESS;
    }

    private int listArenas(@NotNull CommandSender sender) {
        boolean isAdminOrConsole = !(sender instanceof Player) || sender.hasPermission(ADMIN_PERMISSION);
        boolean isPlayer = sender instanceof Player;
        List<ArenaDefinition> arenas = isAdminOrConsole ? arenaManager.all() : arenaManager.readyArenas();
        if (arenas.isEmpty()) {
            SetupMessages.send(sender, isAdminOrConsole
                    ? "<yellow>No arenas configured yet. Use <white>/bb setup</white> to create one.</yellow>"
                    : "<yellow>No Battle Box arenas are currently enabled.</yellow>");
            return Command.SINGLE_SUCCESS;
        }

        int teamCap = Math.max(1, matchManager.configSupplier().get().rules().teamSize());
        SetupMessages.send(sender, "<gold><bold>Battle Box Arenas (<count>)</bold></gold>",
                Placeholder.unparsed("count", String.valueOf(arenas.size())));

        for (ArenaDefinition arena : arenas) {
            String modeTag = arena.gameMode() == GameModeType.STANDALONE_4V4 ? "4v4" : "4x4";
            ArenaValidationResult validation = arena.validate();
            BattleBoxMatch match = matchManager.matchForArena(arena.id()).orElse(null);

            String statusPart;
            if (!validation.valid()) {
                statusPart = "<yellow>INCOMPLETE (" + validation.missingChecks().size() + " missing)</yellow>";
            } else if (!arena.enabled()) {
                statusPart = "<gray>DISABLED</gray>";
            } else {
                MatchState state = match != null ? match.state() : MatchState.WAITING;
                int count = match != null ? match.playerCount() : 0;
                int max = match != null ? match.maxPlayers() : arena.requiredTeams().size() * teamCap;
                String stateLabel = switch (state) {
                    case WAITING -> "<green>WAITING</green>";
                    case STARTING -> "<gold>STARTING</gold>";
                    case KIT_SELECTION, ACTIVE, ROUND_END -> "<red>IN GAME</red>";
                    case MATCH_END, RESETTING -> "<yellow>RESETTING</yellow>";
                };
                statusPart = stateLabel + " <white>" + count + "/" + max + "</white>";
            }

            String safeId = arena.id();
            String linePrefix = "<dark_gray>•</dark_gray> <white><bold><name></bold></white> <dark_gray>(</dark_gray><gray><id></gray><dark_gray>)</dark_gray> "
                    + "<dark_gray>[</dark_gray><aqua>" + modeTag + "</aqua><dark_gray>]</dark_gray> " + statusPart;

            if (isPlayer && arena.isReadyAndEnabled()) {
                linePrefix = "<click:run_command:'/bb join " + safeId + "'><hover:show_text:'<green>Click to join " + safeId + "</green>'>"
                        + linePrefix + "</hover></click>";
            }
            if (isPlayer && isAdminOrConsole) {
                linePrefix = linePrefix + " <click:run_command:'/bb edit " + safeId + "'><hover:show_text:'<yellow>Click to edit "
                        + safeId + "</yellow>'><yellow>[Edit]</yellow></hover></click>";
            }

            SetupMessages.sendRaw(
                    sender,
                    linePrefix,
                    Placeholder.unparsed("name", arena.displayName()),
                    Placeholder.unparsed("id", safeId)
            );
        }
        if (isPlayer) {
            SetupMessages.sendRaw(sender,
                    "<dark_gray>────────────────────</dark_gray> "
                            + "<click:run_command:'/bb play'><hover:show_text:'<green>Open Arena Selector GUI</green>'><aqua>[Open GUI Menu]</aqua></hover></click> "
                            + "<click:run_command:'/bb list'><hover:show_text:'<yellow>Refresh list</yellow>'><yellow>[Refresh]</yellow></hover></click> "
                            + "<click:run_command:'/bb help'><hover:show_text:'<gray>View all commands</gray>'><gray>[Help]</gray></hover></click>");
        }
        return Command.SINGLE_SUCCESS;
    }

    private record HelpEntry(
            @NotNull String syntax,
            @NotNull String actionCommand,
            boolean runDirectly,
            @NotNull String description
    ) {
    }

    private static final List<HelpEntry> PLAYER_HELP_ENTRIES = List.of(
            new HelpEntry("/bb play [mode]", "/bb play", true, "Open the interactive Arena Selector GUI (4v4 or 4x4)"),
            new HelpEntry("/bb join [arena|random] [mode]", "/bb join ", false, "Join a specific arena or the fullest waiting match"),
            new HelpEntry("/bb leave", "/bb leave", true, "Leave your match and restore your inventory/location"),
            new HelpEntry("/bb rejoin", "/bb rejoin", true, "Reconnect to an ongoing match after disconnecting"),
            new HelpEntry("/bb list", "/bb list", true, "List arenas with live clickable statuses"),
            new HelpEntry("/bb kit", "/bb kit", true, "Open or reopen the Kit Selector during kit selection"),
            new HelpEntry("/bb stats [player]", "/bb stats", true, "Inspect lifetime Battle Box stats in a GUI"),
            new HelpEntry("/bb top [metric]", "/bb top", true, "View top 10 rankings (points, kills, wins, round_wins, wool)"),
            new HelpEntry("/bb help [player|admin]", "/bb help", true, "Show this command guide")
    );

    private static final List<HelpEntry> ADMIN_HELP_ENTRIES = List.of(
            new HelpEntry("/bb setup | edit [arena]", "/bb setup", true, "Open the Arena Dashboard GUI or edit a specific arena"),
            new HelpEntry("/bb setup save | exit", "/bb setup save", true, "Save or discard your active setup session"),
            new HelpEntry("/bb import [world] [arena]", "/bb import", true, "Open World Import GUI or import a folder/.zip world"),
            new HelpEntry("/bb enable <arena> / disable <arena>", "/bb enable ", false, "Enable or safely disable an arena"),
            new HelpEntry("/bb forcestart [arena]", "/bb forcestart", true, "Force-start your waiting lobby or a named arena"),
            new HelpEntry("/bb stop <arena>", "/bb stop ", false, "Safely abort a running match and restore players"),
            new HelpEntry("/bb giveitem <item> [amount]", "/bb giveitem ", false, "Give custom Battle Box Sparks or Orbs"),
            new HelpEntry("/bb reload", "/bb reload", true, "Reload configs, messages, scoreboard, tab, arenas, and signs")
    );

    private int showHelp(@NotNull CommandSender sender, @org.jetbrains.annotations.Nullable String rawCategory) {
        return dispatchHelp(sender, rawCategory, plugin.getPluginMeta().getVersion());
    }

    public static int dispatchHelp(
            @NotNull CommandSender sender,
            @org.jetbrains.annotations.Nullable String rawCategory,
            @NotNull String pluginVersion
    ) {
        boolean isAdmin = !(sender instanceof Player) || sender.hasPermission(ADMIN_PERMISSION);
        boolean isPlayer = sender instanceof Player;
        String category = rawCategory == null ? "" : rawCategory.trim().toLowerCase(Locale.ROOT);

        boolean wantAdmin;
        boolean wantPlayer;
        if (category.isEmpty()) {
            wantPlayer = true;
            wantAdmin = !isPlayer && isAdmin;
        } else if ("admin".equals(category) || "setup".equals(category)) {
            if (!isAdmin) {
                MessageManager.global().send(sender, "command.no-permission");
                return Command.SINGLE_SUCCESS;
            }
            wantPlayer = false;
            wantAdmin = true;
        } else if ("all".equals(category)) {
            if (!isAdmin) {
                MessageManager.global().send(sender, "command.no-permission");
                return Command.SINGLE_SUCCESS;
            }
            wantPlayer = true;
            wantAdmin = true;
        } else if ("player".equals(category) || "play".equals(category)) {
            wantPlayer = true;
            wantAdmin = false;
        } else {
            SetupMessages.send(sender, "<red>Unknown help category <yellow><topic></yellow>. Use <white>player</white>"
                    + (isAdmin ? ", <white>admin</white>, <white>setup</white>, or <white>all</white>" : "") + ".</red>",
                    Placeholder.unparsed("topic", rawCategory));
            return Command.SINGLE_SUCCESS;
        }

        MessageManager.global().send(sender, "command.help-header",
                Placeholder.unparsed("version", pluginVersion));

        if (wantPlayer) {
            SetupMessages.sendRaw(sender, "<yellow><bold>Player Commands</bold></yellow>");
            for (HelpEntry entry : PLAYER_HELP_ENTRIES) {
                sendHelpLine(sender, entry, isPlayer, "<aqua>");
            }
        }
        if (wantAdmin) {
            SetupMessages.sendRaw(sender, "<gold><bold>Admin & Setup Commands</bold></gold>");
            for (HelpEntry entry : ADMIN_HELP_ENTRIES) {
                sendHelpLine(sender, entry, isPlayer, "<gold>");
            }
        }

        if (isPlayer) {
            StringBuilder footer = new StringBuilder("<dark_gray>»</dark_gray> ");
            footer.append("<click:run_command:'/bb play'><hover:show_text:'<green>Open Play GUI</green>'><green>[Open Play Menu]</green></hover></click>");
            if (isAdmin) {
                if (!wantAdmin) {
                    footer.append(" <click:run_command:'/bb help admin'><hover:show_text:'<gold>View Admin & Setup Commands</gold>'><gold>[Admin Commands]</gold></hover></click>");
                }
                if (!wantPlayer) {
                    footer.append(" <click:run_command:'/bb help player'><hover:show_text:'<aqua>View Player Commands</aqua>'><aqua>[Player Commands]</aqua></hover></click>");
                }
                footer.append(" <click:run_command:'/bb setup'><hover:show_text:'<yellow>Open Arena Dashboard GUI</yellow>'><yellow>[Arena Setup GUI]</yellow></hover></click>");
            }
            SetupMessages.sendRaw(sender, footer.toString());
        }
        return Command.SINGLE_SUCCESS;
    }

    private static void sendHelpLine(
            @NotNull CommandSender sender,
            @NotNull HelpEntry entry,
            boolean isPlayer,
            @NotNull String cmdColorTag
    ) {
        String cmdLabel = cmdColorTag + "<syntax></" + cmdColorTag.substring(1);
        String line;
        if (isPlayer) {
            String action = entry.runDirectly()
                    ? "<click:run_command:'" + entry.actionCommand() + "'>"
                    : "<click:suggest_command:'" + entry.actionCommand() + "'>";
            String hoverText = entry.runDirectly()
                    ? "<green>Click to run " + entry.actionCommand() + "</green>"
                    : "<yellow>Click to type " + entry.actionCommand() + "</yellow>";
            line = "  <dark_gray>•</dark_gray> " + action + "<hover:show_text:'" + hoverText + "'>"
                    + cmdLabel + "</hover></click> <dark_gray>-</dark_gray> <gray><desc></gray>";
        } else {
            line = "  - " + cmdLabel + " <dark_gray>-</dark_gray> <gray><desc></gray>";
        }
        SetupMessages.sendRaw(
                sender,
                line,
                Placeholder.unparsed("syntax", entry.syntax()),
                Placeholder.unparsed("desc", entry.description())
        );
    }

    private int forceStartArena(@NotNull CommandSender sender, @NotNull String arenaId) {
        MessageManager msgs = MessageManager.global();
        if (arenaManager.find(arenaId).isEmpty()) {
            msgs.send(sender, "command.arena-not-found", Placeholder.unparsed("id", arenaId));
            return Command.SINGLE_SUCCESS;
        }
        BattleBoxMatch match = matchManager.matchForArena(arenaId).orElse(null);
        if (match == null) {
            msgs.send(sender, "command.forcestart-arena-empty", Placeholder.unparsed("id", arenaId));
            return Command.SINGLE_SUCCESS;
        }
        if (!match.forceStart()) {
            msgs.send(sender, "command.forcestart-cannot");
        } else {
            msgs.send(sender, "command.forcestart-success");
        }
        return Command.SINGLE_SUCCESS;
    }

    private int openOrDescribeWorldImport(@NotNull CommandSender sender) {
        if (sender instanceof Player player) {
            WorldImportGui.open(
                    player,
                    worldImportManager,
                    arenaManager,
                    setupManager,
                    plugin.getFoliaScheduler(),
                    plugin::getBattleBoxConfig
            );
            return Command.SINGLE_SUCCESS;
        }
        List<WorldImportManager.ImportableWorld> worlds = worldImportManager.discoverImportableWorlds();
        SetupMessages.send(sender, "<gold>Usage:</gold> <white>/bb import <worldFolder> [arenaId]</white> <gray>("
                + worlds.size() + " importable world(s) discovered)</gray>");
        return Command.SINGLE_SUCCESS;
    }

    private static @org.jetbrains.annotations.Nullable GameModeType parseModeFilter(@NotNull String raw) {
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "4v4", "standalone", "standalone_4v4" -> GameModeType.STANDALONE_4V4;
            case "4x4", "round_robin", "round_robin_4x4" -> GameModeType.ROUND_ROBIN_4X4;
            default -> null;
        };
    }

    private void enterArenaEdit(@NotNull Player player, @NotNull String arenaId) {
        ArenaDefinition arena = arenaManager.find(arenaId).orElse(null);
        if (arena == null) {
            SetupMessages.send(player, "<red>Arena <yellow><id></yellow> not found. Use <white>/bb setup</white> to create one.</red>",
                    Placeholder.unparsed("id", arenaId));
            return;
        }
        setupManager.enterSetup(player, arena);
    }

    private int enableArena(@NotNull CommandSender sender, @NotNull String arenaId) {
        MessageManager msgs = MessageManager.global();
        ArenaDefinition arena = arenaManager.find(arenaId).orElse(null);
        if (arena == null) {
            msgs.send(sender, "command.arena-not-found", Placeholder.unparsed("id", arenaId));
            return Command.SINGLE_SUCCESS;
        }
        ArenaValidationResult validation = arena.validate();
        if (!validation.valid()) {
            msgs.send(sender, "command.enable-incomplete",
                    Placeholder.unparsed("id", arena.id()),
                    Placeholder.unparsed("count", String.valueOf(validation.missingChecks().size())));
            for (ArenaValidationResult.ValidationCheck missing : validation.missingChecks()) {
                msgs.sendRaw(sender, "command.enable-incomplete-item",
                        Placeholder.unparsed("item", missing.label()));
            }
            return Command.SINGLE_SUCCESS;
        }
        if (arena.enabled()) {
            msgs.send(sender, "command.enable-already", Placeholder.unparsed("id", arena.id()));
            return Command.SINGLE_SUCCESS;
        }
        try {
            ArenaDefinition enabledArena = arena.withEnabled(true);
            arenaManager.save(enabledArena);
            plugin.getSignManager().updateSignsForArena(arena.id(), arenaManager, matchManager);
            msgs.send(sender, "command.enable-success", Placeholder.unparsed("id", arena.id()));
            SpawnProtectionChecker.warnIfOverlapping(enabledArena, sender);
        } catch (IOException ex) {
            ErrorLogger.global().logAndNotify(
                    sender,
                    "enabling arena " + arena.id(),
                    "Failed to save arena " + arena.id() + ".",
                    ex
            );
        }
        return Command.SINGLE_SUCCESS;
    }

    private int disableArena(@NotNull CommandSender sender, @NotNull String arenaId) {
        MessageManager msgs = MessageManager.global();
        ArenaDefinition arena = arenaManager.find(arenaId).orElse(null);
        if (arena == null) {
            msgs.send(sender, "command.arena-not-found", Placeholder.unparsed("id", arenaId));
            return Command.SINGLE_SUCCESS;
        }
        try {
            arenaManager.save(arena.withEnabled(false));
        } catch (IOException ex) {
            ErrorLogger.global().logAndNotify(
                    sender,
                    "disabling arena " + arena.id(),
                    "Failed to save arena " + arena.id() + ".",
                    ex
            );
            return Command.SINGLE_SUCCESS;
        }
        boolean stopped = matchManager.abortMatch(
                arena.id(),
                msgs.raw("match.arena-disabled-abort").replace("<id>", arena.id())
        );
        plugin.getSignManager().updateSignsForArena(arena.id(), arenaManager, matchManager);
        msgs.send(sender, stopped ? "command.disable-stopped" : "command.disable-success",
                Placeholder.unparsed("id", arena.id()));
        return Command.SINGLE_SUCCESS;
    }

    private int stopArenaMatch(@NotNull CommandSender sender, @NotNull String arenaId) {
        MessageManager msgs = MessageManager.global();
        if (arenaManager.find(arenaId).isEmpty()) {
            msgs.send(sender, "command.arena-not-found", Placeholder.unparsed("id", arenaId));
            return Command.SINGLE_SUCCESS;
        }
        boolean stopped = matchManager.abortMatch(arenaId, msgs.raw("match.admin-stop-abort"));
        msgs.send(sender, stopped ? "command.stop-success" : "command.stop-not-running",
                Placeholder.unparsed("id", arenaId));
        return Command.SINGLE_SUCCESS;
    }

    private int importWorldCommand(
            @NotNull CommandSender sender,
            @NotNull String worldFolder,
            @org.jetbrains.annotations.Nullable String arenaId
    ) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return Command.SINGLE_SUCCESS;
        }
        if (matchManager.isInMatch(player.getUniqueId())) {
            MessageManager.global().send(player, "command.leave-match-first");
            return Command.SINGLE_SUCCESS;
        }
        try {
            worldImportManager.importAndEnterSetup(
                    player,
                    worldFolder,
                    arenaId,
                    setupManager,
                    plugin.getFoliaScheduler()
            );
        } catch (Throwable t) {
            ErrorLogger.global().logAndNotify(
                    player,
                    "/bb import " + worldFolder,
                    "Failed to import world '" + worldFolder + "'.",
                    t
            );
        }
        return Command.SINGLE_SUCCESS;
    }

    private @NotNull CompletableFuture<Suggestions> suggestImportableWorlds(
            @NotNull CommandContext<CommandSourceStack> ctx,
            @NotNull SuggestionsBuilder builder
    ) {
        String remaining = builder.getRemainingLowerCase();
        for (WorldImportManager.ImportableWorld world : worldImportManager.discoverImportableWorlds()) {
            if (world.name().toLowerCase(Locale.ROOT).startsWith(remaining)) {
                builder.suggest(world.name());
            }
        }
        return builder.buildFuture();
    }

    private @NotNull CompletableFuture<Suggestions> suggestAllArenaIds(
            @NotNull CommandContext<CommandSourceStack> ctx,
            @NotNull SuggestionsBuilder builder
    ) {
        String remaining = builder.getRemainingLowerCase();
        for (String id : arenaManager.arenaIds()) {
            if (id.toLowerCase(Locale.ROOT).startsWith(remaining)) {
                builder.suggest(id);
            }
        }
        return builder.buildFuture();
    }

    private static @org.jetbrains.annotations.Nullable Player requirePlayer(@NotNull CommandSender sender) {
        if (sender instanceof Player player) {
            return player;
        }
        MessageManager.global().send(sender, "command.player-only");
        return null;
    }
}
