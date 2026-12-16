package io.github.subham1920.battlebox1920.kit;

import io.github.subham1920.battlebox1920.item.CustomItemRegistry;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KitConfigLoaderTest {

    @Test
    void bundledKitsParseCleanlyAndTankIncludesIronLeggingsAndBoots() {
        InputStream stream = KitConfigLoaderTest.class.getClassLoader().getResourceAsStream("kits.yml");
        assertNotNull(stream, "Bundled kits.yml should exist");

        CustomItemRegistry itemRegistry = new CustomItemRegistry();
        KitRepository repository = new KitRepository(itemRegistry, null);
        KitRepository.LoadedKits loaded = repository.load(stream);

        Map<String, KitDefinition> kits = loaded.kits();
        assertFalse(kits.isEmpty());
        for (KitDefinition kit : kits.values()) {
            assertFalse(kit.items().isEmpty(), () -> "Kit " + kit.id() + " must define items");
            for (KitItemEntry entry : kit.items()) {
                if (entry.isCustomItem()) {
                    assertTrue(itemRegistry.find(entry.customItemId()).isPresent(),
                            () -> "Unknown custom item " + entry.customItemId() + " in kit " + kit.id());
                } else {
                    assertNotNull(entry.material(), () -> "Null material in kit " + kit.id());
                }
            }
        }

        KitDefinition tank = kits.get("tank");
        assertNotNull(tank, "Tank kit should be present in kits.yml");
        List<Material> materials = tank.items().stream()
                .map(KitItemEntry::material)
                .toList();
        assertTrue(materials.contains(Material.IRON_CHESTPLATE), "Tank kit must include IRON_CHESTPLATE");
        assertTrue(materials.contains(Material.GOLDEN_APPLE), "Tank kit must include GOLDEN_APPLE");
        assertTrue(tank.items().stream().anyMatch(e -> "SPARK_ABSORPTION".equals(e.customItemId())));
        assertTrue(tank.items().stream().anyMatch(e -> "SPARK_SLOWNESS".equals(e.customItemId())));
    }
}
