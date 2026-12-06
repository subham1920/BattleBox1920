package io.github.subham1920.battlebox1920.kit;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.item.CustomItemRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KitSelectionTrackerTest {

    @TempDir
    Path tempDir;

    private KitManager newLoadedKitManager() {
        KitRepository repo = new KitRepository(new CustomItemRegistry(), null);
        KitManager manager = new KitManager(
                repo,
                tempDir.resolve("kits.yml"),
                () -> KitSelectionTrackerTest.class.getClassLoader().getResourceAsStream("kits.yml"),
                null
        );
        manager.reload();
        return manager;
    }

    @Test
    void enforcesOnePerTeamExclusivityAndReleasesOldKitOnSwitch() {
        KitManager manager = newLoadedKitManager();
        KitSelectionTracker tracker = new KitSelectionTracker(manager);

        UUID red1 = UUID.randomUUID();
        UUID red2 = UUID.randomUUID();
        UUID blue1 = UUID.randomUUID();

        assertEquals(KitSelectionTracker.SelectionResult.UNKNOWN_KIT,
                tracker.selectKit(TeamColor.RED, red1, "nonexistent"));

        assertEquals(KitSelectionTracker.SelectionResult.SELECTED,
                tracker.selectKit(TeamColor.RED, red1, "healer"));
        assertEquals(KitSelectionTracker.SelectionResult.ALREADY_SELECTED,
                tracker.selectKit(TeamColor.RED, red1, "healer"));
        assertEquals(KitSelectionTracker.SelectionResult.ALREADY_TAKEN,
                tracker.selectKit(TeamColor.RED, red2, "healer"));

        // Independent across teams
        assertEquals(KitSelectionTracker.SelectionResult.SELECTED,
                tracker.selectKit(TeamColor.BLUE, blue1, "healer"));

        // Switching kit atomically frees previous kit for red2
        assertEquals(KitSelectionTracker.SelectionResult.SELECTED,
                tracker.selectKit(TeamColor.RED, red1, "flanker"));
        assertTrue(tracker.getKitOwner(TeamColor.RED, "healer").isEmpty());
        assertEquals(KitSelectionTracker.SelectionResult.SELECTED,
                tracker.selectKit(TeamColor.RED, red2, "healer"));
        assertEquals("flanker", tracker.getSelectedKitId(red1).orElseThrow());
        assertEquals("healer", tracker.getSelectedKitId(red2).orElseThrow());
    }

    @Test
    void assignsDistinctUnclaimedKitsToPlayersWhoDidNotPick() {
        KitManager manager = newLoadedKitManager();
        KitSelectionTracker tracker = new KitSelectionTracker(manager);

        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID p3 = UUID.randomUUID();

        tracker.selectKit(TeamColor.LIME, p1, "healer");

        KitDefinition assignedP2 = tracker.assignDefaultUnclaimedKit(TeamColor.LIME, p2).orElseThrow();
        KitDefinition assignedP3 = tracker.assignDefaultUnclaimedKit(TeamColor.LIME, p3).orElseThrow();

        assertNotEquals("healer", assignedP2.id());
        assertNotEquals("healer", assignedP3.id());
        assertNotEquals(assignedP2.id(), assignedP3.id());
        assertEquals("healer", tracker.assignDefaultUnclaimedKit(TeamColor.LIME, p1).orElseThrow().id());
    }
}
