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
    void bundledKitsYmlLoadsAllSixDefaultKitsAndBaseLoadout() {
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
        assertEquals(6, kits.size());

        // 1. Tank
        KitDefinition tank = kits.get("tank");
        assertNotNull(tank);
        assertEquals(Material.IRON_CHESTPLATE, tank.items().get(0).material());
        assertEquals(Material.GOLDEN_APPLE, tank.items().get(1).material());
        assertEquals("SPARK_ABSORPTION", tank.items().get(2).customItemId());
        assertEquals("SPARK_SLOWNESS", tank.items().get(3).customItemId());

        // 2. Sharpshooter
        KitDefinition sharpshooter = kits.get("sharpshooter");
        assertNotNull(sharpshooter);
        assertEquals(Material.BOW, sharpshooter.items().get(0).material());
        assertEquals(1, sharpshooter.items().get(0).enchantments().get("power"));
        assertEquals(8, sharpshooter.items().get(1).amount());
        assertEquals("ORB_HOVERING", sharpshooter.items().get(2).customItemId());
        assertEquals(2, sharpshooter.items().get(2).amount());
        assertEquals("QUICK_TIMED_ORB_BLINDNESS", sharpshooter.items().get(3).customItemId());

        // 3. Scrapper
        KitDefinition scrapper = kits.get("scrapper");
        assertNotNull(scrapper);
        assertEquals(Material.CROSSBOW, scrapper.items().get(0).material());
        assertEquals(1, scrapper.items().get(0).enchantments().get("multishot"));
        assertEquals(1, scrapper.items().get(0).enchantments().get("quick_charge"));
        assertEquals("TIMED_ORB_POISON", scrapper.items().get(2).customItemId());
        assertEquals(Material.GOLDEN_APPLE, scrapper.items().get(3).material());

        // 4. Flanker
        KitDefinition flanker = kits.get("flanker");
        assertNotNull(flanker);
        assertEquals(Material.BOW, flanker.items().get(0).material());
        assertEquals(4, flanker.items().get(1).amount());
        assertEquals(2, flanker.items().get(2).amount());
        assertEquals("SPARK_SPEED", flanker.items().get(2).customItemId());
        assertEquals("SPARK_INVISIBILITY", flanker.items().get(3).customItemId());
        assertEquals(2, flanker.items().get(3).amount());
        assertEquals("TNT_BOMB", flanker.items().get(4).customItemId());
        assertEquals(2, flanker.items().get(4).amount());

        // 5. Healer
        KitDefinition healer = kits.get("healer");
        assertNotNull(healer);
        assertEquals(5, healer.items().size());
        assertEquals(Material.BOW, healer.items().get(0).material());
        assertEquals(4, healer.items().get(1).amount());
        assertEquals("ORB_HEALING", healer.items().get(2).customItemId());
        assertEquals(2, healer.items().get(2).amount());
        assertEquals("ORB_REGEN", healer.items().get(3).customItemId());
        assertEquals(2, healer.items().get(3).amount());
        assertEquals("ORB_CLEANSING", healer.items().get(4).customItemId());

        // 6. Gadgeteer
        KitDefinition gadgeteer = kits.get("gadgeteer");
        assertNotNull(gadgeteer);
        assertEquals(6, gadgeteer.items().size());
        assertEquals(Material.BOW, gadgeteer.items().get(0).material());
        assertEquals(3, gadgeteer.items().get(2).amount());
        assertEquals(Material.COBWEB, gadgeteer.items().get(2).material());
        assertEquals("TIMED_ORB_POISON", gadgeteer.items().get(3).customItemId());
        assertEquals("ORB_HOVERING", gadgeteer.items().get(4).customItemId());
        assertEquals("TIMED_ORB_HARMING", gadgeteer.items().get(5).customItemId());
    }
}
