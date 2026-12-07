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
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.arena.world.WorldImportManager;
import io.github.subham1920.battlebox1920.config.GameModeType;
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
import io.github.subham1920.battlebox1920.storage.LeaderboardEntry;
import io.github.subham1920.battlebox1920.storage.LeaderboardMetric;
import io.github.subham1920.battlebox1920.storage.PlayerStats;
import io.github.subham1920.battlebox1920.storage.StatsRepository;
import io.github.subham1920.battlebox1920.ui.ArenaSelectorGui;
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
                .then(Commands.literal("join")
                        .executes(ctx -> {
                            Player player = requirePlayer(ctx.getSource().getSender());
                            if (player != null) {
                                matchManager.joinArena(player, null);
                            }
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(Commands.argument("arenaId", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    String remaining = builder.getRemainingLowerCase();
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
                        .executes(ctx -> {
                            Player player = requirePlayer(ctx.getSource().getSender());
                            if (player != null) {
                                matchManager.leaveMatch(player);
                            }
                            return Command.SINGLE_SUCCESS;
                        }))
                .then(Commands.literal("rejoin")
                        .executes(ctx -> {
                            Player player = requirePlayer(ctx.getSource().getSender());
                            if (player != null) {
                                matchManager.rejoinMatch(player, false);
                            }
                            return Command.SINGLE_SUCCESS;
                        }))
                .then(Commands.literal("play")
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
                        .executes(ctx -> openPlayGui(ctx.getSource().getSender(), null)))
                .then(Commands.literal("list")
                        .executes(ctx -> listArenas(ctx.getSource().getSender())))
                .then(Commands.literal("arenas")
                        .executes(ctx -> listArenas(ctx.getSource().getSender())))
                .then(Commands.literal("kit")
                        .executes(ctx -> {
                            Player player = requirePlayer(ctx.getSource().getSender());
                            if (player == null) {
                                return Command.SINGLE_SUCCESS;
                            }
                            BattleBoxMatch match = matchManager.matchForPlayer(player.getUniqueId()).orElse(null);
                            if (match == null) {
                                SetupMessages.send(player, "<red>You are not in an active match.</red>");
                                return Command.SINGLE_SUCCESS;
                            }
                            match.openKitSelector(player);
                            return Command.SINGLE_SUCCESS;
                        }))
                .then(Commands.literal("stats")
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
                                        SetupMessages.send(sender, "<red>Player <yellow><name></yellow> has not played on this server.</red>",
                                                Placeholder.unparsed("name", targetName));
                                        return Command.SINGLE_SUCCESS;
                                    }
                                    showStats(sender, cached.getUniqueId(), cached.getName());
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(Commands.literal("top")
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
                                SetupMessages.send(player, "<red>Join a waiting arena first with <white>/bb join</white>.</red>");
                                return Command.SINGLE_SUCCESS;
                            }
                            if (!match.forceStart()) {
                                SetupMessages.send(player, "<red>Match cannot be force-started from its current state.</red>");
                            } else {
                                SetupMessages.send(player, "<green>Force-started Battle Box match!</green>");
                            }
                            return Command.SINGLE_SUCCESS;
                        }))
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
                            SetupMessages.send(sender,
                                    "<green>Reloaded config, <yellow>scoreboard.yml</yellow>, <yellow>tab.yml</yellow>, <yellow><arenas></yellow> arena(s), and <yellow><kits></yellow> kit(s).</green>",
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
                if (error != null) {
                    SetupMessages.send(sender, "<red>Failed to load stats for <yellow><name></yellow> <gray>(check server console for details).</gray></red>",
                            Placeholder.unparsed("name", targetName));
                    return;
                }
                if (optStats == null || optStats.isEmpty()) {
                    SetupMessages.send(sender, "<yellow>No Battle Box stats recorded for <white><name></white> yet.</yellow>",
                            Placeholder.unparsed("name", targetName));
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
                if (error != null || entries == null) {
                    SetupMessages.send(sender, "<red>Failed to load leaderboard <gray>(check server console for details).</gray></red>");
                    return;
                }
                SetupMessages.send(sender, "<gold><bold>Top 10 — " + formatMetricLabel(metric) + "</bold></gold>");
                if (entries.isEmpty()) {
                    SetupMessages.sendRaw(sender, "<gray>No recorded stats yet.</gray>");
                    return;
                }
                for (LeaderboardEntry entry : entries) {
                    SetupMessages.sendRaw(sender,
                            "<yellow>#" + entry.rank() + "</yellow> <white><player></white> <dark_gray>-</dark_gray> <aqua>"
                                    + entry.value() + "</aqua>",
                            Placeholder.unparsed("player", entry.playerName()));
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
        SetupMessages.send(sender, "<gold><bold>Stats: <player></bold></gold>",
                Placeholder.unparsed("player", stats.lastKnownName()));
        SetupMessages.sendRaw(sender, "<gray>Points:</gray> <gold>" + stats.points()
                + "</gold> <dark_gray>|</dark_gray> <gray>Match Wins:</gray> <green>" + stats.matchWins()
                + "</green><gray>/</gray><white>" + stats.matchesPlayed() + "</white>");
        SetupMessages.sendRaw(sender, "<gray>Kills / Deaths:</gray> <green>" + stats.kills()
                + "</green><gray>/</gray><red>" + stats.deaths()
                + "</red> <dark_gray>|</dark_gray> <gray>Round W/L/D:</gray> <white>"
                + stats.roundWins() + "/" + stats.roundLosses() + "/" + stats.roundDraws() + "</white>");
        String fav = stats.favoriteKit() != null && !stats.favoriteKit().isBlank() ? stats.favoriteKit() : "None";
        SetupMessages.sendRaw(sender, "<gray>Center Blocks:</gray> <aqua>" + stats.woolPlaced()
                + "</aqua> <dark_gray>|</dark_gray> <gray>Favorite Kit:</gray> <light_purple><kit></light_purple>",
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
                int max = match != null ? match.maxPlayers() : TeamColor.requiredTeams(arena.gameMode()).size() * teamCap;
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
        ArenaDefinition arena = arenaManager.find(arenaId).orElse(null);
        if (arena == null) {
            SetupMessages.send(sender, "<red>Arena <yellow><id></yellow> not found.</red>",
                    Placeholder.unparsed("id", arenaId));
            return Command.SINGLE_SUCCESS;
        }
        ArenaValidationResult validation = arena.validate();
        if (!validation.valid()) {
            SetupMessages.send(sender, "<red>Cannot enable <yellow><id></yellow> — missing setup steps:</red>",
                    Placeholder.unparsed("id", arena.id()));
            for (ArenaValidationResult.ValidationCheck missing : validation.missingChecks()) {
                SetupMessages.sendRaw(sender, "<dark_gray>•</dark_gray> <gray><item></gray>",
                        Placeholder.unparsed("item", missing.label()));
            }
            return Command.SINGLE_SUCCESS;
        }
        if (arena.enabled()) {
            SetupMessages.send(sender, "<yellow>Arena <white><id></white> is already enabled.</yellow>",
                    Placeholder.unparsed("id", arena.id()));
            return Command.SINGLE_SUCCESS;
        }
        try {
            arenaManager.save(arena.withEnabled(true));
            plugin.getSignManager().updateSignsForArena(arena.id(), arenaManager, matchManager);
            SetupMessages.send(sender, "<green>Enabled arena <yellow><id></yellow>.</green>",
                    Placeholder.unparsed("id", arena.id()));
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
        ArenaDefinition arena = arenaManager.find(arenaId).orElse(null);
        if (arena == null) {
            SetupMessages.send(sender, "<red>Arena <yellow><id></yellow> not found.</red>",
                    Placeholder.unparsed("id", arenaId));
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
                "<yellow>Arena <white>" + arena.id() + "</white> was disabled by an administrator.</yellow>"
        );
        plugin.getSignManager().updateSignsForArena(arena.id(), arenaManager, matchManager);
        if (stopped) {
            SetupMessages.send(sender, "<yellow>Disabled arena <white><id></white> and safely stopped its live match.</yellow>",
                    Placeholder.unparsed("id", arena.id()));
        } else {
            SetupMessages.send(sender, "<yellow>Disabled arena <white><id></white>.</yellow>",
                    Placeholder.unparsed("id", arena.id()));
        }
        return Command.SINGLE_SUCCESS;
    }

    private int stopArenaMatch(@NotNull CommandSender sender, @NotNull String arenaId) {
        if (arenaManager.find(arenaId).isEmpty()) {
            SetupMessages.send(sender, "<red>Arena <yellow><id></yellow> not found.</red>",
                    Placeholder.unparsed("id", arenaId));
            return Command.SINGLE_SUCCESS;
        }
        boolean stopped = matchManager.abortMatch(arenaId, "<yellow>Match stopped by an administrator.</yellow>");
        if (stopped) {
            SetupMessages.send(sender, "<green>Safely stopped live match on arena <yellow><id></yellow>.</green>",
                    Placeholder.unparsed("id", arenaId));
        } else {
            SetupMessages.send(sender, "<yellow>No active match is running on arena <white><id></white>.</yellow>",
                    Placeholder.unparsed("id", arenaId));
        }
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
            SetupMessages.send(player, "<red>Leave your active Battle Box match first (<white>/bb leave</white>).</red>");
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
        SetupMessages.send(sender, "<red>This command can only be executed by a player.</red>");
        return null;
    }
}
