package io.github.subham1920.battlebox1920.kit;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.item.CustomItemRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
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

    @Test
    void preAssignsUniqueKitsAtRoundStartAndPrefersPreviousRoundSelection() {
        KitManager manager = newLoadedKitManager();
        KitSelectionTracker tracker = new KitSelectionTracker(manager);

        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID p3 = UUID.randomUUID();

        // Round 1 pre-assignment distributes distinct unclaimed kits
        tracker.preAssignDefaultKits(TeamColor.RED, List.of(p1, p2));
        String r1P1 = tracker.getSelectedKitId(p1).orElseThrow();
        String r1P2 = tracker.getSelectedKitId(p2).orElseThrow();
        assertNotEquals(r1P1, r1P2);
        assertEquals(p1, tracker.getKitOwner(TeamColor.RED, r1P1).orElseThrow());

        // Player 1 switches to "flanker", releasing their pre-assigned kit so Player 2 can claim it
        assertEquals(KitSelectionTracker.SelectionResult.SELECTED,
                tracker.selectKit(TeamColor.RED, p1, "flanker"));
        assertTrue(tracker.getKitOwner(TeamColor.RED, r1P1).isEmpty());
        assertEquals(KitSelectionTracker.SelectionResult.SELECTED,
                tracker.selectKit(TeamColor.RED, p2, r1P1));

        // Round 2 (even with reversed player order & a new joiner) preserves previous choices
        tracker.preAssignDefaultKits(TeamColor.RED, List.of(p3, p2, p1));
        assertEquals("flanker", tracker.getSelectedKitId(p1).orElseThrow());
        assertEquals(r1P1, tracker.getSelectedKitId(p2).orElseThrow());
        String r2P3 = tracker.getSelectedKitId(p3).orElseThrow();
        assertNotEquals("flanker", r2P3);
        assertNotEquals(r1P1, r2P3);
    }
}
