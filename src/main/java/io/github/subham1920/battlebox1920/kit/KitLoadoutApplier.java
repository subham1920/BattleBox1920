package io.github.subham1920.battlebox1920.kit;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import io.github.subham1920.battlebox1920.item.CustomItemDefinition;
import io.github.subham1920.battlebox1920.item.CustomItemFactory;
import io.github.subham1920.battlebox1920.item.CustomItemRegistry;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Objects;

/**
 * Equips players with team-colored unbreakable leather armor, shared base loadout
 * (melee weapon, center-breaking tool, 64x team blocks), and chosen {@link KitDefinition} items.
 */
public final class KitLoadoutApplier {

    private final CustomItemRegistry itemRegistry;
    private final CustomItemFactory itemFactory;
    private final NamespacedKey lockedArmorKey;

    public KitLoadoutApplier(
            @NotNull Plugin plugin,
            @NotNull CustomItemRegistry itemRegistry,
            @NotNull CustomItemFactory itemFactory
    ) {
        this(
                new NamespacedKey(Objects.requireNonNull(plugin, "plugin"), "locked_armor"),
                itemRegistry,
                itemFactory
        );
    }

    public KitLoadoutApplier(
            @NotNull NamespacedKey lockedArmorKey,
            @NotNull CustomItemRegistry itemRegistry,
            @NotNull CustomItemFactory itemFactory
    ) {
        this.lockedArmorKey = Objects.requireNonNull(lockedArmorKey, "lockedArmorKey");
        this.itemRegistry = Objects.requireNonNull(itemRegistry, "itemRegistry");
        this.itemFactory = Objects.requireNonNull(itemFactory, "itemFactory");
    }

    public boolean isLockedArmor(@Nullable ItemStack stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) {
            return false;
        }
        Byte flag = stack.getItemMeta().getPersistentDataContainer().get(lockedArmorKey, PersistentDataType.BYTE);
        return flag != null && flag == (byte) 1;
    }

    public void applyLoadout(
            @NotNull Player player,
            @NotNull TeamColor team,
            @NotNull CenterMaterialType centerMaterial,
            @NotNull BaseLoadoutConfig baseLoadout,
            @NotNull KitDefinition kit
    ) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(team, "team");
        Objects.requireNonNull(centerMaterial, "centerMaterial");
        Objects.requireNonNull(baseLoadout, "baseLoadout");
        Objects.requireNonNull(kit, "kit");

        PlayerInventory inv = player.getInventory();
        inv.clear();
        inv.setItemInOffHand(ItemStack.empty());

        Color color = team.dustColor();
        inv.setHelmet(createLockedArmorPiece(Material.LEATHER_HELMET, color, baseLoadout.unbreakable()));
        inv.setChestplate(createLockedArmorPiece(Material.LEATHER_CHESTPLATE, color, baseLoadout.unbreakable()));
        inv.setLeggings(createLockedArmorPiece(Material.LEATHER_LEGGINGS, color, baseLoadout.unbreakable()));
        inv.setBoots(createLockedArmorPiece(Material.LEATHER_BOOTS, color, baseLoadout.unbreakable()));

        // Base loadout: melee sword ALWAYS in slot 0 (held), center tool in slot 1, 64x center blocks in off-hand
        KitItemEntry kitSwordEntry = null;
        for (KitItemEntry entry : kit.items()) {
            if (!entry.isCustomItem() && entry.material() != null && entry.material().name().endsWith("_SWORD")) {
                kitSwordEntry = entry;
                break;
            }
        }
        ItemStack meleeSword = kitSwordEntry != null
                ? createKitItemStack(kitSwordEntry, baseLoadout)
                : createVanillaItem(baseLoadout.meleeWeapon(), 1, null, Map.of(), baseLoadout.unbreakable());
        inv.setItem(0, meleeSword);
        inv.setItem(1, createCenterTool(centerMaterial, baseLoadout.toolEfficiencyLevel(), baseLoadout.unbreakable()));

        Material centerBlock = centerMaterial == CenterMaterialType.WOOL
                ? team.woolMaterial()
                : team.concreteMaterial();
        inv.setItemInOffHand(new ItemStack(centerBlock, Math.clamp(baseLoadout.centerBlocksAmount(), 1, 64)));

        // Remaining kit items go into slots 2+ (armor overrides onto equipment slots)
        for (KitItemEntry entry : kit.items()) {
            if (entry == kitSwordEntry) {
                continue;
            }
            ItemStack stack = createKitItemStack(entry, baseLoadout);
            if (stack.isEmpty()) {
                continue;
            }
            if (!equipArmorOverrideIfApplicable(inv, stack)) {
                inv.addItem(stack);
            }
        }

        inv.setHeldItemSlot(0);
        player.updateInventory();
    }

    /**
     * Builds the actual {@link ItemStack} represented by {@code entry} for loadout granting
     * and GUI item preview display.
     */
    public @NotNull ItemStack createKitItemStack(
            @NotNull KitItemEntry entry,
            @NotNull BaseLoadoutConfig baseLoadout
    ) {
        Objects.requireNonNull(entry, "entry");
        Objects.requireNonNull(baseLoadout, "baseLoadout");
        if (entry.isCustomItem()) {
            CustomItemDefinition def = itemRegistry.find(entry.customItemId()).orElse(null);
            return def != null ? itemFactory.createItem(def, entry.amount()) : ItemStack.empty();
        }
        if (entry.material() != null) {
            return createVanillaItem(
                    entry.material(),
                    entry.amount(),
                    entry.displayName(),
                    entry.enchantments(),
                    baseLoadout.unbreakable()
            );
        }
        return ItemStack.empty();
    }

    private boolean equipArmorOverrideIfApplicable(@NotNull PlayerInventory inv, @NotNull ItemStack stack) {
        String typeName = stack.getType().name();
        if (typeName.endsWith("_HELMET")) {
            inv.setHelmet(lockArmorPiece(stack));
            return true;
        }
        if (typeName.endsWith("_CHESTPLATE")) {
            inv.setChestplate(lockArmorPiece(stack));
            return true;
        }
        if (typeName.endsWith("_LEGGINGS")) {
            inv.setLeggings(lockArmorPiece(stack));
            return true;
        }
        if (typeName.endsWith("_BOOTS")) {
            inv.setBoots(lockArmorPiece(stack));
            return true;
        }
        return false;
    }

    private @NotNull ItemStack lockArmorPiece(@NotNull ItemStack piece) {
        ItemMeta meta = piece.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(lockedArmorKey, PersistentDataType.BYTE, (byte) 1);
            piece.setItemMeta(meta);
        }
        return piece;
    }

    private @NotNull ItemStack createLockedArmorPiece(
            @NotNull Material material,
            @NotNull Color color,
            boolean unbreakable
    ) {
        ItemStack piece = new ItemStack(material);
        if (piece.getItemMeta() instanceof LeatherArmorMeta meta) {
            meta.setColor(color);
            meta.setUnbreakable(unbreakable);
            meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_DYE);
            meta.getPersistentDataContainer().set(lockedArmorKey, PersistentDataType.BYTE, (byte) 1);
            piece.setItemMeta(meta);
        }
        return piece;
    }

    private static @NotNull ItemStack createCenterTool(
            @NotNull CenterMaterialType centerMaterial,
            int efficiencyLevel,
            boolean unbreakable
    ) {
        Material toolMat = centerMaterial == CenterMaterialType.WOOL ? Material.SHEARS : Material.IRON_PICKAXE;
        Map<String, Integer> enchants = efficiencyLevel > 0 ? Map.of("efficiency", efficiencyLevel) : Map.of();
        return createVanillaItem(toolMat, 1, null, enchants, unbreakable);
    }

    private static @NotNull ItemStack createVanillaItem(
            @NotNull Material material,
            int amount,
            @Nullable String displayName,
            @NotNull Map<String, Integer> enchantments,
            boolean unbreakable
    ) {
        ItemStack stack = new ItemStack(material, Math.clamp(amount, 1, 64));
        ItemMeta meta = stack.getItemMeta();
        if (displayName != null && !displayName.isBlank()) {
            meta.displayName(SetupMessages.guiText(displayName));
        }
        if (unbreakable && material.getMaxStackSize() == 1) {
            meta.setUnbreakable(true);
            meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
        }
        if (!enchantments.isEmpty()) {
            Registry<Enchantment> registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT);
            for (Map.Entry<String, Integer> entry : enchantments.entrySet()) {
                Enchantment ench = registry.get(NamespacedKey.minecraft(entry.getKey()));
                if (ench != null) {
                    meta.addEnchant(ench, entry.getValue(), true);
                }
            }
        }
        stack.setItemMeta(meta);
        return stack;
    }
}
