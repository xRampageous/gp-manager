package com.gpmanager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static com.gpmanager.MilestoneTest.onEdt;
import static org.junit.Assert.*;

/**
 * The 1.8.0 Grinds upgrade: the All Time card's computed bests render, and the running strip
 * compares this run to the same Grind's last finished run (owner 1.8.0).
 */
public class GrindsUpgradeTest {
    private static Transaction booked(long at, String name, int itemId, long quantity, int unitPrice, long value) {
        return new Transaction(at, TransactionType.GAIN, Context.GENERIC, "", name, true,
                Collections.singletonList(new Flow(itemId, name, quantity, unitPrice, value)), Confidence.LIKELY, "test", null);
    }

    static SidebarPanel panel(Engine engine) throws Exception {
        return onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
    }

    @Test public void theLiveSectionComparesToTheSameGrindsLastRun() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis() - 10L * 3_600_000L;
        engine.startGrind("Vorkath", null, null, null, now);
        engine.session().addTransaction(booked(now + 1_000L, "Dragon bones", 536, 1, 2_000_000, 2_000_000L), 2_000, false);
        engine.finishCustom(now + 3_600_000L);
        engine.startGrind("Vorkath", null, null, null, now + 8_000_000L);
        engine.session().addTransaction(booked(now + 8_001_000L, "Dragon bones", 536, 1, 2_300_000, 2_300_000L), 2_000, false);
        SidebarPanel view = panel(engine);
        onEdt(() -> {
            view.shell.show(Shell.GRINDS);
            view.refreshNow();
            String tip = GrindsTrimContractTest.header(view).getToolTipText();
            assertNotNull(tip);
            assertTrue("the live header names the gap to the last run: " + tip, tip.contains("vs last +300k"));
            return null;
        });
        Engine single = PresentationLifecycleTest.engine();
        single.startGrind("Muspah", null, null, null, System.currentTimeMillis() - 60_000L);
        single.session().addTransaction(booked(System.currentTimeMillis() - 30_000L, "Snake hide", 538, 1, 500_000, 500_000L), 2_000, false);
        SidebarPanel first = panel(single);
        onEdt(() -> {
            first.shell.show(Shell.GRINDS);
            first.refreshNow();
            String tip = GrindsTrimContractTest.header(first).getToolTipText();
            assertFalse("no previous run, no comparison: " + tip, tip.contains("vs last"));
            return null;
        });
    }

    @Test public void theAllTimeCardNamesItsBestRunAndItsBestRate() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis() - 10L * 3_600_000L;
        // The best Net run is Vorkath's; the best hourly rate is Zulrah's shorter run.
        engine.startGrind("Vorkath", null, null, null, now);
        engine.session().addTransaction(booked(now + 1_000L, "Dragon bones", 536, 1, 4_200_000, 4_200_000L), 2_000, false);
        engine.finishCustom(now + 2L * 3_600_000L);
        engine.startGrind("Zulrah", null, null, null, now + 3L * 3_600_000L);
        engine.session().addTransaction(booked(now + 3L * 3_600_000L + 1_000L, "Snake hide", 538, 1, 1_300_000, 1_300_000L), 2_000, false);
        engine.finishCustom(now + 3L * 3_600_000L + 1_800_000L);
        SidebarPanel view = panel(engine);
        onEdt(() -> {
            view.shell.show(Shell.GRINDS);
            view.refreshNow();
            var labels = new ArrayList<String>();
            RaidHistoryUiTest.labels(view.plans.overall, labels);
            assertTrue("the best line leads: " + labels, labels.contains("Best: "));
            assertTrue("the best run's Net renders: " + labels, labels.contains("Vorkath +4.20M"));
            assertTrue("the best hourly rate renders: " + labels, labels.contains("Zulrah 2.60M/h"));
            return null;
        });
        SidebarPanel fresh = panel(PresentationLifecycleTest.engine());
        onEdt(() -> {
            fresh.shell.show(Shell.GRINDS);
            fresh.refreshNow();
            var labels = new ArrayList<String>();
            RaidHistoryUiTest.labels(fresh.plans.overall, labels);
            assertFalse("no finished run, no best line: " + labels, labels.contains("Best: "));
            return null;
        });
    }
}