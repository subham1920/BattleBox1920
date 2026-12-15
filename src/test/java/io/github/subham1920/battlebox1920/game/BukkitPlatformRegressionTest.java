package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.BattleBox1920Plugin;
import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.arena.ArenaRepository;
import io.github.subham1920.battlebox1920.arena.BlockPos;
import io.github.subham1920.battlebox1920.arena.CuboidRegion;
import io.github.subham1920.battlebox1920.arena.SpawnPoint;
import io.github.subham1920.battlebox1920.arena.TeamArenaData;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.arena.reset.InPlaceArenaResetStrategy;
import io.github.subham1920.battlebox1920.arena.world.WorldImportManager;
import io.github.subham1920.battlebox1920.command.BattleBoxCommand;
import io.github.subham1920.battlebox1920.config.ArenaResetStrategyType;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.config.MessageManager;
import io.github.subham1920.battlebox1920.config.ScoreboardConfig;
import io.github.subham1920.battlebox1920.config.ServerMode;
import io.github.subham1920.battlebox1920.config.StorageType;
import io.github.subham1920.battlebox1920.config.TabConfig;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.item.CustomItemFactory;
import io.github.subham1920.battlebox1920.item.CustomItemRegistry;
import io.github.subham1920.battlebox1920.item.TimedOrbManager;
import io.github.subham1920.battlebox1920.kit.KitLoadoutApplier;
import io.github.subham1920.battlebox1920.kit.KitManager;
import io.github.subham1920.battlebox1920.kit.KitRepository;
import io.github.subham1920.battlebox1920.kit.KitSelectionTracker;
import io.github.subham1920.battlebox1920.kit.KitSelectorGui;
import io.github.subham1920.battlebox1920.setup.SetupSessionManager;
import io.github.subham1920.battlebox1920.setup.gui.ArenaChecklistGui;
import io.github.subham1920.battlebox1920.storage.LeaderboardCache;
import io.github.subham1920.battlebox1920.storage.LeaderboardEntry;
import io.github.subham1920.battlebox1920.storage.LeaderboardMetric;
import io.github.subham1920.battlebox1920.storage.PlayerStats;
import io.github.subham1920.battlebox1920.storage.RoundOutcome;
import io.github.subham1920.battlebox1920.storage.StatsRepository;
import io.github.subham1920.battlebox1920.ui.ArenaSelectorGui;
import io.github.subham1920.battlebox1920.ui.MatchHotbarItems;
import io.github.subham1920.battlebox1920.ui.MatchHudManager;
import io.github.subham1920.battlebox1920.ui.MatchTabManager;
import io.github.subham1920.battlebox1920.ui.SpectatorTeleporterGui;
import io.github.subham1920.battlebox1920.ui.TeamSelectorGui;
import io.github.subham1920.battlebox1920.ui.UiPlaceholderResolver;
import io.papermc.paper.ServerBuildInfo;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import io.papermc.paper.threadedregions.scheduler.GlobalRegionScheduler;
import io.papermc.paper.threadedregions.scheduler.RegionScheduler;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Keyed;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Registry;
import org.bukkit.Server;
import org.bukkit.Sound;
import org.bukkit.UnsafeValues;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.CommandSender;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemFactory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ItemType;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Isolated-JVM Paper API proxy regression test verifying HUD/scoreboard reset, disabled-plugin
 * shutdown, arena cache invalidation, spectator indirect combat damage, cross-arena/Folia GUI
 * refreshes, and UI/command ergonomics without polluting shared Gradle worker static state.
 */
class BukkitPlatformRegressionTest {

    @TempDir
    Path tempDir;

    @Test
    void verifiesBukkitAndFoliaFixesInIsolatedJvm() throws Exception {
        Path servicesDir = tempDir.resolve("services");
        Path metaServices = servicesDir.resolve("META-INF").resolve("services");
        Files.createDirectories(metaServices);
        Files.writeString(
                metaServices.resolve(ServerBuildInfo.class.getName()),
                ProbeServerBuildInfo.class.getName() + System.lineSeparator()
        );
        Files.writeString(
                metaServices.resolve(RegistryAccess.class.getName()),
                ProbeRegistryAccess.class.getName() + System.lineSeparator()
        );

        String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = servicesDir.toAbsolutePath() + File.pathSeparator + System.getProperty("java.class.path");
        ProcessBuilder pb = new ProcessBuilder(
                javaBin,
                "--enable-native-access=ALL-UNNAMED",
                "-cp", classpath,
                IsolatedProbe.class.getName(),
                tempDir.resolve("probe").toAbsolutePath().toString()
        );
        pb.redirectErrorStream(true);
        Process proc = pb.start();
        String output = new String(proc.getInputStream().readAllBytes());
        int exit = proc.waitFor();
        assertEquals(0, exit, "Isolated Bukkit regression probe failed:\n" + output);
        assertTrue(output.contains("SCOREBOARD_AND_TAB_RESET_OK"), output);
        assertTrue(output.contains("SHUTDOWN_DISABLED_SAFE_OK"), output);
        assertTrue(output.contains("ARENA_CACHE_INVALIDATED_OK"), output);
        assertTrue(output.contains("INDIRECT_SPECTATOR_DAMAGE_OK"), output);
        assertTrue(output.contains("GUI_SCOPED_ENTITY_REFRESH_OK"), output);
        assertTrue(output.contains("UX_AND_GUIS_OK"), output);
    }

    public static final class ProbeServerBuildInfo implements ServerBuildInfo {
        @Override public Key brandId() { return ServerBuildInfo.BRAND_PAPER_ID; }
        @Override public boolean isBrandCompatible(Key brandId) { return ServerBuildInfo.BRAND_PAPER_ID.equals(brandId); }
        @Override public String brandName() { return "Paper"; }
        @Override public String minecraftVersionId() { return "26.1.1"; }
        @Override public String minecraftVersionName() { return "26.1.1"; }
        @Override public OptionalInt buildNumber() { return OptionalInt.of(1); }
        @Override public Instant buildTime() { return Instant.EPOCH; }
        @Override public Optional<String> gitBranch() { return Optional.empty(); }
        @Override public Optional<String> gitCommit() { return Optional.empty(); }
        @Override public String asString(StringRepresentation representation) { return "26.1.1"; }
    }

    public static final class ProbeRegistryAccess implements RegistryAccess {
        @Override
        @SuppressWarnings("unchecked")
        public <T extends Keyed> Registry<T> getRegistry(Class<T> type) {
            return (Registry<T>) createRegistryProxy(type.getSimpleName().toLowerCase());
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T extends Keyed> Registry<T> getRegistry(RegistryKey<T> registryKey) {
            return (Registry<T>) createRegistryProxy(registryKey.key().value());
        }

        private static Registry<?> createRegistryProxy(String regName) {
            Map<NamespacedKey, Object> entries = new HashMap<>();
            return (Registry<?>) Proxy.newProxyInstance(
                    Registry.class.getClassLoader(),
                    new Class<?>[]{Registry.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "get", "getOrThrow" -> {
                            NamespacedKey key = a[0] instanceof NamespacedKey nk ? nk : NamespacedKey.minecraft("air");
                            yield entries.computeIfAbsent(key, k -> createEntry(regName, k));
                        }
                        default -> null;
                    }
            );
        }

        private static Object createEntry(String regName, NamespacedKey key) {
            if (regName.contains("sound")) {
                return Proxy.newProxyInstance(
                        Sound.class.getClassLoader(),
                        new Class<?>[]{Sound.class},
                        (p, m, a) -> switch (m.getName()) {
                            case "getKey", "key" -> key;
                            case "name", "toString" -> key.getKey().toUpperCase();
                            default -> defaultPrimitive(m.getReturnType());
                        }
                );
            }
            if (regName.contains("attribute")) {
                return Proxy.newProxyInstance(
                        Attribute.class.getClassLoader(),
                        new Class<?>[]{Attribute.class},
                        (p, m, a) -> switch (m.getName()) {
                            case "getKey", "key" -> key;
                            case "name" -> key.getKey().toUpperCase();
                            case "getDefaultValue" -> 20.0;
                            default -> defaultPrimitive(m.getReturnType());
                        }
                );
            }
            if (regName.contains("damage_type") || regName.contains("damagetype")) {
                return Proxy.newProxyInstance(
                        DamageType.class.getClassLoader(),
                        new Class<?>[]{DamageType.class},
                        (p, m, a) -> switch (m.getName()) {
                            case "getKey", "key" -> key;
                            default -> defaultPrimitive(m.getReturnType());
                        }
                );
            }
            if (regName.contains("enchant")) {
                return null;
            }
            return Proxy.newProxyInstance(
                    ItemType.class.getClassLoader(),
                    new Class<?>[]{ItemType.Typed.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "getKey", "key" -> key;
                        case "createItemStack" -> new StubItemStack(key.getKey().equals("air") ? Material.AIR : Material.STONE);
                        case "asMaterial" -> Material.STONE;
                        default -> defaultPrimitive(m.getReturnType());
                    }
            );
        }
    }

    private static Object defaultPrimitive(Class<?> rt) {
        if (rt == boolean.class) return false;
        if (rt == int.class) return 0;
        if (rt == float.class) return 0.0f;
        if (rt == double.class) return 0.0;
        if (rt == long.class) return 0L;
        if (rt == short.class) return (short) 0;
        if (rt == byte.class) return (byte) 0;
        if (rt == char.class) return '\0';
        return null;
    }

    private static final class StubItemStack extends ItemStack {
        private final Material type;
        private int amount = 1;
        private ItemMeta meta;

        StubItemStack(Material type) {
            this.type = type;
            PersistentDataContainer pdc = (PersistentDataContainer) Proxy.newProxyInstance(
                    PersistentDataContainer.class.getClassLoader(),
                    new Class<?>[]{PersistentDataContainer.class},
                    (p, m, a) -> defaultPrimitive(m.getReturnType())
            );
            this.meta = (SkullMeta) Proxy.newProxyInstance(
                    SkullMeta.class.getClassLoader(),
                    new Class<?>[]{SkullMeta.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "getPersistentDataContainer" -> pdc;
                        case "setOwningPlayer" -> true;
                        case "clone" -> this.meta;
                        default -> defaultPrimitive(m.getReturnType());
                    }
            );
        }

        @Override public Material getType() { return type; }
        @Override public int getAmount() { return amount; }
        @Override public void setAmount(int amount) { this.amount = amount; }
        @Override public boolean isEmpty() { return type == Material.AIR || amount <= 0; }
        @Override public boolean hasItemMeta() { return meta != null; }
        @Override public ItemMeta getItemMeta() { return meta; }
        @Override public boolean setItemMeta(ItemMeta itemMeta) { this.meta = itemMeta; return true; }
        @Override public ItemStack clone() { return new StubItemStack(type); }
    }

    public static final class IsolatedProbe {
        public static void main(String[] args) throws Exception {
            Path workDir = Path.of(args[0]);
            Files.createDirectories(workDir);
            MessageManager.setGlobal(MessageManager.loadFromStream(
                    IsolatedProbe.class.getClassLoader().getResourceAsStream("messages.yml"),
                    IsolatedProbe.class.getClassLoader().getResourceAsStream("messages.yml")
            ));

            Map<UUID, Player> players = new HashMap<>();
            Map<String, World> worlds = new HashMap<>();
            Map<UUID, Scoreboard> playerBoards = new HashMap<>();
            Map<UUID, InventoryView> openViews = new HashMap<>();
            Map<InventoryHolder, AtomicInteger> invClearCounts = new IdentityHashMap<>();
            List<String> tabResetCalls = new ArrayList<>();
            AtomicInteger entityScheduleCalls = new AtomicInteger();
            AtomicBoolean pluginEnabled = new AtomicBoolean(true);
            AtomicBoolean deferEntityTasks = new AtomicBoolean(false);
            List<Runnable> deferredEntityTasks = new ArrayList<>();

            Scoreboard mainBoard = newScoreboardProxy();
            ScoreboardManager scoreboardManager = (ScoreboardManager) Proxy.newProxyInstance(
                    ScoreboardManager.class.getClassLoader(),
                    new Class<?>[]{ScoreboardManager.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "getMainScoreboard" -> mainBoard;
                        case "getNewScoreboard" -> newScoreboardProxy();
                        default -> null;
                    }
            );

            PluginManager pluginManager = (PluginManager) Proxy.newProxyInstance(
                    PluginManager.class.getClassLoader(),
                    new Class<?>[]{PluginManager.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "isPluginEnabled" -> false;
                        default -> defaultPrimitive(m.getReturnType());
                    }
            );

            GlobalRegionScheduler globalScheduler = (GlobalRegionScheduler) Proxy.newProxyInstance(
                    GlobalRegionScheduler.class.getClassLoader(),
                    new Class<?>[]{GlobalRegionScheduler.class},
                    (p, m, a) -> {
                        if (m.getName().equals("run")) {
                            @SuppressWarnings("unchecked")
                            Consumer<ScheduledTask> c = (Consumer<ScheduledTask>) a[1];
                            c.accept(null);
                        }
                        return Proxy.newProxyInstance(
                                ScheduledTask.class.getClassLoader(),
                                new Class<?>[]{ScheduledTask.class},
                                (sp, sm, sa) -> sm.getName().equals("isCancelled") ? false : null
                        );
                    }
            );

            RegionScheduler regionScheduler = (RegionScheduler) Proxy.newProxyInstance(
                    RegionScheduler.class.getClassLoader(),
                    new Class<?>[]{RegionScheduler.class},
                    (p, m, a) -> {
                        if (m.getName().equals("run")) {
                            @SuppressWarnings("unchecked")
                            Consumer<ScheduledTask> c = (Consumer<ScheduledTask>) a[a.length - 1];
                            c.accept(null);
                        }
                        return Proxy.newProxyInstance(
                                ScheduledTask.class.getClassLoader(),
                                new Class<?>[]{ScheduledTask.class},
                                (sp, sm, sa) -> sm.getName().equals("isCancelled") ? false : null
                        );
                    }
            );

            UnsafeValues unsafe = (UnsafeValues) Proxy.newProxyInstance(
                    UnsafeValues.class.getClassLoader(),
                    new Class<?>[]{UnsafeValues.class},
                    (p, m, a) -> null
            );

            ItemFactory itemFactory = (ItemFactory) Proxy.newProxyInstance(
                    ItemFactory.class.getClassLoader(),
                    new Class<?>[]{ItemFactory.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "getItemMeta" -> new StubItemStack(Material.STONE).getItemMeta();
                        case "isApplicable" -> true;
                        case "asMetaFor" -> a[0];
                        default -> defaultPrimitive(m.getReturnType());
                    }
            );

            Server server = (Server) Proxy.newProxyInstance(
                    Server.class.getClassLoader(),
                    new Class<?>[]{Server.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "getName" -> "Paper";
                        case "getVersion" -> "26.1.1";
                        case "getBukkitVersion" -> "26.1.1-R0.1-SNAPSHOT";
                        case "getLogger" -> Logger.getLogger("ProbeServer");
                        case "isPrimaryThread" -> true;
                        case "getWorld" -> a[0] instanceof String s ? worlds.get(s) : null;
                        case "getWorlds" -> List.copyOf(worlds.values());
                        case "getPlayer" -> a[0] instanceof UUID id ? players.get(id) : null;
                        case "getOfflinePlayer" -> {
                            UUID id = a[0] instanceof UUID u ? u : UUID.randomUUID();
                            yield Proxy.newProxyInstance(
                                    OfflinePlayer.class.getClassLoader(),
                                    new Class<?>[]{OfflinePlayer.class},
                                    (op, om, oa) -> switch (om.getName()) {
                                        case "getUniqueId" -> id;
                                        case "getName" -> players.containsKey(id) ? players.get(id).getName() : "Offline";
                                        case "hasPlayedBefore", "isOnline" -> players.containsKey(id);
                                        case "equals" -> op == oa[0];
                                        case "hashCode" -> id.hashCode();
                                        default -> defaultPrimitive(om.getReturnType());
                                    }
                            );
                        }
                        case "getOnlinePlayers" -> List.copyOf(players.values());
                        case "getScoreboardManager" -> scoreboardManager;
                        case "getPluginManager" -> pluginManager;
                        case "getGlobalRegionScheduler" -> globalScheduler;
                        case "getRegionScheduler" -> regionScheduler;
                        case "getUnsafe" -> unsafe;
                        case "getItemFactory" -> itemFactory;
                        case "createInventory" -> createInventoryProxy((InventoryHolder) a[0], (int) a[1], invClearCounts);
                        default -> defaultPrimitive(m.getReturnType());
                    }
            );
            Bukkit.setServer(server);

            BlockData airData = (BlockData) Proxy.newProxyInstance(
                    BlockData.class.getClassLoader(),
                    new Class<?>[]{BlockData.class},
                    (p, m, a) -> m.getName().equals("clone") ? p : null
            );
            Block dummyBlock = (Block) Proxy.newProxyInstance(
                    Block.class.getClassLoader(),
                    new Class<?>[]{Block.class},
                    (p, m, a) -> m.getName().equals("getBlockData") ? airData : null
            );
            World world = (World) Proxy.newProxyInstance(
                    World.class.getClassLoader(),
                    new Class<?>[]{World.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "getName" -> "world";
                        case "getBlockAt" -> dummyBlock;
                        case "isChunkLoaded" -> false;
                        default -> defaultPrimitive(m.getReturnType());
                    }
            );
            worlds.put("world", world);

            Plugin plugin = (Plugin) Proxy.newProxyInstance(
                    Plugin.class.getClassLoader(),
                    new Class<?>[]{Plugin.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "isEnabled" -> pluginEnabled.get();
                        case "getName" -> "BattleBox1920";
                        case "namespace" -> "battlebox1920";
                        case "getServer" -> server;
                        case "getLogger" -> Logger.getLogger("ProbePlugin");
                        default -> defaultPrimitive(m.getReturnType());
                    }
            );
            FoliaScheduler scheduler = new FoliaScheduler(plugin);

            // 1. Scoreboard + DEDICATED tab reset + updateAll/clearAll race guard (#3 + match-end bug)
            UUID hudId = UUID.randomUUID();
            Player hudPlayer = newPlayerProxy(
                    hudId, "HudPlayer", world, playerBoards, mainBoard, openViews,
                    tabResetCalls, entityScheduleCalls, deferEntityTasks, deferredEntityTasks, pluginEnabled
            );
            players.put(hudId, hudPlayer);

            MatchHudManager hudManager = new MatchHudManager(scheduler, ScoreboardConfig::defaults, TabConfig::defaults);
            hudManager.updateAll(
                    "Arena", MatchState.MATCH_END, 1, 1, 0, 5, 8,
                    List.of(new MatchPlayerState(hudId, "HudPlayer", TeamColor.RED, null)),
                    Map.of(TeamColor.RED, 100), Map.of(TeamColor.RED, 9), 9, Set.of()
            );
            if (playerBoards.get(hudId) == mainBoard) {
                throw new AssertionError("Expected sidebar scoreboard assigned before detach");
            }

            // Simulate updateAll entity task racing behind detachPlayer + clearAll
            deferEntityTasks.set(true);
            hudManager.updateAll(
                    "Arena", MatchState.MATCH_END, 1, 1, 0, 5, 8,
                    List.of(new MatchPlayerState(hudId, "HudPlayer", TeamColor.RED, null)),
                    Map.of(TeamColor.RED, 100), Map.of(TeamColor.RED, 9), 9, Set.of()
            );
            hudManager.detachPlayer(hudPlayer, ServerMode.DEDICATED);
            hudManager.clearAll();
            tabResetCalls.clear();
            deferEntityTasks.set(false);
            for (Runnable task : List.copyOf(deferredEntityTasks)) {
                task.run();
            }
            deferredEntityTasks.clear();

            if (playerBoards.get(hudId) != mainBoard || tabResetCalls.isEmpty()) {
                throw new AssertionError("Scoreboard or DEDICATED tab failed to reset after match end/race");
            }
            System.out.println("SCOREBOARD_AND_TAB_RESET_OK");

            // 2. Disabled-plugin shutdown safety (#4)
            hudManager.updateAll(
                    "Arena", MatchState.ACTIVE, 1, 1, 30, 60, 8,
                    List.of(new MatchPlayerState(hudId, "HudPlayer", TeamColor.RED, null)),
                    Map.of(TeamColor.RED, 0), Map.of(TeamColor.RED, 0), 9, Set.of()
            );
            pluginEnabled.set(false);
            entityScheduleCalls.set(0);
            hudManager.detachPlayer(hudPlayer, ServerMode.MULTI_ARENA, false);
            if (entityScheduleCalls.get() != 0 || playerBoards.get(hudId) != mainBoard) {
                throw new AssertionError("Expected synchronous detach without EntityScheduler when disabled");
            }
            pluginEnabled.set(true);
            System.out.println("SHUTDOWN_DISABLED_SAFE_OK");

            // 3. Stale arena cache invalidation + full match-end scoreboard reset (#5 + user bug)
            ArenaRepository arenaRepo = new ArenaRepository(workDir.resolve("arenas"), Logger.getLogger("Probe"));
            ArenaManager arenaManager = new ArenaManager(arenaRepo, Logger.getLogger("Probe"));
            ArenaDefinition v1 = createWorldArena("a1", CenterMaterialType.CONCRETE, 60, world);
            arenaManager.save(v1);

            CustomItemRegistry itemRegistry = new CustomItemRegistry();
            KitManager kitManager = new KitManager(
                    new KitRepository(itemRegistry, Logger.getLogger("Probe")),
                    workDir.resolve("kits.yml"),
                    () -> IsolatedProbe.class.getClassLoader().getResourceAsStream("kits.yml"),
                    Logger.getLogger("Probe")
            );
            kitManager.reload();
            KitLoadoutApplier applier = new KitLoadoutApplier(
                    new NamespacedKey("battlebox1920", "locked_armor"),
                    itemRegistry,
                    new CustomItemFactory(itemRegistry)
            );
            InPlaceArenaResetStrategy resetStrategy = new InPlaceArenaResetStrategy(scheduler, Logger.getLogger("Probe"));
            TimedOrbManager orbManager = new TimedOrbManager(scheduler);
            StatsRepository noopStats = new StatsRepository() {
                @Override public CompletableFuture<Void> initialize() { return CompletableFuture.completedFuture(null); }
                @Override public CompletableFuture<Optional<PlayerStats>> findByUuid(UUID u) { return CompletableFuture.completedFuture(Optional.empty()); }
                @Override public CompletableFuture<PlayerStats> loadOrCreate(UUID u, String n) {
                    return CompletableFuture.completedFuture(new PlayerStats(u, n, 0, 0, 0, 0, 0, 0, 0, 0, 0, null));
                }
                @Override public CompletableFuture<Void> recordRoundResult(UUID u, String n, int k, int d, int w, int p, RoundOutcome o) {
                    return CompletableFuture.completedFuture(null);
                }
                @Override public CompletableFuture<Void> recordMatchResult(UUID u, String n, boolean won) {
                    return CompletableFuture.completedFuture(null);
                }
                @Override public CompletableFuture<Void> updateFavoriteKit(UUID u, String k) { return CompletableFuture.completedFuture(null); }
                @Override public CompletableFuture<List<LeaderboardEntry>> getTopPlayers(LeaderboardMetric m, int l) {
                    return CompletableFuture.completedFuture(List.of());
                }
                @Override public CompletableFuture<Integer> getPlayerRank(UUID u, LeaderboardMetric m) {
                    return CompletableFuture.completedFuture(-1);
                }
                @Override public void close() { }
            };
            BattleBoxConfig cfg = BattleBoxConfig.defaults();
            MatchManager matchManager = new MatchManager(
                    plugin, arenaManager, scheduler, () -> cfg, ScoreboardConfig::defaults, TabConfig::defaults,
                    resetStrategy, orbManager, itemRegistry, kitManager, applier, () -> noopStats,
                    new MatchHotbarItems(plugin), uuid -> false, Logger.getLogger("Probe")
            );
            arenaManager.setArenaChangeListener(matchManager::invalidateArena);

            matchManager.joinArena(hudPlayer, "a1");
            matchManager.leaveMatch(hudPlayer);

            ArenaDefinition v2 = createWorldArena("a1", CenterMaterialType.WOOL, 45, world);
            arenaManager.save(v2);
            matchManager.joinArena(hudPlayer, "a1");
            BattleBoxMatch refreshed = matchManager.matchForArena("a1").orElseThrow();
            if (refreshed.arena().centerMaterial() != CenterMaterialType.WOOL
                    || refreshed.arena().roundDurationSeconds() != 45) {
                throw new AssertionError("Expected idle match to pick up edited ArenaDefinition v2");
            }
            matchManager.leaveMatch(hudPlayer);
            arenaManager.delete("a1");
            if (matchManager.activeArenaId(new Location(world, 0, 65, 0)) != null) {
                throw new AssertionError("Expected deleted idle arena to be removed from activeArenaId");
            }
            System.out.println("ARENA_CACHE_INVALIDATED_OK");

            // 4. Indirect spectator orb damage allowed vs direct spectator hit cancelled (#7)
            // Also verify end-to-end BattleBoxMatch finish resets scoreboard on BukkitMatchPlatform
            ArenaDefinition combatArena = createWorldArena("combat", CenterMaterialType.CONCRETE, 60, world);
            arenaManager.save(combatArena);
            UUID redId = UUID.randomUUID();
            UUID blueId = UUID.randomUUID();
            UUID blueBuddyId = UUID.randomUUID();
            Player redP = newPlayerProxy(redId, "RedThrower", world, playerBoards, mainBoard, openViews,
                    tabResetCalls, entityScheduleCalls, deferEntityTasks, deferredEntityTasks, pluginEnabled);
            Player blueP = newPlayerProxy(blueId, "BlueVictim", world, playerBoards, mainBoard, openViews,
                    tabResetCalls, entityScheduleCalls, deferEntityTasks, deferredEntityTasks, pluginEnabled);
            Player blueBuddy = newPlayerProxy(blueBuddyId, "BlueBuddy", world, playerBoards, mainBoard, openViews,
                    tabResetCalls, entityScheduleCalls, deferEntityTasks, deferredEntityTasks, pluginEnabled);
            players.put(redId, redP);
            players.put(blueId, blueP);
            players.put(blueBuddyId, blueBuddy);

            matchManager.joinArena(redP, "combat");
            matchManager.joinArena(blueP, "combat");
            matchManager.joinArena(blueBuddy, "combat");
            BattleBoxMatch combatMatch = matchManager.matchForArena("combat").orElseThrow();
            combatMatch.selectLobbyTeam(redId, TeamColor.RED);
            combatMatch.selectLobbyTeam(blueId, TeamColor.BLUE);
            combatMatch.selectLobbyTeam(blueBuddyId, TeamColor.BLUE);
            combatMatch.forceStart();
            for (int i = 0; i < 16; i++) combatMatch.tickSecond();

            combatMatch.handleElimination(redP, blueBuddyId);
            DamageSource orbSource = (DamageSource) Proxy.newProxyInstance(
                    DamageSource.class.getClassLoader(),
                    new Class<?>[]{DamageSource.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "getCausingEntity" -> redP;
                        case "getDirectEntity" -> null;
                        case "getDamageType" -> DamageType.MAGIC;
                        case "isIndirect" -> true;
                        default -> defaultPrimitive(m.getReturnType());
                    }
            );
            EntityDamageEvent orbDamage = new EntityDamageEvent(blueP, EntityDamageEvent.DamageCause.MAGIC, orbSource, 6.0);
            MatchListener listener = new MatchListener(matchManager, resetStrategy, new MatchHotbarItems(plugin), scheduler);
            listener.onEntityDamage(orbDamage);
            if (orbDamage.isCancelled()) {
                throw new AssertionError("Expected already-launched indirect orb damage to still apply");
            }

            DamageSource meleeSource = (DamageSource) Proxy.newProxyInstance(
                    DamageSource.class.getClassLoader(),
                    new Class<?>[]{DamageSource.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "getCausingEntity", "getDirectEntity" -> redP;
                        case "getDamageType" -> DamageType.PLAYER_ATTACK;
                        case "isIndirect" -> false;
                        default -> defaultPrimitive(m.getReturnType());
                    }
            );
            EntityDamageByEntityEvent meleeHit = new EntityDamageByEntityEvent(
                    redP, blueP, EntityDamageEvent.DamageCause.ENTITY_ATTACK, meleeSource, 4.0
            );
            listener.onEntityDamage(meleeHit);
            if (!meleeHit.isCancelled()) {
                throw new AssertionError("Expected direct spectator melee punch to be cancelled");
            }
            System.out.println("INDIRECT_SPECTATOR_DAMAGE_OK");

            // Conclude combatMatch end-to-end and verify scoreboards reset back to mainBoard
            combatMatch.handleElimination(blueP, redId);
            combatMatch.handleElimination(blueBuddy, redId);
            combatMatch.onCenterBlockPlaced(new BlockPos(0, 64, 0), combatMatch.playerState(blueBuddyId).orElseThrow());
            combatMatch.abortAndRestore("Done");
            if (playerBoards.get(blueId) != mainBoard || playerBoards.get(redId) != mainBoard) {
                throw new AssertionError("Expected participant scoreboards to reset back to mainBoard after match end");
            }

            // 5. Cross-arena + Folia EntityScheduler GUI refreshes (#9)
            UUID a1ViewerId = UUID.randomUUID();
            UUID a2ViewerId = UUID.randomUUID();
            UUID bViewerId = UUID.randomUUID();
            Player a1Viewer = newPlayerProxy(a1ViewerId, "A1Red", world, playerBoards, mainBoard, openViews,
                    tabResetCalls, entityScheduleCalls, deferEntityTasks, deferredEntityTasks, pluginEnabled);
            Player a2Viewer = newPlayerProxy(a2ViewerId, "A2Red", world, playerBoards, mainBoard, openViews,
                    tabResetCalls, entityScheduleCalls, deferEntityTasks, deferredEntityTasks, pluginEnabled);
            Player bViewer = newPlayerProxy(bViewerId, "BRed", world, playerBoards, mainBoard, openViews,
                    tabResetCalls, entityScheduleCalls, deferEntityTasks, deferredEntityTasks, pluginEnabled);
            players.put(a1ViewerId, a1Viewer);
            players.put(a2ViewerId, a2Viewer);
            players.put(bViewerId, bViewer);

            KitSelectionTracker trackerA = new KitSelectionTracker(kitManager);
            KitSelectionTracker trackerB = new KitSelectionTracker(kitManager);
            KitSelectorGui.open(a1Viewer, v2, TeamColor.RED, kitManager, trackerA, applier, scheduler);
            KitSelectorGui.open(a2Viewer, v2, TeamColor.RED, kitManager, trackerA, applier, scheduler);
            KitSelectorGui.open(bViewer, v2, TeamColor.RED, kitManager, trackerB, applier, pluginEnabled.get() ? scheduler : null);

            InventoryHolder a2Holder = openViews.get(a2ViewerId).getTopInventory().getHolder();
            InventoryHolder bHolder = openViews.get(bViewerId).getTopInventory().getHolder();
            invClearCounts.get(a2Holder).set(0);
            invClearCounts.get(bHolder).set(0);
            entityScheduleCalls.set(0);

            KitSelectorGui.refreshAllViewersForTeam(TeamColor.RED, trackerA, scheduler);
            if (invClearCounts.get(a2Holder).get() == 0 || invClearCounts.get(bHolder).get() != 0 || entityScheduleCalls.get() < 2) {
                throw new AssertionError("Expected Arena A viewers refreshed via runForEntity and Arena B viewer untouched");
            }
            System.out.println("GUI_SCOPED_ENTITY_REFRESH_OK");

            // 6. UI/UX GUIs + 4x4 ArenaChecklistGui MiniMessage safety + /bb help verification
            ArenaSelectorGui.open(hudPlayer, arenaManager, matchManager, () -> cfg, GameModeType.ROUND_ROBIN_4X4);
            Inventory selectorInv = openViews.get(hudId).getTopInventory();
            if (selectorInv.getItem(22) == null || selectorInv.getItem(45) == null || selectorInv.getItem(47) == null) {
                throw new AssertionError("Expected empty-state guide, Refresh, and Mode Filter buttons in ArenaSelectorGui");
            }
            SpectatorTeleporterGui.open(hudPlayer, combatMatch, scheduler);
            Inventory specInv = openViews.get(hudId).getTopInventory();
            if (specInv.getItem(13) == null || specInv.getItem(26) == null) {
                throw new AssertionError("Expected empty-state indicator and Close button in SpectatorTeleporterGui");
            }
            ArenaDefinition fourTeamArena = ArenaDefinition.createDraft(
                    "quad", "Quad", "world", GameModeType.ROUND_ROBIN_4X4, CenterMaterialType.WOOL, 60, 15, false, true
            );
            ArenaChecklistGui.open(hudPlayer, fourTeamArena, arenaManager, new SetupSessionManager(plugin, arenaManager, scheduler, () -> cfg), scheduler, () -> cfg);

            // TeamSelectorGui entity-scheduler refresh check (#9)
            MatchManager teamMatchMgr = matchManager;
            teamMatchMgr.joinArena(a1Viewer, "combat");
            teamMatchMgr.joinArena(a2Viewer, "combat");
            BattleBoxMatch teamMatch = teamMatchMgr.matchForArena("combat").orElseThrow();
            TeamSelectorGui.open(a1Viewer, teamMatch, scheduler);
            TeamSelectorGui.open(a2Viewer, teamMatch, scheduler);
            InventoryView a1TeamView = openViews.get(a1ViewerId);
            entityScheduleCalls.set(0);
            ((TeamSelectorGui) a1TeamView.getTopInventory().getHolder()).handleClick(
                    new InventoryClickEvent(a1TeamView, InventoryType.SlotType.CONTAINER, 11, ClickType.LEFT, InventoryAction.PICKUP_ALL),
                    a1Viewer
            );
            if (entityScheduleCalls.get() < 2) {
                throw new AssertionError("Expected TeamSelectorGui refresh to dispatch through EntityScheduler");
            }
            teamMatchMgr.leaveMatch(a1Viewer);
            teamMatchMgr.leaveMatch(a2Viewer);

            // ArenaSelectorGui mode filter cycle check
            InventoryView selectorView = openViews.get(hudId);
            ArenaSelectorGui.open(hudPlayer, arenaManager, matchManager, () -> cfg);
            selectorView = openViews.get(hudId);
            ArenaSelectorGui selectorGui = (ArenaSelectorGui) selectorView.getTopInventory().getHolder();
            selectorGui.handleClick(
                    new InventoryClickEvent(selectorView, InventoryType.SlotType.CONTAINER, 47, ClickType.LEFT, InventoryAction.PICKUP_ALL),
                    hudPlayer
            );

            // /bb help command UX & permission check
            List<String> sentHelp = new ArrayList<>();
            AtomicBoolean isAdminSender = new AtomicBoolean(false);
            Player helpSender = (Player) Proxy.newProxyInstance(
                    Player.class.getClassLoader(),
                    new Class<?>[]{Player.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "hasPermission" -> {
                            String perm = (String) a[0];
                            yield BattleBoxCommand.PLAY_PERMISSION.equals(perm)
                                    || (BattleBoxCommand.ADMIN_PERMISSION.equals(perm) && isAdminSender.get());
                        }
                        case "sendMessage" -> {
                            if (a != null) {
                                for (Object arg : a) {
                                    if (arg instanceof Component c) {
                                        sentHelp.add(PlainTextComponentSerializer.plainText().serialize(c));
                                    }
                                }
                            }
                            yield null;
                        }
                        default -> defaultPrimitive(m.getReturnType());
                    }
            );
            BattleBoxCommand.dispatchHelp(helpSender, "admin", "1.0.0");
            if (sentHelp.stream().noneMatch(line -> line.contains("permission"))) {
                throw new AssertionError("Expected non-admin /bb help admin to require admin permission: " + sentHelp);
            }
            sentHelp.clear();
            isAdminSender.set(true);
            BattleBoxCommand.dispatchHelp(helpSender, "all", "1.0.0");
            if (sentHelp.stream().noneMatch(line -> line.contains("/bb play"))
                    || sentHelp.stream().noneMatch(line -> line.contains("/bb setup"))
                    || sentHelp.stream().noneMatch(line -> line.contains("/bb help"))) {
                throw new AssertionError("Expected /bb help all to render both player and admin commands: " + sentHelp);
            }
            System.out.println("UX_AND_GUIS_OK");
        }

        private static Inventory createInventoryProxy(
                InventoryHolder holder,
                int size,
                Map<InventoryHolder, AtomicInteger> clearCounts
        ) {
            ItemStack[] contents = new ItemStack[size];
            AtomicInteger clears = holder != null && clearCounts != null
                    ? clearCounts.computeIfAbsent(holder, ignored -> new AtomicInteger())
                    : new AtomicInteger();
            return (Inventory) Proxy.newProxyInstance(
                    Inventory.class.getClassLoader(),
                    new Class<?>[]{Inventory.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "getHolder" -> holder;
                        case "getSize" -> size;
                        case "clear" -> {
                            clears.incrementAndGet();
                            Arrays.fill(contents, null);
                            yield null;
                        }
                        case "setItem" -> {
                            contents[(int) a[0]] = (ItemStack) a[1];
                            yield null;
                        }
                        case "getItem" -> contents[(int) a[0]];
                        default -> defaultPrimitive(m.getReturnType());
                    }
            );
        }

        private static ArenaDefinition createWorldArena(
                String id,
                CenterMaterialType centerMaterial,
                int roundDuration,
                World world
        ) {
            Map<TeamColor, TeamArenaData> teams = new EnumMap<>(TeamColor.class);
            teams.put(TeamColor.RED, new TeamArenaData(new SpawnPoint(-10, 65, 0, 0, 0), null));
            teams.put(TeamColor.BLUE, new TeamArenaData(new SpawnPoint(10, 65, 0, 0, 0), null));
            return new ArenaDefinition(
                    id, id, world.getName(), false, true,
                    GameModeType.STANDALONE_4V4, centerMaterial,
                    roundDuration, 15,
                    new SpawnPoint(0, 80, 0, 0, 0),
                    new SpawnPoint(0, 82, 0, 0, 0),
                    new CuboidRegion(new BlockPos(-40, 40, -40), new BlockPos(40, 100, 40)),
                    CuboidRegion.fromCenter3x3(new BlockPos(0, 64, 0)),
                    teams
            );
        }

        private static Scoreboard newScoreboardProxy() {
            Map<String, Objective> objectives = new HashMap<>();
            Map<String, org.bukkit.scoreboard.Team> teams = new HashMap<>();
            return (Scoreboard) Proxy.newProxyInstance(
                    Scoreboard.class.getClassLoader(),
                    new Class<?>[]{Scoreboard.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "registerNewObjective" -> {
                            Objective obj = (Objective) Proxy.newProxyInstance(
                                    Objective.class.getClassLoader(),
                                    new Class<?>[]{Objective.class},
                                    (op, om, oa) -> om.getName().equals("getScore")
                                            ? Proxy.newProxyInstance(Score.class.getClassLoader(), new Class<?>[]{Score.class}, (sp, sm, sa) -> null)
                                            : null
                            );
                            objectives.put((String) a[0], obj);
                            yield obj;
                        }
                        case "getObjective" -> objectives.get(a[0]);
                        case "registerNewTeam" -> {
                            Set<String> entries = new HashSet<>();
                            org.bukkit.scoreboard.Team team = (org.bukkit.scoreboard.Team) Proxy.newProxyInstance(
                                    org.bukkit.scoreboard.Team.class.getClassLoader(),
                                    new Class<?>[]{org.bukkit.scoreboard.Team.class},
                                    (tp, tm, ta) -> switch (tm.getName()) {
                                        case "hasEntry" -> entries.contains(ta[0]);
                                        case "addEntry" -> { entries.add((String) ta[0]); yield null; }
                                        case "removeEntry" -> entries.remove(ta[0]);
                                        default -> null;
                                    }
                            );
                            teams.put((String) a[0], team);
                            yield team;
                        }
                        case "getTeam" -> teams.get(a[0]);
                        default -> null;
                    }
            );
        }

        private static Player newPlayerProxy(
                UUID uuid,
                String name,
                World world,
                Map<UUID, Scoreboard> playerBoards,
                Scoreboard mainBoard,
                Map<UUID, InventoryView> openViews,
                List<String> tabResetCalls,
                AtomicInteger runForEntityCount,
                AtomicBoolean deferEntityTasks,
                List<Runnable> deferredEntityTasks,
                AtomicBoolean pluginEnabled
        ) {
            playerBoards.put(uuid, mainBoard);
            Location loc = new Location(world, 0, 65, 0);
            PlayerInventory inv = (PlayerInventory) Proxy.newProxyInstance(
                    PlayerInventory.class.getClassLoader(),
                    new Class<?>[]{PlayerInventory.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "getStorageContents" -> new ItemStack[36];
                        case "getArmorContents" -> new ItemStack[4];
                        case "getItemInOffHand" -> new StubItemStack(Material.AIR);
                        default -> defaultPrimitive(m.getReturnType());
                    }
            );
            EntityScheduler sched = (EntityScheduler) Proxy.newProxyInstance(
                    EntityScheduler.class.getClassLoader(),
                    new Class<?>[]{EntityScheduler.class},
                    (p, m, a) -> {
                        if (m.getName().equals("run")) {
                            runForEntityCount.incrementAndGet();
                            if (!pluginEnabled.get()) {
                                throw new IllegalStateException("Plugin attempted to register task while disabled");
                            }
                            @SuppressWarnings("unchecked")
                            Consumer<ScheduledTask> task = (Consumer<ScheduledTask>) a[1];
                            Runnable r = () -> task.accept(null);
                            if (deferEntityTasks.get()) {
                                deferredEntityTasks.add(r);
                            } else {
                                r.run();
                            }
                        }
                        return null;
                    }
            );
            AttributeInstance attr = (AttributeInstance) Proxy.newProxyInstance(
                    AttributeInstance.class.getClassLoader(),
                    new Class<?>[]{AttributeInstance.class},
                    (p, m, a) -> m.getName().equals("getValue") ? 20.0 : null
            );
            return (Player) Proxy.newProxyInstance(
                    Player.class.getClassLoader(),
                    new Class<?>[]{Player.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "getUniqueId" -> uuid;
                        case "getName" -> name;
                        case "isOnline" -> true;
                        case "getWorld" -> world;
                        case "getLocation" -> loc;
                        case "getInventory" -> inv;
                        case "getGameMode" -> GameMode.SURVIVAL;
                        case "getAllowFlight", "isFlying" -> false;
                        case "getHealth" -> 20.0;
                        case "getFoodLevel" -> 20;
                        case "getSaturation", "getExp", "getFallDistance" -> 0.0f;
                        case "getLevel", "getFireTicks" -> 0;
                        case "getActivePotionEffects" -> List.of();
                        case "getAttribute" -> attr;
                        case "getScheduler" -> sched;
                        case "getScoreboard" -> playerBoards.get(uuid);
                        case "setScoreboard" -> {
                            playerBoards.put(uuid, (Scoreboard) a[0]);
                            yield null;
                        }
                        case "sendPlayerListHeaderAndFooter", "playerListName" -> {
                            tabResetCalls.add(m.getName());
                            yield null;
                        }
                        case "openInventory" -> {
                            Inventory top = (Inventory) a[0];
                            InventoryView view = (InventoryView) Proxy.newProxyInstance(
                                    InventoryView.class.getClassLoader(),
                                    new Class<?>[]{InventoryView.class},
                                    (vp, vm, va) -> switch (vm.getName()) {
                                        case "getTopInventory" -> top;
                                        case "getBottomInventory" -> inv;
                                        case "getInventory" -> ((int) va[0]) < top.getSize() ? top : inv;
                                        case "getType" -> InventoryType.CHEST;
                                        case "getPlayer" -> p;
                                        default -> defaultPrimitive(vm.getReturnType());
                                    }
                            );
                            openViews.put(uuid, view);
                            yield view;
                        }
                        case "closeInventory" -> {
                            openViews.remove(uuid);
                            yield null;
                        }
                        case "getOpenInventory" -> openViews.computeIfAbsent(uuid, ignored -> {
                            Inventory defaultTop = createInventoryProxy(null, 5, null);
                            return (InventoryView) Proxy.newProxyInstance(
                                    InventoryView.class.getClassLoader(),
                                    new Class<?>[]{InventoryView.class},
                                    (vp, vm, va) -> switch (vm.getName()) {
                                        case "getTopInventory" -> defaultTop;
                                        case "getBottomInventory" -> inv;
                                        case "getType" -> InventoryType.CRAFTING;
                                        case "getPlayer" -> p;
                                        default -> defaultPrimitive(vm.getReturnType());
                                    }
                            );
                        });
                        case "teleportAsync" -> CompletableFuture.completedFuture(true);
                        case "equals" -> p == a[0];
                        case "hashCode" -> uuid.hashCode();
                        default -> defaultPrimitive(m.getReturnType());
                    }
            );
        }
    }
}
