package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.BattleBox1920Plugin;
import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.arena.ArenaRepository;
import io.github.subham1920.battlebox1920.arena.ArenaTeamPair;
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
import io.github.subham1920.battlebox1920.item.ItemEffectExecutor;
import io.github.subham1920.battlebox1920.item.TimedOrbManager;
import io.github.subham1920.battlebox1920.kit.KitDefinition;
import io.github.subham1920.battlebox1920.kit.KitItemEntry;
import io.github.subham1920.battlebox1920.kit.KitLoadoutApplier;
import io.github.subham1920.battlebox1920.kit.KitManager;
import io.github.subham1920.battlebox1920.kit.KitRepository;
import io.github.subham1920.battlebox1920.kit.KitSelectionTracker;
import io.github.subham1920.battlebox1920.kit.KitSelectorGui;
import io.github.subham1920.battlebox1920.setup.SetupSession;
import io.github.subham1920.battlebox1920.setup.SetupSessionListener;
import io.github.subham1920.battlebox1920.setup.SetupSessionManager;
import io.github.subham1920.battlebox1920.setup.SetupToolType;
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
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemFactory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ItemType;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;
import org.bukkit.scoreboard.Team;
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
        assertTrue(output.contains("TIMED_ORB_DAMAGE_SOURCE_OK"), output);
        assertTrue(output.contains("KIT_LAYOUT_OFFHAND_OK"), output);
        assertTrue(output.contains("SETUP_BOUNDED_TEAMS_AND_GUI_OK"), output);
        assertTrue(output.contains("BLINDNESS_AND_INVISIBILITY_OK"), output);
        assertTrue(output.contains("MCC_HUNGER_REGEN_OK"), output);
        assertTrue(output.contains("CUSTOM_ITEMS_EFFECTS_OK"), output);
        assertTrue(output.contains("REJOIN_ENDED_RESTORE_OK"), output);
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
            if (regName.contains("mob_effect") || regName.contains("potioneffecttype")) {
                return new org.bukkit.potion.PotionEffectType() {
                    @Override public NamespacedKey getKey() { return key; }
                    @Override public org.bukkit.potion.PotionEffect createEffect(int duration, int amplifier) {
                        return new org.bukkit.potion.PotionEffect(this, duration, amplifier);
                    }
                    @Override public boolean isInstant() { return false; }
                    @Override public org.bukkit.potion.PotionEffectTypeCategory getCategory() {
                        return key.getKey().equals("poison") || key.getKey().equals("blindness") || key.getKey().equals("slowness")
                                ? org.bukkit.potion.PotionEffectTypeCategory.HARMFUL
                                : org.bukkit.potion.PotionEffectTypeCategory.BENEFICIAL;
                    }
                    @Override public org.bukkit.Color getColor() { return org.bukkit.Color.WHITE; }
                    @Override public double getDurationModifier() { return 1.0; }
                    @Override public int getId() { return Math.abs(key.getKey().hashCode()); }
                    @Override public String getName() { return key.getKey().toUpperCase(java.util.Locale.ROOT); }
                    @Override public Map<Attribute, org.bukkit.attribute.AttributeModifier> getEffectAttributes() { return Map.of(); }
                    @Override public double getAttributeModifierAmount(Attribute attribute, int effectAmplifier) { return 0.0; }
                    @Override @SuppressWarnings("removal") public org.bukkit.potion.PotionEffectType.Category getEffectCategory() {
                        return org.bukkit.potion.PotionEffectType.Category.BENEFICIAL;
                    }
                    @Override public String getTranslationKey() { return "effect.minecraft." + key.getKey(); }
                    @Override public String translationKey() { return "effect.minecraft." + key.getKey(); }
                    @Override public String toString() { return "StubPotionEffectType[" + key + "]"; }
                };
            }
            if (regName.contains("enchant")) {
                return null;
            }
            if (regName.contains("block")) {
                return Proxy.newProxyInstance(
                        org.bukkit.block.BlockType.class.getClassLoader(),
                        new Class<?>[]{org.bukkit.block.BlockType.class},
                        (p, m, a) -> switch (m.getName()) {
                            case "getKey", "key" -> key;
                            case "isAir" -> key.getKey().equals("air") || key.getKey().endsWith("_air");
                            case "asMaterial" -> Material.matchMaterial(key.getKey());
                            default -> defaultPrimitive(m.getReturnType());
                        }
                );
            }
            return Proxy.newProxyInstance(
                    ItemType.class.getClassLoader(),
                    new Class<?>[]{ItemType.Typed.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "getKey", "key" -> key;
                        case "createItemStack" -> {
                            Material resolved = Material.matchMaterial(key.getKey());
                            Material mat = key.getKey().equals("air")
                                    ? Material.AIR
                                    : (resolved != null ? resolved : Material.STONE);
                            int amt = (a != null && a.length == 1 && a[0] instanceof Integer i) ? i : 1;
                            yield new StubItemStack(mat, amt);
                        }
                        case "asMaterial" -> {
                            Material resolved = Material.matchMaterial(key.getKey());
                            yield resolved != null ? resolved : Material.STONE;
                        }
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
        private int amount;
        private ItemMeta meta;

        StubItemStack(Material type) {
            this(type, 1);
        }

        StubItemStack(Material type, int amount) {
            this.type = type;
            this.amount = amount;
            Map<NamespacedKey, Object> pdcValues = new HashMap<>();
            PersistentDataContainer pdc = (PersistentDataContainer) Proxy.newProxyInstance(
                    PersistentDataContainer.class.getClassLoader(),
                    new Class<?>[]{PersistentDataContainer.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "set" -> {
                            pdcValues.put((NamespacedKey) a[0], a[2]);
                            yield null;
                        }
                        case "get" -> pdcValues.get(a[0]);
                        case "has" -> pdcValues.containsKey(a[0]);
                        case "remove" -> {
                            pdcValues.remove(a[0]);
                            yield null;
                        }
                        default -> defaultPrimitive(m.getReturnType());
                    }
            );
            Class<?> metaIface = type.name().startsWith("LEATHER_")
                    ? LeatherArmorMeta.class
                    : SkullMeta.class;
            this.meta = (ItemMeta) Proxy.newProxyInstance(
                    metaIface.getClassLoader(),
                    new Class<?>[]{metaIface},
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
        @Override public ItemStack clone() { return new StubItemStack(type, amount); }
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
            Map<UUID, Map<UUID, Map<EquipmentSlot, ItemStack>>> equipmentSent = new HashMap<>();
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
                    (p, m, a) -> {
                        if (m.getName().equals("createEmptyStack")) {
                            return new StubItemStack(Material.AIR, 0);
                        }
                        if (m.getName().equals("createDamageSourceBuilder")) {
                            DamageType dt = (DamageType) a[0];
                            Entity[] causing = new Entity[1];
                            Entity[] direct = new Entity[1];
                            return Proxy.newProxyInstance(
                                    DamageSource.Builder.class.getClassLoader(),
                                    new Class<?>[]{DamageSource.Builder.class},
                                    (bp, bm, ba) -> switch (bm.getName()) {
                                        case "withCausingEntity" -> { causing[0] = (Entity) ba[0]; yield bp; }
                                        case "withDirectEntity" -> { direct[0] = (Entity) ba[0]; yield bp; }
                                        case "build" -> {
                                            if (causing[0] != null && direct[0] == null) {
                                                throw new IllegalArgumentException("Direct entity must be set if causing entity is set");
                                            }
                                            yield Proxy.newProxyInstance(
                                                    DamageSource.class.getClassLoader(),
                                                    new Class<?>[]{DamageSource.class},
                                                    (dsp, dsm, dsa) -> switch (dsm.getName()) {
                                                        case "getDamageType" -> dt;
                                                        case "getCausingEntity" -> causing[0];
                                                        case "getDirectEntity" -> direct[0];
                                                        case "isIndirect" -> causing[0] != null && direct[0] != causing[0];
                                                        default -> defaultPrimitive(dsm.getReturnType());
                                                    }
                                            );
                                        }
                                        default -> bp;
                                    }
                            );
                        }
                        return null;
                    }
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
                    (p, m, a) -> switch (m.getName()) {
                        case "getBlockData" -> airData;
                        case "getType" -> Material.STONE;
                        default -> defaultPrimitive(m.getReturnType());
                    }
            );
            World world = (World) Proxy.newProxyInstance(
                    World.class.getClassLoader(),
                    new Class<?>[]{World.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "getName" -> "world";
                        case "getBlockAt" -> dummyBlock;
                        case "isChunkLoaded" -> false;
                        case "getNearbyEntities" -> {
                            Location center = (Location) a[0];
                            double rx = (double) a[1];
                            double ry = (double) a[2];
                            double rz = (double) a[3];
                            List<Entity> matched = new ArrayList<>();
                            for (Player pl : players.values()) {
                                Location l = pl.getLocation();
                                if (Math.abs(l.getX() - center.getX()) <= rx
                                        && Math.abs(l.getY() - center.getY()) <= ry
                                        && Math.abs(l.getZ() - center.getZ()) <= rz) {
                                    matched.add(pl);
                                }
                            }
                            yield matched;
                        }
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

            // 7. TimedOrb DamageSource directEntity invariant check
            DamageSource directFallbackSource = ItemEffectExecutor.buildMagicDamageSource(null, hudPlayer);
            if (directFallbackSource.getDirectEntity() != hudPlayer || directFallbackSource.getCausingEntity() != hudPlayer) {
                throw new AssertionError("Expected causer to populate directEntity when direct source is null");
            }
            DamageSource markerSource = ItemEffectExecutor.buildMagicDamageSource(a1Viewer, hudPlayer);
            if (markerSource.getDirectEntity() != a1Viewer || markerSource.getCausingEntity() != hudPlayer || !markerSource.isIndirect()) {
                throw new AssertionError("Expected distinct marker directEntity and player causingEntity");
            }
            DamageSource nullBothSource = ItemEffectExecutor.buildMagicDamageSource(null, null);
            if (nullBothSource.getDirectEntity() != null || nullBothSource.getCausingEntity() != null) {
                throw new AssertionError("Expected null direct and causing entities when both missing");
            }
            System.out.println("TIMED_ORB_DAMAGE_SOURCE_OK");

            // 8. Kit loadout slot ordering: sword ALWAYS slot 0 + held, pickaxe/shears slot 1, concrete/wool OFF_HAND
            KitDefinition customSwordKit = new KitDefinition(
                    "duelist", "Duelist", "Test sword override kit", Material.IRON_SWORD,
                    List.of(new KitItemEntry(Material.IRON_SWORD, null, 1, null, Map.of()))
            );
            applier.applyLoadout(hudPlayer, TeamColor.RED, CenterMaterialType.CONCRETE, kitManager.baseLoadout(), customSwordKit);
            if (hudPlayer.getInventory().getHeldItemSlot() != 0
                    || hudPlayer.getInventory().getItem(0).getType() != Material.IRON_SWORD
                    || hudPlayer.getInventory().getItem(1).getType() != Material.IRON_PICKAXE
                    || hudPlayer.getInventory().getItemInOffHand().getType() != Material.RED_CONCRETE
                    || hudPlayer.getInventory().getItemInOffHand().getAmount() != 64) {
                throw new AssertionError("Expected overriding kit sword in slot 0 (held), pickaxe in slot 1, 64x RED_CONCRETE in offhand");
            }
            KitDefinition defaultTank = kitManager.findKit("tank").orElseThrow();
            applier.applyLoadout(hudPlayer, TeamColor.BLUE, CenterMaterialType.WOOL, kitManager.baseLoadout(), defaultTank);
            if (hudPlayer.getInventory().getHeldItemSlot() != 0
                    || hudPlayer.getInventory().getItem(0).getType() != Material.STONE_SWORD
                    || hudPlayer.getInventory().getItem(1).getType() != Material.SHEARS
                    || hudPlayer.getInventory().getItemInOffHand().getType() != Material.BLUE_WOOL
                    || hudPlayer.getInventory().getChestplate().getType() != Material.IRON_CHESTPLATE) {
                throw new AssertionError("Expected Tank kit STONE_SWORD in slot 0, SHEARS in slot 1, BLUE_WOOL in offhand, IRON_CHESTPLATE equipped");
            }
            System.out.println("KIT_LAYOUT_OFFHAND_OK");

            // 9. ArenaChecklistGui rounds / minPlayers / mode&teams controls + bounded SetupSessionListener team cycling
            ArenaDefinition twoTeamArena = createWorldArena("red_blue_map", CenterMaterialType.CONCRETE, 60, world);
            arenaManager.save(twoTeamArena);
            SetupSessionManager setupMgr = new SetupSessionManager(plugin, arenaManager, scheduler, () -> cfg);
            ArenaChecklistGui.open(hudPlayer, twoTeamArena, arenaManager, setupMgr, scheduler, () -> cfg);
            InventoryView checklistView = openViews.get(hudId);
            Inventory checklistInv = checklistView.getTopInventory();
            if (checklistInv.getItem(38) == null || checklistInv.getItem(40) == null || checklistInv.getItem(42) == null) {
                throw new AssertionError("Expected Rounds (38), Min Players (40), and Mode & Teams (42) buttons in ArenaChecklistGui");
            }
            ArenaChecklistGui checklistGui = (ArenaChecklistGui) checklistInv.getHolder();
            // +1 round -> 2 rounds (standalone defaults to 1)
            checklistGui.handleClick(new InventoryClickEvent(checklistView, InventoryType.SlotType.CONTAINER, 38, ClickType.LEFT, InventoryAction.PICKUP_ALL), hudPlayer);
            // +1 min player -> 3 minPlayers (default 2)
            checklistView = openViews.get(hudId);
            ((ArenaChecklistGui) checklistView.getTopInventory().getHolder()).handleClick(
                    new InventoryClickEvent(checklistView, InventoryType.SlotType.CONTAINER, 40, ClickType.LEFT, InventoryAction.PICKUP_ALL), hudPlayer
            );
            ArenaDefinition updatedSettingsArena = arenaManager.find("red_blue_map").orElseThrow();
            if (updatedSettingsArena.rounds() != 2 || updatedSettingsArena.minPlayers() != 3) {
                throw new AssertionError("Expected Checklist GUI edits to save rounds=2, minPlayers=3; got " + updatedSettingsArena.rounds() + ", " + updatedSettingsArena.minPlayers());
            }
            // Cycle mode/team pair from RED_VS_BLUE -> LIME_VS_YELLOW
            checklistView = openViews.get(hudId);
            ((ArenaChecklistGui) checklistView.getTopInventory().getHolder()).handleClick(
                    new InventoryClickEvent(checklistView, InventoryType.SlotType.CONTAINER, 42, ClickType.LEFT, InventoryAction.PICKUP_ALL), hudPlayer
            );
            ArenaDefinition switchedPairArena = arenaManager.find("red_blue_map").orElseThrow();
            if (switchedPairArena.gameMode() != GameModeType.STANDALONE_4V4 || switchedPairArena.teamPair() != ArenaTeamPair.LIME_VS_YELLOW) {
                throw new AssertionError("Expected Team Pair button click to switch RED_VS_BLUE -> LIME_VS_YELLOW");
            }

            // Verify SetupSessionListener Shift+Right-Click cycles ONLY RED <-> BLUE on RED_VS_BLUE arena
            ArenaDefinition redBlueOnly = createWorldArena("rb_cycle", CenterMaterialType.CONCRETE, 60, world);
            setupMgr.enterSetup(hudPlayer, redBlueOnly);
            SetupSession rbSession = setupMgr.activeSession(hudPlayer).orElseThrow();
            SetupSessionListener setupListener = new SetupSessionListener(setupMgr);
            final boolean[] sneaking = {true};
            Player sneakingHud = (Player) Proxy.newProxyInstance(
                    Player.class.getClassLoader(),
                    new Class<?>[]{Player.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "getUniqueId" -> hudId;
                        case "isSneaking" -> sneaking[0];
                        case "getInventory" -> hudPlayer.getInventory();
                        case "getLocation" -> hudPlayer.getLocation();
                        case "getWorld" -> world;
                        default -> defaultPrimitive(m.getReturnType());
                    }
            );
            ItemStack wandItem = hudPlayer.getInventory().getItem(SetupToolType.TEAM_SPAWN_TOOL.slot());
            setupListener.onPlayerInteract(new PlayerInteractEvent(sneakingHud, Action.RIGHT_CLICK_AIR, wandItem, null, org.bukkit.block.BlockFace.SELF, EquipmentSlot.HAND));
            if (rbSession.activeTeam() != TeamColor.BLUE) {
                throw new AssertionError("Expected Shift+Right-Click 1 to cycle RED -> BLUE, got " + rbSession.activeTeam());
            }
            wandItem = hudPlayer.getInventory().getItem(SetupToolType.TEAM_SPAWN_TOOL.slot());
            setupListener.onPlayerInteract(new PlayerInteractEvent(sneakingHud, Action.RIGHT_CLICK_AIR, wandItem, null, org.bukkit.block.BlockFace.SELF, EquipmentSlot.HAND));
            if (rbSession.activeTeam() != TeamColor.RED) {
                throw new AssertionError("Expected Shift+Right-Click 2 in Red-vs-Blue mode to wrap back to RED, not Lime/Yellow! Got " + rbSession.activeTeam());
            }
            setupMgr.exitSetup(hudPlayer, false);
            System.out.println("SETUP_BOUNDED_TEAMS_AND_GUI_OK");

            // 10. Blindness nametag option sync + Invisibility armor packet hide/restore
            Scoreboard blindBoard = newScoreboardProxy();
            Team redTeam = blindBoard.registerNewTeam("01_red");
            Team specTeam = blindBoard.registerNewTeam("99_spec");
            MatchTabManager.applyNametagVisibility(blindBoard, true);
            if (redTeam.getOption(Team.Option.NAME_TAG_VISIBILITY) != Team.OptionStatus.NEVER
                    || specTeam.getOption(Team.Option.NAME_TAG_VISIBILITY) != Team.OptionStatus.NEVER) {
                throw new AssertionError("Expected blinded viewer scoreboard teams to hide all nametags");
            }
            MatchTabManager.applyNametagVisibility(blindBoard, false);
            if (redTeam.getOption(Team.Option.NAME_TAG_VISIBILITY) != Team.OptionStatus.ALWAYS
                    || specTeam.getOption(Team.Option.NAME_TAG_VISIBILITY) != Team.OptionStatus.NEVER) {
                throw new AssertionError("Expected clearing blindness to restore non-spectator nametags");
            }

            Player armorTarget = newPlayerProxy(UUID.randomUUID(), "InvisGuy", world, playerBoards, mainBoard, openViews,
                    tabResetCalls, entityScheduleCalls, deferEntityTasks, deferredEntityTasks, pluginEnabled, equipmentSent);
            Player armorViewer = newPlayerProxy(UUID.randomUUID(), "ViewerGuy", world, playerBoards, mainBoard, openViews,
                    tabResetCalls, entityScheduleCalls, deferEntityTasks, deferredEntityTasks, pluginEnabled, equipmentSent);
            players.put(armorTarget.getUniqueId(), armorTarget);
            players.put(armorViewer.getUniqueId(), armorViewer);
            armorTarget.getInventory().setChestplate(new StubItemStack(Material.IRON_CHESTPLATE, 1));
            armorTarget.getInventory().setHelmet(new StubItemStack(Material.LEATHER_HELMET, 1));
            ArmorVisibilityManager armorMgr = new ArmorVisibilityManager(plugin, scheduler);
            armorMgr.hideArmor(armorTarget);
            Map<EquipmentSlot, ItemStack> hiddenSent = equipmentSent.getOrDefault(armorViewer.getUniqueId(), Map.of()).get(armorTarget.getUniqueId());
            if (!armorMgr.isArmorHidden(armorTarget.getUniqueId())
                    || hiddenSent == null
                    || !hiddenSent.get(EquipmentSlot.CHEST).isEmpty()
                    || !hiddenSent.get(EquipmentSlot.HEAD).isEmpty()) {
                throw new AssertionError("Expected ArmorVisibilityManager.hideArmor to send AIR equipment packets to viewers");
            }
            armorMgr.restoreArmor(armorTarget);
            Map<EquipmentSlot, ItemStack> restoredSent = equipmentSent.getOrDefault(armorViewer.getUniqueId(), Map.of()).get(armorTarget.getUniqueId());
            if (armorMgr.isArmorHidden(armorTarget.getUniqueId())
                    || restoredSent == null
                    || restoredSent.get(EquipmentSlot.CHEST).getType() != Material.IRON_CHESTPLATE
                    || restoredSent.get(EquipmentSlot.HEAD).getType() != Material.LEATHER_HELMET) {
                throw new AssertionError("Expected ArmorVisibilityManager.restoreArmor to send real armor back to viewers");
            }
            System.out.println("BLINDNESS_AND_INVISIBILITY_OK");

            // 11. MCC hunger & natural regen rule check (allowing Golden Apple EATING regain!)
            if (!MatchListener.shouldCancelNaturalRegen(EntityRegainHealthEvent.RegainReason.SATIATED, false)
                    || !MatchListener.shouldCancelNaturalRegen(EntityRegainHealthEvent.RegainReason.REGEN, false)
                    || MatchListener.shouldCancelNaturalRegen(EntityRegainHealthEvent.RegainReason.EATING, false)
                    || MatchListener.shouldCancelNaturalRegen(EntityRegainHealthEvent.RegainReason.MAGIC_REGEN, false)
                    || MatchListener.shouldCancelNaturalRegen(EntityRegainHealthEvent.RegainReason.SATIATED, true)) {
                throw new AssertionError("Expected MCC hunger rule to cancel SATIATED/REGEN when naturalRegeneration=false while allowing EATING and MAGIC_REGEN");
            }
            System.out.println("MCC_HUNGER_REGEN_OK");

            // 12. MCCI custom items: distinct materials, TNT_BOMB knockback + damage, Hovering, Poison, Absorption
            CustomItemRegistry probeRegistry = new CustomItemRegistry();
            CustomItemFactory probeFactory = new CustomItemFactory(probeRegistry);
            ItemStack tntStack = probeFactory.createItem(probeRegistry.find("TNT_BOMB").orElseThrow(), 2);
            ItemStack hoverStack = probeFactory.createItem(probeRegistry.find("ORB_HOVERING").orElseThrow(), 2);
            ItemStack poisonStack = probeFactory.createItem(probeRegistry.find("TIMED_ORB_POISON").orElseThrow(), 1);
            ItemStack absorbStack = probeFactory.createItem(probeRegistry.find("SPARK_ABSORPTION").orElseThrow(), 1);
            if (tntStack.getType() != Material.TNT
                    || hoverStack.getType() != Material.WIND_CHARGE
                    || poisonStack.getType() != Material.SLIME_BALL
                    || absorbStack.getType() != Material.HONEYCOMB) {
                throw new AssertionError("Expected distinct vanilla Materials for MCCI custom items");
            }
            UUID shooterId = hudPlayer.getUniqueId();
            UUID victimId = armorTarget.getUniqueId();
            UUID allyId = armorViewer.getUniqueId();
            hudPlayer.teleportAsync(new Location(world, 100.0, 65.0, 0.0));
            armorViewer.teleportAsync(new Location(world, 100.5, 65.0, 0.0));
            armorTarget.teleportAsync(new Location(world, 102.0, 65.0, 0.0));
            io.github.subham1920.battlebox1920.item.CombatContext testCombat = new io.github.subham1920.battlebox1920.item.CombatContext() {
                @Override
                public boolean areTeammates(UUID first, UUID second) {
                    return first.equals(second)
                            || (first.equals(shooterId) && second.equals(allyId))
                            || (first.equals(allyId) && second.equals(shooterId));
                }

                @Override
                public String activeArenaId(Location location) {
                    return "probe_arena";
                }
            };
            int tntHits = ItemEffectExecutor.triggerAreaOfEffect(
                    probeRegistry.find("TNT_BOMB").orElseThrow(),
                    new Location(world, 100.0, 65.0, 0.0),
                    shooterId,
                    hudPlayer,
                    testCombat
            );
            if (tntHits != 1
                    || armorTarget.getLastDamage() != 7.0
                    || hudPlayer.getLastDamage() != 0.0
                    || armorViewer.getLastDamage() != 0.0
                    || armorTarget.getVelocity().getX() <= 0.8
                    || armorTarget.getVelocity().getY() < 0.4) {
                throw new AssertionError("Expected TNT_BOMB to hit only enemy with 7.0 damage and outward knockback: hits="
                        + tntHits + " dmg=" + armorTarget.getLastDamage() + " vel=" + armorTarget.getVelocity());
            }
            ItemEffectExecutor.triggerAreaOfEffect(
                    probeRegistry.find("ORB_HOVERING").orElseThrow(),
                    new Location(world, 100.5, 65.0, 0.0),
                    shooterId,
                    hudPlayer,
                    testCombat
            );
            ItemEffectExecutor.triggerAreaOfEffect(
                    probeRegistry.find("TIMED_ORB_POISON").orElseThrow(),
                    new Location(world, 100.5, 65.0, 0.0),
                    shooterId,
                    hudPlayer,
                    testCombat
            );
            ItemEffectExecutor.applySingleTarget(
                    probeRegistry.find("SPARK_ABSORPTION").orElseThrow(),
                    hudPlayer,
                    shooterId,
                    hudPlayer,
                    testCombat
            );
            boolean targetHasLevitation = armorTarget.getActivePotionEffects().stream()
                    .anyMatch(e -> e.getType().getKey().getKey().equals("levitation") && e.getAmplifier() == 1);
            boolean targetHasPoison = armorTarget.getActivePotionEffects().stream()
                    .anyMatch(e -> e.getType().getKey().getKey().equals("poison") && e.getAmplifier() == 1);
            boolean shooterHasAbsorption = hudPlayer.getActivePotionEffects().stream()
                    .anyMatch(e -> e.getType().getKey().getKey().equals("absorption"));
            if (!targetHasLevitation || !targetHasPoison || !shooterHasAbsorption) {
                throw new AssertionError("Expected ORB_HOVERING, TIMED_ORB_POISON, and SPARK_ABSORPTION to apply real potion effects");
            }
            System.out.println("CUSTOM_ITEMS_EFFECTS_OK");

            // 13. Rejoin race check: auto-rejoin scheduled right before final round ends must restore pre-match inventory
            ArenaDefinition rejoinArena = createWorldArena("rejoin_guard", CenterMaterialType.CONCRETE, 60, world);
            arenaManager.save(rejoinArena);
            UUID rjRedId = UUID.randomUUID();
            UUID rjBlueId = UUID.randomUUID();
            Player rjRed = newPlayerProxy(rjRedId, "RejoinRed", world, playerBoards, mainBoard, openViews,
                    tabResetCalls, entityScheduleCalls, deferEntityTasks, deferredEntityTasks, pluginEnabled);
            Player rjBlue = newPlayerProxy(rjBlueId, "RejoinBlue", world, playerBoards, mainBoard, openViews,
                    tabResetCalls, entityScheduleCalls, deferEntityTasks, deferredEntityTasks, pluginEnabled);
            rjBlue.getInventory().setItem(0, new StubItemStack(Material.DIAMOND_SWORD, 1));
            players.put(rjRedId, rjRed);
            players.put(rjBlueId, rjBlue);

            matchManager.joinArena(rjRed, "rejoin_guard");
            matchManager.joinArena(rjBlue, "rejoin_guard");
            BattleBoxMatch rjMatch = matchManager.matchForArena("rejoin_guard").orElseThrow();
            rjMatch.selectLobbyTeam(rjRedId, TeamColor.RED);
            rjMatch.selectLobbyTeam(rjBlueId, TeamColor.BLUE);
            rjMatch.forceStart();
            for (int i = 0; i < 16; i++) rjMatch.tickSecond();
            if (rjBlue.getInventory().getItem(0).getType() != Material.STONE_SWORD) {
                throw new AssertionError("Expected active match kit STONE_SWORD in slot 0 before disconnect");
            }

            // Player disconnects with Battle Box kit; auto-rejoin login task is scheduled right before match ends
            matchManager.handleQuit(rjBlue);
            deferredEntityTasks.clear();
            deferEntityTasks.set(true);
            matchManager.handleJoin(rjBlue);
            // Final round (1 of 1) ends while the auto-rejoin delayed task is still pending
            MatchPlayerState rjRedState = rjMatch.playerState(rjRedId).orElseThrow();
            for (int cx = -1; cx <= 1; cx++) {
                for (int cz = -1; cz <= 1; cz++) {
                    rjMatch.onCenterBlockPlaced(new BlockPos(cx, 64, cz), rjRedState);
                }
            }
            deferEntityTasks.set(false);
            for (Runnable r : List.copyOf(deferredEntityTasks)) {
                r.run();
            }
            deferredEntityTasks.clear();

            if (matchManager.isInMatch(rjBlueId)
                    || matchManager.hasRejoinSession(rjBlueId)
                    || rjBlue.getInventory().getItem(0) == null
                    || rjBlue.getInventory().getItem(0).getType() != Material.DIAMOND_SWORD) {
                throw new AssertionError("Expected rejected post-end auto-rejoin to clear Battle Box kit and restore DIAMOND_SWORD; slot0="
                        + (rjBlue.getInventory().getItem(0) != null ? rjBlue.getInventory().getItem(0).getType() : "null"));
            }
            System.out.println("REJOIN_ENDED_RESTORE_OK");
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
                            Map<Team.Option, Team.OptionStatus> options = new EnumMap<>(Team.Option.class);
                            org.bukkit.scoreboard.Team team = (org.bukkit.scoreboard.Team) Proxy.newProxyInstance(
                                    org.bukkit.scoreboard.Team.class.getClassLoader(),
                                    new Class<?>[]{org.bukkit.scoreboard.Team.class},
                                    (tp, tm, ta) -> switch (tm.getName()) {
                                        case "hasEntry" -> entries.contains(ta[0]);
                                        case "addEntry" -> { entries.add((String) ta[0]); yield null; }
                                        case "removeEntry" -> entries.remove(ta[0]);
                                        case "setOption" -> {
                                            options.put((Team.Option) ta[0], (Team.OptionStatus) ta[1]);
                                            yield null;
                                        }
                                        case "getOption" -> options.getOrDefault((Team.Option) ta[0], Team.OptionStatus.ALWAYS);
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
            return newPlayerProxy(uuid, name, world, playerBoards, mainBoard, openViews,
                    tabResetCalls, runForEntityCount, deferEntityTasks, deferredEntityTasks, pluginEnabled, null);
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
                AtomicBoolean pluginEnabled,
                Map<UUID, Map<UUID, Map<EquipmentSlot, ItemStack>>> equipmentSent
        ) {
            playerBoards.put(uuid, mainBoard);
            java.util.concurrent.atomic.AtomicReference<Location> playerLoc = new java.util.concurrent.atomic.AtomicReference<>(new Location(world, 0, 65, 0));
            org.bukkit.util.Vector[] velocity = new org.bukkit.util.Vector[]{new org.bukkit.util.Vector(0, 0, 0)};
            double[] lastDamage = new double[]{0.0};
            List<org.bukkit.potion.PotionEffect> activeEffects = new ArrayList<>();
            ItemStack[] storage = new ItemStack[36];
            ItemStack[] armor = new ItemStack[4];
            ItemStack[] offhand = new ItemStack[]{new StubItemStack(Material.AIR)};
            int[] heldSlot = new int[]{0};
            PlayerInventory inv = (PlayerInventory) Proxy.newProxyInstance(
                    PlayerInventory.class.getClassLoader(),
                    new Class<?>[]{PlayerInventory.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "clear" -> {
                            Arrays.fill(storage, null);
                            Arrays.fill(armor, null);
                            offhand[0] = new StubItemStack(Material.AIR);
                            yield null;
                        }
                        case "getStorageContents" -> storage;
                        case "setStorageContents" -> {
                            ItemStack[] incoming = (ItemStack[]) a[0];
                            Arrays.fill(storage, null);
                            for (int i = 0; i < Math.min(storage.length, incoming.length); i++) {
                                storage[i] = incoming[i];
                            }
                            yield null;
                        }
                        case "getArmorContents" -> armor;
                        case "setArmorContents" -> {
                            ItemStack[] incoming = (ItemStack[]) a[0];
                            Arrays.fill(armor, null);
                            for (int i = 0; i < Math.min(armor.length, incoming.length); i++) {
                                armor[i] = incoming[i];
                            }
                            yield null;
                        }
                        case "setHelmet" -> { armor[3] = (ItemStack) a[0]; yield null; }
                        case "getHelmet" -> armor[3];
                        case "setChestplate" -> { armor[2] = (ItemStack) a[0]; yield null; }
                        case "getChestplate" -> armor[2];
                        case "setLeggings" -> { armor[1] = (ItemStack) a[0]; yield null; }
                        case "getLeggings" -> armor[1];
                        case "setBoots" -> { armor[0] = (ItemStack) a[0]; yield null; }
                        case "getBoots" -> armor[0];
                        case "setItem" -> {
                            int slot = (int) a[0];
                            if (slot >= 0 && slot < storage.length) {
                                storage[slot] = (ItemStack) a[1];
                            }
                            yield null;
                        }
                        case "getItem" -> {
                            int slot = (int) a[0];
                            yield (slot >= 0 && slot < storage.length) ? storage[slot] : null;
                        }
                        case "addItem" -> {
                            ItemStack[] items = (ItemStack[]) a[0];
                            for (ItemStack item : items) {
                                for (int s = 0; s < storage.length; s++) {
                                    if (storage[s] == null || storage[s].isEmpty()) {
                                        storage[s] = item;
                                        break;
                                    }
                                }
                            }
                            yield new HashMap<>();
                        }
                        case "setItemInOffHand" -> {
                            offhand[0] = a[0] != null ? (ItemStack) a[0] : new StubItemStack(Material.AIR);
                            yield null;
                        }
                        case "getItemInOffHand" -> offhand[0];
                        case "setHeldItemSlot" -> { heldSlot[0] = (int) a[0]; yield null; }
                        case "getHeldItemSlot" -> heldSlot[0];
                        default -> defaultPrimitive(m.getReturnType());
                    }
            );
            EntityScheduler sched = (EntityScheduler) Proxy.newProxyInstance(
                    EntityScheduler.class.getClassLoader(),
                    new Class<?>[]{EntityScheduler.class},
                    (p, m, a) -> {
                        if (m.getName().equals("run") || m.getName().equals("runDelayed")) {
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
                        case "getLocation" -> playerLoc.get();
                        case "getVelocity" -> velocity[0].clone();
                        case "setVelocity" -> {
                            velocity[0] = ((org.bukkit.util.Vector) a[0]).clone();
                            yield null;
                        }
                        case "damage" -> {
                            if (a != null && a.length >= 1 && a[0] instanceof Double d) {
                                lastDamage[0] = d;
                            }
                            yield null;
                        }
                        case "getLastDamage" -> lastDamage[0];
                        case "addPotionEffect" -> {
                            if (a != null && a.length >= 1 && a[0] instanceof org.bukkit.potion.PotionEffect pe) {
                                activeEffects.add(pe);
                            }
                            yield true;
                        }
                        case "getActivePotionEffects" -> List.copyOf(activeEffects);
                        case "getInventory" -> inv;
                        case "getGameMode" -> GameMode.SURVIVAL;
                        case "getAllowFlight", "isFlying" -> false;
                        case "getHealth" -> 20.0;
                        case "getFoodLevel" -> 20;
                        case "getSaturation", "getExp", "getFallDistance" -> 0.0f;
                        case "getLevel", "getFireTicks" -> 0;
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
                        case "sendEquipmentChange" -> {
                            if (equipmentSent != null && a != null && a.length == 2 && a[0] instanceof org.bukkit.entity.LivingEntity target) {
                                @SuppressWarnings("unchecked")
                                Map<EquipmentSlot, ItemStack> items = (Map<EquipmentSlot, ItemStack>) a[1];
                                equipmentSent
                                        .computeIfAbsent(uuid, ignored -> new HashMap<>())
                                        .put(target.getUniqueId(), new HashMap<>(items));
                            }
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
                        case "teleportAsync" -> {
                            if (a != null && a.length >= 1 && a[0] instanceof Location l) {
                                playerLoc.set(l.clone());
                            }
                            yield CompletableFuture.completedFuture(true);
                        }
                        case "equals" -> p == a[0];
                        case "hashCode" -> uuid.hashCode();
                        default -> defaultPrimitive(m.getReturnType());
                    }
            );
        }
    }
}
