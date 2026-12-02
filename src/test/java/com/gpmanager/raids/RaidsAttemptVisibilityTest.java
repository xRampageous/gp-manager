package com.gpmanager;

import java.util.*;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;

/** Owner 2026-11-20: Raids lists completions and paid failures; an attempt left mid-raid stays hidden. */
public class RaidsAttemptVisibilityTest {
    static final int TOA = 2, TOB = 1, TFA = 3;
    static final long AT = ReviewFixesTest.T0;

    static SidebarPanel panel(Engine engine) {return new RaidHistoryUiTest().panel(engine);}

    static List<String> keys(List<Table.Row> rows) {
        var keys = new ArrayList<String>();
        for (var row : rows) keys.add(row.key);
        return keys;
    }

    static Transaction loot(RaidHistoryTest fixture, RaidHistory.Run run, long value) {
        var flow = new Flow(565, "Blood rune", 50, value / 50, value); flow.raid = run.id;
        var row = new Transaction(fixture.now(), TransactionType.LOOT, Context.GENERIC, "", "General", true,
                List.of(flow), Confidence.CONFIRMED, "", null);
        fixture.engine.add(row, false); return row;
    }

    static RaidHistory.Run abandoned(Engine engine, int kind, long at) {
        var run = engine.raids.start(kind, "Normal", at, false); engine.raids.active = run;
        engine.raids.end(at + 600); return run;
    }

    static RaidHistory.Run paidFailure(Engine engine, int kind, long at, long fee) {
        var run = engine.raids.start(kind, "Normal", at, false); engine.raids.active = run;
        engine.markPvmDeath(5, Map.of(4151, 1L), Map.of(), engine.events.owner);
        engine.raids.end(at + 600);
        var row = engine.bookDeathFee(fee, null, at + 1_200);
        assertEquals(run.id, row.flows().get(0).raid); return run;
    }

    static RaidHistory.Run failed(Engine engine, int kind, long at) {
        var run = engine.raids.start(kind, "Normal", at, false); engine.raids.active = run;
        engine.raids.death(); run.failed = run.died = true; engine.raids.end(at + 600); return run;
    }

    @Test public void aCompletionListsInItsFamilyAndInTheRecentsStrip() throws Exception {
        var f = new RaidHistoryTest();
        var run = f.engine.raids.start(TOA, "Normal", AT, false);
        run.complete = true; run.ended = AT + 600;
        SwingUtilities.invokeAndWait(() -> {
            var panel = panel(f.engine); panel.refreshNow(); panel.shell.show(Shell.RAIDS);
            panel.raids.open(null, null); panel.refreshNow();
            assertEquals(List.of(run.id), keys(panel.raids.history.rows));
            assertEquals("Not claimed", panel.raids.history.rows.get(0).qty);
            panel.raids.open(TOA, null); panel.refreshNow();
            assertEquals(List.of(run.id), keys(panel.raids.history.rows));
            assertEquals("Not claimed", panel.raids.history.rows.get(0).name);
        });
    }

    @Test public void anAttemptLeftMidRaidListsNowhere() throws Exception {
        var f = new RaidHistoryTest();
        var run = abandoned(f.engine, TOA, AT);
        assertFalse(run.complete); assertFalse(run.failed);
        SwingUtilities.invokeAndWait(() -> {
            var panel = panel(f.engine); panel.refreshNow(); panel.shell.show(Shell.RAIDS);
            panel.raids.open(null, null); panel.refreshNow();
            assertTrue("an abandoned attempt leaves the recents strip", panel.raids.history.rows.isEmpty());
            panel.raids.open(TOA, null); panel.refreshNow();
            assertTrue("an abandoned attempt leaves its family view", panel.raids.history.rows.isEmpty());
        });
    }

    @Test public void aPaidRaidDeathListsAsDeathFeeInBothViews() throws Exception {
        var f = new RaidHistoryTest();
        var run = paidFailure(f.engine, TOA, AT, 500_000);
        SwingUtilities.invokeAndWait(() -> {
            var panel = panel(f.engine); panel.refreshNow(); panel.shell.show(Shell.RAIDS);
            panel.raids.open(null, null); panel.refreshNow();
            assertEquals(List.of(run.id), keys(panel.raids.history.rows));
            assertEquals("Death Fee", panel.raids.history.rows.get(0).qty);
            panel.raids.open(TOA, null); panel.refreshNow();
            assertEquals(List.of(run.id), keys(panel.raids.history.rows));
            assertEquals("Death Fee", panel.raids.history.rows.get(0).name);
        });
    }

    @Test public void aFailedFlagWithoutAFeeStaysHiddenButWithAFeeListsAsDeathFee() throws Exception {
        var f = new RaidHistoryTest();
        var run = failed(f.engine, TFA, AT);
        assertTrue(run.failed);
        SwingUtilities.invokeAndWait(() -> {
            var panel = panel(f.engine); panel.refreshNow(); panel.shell.show(Shell.RAIDS);
            panel.raids.open(null, null); panel.refreshNow();
            assertTrue("the failed flag alone cannot list an attempt", panel.raids.history.rows.isEmpty());
            panel.raids.open(TFA, null); panel.refreshNow();
            assertTrue("the failed flag alone cannot list an attempt", panel.raids.history.rows.isEmpty());
        });
        var fee = f.engine.bookDeathFee(125_000, null, AT + 1_200);
        assertEquals(run.id, fee.flows().get(0).raid);
        SwingUtilities.invokeAndWait(() -> {
            var panel = panel(f.engine); panel.refreshNow(); panel.shell.show(Shell.RAIDS);
            panel.raids.open(null, null); panel.refreshNow();
            assertEquals(List.of(run.id), keys(panel.raids.history.rows));
            assertEquals("Death Fee", panel.raids.history.rows.get(0).qty);
            panel.raids.open(TFA, null); panel.refreshNow();
            assertEquals(List.of(run.id), keys(panel.raids.history.rows));
            assertEquals("Death Fee", panel.raids.history.rows.get(0).name);
        });
    }

    @Test public void theRunningRaidStillHeadsTheRecentsStrip() throws Exception {
        var f = new RaidHistoryTest();
        var ended = abandoned(f.engine, TOA, AT);
        var running = f.engine.raids.start(TOB, "Normal", AT + 1_200, false);
        SwingUtilities.invokeAndWait(() -> {
            var panel = panel(f.engine); panel.refreshNow(); panel.shell.show(Shell.RAIDS);
            panel.raids.open(null, null); panel.refreshNow();
            assertEquals("the abandoned attempt is hidden", 1, panel.raids.history.rows.size());
            assertEquals(running.id, panel.raids.history.rows.get(0).key);
            assertEquals("In progress", panel.raids.history.rows.get(0).qty);
            var labels = new ArrayList<String>(); RaidHistoryUiTest.labels(panel.raids.body, labels);
            assertTrue(labels.contains("In progress"));
            assertNotEquals(ended.id, panel.raids.history.rows.get(0).key);
        });
    }

    @Test public void aRunningRaidListsInItsFamilyAsInProgress() throws Exception {
        var f = new RaidHistoryTest();
        var running = f.engine.raids.start(TOA, "Normal", AT, false);
        SwingUtilities.invokeAndWait(() -> {
            var panel = panel(f.engine); panel.refreshNow(); panel.shell.show(Shell.RAIDS);
            panel.raids.open(TOA, null); panel.refreshNow();
            assertEquals(List.of(running.id), keys(panel.raids.history.rows));
            assertEquals("In progress", panel.raids.history.rows.get(0).name);
        });
    }

    @Test public void theOverviewCapsAtThePagedFifteenRuns() throws Exception {
        var f = new RaidHistoryTest();
        for (int i = 0; i < 16; i++) {
            var run = f.engine.raids.start(TOA, "Normal", AT + i * 1_000L, false);
            run.complete = true; run.ended = AT + i * 1_000L + 500L;
        }
        SwingUtilities.invokeAndWait(() -> {
            var panel = panel(f.engine); panel.refreshNow(); panel.shell.show(Shell.RAIDS);
            panel.raids.open(null, null); panel.refreshNow();
            assertEquals("the overview matches the table's 15-row page", 15,
                panel.raids.history.rows.size());
        });
    }

    @Test public void aHiddenAttemptsBookedLootStillCountsInItsFamilyTotal() throws Exception {
        var f = new RaidHistoryTest();
        var run = abandoned(f.engine, TOA, AT);
        loot(f, run, 5_000);
        f.engine.raids.read("all");
        assertEquals("the run keeps its own loot", 5_000, f.engine.raids.totals.get(run.id)[0]);
        assertEquals("the family keeps the run's loot", 5_000, f.engine.raids.totals.get(Integer.toString(TOA))[0]);
        SwingUtilities.invokeAndWait(() -> {
            var panel = panel(f.engine); panel.refreshNow(); panel.shell.show(Shell.RAIDS);
            panel.raids.open(TOA, null); panel.refreshNow();
            assertTrue("the abandoned row is still hidden", panel.raids.history.rows.isEmpty());
            var labels = new ArrayList<String>(); RaidHistoryUiTest.labels(panel.raids.overview, labels);
            assertTrue("the family card keeps the booked loot: " + labels,
                    labels.stream().anyMatch(text -> text.contains(Fmt.signed(5_000))));
            panel.raids.open(null, "all"); panel.refreshNow();
            assertEquals("the all-raids ledger keeps the booked loot", 5_000,
                    panel.raids.ledger.data.income.total);
        });
    }
}
