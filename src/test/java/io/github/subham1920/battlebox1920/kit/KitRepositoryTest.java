package io.github.subham1920.battlebox1920.kit;

import io.github.subham1920.battlebox1920.item.CustomItemRegistry;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KitRepositoryTest {

    @Test
    void bundledKitsYmlLoadsAllFiveDefaultKitsAndBaseLoadout() {
        InputStream stream = KitRepositoryTest.class.getClassLoader().getResourceAsStream("kits.yml");
        assertNotNull(stream, "Bundled kits.yml should be on test classpath");

        CustomItemRegistry itemRegistry = new CustomItemRegistry();
        KitRepository repository = new KitRepository(itemRegistry, null);
        KitRepository.LoadedKits loaded = repository.load(stream);

        BaseLoadoutConfig base = loaded.baseLoadout();
        assertEquals(Material.STONE_SWORD, base.meleeWeapon());
        assertEquals(64, base.centerBlocksAmount());
        assertEquals(2, base.toolEfficiencyLevel());
        assertTrue(base.unbreakable());

        Map<String, KitDefinition> kits = loaded.kits();
        assertEquals(5, kits.size());

        // 1. Healer
        KitDefinition healer = kits.get("healer");
        assertNotNull(healer);
        assertEquals(4, healer.items().size());
        assertEquals(Material.WOODEN_AXE, healer.items().get(0).material());
        assertEquals(1, healer.items().get(0).enchantments().get("knockback"));
        assertEquals("ORB_REGEN", healer.items().get(1).customItemId());
        assertEquals(2, healer.items().get(1).amount());
        assertEquals("SPARK_INVISIBILITY", healer.items().get(2).customItemId());
        assertEquals("ORB_CLEANSING", healer.items().get(3).customItemId());

        // 2. Sharpshooter
        KitDefinition sharpshooter = kits.get("sharpshooter");
        assertNotNull(sharpshooter);
        assertEquals(Material.CROSSBOW, sharpshooter.items().get(0).material());
        assertEquals(1, sharpshooter.items().get(0).enchantments().get("quick_charge"));
        assertEquals(12, sharpshooter.items().get(1).amount());
        assertEquals("ORB_HOVERING", sharpshooter.items().get(2).customItemId());
        assertEquals("SPARK_REGEN", sharpshooter.items().get(3).customItemId());

        // 3. Gadgeteer
        KitDefinition gadgeteer = kits.get("gadgeteer");
        assertNotNull(gadgeteer);
        assertEquals(Material.BOW, gadgeteer.items().get(0).material());
        assertEquals(4, gadgeteer.items().get(2).amount());
        assertEquals(Material.COBWEB, gadgeteer.items().get(2).material());
        assertEquals("TIMED_ORB_HARMING", gadgeteer.items().get(3).customItemId());
        assertEquals("QUICK_TIMED_ORB_BLINDNESS", gadgeteer.items().get(4).customItemId());

        // 4. Flanker
        KitDefinition flanker = kits.get("flanker");
        assertNotNull(flanker);
        assertEquals(3, flanker.items().get(2).amount());
        assertEquals("SPARK_SPEED", flanker.items().get(2).customItemId());
        assertEquals("SPARK_INVISIBILITY", flanker.items().get(3).customItemId());
        assertEquals("TIMED_ORB_HARMING", flanker.items().get(4).customItemId());

        // 5. Scrapper
        KitDefinition scrapper = kits.get("scrapper");
        assertNotNull(scrapper);
        assertEquals(Material.CROSSBOW, scrapper.items().get(0).material());
        assertEquals(1, scrapper.items().get(0).enchantments().get("multishot"));
        assertEquals("SPARK_REGEN", scrapper.items().get(2).customItemId());
        assertEquals("QUICK_TIMED_ORB_BLINDNESS", scrapper.items().get(3).customItemId());
    }
}
