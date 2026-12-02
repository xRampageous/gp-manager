package com.gpmanager;
import java.util.*;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;

/** The 1.8.0 family cards: best drop, recency, unclaimed loot and recent runs (owner 1.8.0). */
public class RaidsOverviewCardsTest {
    static Transaction drop(RaidHistoryTest f, RaidHistory.Run run, int item, String name, long value) {
        var flow = new Flow(item, name, 1, value, value); flow.raid = run.id;
        var row = new Transaction(f.now(), TransactionType.LOOT, Context.GENERIC, "", "General", true,
                List.of(flow), Confidence.CONFIRMED, "", null);
        f.engine.add(row, false); return row;
    }

    @Test public void theHighestValuedGainPerFamilyBecomesItsBestDrop() {
        var f = new RaidHistoryTest();
        var cox = f.engine.raids.start(0, "Normal", ReviewFixesTest.T0, false);
        var tob = f.engine.raids.start(1, "Normal", ReviewFixesTest.T0, false);
        drop(f, cox, 565, "Blood rune", 300);
        drop(f, cox, 21034, "Dexterous prayer scroll", 1_000);
        drop(f, tob, 566, "Smaller", 900);
        drop(f, tob, 22486, "Scythe of Vitur", 1_200_000);
        f.engine.raids.read("all");
        assertEquals("Dexterous prayer scroll", f.engine.raids.bestFlows.get(0).name);
        assertEquals(cox.id, f.engine.raids.bestRunIds.get(0));
        assertEquals("Scythe of Vitur", f.engine.raids.bestFlows.get(1).name);
        assertEquals(tob.id, f.engine.raids.bestRunIds.get(1));
    }

    @Test public void suppliesNeverBecomeTheBestDrop() {
        var f = new RaidHistoryTest();
        var run = f.engine.raids.start(0, "Normal", ReviewFixesTest.T0, false);
        drop(f, run, 565, "Blood rune", 500);
        var supply = new Flow(2434, "Supplies", -1, 900, -900); supply.raid = run.id;
        f.engine.add(new Transaction(f.now(), TransactionType.CONSUMPTION, Context.GENERIC, "", "General", true,
                List.of(supply), Confidence.CONFIRMED, "", null), false);
        f.engine.raids.read("all");
        assertEquals("Blood rune", f.engine.raids.bestFlows.get(0).name);
    }

    @Test public void aStrictlyLargerDropReplacesTheBestAndTiesKeepTheFirst() {
        var f = new RaidHistoryTest();
        var run = f.engine.raids.start(2, "Expert", ReviewFixesTest.T0, false);
        drop(f, run, 565, "First", 500);
        f.engine.raids.read("all");
        assertEquals("First", f.engine.raids.bestFlows.get(2).name);
        drop(f, run, 566, "Smaller", 400);
        f.engine.changed(); f.engine.raids.read("all");
        assertEquals("a smaller drop cannot replace the best", "First", f.engine.raids.bestFlows.get(2).name);
        drop(f, run, 567, "Tied", 500);
        f.engine.changed(); f.engine.raids.read("all");
        assertEquals("an equal drop keeps the first observed", "First", f.engine.raids.bestFlows.get(2).name);
        drop(f, run, 568, "Larger", 600);
        f.engine.changed(); f.engine.raids.read("all");
        assertEquals("Larger", f.engine.raids.bestFlows.get(2).name);
    }

    @Test public void aRunScopedReadTracksOnlyThatRun() {
        var f = new RaidHistoryTest();
        var first = f.engine.raids.start(2, "Normal", ReviewFixesTest.T0, false);
        var second = f.engine.raids.start(2, "Normal", ReviewFixesTest.T0 + 600, false);
        drop(f, first, 565, "First drop", 700);
        drop(f, second, 566, "Second drop", 300);
        f.engine.raids.read(first.id);
        assertEquals("First drop", f.engine.raids.bestFlows.get(2).name);
        assertEquals(first.id, f.engine.raids.bestRunIds.get(2));
    }

    @Test public void familyCardsShowBestDropRecencyAndUnclaimedLoot() throws Exception {
        var f = new RaidHistoryTest();
        var old = f.engine.raids.start(0, "Normal", ReviewFixesTest.T0, false);
        drop(f, old, 21034, "Dexterous prayer scroll", 1_000);
        f.engine.raids.received(old.id, f.engine.session(), ReviewFixesTest.T0 + 600);
        var fresh = f.engine.raids.start(0, "Normal", ReviewFixesTest.T0 + 1200, false);
        drop(f, fresh, 565, "Blood rune", 100);
        fresh.complete = true; fresh.ended = ReviewFixesTest.T0 + 1800;
        SwingUtilities.invokeAndWait(() -> {
            String before = RaidHistoryUiTest.graph(f.engine);
            var panel = new RaidHistoryUiTest().panel(f.engine);
            panel.refreshNow(); panel.shell.show(Shell.RAIDS); panel.raids.open(null, null); panel.refreshNow();
            var labels = new ArrayList<String>(); RaidHistoryUiTest.labels(panel.raids.overview, labels);
            assertTrue(labels.contains("All Time Raids"));
            assertTrue(labels.contains("Chambers of Xeric"));
            assertTrue("the family card keeps the compact fee breakdown", labels.contains("Death fees:"));
            assertTrue(labels.contains("Best: "));
            assertTrue(labels.stream().anyMatch(text -> text.contains("Dexterous prayer scroll")));
            assertTrue("the best drop shows its recency", labels.contains("1 raid ago"));
            assertTrue("an unlooted chest is visible without the drill-down", labels.contains("1 loot not claimed"));
            assertEquals(before, RaidHistoryUiTest.graph(f.engine));
        });
    }

    @Test public void recentRunsOpenTheirAttemptFromTheTopLevel() throws Exception {
        var f = new RaidHistoryTest();
        var older = f.engine.raids.start(1, "Normal", ReviewFixesTest.T0, false);
        drop(f, older, 565, "Blood rune", 100);
        var active = f.engine.raids.start(2, "Expert", ReviewFixesTest.T0 + 600, false);
        SwingUtilities.invokeAndWait(() -> {
            var panel = new RaidHistoryUiTest().panel(f.engine);
            panel.refreshNow(); panel.shell.show(Shell.RAIDS); panel.raids.open(null, null); panel.refreshNow();
            var labels = new ArrayList<String>(); RaidHistoryUiTest.labels(panel.raids.body, labels);
            assertTrue("an in-progress raid heads the recent runs", labels.contains("In progress"));
            panel.raids.history.rows.get(0).open.run();
            assertEquals("newest run opens first", active.id, panel.raids.selected);
            assertEquals(Integer.valueOf(2), panel.raids.kind);
        });
    }
}
