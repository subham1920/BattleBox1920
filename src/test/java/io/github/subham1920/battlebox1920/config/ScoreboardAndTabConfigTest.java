package io.github.subham1920.battlebox1920.config;

import io.github.subham1920.battlebox1920.game.MatchState;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScoreboardAndTabConfigTest {

    @Test
    void bundledScoreboardYmlParsesWithDefaultsAndDisabledToggle() {
        YamlConfiguration bundled;
        try (InputStream stream = getClass().getClassLoader().getResourceAsStream("scoreboard.yml")) {
            assertNotNull(stream, "scoreboard.yml resource should exist");
            bundled = YamlConfiguration.loadConfiguration(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new AssertionError(ex);
        }

        ScoreboardConfig cfg = ScoreboardConfig.loadFromConfiguration(bundled);
        assertTrue(cfg.enabled());
        assertTrue(cfg.title().contains("BATTLE BOX"));
        assertTrue(cfg.foliaActionBar().contains("{team_color}"));
        assertFalse(cfg.linesFor(MatchState.WAITING).isEmpty());
        assertFalse(cfg.linesFor(MatchState.KIT_SELECTION).isEmpty());
        assertFalse(cfg.linesFor(MatchState.ACTIVE).isEmpty());
        assertFalse(cfg.linesFor(MatchState.ROUND_END).isEmpty());
        assertFalse(cfg.linesFor(MatchState.MATCH_END).isEmpty());
        assertEquals(cfg.linesFor(MatchState.WAITING), cfg.linesFor(MatchState.STARTING));

        YamlConfiguration disabledYaml = new YamlConfiguration();
        disabledYaml.set("enabled", false);
        ScoreboardConfig disabled = ScoreboardConfig.loadFromConfiguration(disabledYaml);
        assertFalse(disabled.enabled());
    }

    @Test
    void bundledTabYmlParsesWithDefaultsAndDisabledToggle() {
        YamlConfiguration bundled;
        try (InputStream stream = getClass().getClassLoader().getResourceAsStream("tab.yml")) {
            assertNotNull(stream, "tab.yml resource should exist");
            bundled = YamlConfiguration.loadConfiguration(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new AssertionError(ex);
        }

        TabConfig cfg = TabConfig.loadFromConfiguration(bundled);
        assertTrue(cfg.enabled());
        assertTrue(cfg.sortByTeam());
        assertTrue(cfg.teamNametagPrefixes());
        assertFalse(cfg.header().isEmpty());
        assertFalse(cfg.footer().isEmpty());
        assertTrue(cfg.playerFormat().contains("{team_short}"));
        assertTrue(cfg.spectatorFormat().contains("SPEC"));
        assertTrue(cfg.lobbyFormat().contains("LOBBY"));

        YamlConfiguration disabledYaml = new YamlConfiguration();
        disabledYaml.set("enabled", false);
        disabledYaml.set("sort-by-team", false);
        disabledYaml.set("team-nametag-prefixes", false);
        TabConfig disabled = TabConfig.loadFromConfiguration(disabledYaml);
        assertFalse(disabled.enabled());
        assertFalse(disabled.sortByTeam());
        assertFalse(disabled.teamNametagPrefixes());
    }
}
