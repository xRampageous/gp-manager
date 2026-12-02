package com.gpmanager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** The real Sidebar controller applies the Ate choice, saves once and names the row. */
public class AteCorrectionTest
{
    private static final long NOW = 1_700_000_000_000L;

    @Test
    public void theRealControllerAppliesTheAteCorrection() throws Exception
    {
        var engine = ReviewFixesTest.engine();
        engine.startCustom("Ate", NOW);
        engine.setBaseline(new Snapshot(Map.of(995, 1_000_000L)));
        var row = new Transaction(NOW - 60_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", "Ate",
            true, List.of(new Flow(24592, "Blighted anglerfish", -1, 55, -55, PriceSource.GRAND_EXCHANGE)),
            Confidence.CONFIRMED, "", null);
        row.setAction(ActionKind.SUPPLIES);
        engine.session().addTransaction(row, 500, false);
        verify(engine, row);
    }

    /** The owner's case: an automatic +55 gain already corrected to Cost, then named Ate. */
    @Test
    public void theRealControllerRenamesAnAlreadyCorrectedGain() throws Exception
    {
        var engine = ReviewFixesTest.engine();
        engine.startCustom("Ate", NOW);
        engine.setBaseline(new Snapshot(Map.of(995, 1_000_000L)));
        var row = new Transaction(NOW - 60_000L, TransactionType.UNCERTAIN, Context.GENERIC, "", "Ate",
            true, List.of(new Flow(24592, "Blighted anglerfish", 1, 55, 55, PriceSource.GRAND_EXCHANGE)),
            Confidence.UNCERTAIN, "", null);
        engine.session().addTransaction(row, 500, false);
        assertTrue(engine.correctEntries(List.of(row.id()), Correction.COST, "Ledger correction"));
        verify(engine, row);
        assertEquals("the opened receipt reads Ate", "Ate", openedVerb(engine, row));
    }

    /** A reviewed food loss is named Ate on its opened receipt by the owner's choice. */
    @Test
    public void theOpenedReceiptReadsAteForAReviewedFood() throws Exception
    {
        var engine = ReviewFixesTest.engine();
        engine.startCustom("Ate", NOW);
        engine.setBaseline(new Snapshot(Map.of(995, 1_000_000L)));
        var row = new Transaction(NOW - 60_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", "Ate",
            true, List.of(new Flow(24592, "Blighted anglerfish", -1, 55, -55, PriceSource.GRAND_EXCHANGE)),
            Confidence.UNCERTAIN, "", null);
        engine.session().addTransaction(row, 500, false);
        var flowsBefore = flowSignature(row);
        long netBefore = engine.metrics(NOW).net;

        var saves = new AtomicInteger();
        var panel = panel(engine, saves);
        SwingTestSupport.onEdt(() -> {
            new LedgerController(panel).ate(row.id());
            return null;
        });

        assertEquals("accounting stays COST", Correction.COST, row.correction());
        assertTrue("the Ate reason is recorded: " + row.correctionReason(),
            row.correctionReason().endsWith(": ATE"));
        assertEquals("the booked food flows are unchanged", flowsBefore, flowSignature(row));
        assertEquals("Net is unchanged", netBefore, engine.metrics(NOW).net);
        assertTrue("the correction is saved", saves.get() > 0);

        var opened = SwingTestSupport.onEdt(() -> LedgerData.capture(engine, NOW,
            new LedgerData.Entry(LedgerData.Scope.CURRENT_GRIND, null, null)
                .withSelection(row.id(), null, null)));
        assertNotNull("the opened receipt is selected", opened.detail);
        assertNotNull("the opened receipt is the food receipt", opened.detail.exact);
        assertEquals("Ate", opened.detail.exact.verb);

        assertTrue("one Undo restores the prior decision", engine.undoEdit());
        assertEquals("the prior reason is restored", "", row.correctionReason());
        var undone = SwingTestSupport.onEdt(() -> LedgerData.capture(engine, NOW,
            new LedgerData.Entry(LedgerData.Scope.CURRENT_GRIND, null, null)
                .withSelection(row.id(), null, null)));
        assertNotNull("the receipt is still open after Undo", undone.detail.exact);
        assertNotEquals("the receipt no longer reads Ate", "Ate", undone.detail.exact.verb);
    }

    private static void verify(Engine engine, Transaction row) throws Exception
    {
        var saves = new AtomicInteger();
        var panel = panel(engine, saves);
        SwingTestSupport.onEdt(() -> {
            new LedgerController(panel).ate(row.id());
            return null;
        });

        assertEquals(Correction.COST, row.correction());
        assertTrue("the Ate reason is recorded: " + row.correctionReason(),
            row.correctionReason().endsWith(": ATE"));
        assertTrue("the correction is saved", saves.get() > 0);

        var data = SwingTestSupport.onEdt(() -> LedgerData.capture(engine, NOW,
            new LedgerData.Entry(LedgerData.Scope.CURRENT_GRIND, null, null)));
        assertTrue("the cost row reads Ate",
            data.cost.groups.stream().anyMatch(group -> "Blighted anglerfish".equals(group.name)
                && group.context.contains("Ate")));

    }

    /** The verb on the receipt opened from its selection; the fix must let ATE win it. */
    private static String openedVerb(Engine engine, Transaction row) throws Exception
    {
        var opened = SwingTestSupport.onEdt(() -> LedgerData.capture(engine, NOW,
            new LedgerData.Entry(LedgerData.Scope.CURRENT_GRIND, null, null)
                .withSelection(row.id(), null, null)));
        assertNotNull("the opened receipt is selected", opened.detail);
        assertNotNull("the opened receipt is the corrected receipt", opened.detail.exact);
        return opened.detail.exact.verb;
    }

    /** Flow identity and money that the Ate choice must not rewrite. */
    private static List<String> flowSignature(Transaction row)
    {
        var signature = new ArrayList<String>();
        for (var flow : row.flows())
            signature.add(flow.item + "|" + flow.name + "|" + flow.quantity + "|" + flow.value);
        return signature;
    }

    private static SidebarPanel panel(Engine engine, AtomicInteger saves) throws Exception
    {
        var storage = new Persistence(null, null, null, null, engine) {
            @Override boolean scheduleSave() { saves.incrementAndGet(); return true; }
            @Override SaveStatus saveStatus() { return SaveStatus.neverSaved(); }
        };
        return SwingTestSupport.onEdt(() -> {
            var panel = new SidebarPanel(engine, new GpManagerConfig() {}, null, null, storage);
            panel.mutationOwner = Runnable::run;
            return panel;
        });
    }
}
