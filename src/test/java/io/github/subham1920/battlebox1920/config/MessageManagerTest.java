package io.github.subham1920.battlebox1920.config;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.integration.UpdateChecker;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MessageManagerTest {

    @TempDir
    Path tempDir;

    @Test
    void loadsBundledMessagesAndMergesMissingKeysToDisk() throws IOException {
        Path messagesFile = tempDir.resolve("messages.yml");
        Files.writeString(messagesFile, """
                prefix: "<gold>[CustomBB] </gold>"
                command:
                  player-only: "<red>Players only custom.</red>"
                """, StandardCharsets.UTF_8);

        MessageManager manager = MessageManager.loadFromFile(
                messagesFile,
                () -> MessageManagerTest.class.getClassLoader().getResourceAsStream("messages.yml"),
                null
        );

        assertEquals("<gold>[CustomBB] </gold>", manager.prefix());
        assertEquals("<red>Players only custom.</red>", manager.raw("command.player-only"));
        assertTrue(manager.hasKey("match.joined"));
        assertTrue(manager.hasKey("match.all-opponents-eliminated"));
        assertTrue(manager.hasKey("update.available"));

        Component rendered = manager.format(
                "match.joined",
                Placeholder.unparsed("player", "Alex"),
                Placeholder.unparsed("count", "3"),
                Placeholder.unparsed("max", "8")
        );
        String plain = PlainTextComponentSerializer.plainText().serialize(rendered);
        assertEquals("[CustomBB] Alex joined the match (3/8)", plain);

        // Missing keys were persisted cleanly back into messagesFile
        String savedContent = Files.readString(messagesFile, StandardCharsets.UTF_8);
        assertTrue(savedContent.contains("joined:"));
    }

    @Test
    void streamLoadAndUpdateCheckerVersionComparisonWorkCleanly() {
        InputStream bundled = MessageManagerTest.class.getClassLoader().getResourceAsStream("messages.yml");
        assertNotNull(bundled);
        MessageManager manager = MessageManager.loadFromStream(
                new ByteArrayInputStream("prefix: \"[BB] \"\n".getBytes(StandardCharsets.UTF_8)),
                bundled
        );
        assertEquals("[BB] ", manager.prefix());
        assertTrue(manager.raw("team.cleared").contains("Team preference cleared"));

        assertTrue(UpdateChecker.compareVersions("0.1.0-SNAPSHOT", "1.0.0") < 0);
        assertTrue(UpdateChecker.compareVersions("1.0.0", "1.0.1") < 0);
        assertEquals(0, UpdateChecker.compareVersions("1.0.0", "v1.0.0"));
        assertEquals("1.0.1", UpdateChecker.findNewestVersion("[{\"version_number\":\"0.1.0\"},{\"version_number\":\"1.0.1\"}]"));
    }

    @Test
    void teamColorClosingTagsRenderWithoutRawTagLeakage() {
        InputStream bundled = MessageManagerTest.class.getClassLoader().getResourceAsStream("messages.yml");
        assertNotNull(bundled);
        MessageManager manager = MessageManager.loadFromStream(bundled, bundled);
        PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

        String roundWin = plain.serialize(manager.format(
                "match.round-win-chat",
                Placeholder.styling("team_color", TeamColor.RED.textColor()),
                Placeholder.unparsed("team", TeamColor.RED.displayName()),
                Placeholder.unparsed("round", "1")
        ));
        assertEquals("BattleBox » Red won Round 1!", roundWin);
        assertFalse(roundWin.contains("</team_color>"));

        String matchWinner = plain.serialize(manager.format(
                "match.match-results-winner",
                Placeholder.styling("team_color", TeamColor.RED.textColor()),
                Placeholder.unparsed("team", TeamColor.RED.displayName()),
                Placeholder.unparsed("points", "175")
        ));
        assertEquals("BattleBox » Winner: Red (175 pts)", matchWinner);
        assertFalse(matchWinner.contains("</team_color>"));

        String killFeed = plain.serialize(manager.format(
                "match.elimination-killed",
                Placeholder.styling("victim_color", TeamColor.BLUE.textColor()),
                Placeholder.unparsed("victim", "BlueGuy"),
                Placeholder.styling("killer_color", TeamColor.RED.textColor()),
                Placeholder.unparsed("killer", "RedGuy"),
                Placeholder.unparsed("points", "15")
        ));
        assertEquals("BattleBox » BlueGuy was eliminated by RedGuy (+15 pts)", killFeed);

        String genericDeath = plain.serialize(manager.format(
                "match.elimination-generic",
                Placeholder.styling("victim_color", TeamColor.LIME.textColor()),
                Placeholder.unparsed("victim", "LimeGuy")
        ));
        assertEquals("BattleBox » LimeGuy was eliminated.", genericDeath);

        String teamJoined = plain.serialize(manager.format(
                "team.joined",
                Placeholder.styling("team_color", TeamColor.YELLOW.textColor()),
                Placeholder.unparsed("team", TeamColor.YELLOW.displayName())
        ));
        assertEquals("BattleBox » Joined Yellow Team!", teamJoined);
    }
}
