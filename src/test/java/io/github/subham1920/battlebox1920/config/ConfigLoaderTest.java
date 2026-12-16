package io.github.subham1920.battlebox1920.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigLoaderTest {

    @Test
    void bundledConfigMatchesTypedDefaults() {
        InputStream resource = ConfigLoaderTest.class.getClassLoader().getResourceAsStream("config.yml");
        assertNotNull(resource, "Bundled config.yml should be present on test classpath");

        BattleBoxConfig loaded = new ConfigLoader().load(resource);
        BattleBoxConfig defaults = BattleBoxConfig.defaults();

        assertEquals(defaults, loaded);
        assertEquals(ServerMode.MULTI_ARENA, loaded.serverMode());
        assertEquals(GameModeType.ROUND_ROBIN_4X4, loaded.gameMode());
        assertEquals(4, loaded.rules().teamSize());
        assertEquals(2, loaded.rules().minPlayers());
        assertEquals(3, loaded.rules().rounds());
        assertEquals(60, loaded.rules().roundDurationSeconds());
        assertEquals(15, loaded.rules().kitSelectionSeconds());
        assertEquals(15, loaded.rules().pointsPerKill());
        assertEquals(160, loaded.rules().pointsRoundWinSplit());
        assertEquals(60, loaded.rules().pointsRoundDrawSplit());
        assertEquals(CenterMaterialType.CONCRETE, loaded.rules().defaultCenterMaterial());
        assertFalse(loaded.rules().endRoundOnTeamWipe());
        assertFalse(loaded.rules().fallDamage());
        assertFalse(loaded.rules().naturalRegeneration());
        assertEquals(ArenaResetStrategyType.IN_PLACE, loaded.arenaReset().strategy());
        assertEquals(StorageType.SQLITE, loaded.storage().type());
        assertEquals("localhost", loaded.storage().host());
        assertEquals(3306, loaded.storage().port());
        assertEquals("battlebox1920", loaded.storage().database());
        assertEquals("root", loaded.storage().username());
        assertEquals("", loaded.storage().password());
        assertEquals(8, loaded.storage().poolSize());
        assertTrue(loaded.bstatsEnabled());
        assertTrue(loaded.rejoin().enabled());
        assertEquals(60, loaded.rejoin().graceSeconds());
        assertTrue(loaded.rejoin().autoRejoinOnConnect());
        assertTrue(loaded.updateCheckerEnabled());
    }

    @Test
    void invalidValuesFallBackToDefaults() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("server-mode", "INVALID_MODE");
        yaml.set("game-mode", "standalone_4v4");
        yaml.set("rules.team-size", -2);
        yaml.set("rules.min-players", 4);
        yaml.set("rules.natural-regeneration", true);
        yaml.set("rules.default-center-material", "wool");
        yaml.set("arena-reset.strategy", "slime");
        yaml.set("storage.type", "postgresql");
        yaml.set("storage.port", 99999);
        yaml.set("bstats-enabled", false);
        yaml.set("update-checker.enabled", false);
        yaml.set("rules.end-round-on-team-wipe", true);
        yaml.set("rules.fall-damage", true);

        BattleBoxConfig loaded = new ConfigLoader().load(yaml);

        assertEquals(ServerMode.MULTI_ARENA, loaded.serverMode());
        assertEquals(GameModeType.STANDALONE_4V4, loaded.gameMode());
        assertEquals(4, loaded.rules().teamSize());
        assertEquals(4, loaded.rules().minPlayers());
        assertTrue(loaded.rules().naturalRegeneration());
        assertEquals(CenterMaterialType.WOOL, loaded.rules().defaultCenterMaterial());
        assertTrue(loaded.rules().endRoundOnTeamWipe());
        assertTrue(loaded.rules().fallDamage());
        assertEquals(ArenaResetStrategyType.SLIME, loaded.arenaReset().strategy());
        assertEquals(StorageType.POSTGRESQL, loaded.storage().type());
        assertEquals(3306, loaded.storage().port());
        assertEquals(false, loaded.bstatsEnabled());
        assertEquals(false, loaded.updateCheckerEnabled());
        assertNotNull(Objects.requireNonNull(loaded.storage().host()));
    }
}
