package com.gpmanager;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * C4: a finished run's Ledger corrects its canonical Session with the same preview, basis guard
 * and undo. Saved copies, raids and the mixed Runs today view stay frozen, and no durable field
 * is added.
 */
public class HistoryCorrectionsC4Test
{
    private static final long NOW = 1_700_000_000_000L;
    private static final long DAY = 86_400_000L;
    private static final int BONES = 536;
    private static final int SHARK = 385;
    private static final int COINS = 995;

    private static Engine engine()
    {
        JsonCodec.bind(new Gson());
        return new Engine(changes ->
        {
            List<Flow> flows = new ArrayList<>();
            changes.forEach((id, quantity) -> flows.add(new Flow(id, "Item " + id, quantity, 100, quantity * 100)));
            return flows;
        }, new TransactionClassifier(), new GpManagerConfig()
        {
            @Override public int maxHistorySessions()
            {
                return 100;
            }
        });
    }

    private static Session run(Engine engine, String name)
    {
        engine.startCustom(name, NOW);
        return engine.session();
    }

    private static Transaction book(Session session, long at, TransactionType type, Context context,
        boolean counted, Confidence confidence, Flow... flows)
    {
        Transaction transaction = new Transaction(at, type, context, "", session.name(), counted,
            Arrays.asList(flows), confidence, "C4 fixture", null);
        session.addTransaction(transaction, 2_000, false);
        return transaction;
    }

    private static Transaction gain(Session session, long at, int item, String name, long quantity, int price)
    {
        return book(session, at, TransactionType.LOOT, Context.LOOT, true, Confidence.CONFIRMED,
            new Flow(item, name, quantity, price, quantity * price, PriceSource.GRAND_EXCHANGE));
    }

    private static Transaction review(Session session, long at, int item, String name, long quantity, int price)
    {
        return book(session, at, TransactionType.UNCERTAIN, Context.GENERIC, false, Confidence.UNCERTAIN,
            new Flow(item, name, quantity, price, quantity * price, PriceSource.GRAND_EXCHANGE));
    }

    private static LedgerData ledger(Engine engine, LedgerData.Scope scope, String id, String name)
    {
        return LedgerData.capture(engine, NOW + 60_000L, new LedgerData.Entry(scope, id, name));
    }

    @Test
    public void gainCostNeutralRemoveAndAteApplyToAFinishedRun()
    {
        Engine engine = engine();
        Session session = run(engine, "Vorkath");
        Transaction gain = gain(session, NOW + 1_000L, BONES, "Dragon bones", 2L, 1_000);
        Transaction madeGain = review(session, NOW + 2_000L, COINS, "Coins", 500L, 1);
        Transaction neutral = review(session, NOW + 3_000L, BONES, "Dragon bones", 1L, 1_000);
        Transaction removed = gain(session, NOW + 4_000L, 1_000_000, "Coins", 750L, 1);
        Transaction food = book(session, NOW + 5_000L, TransactionType.CONSUMPTION, Context.GENERIC, true,
            Confidence.UNCERTAIN, new Flow(SHARK, "Shark", -1L, 385, -385L));
        food.setAction(ActionKind.EAT);
        String id = session.id();
        engine.finishCustom(NOW + 10_000L);
        assertNotNull("the finished run is canonical history", engine.canonical(id));
        long before = engine.historyMetrics(id, NOW + 60_000L).net;

        assertTrue(engine.correctEntries(id, List.of(gain.id()), Correction.COST, "Ledger correction"));
        assertTrue(engine.correctEntries(id, List.of(madeGain.id()), Correction.REVENUE, "Ledger correction"));
        assertTrue(engine.correctEntries(id, List.of(neutral.id()), Correction.TRANSFER, "Ledger correction"));
        assertTrue(engine.correctEntries(id, List.of(removed.id()), Correction.IGNORE, "Ledger correction"));
        assertTrue(engine.correctEntries(id, List.of(food.id()), Correction.COST, "Review decision: ATE"));

        assertEquals(Correction.COST, session.lookup(gain.id()).correction());
        assertEquals(Correction.REVENUE, session.lookup(madeGain.id()).correction());
        assertEquals(Correction.TRANSFER, session.lookup(neutral.id()).correction());
        assertEquals(Correction.IGNORE, session.lookup(removed.id()).correction());
        assertEquals(Correction.COST, session.lookup(food.id()).correction());
        assertEquals("the run total follows its corrected receipts", before - 4_000 + 500 - 750,
            engine.historyMetrics(id, NOW + 60_000L).net);

        LedgerData data = ledger(engine, LedgerData.Scope.HISTORY, id, "Vorkath");
        assertFalse("a canonical finished run is editable", data.readonly);
        assertTrue("the Ate choice reads Ate",
            data.cost.groups.stream().anyMatch(group -> group.name.equals("Shark") && group.context.contains("Ate")));
        assertTrue("a removed receipt stays in the audit",
            data.corrected.stream().anyMatch(receipt -> receipt.transaction.equals(removed.id())));
    }

    @Test
    public void aFinishedRunSplitsAndUndoesAsOneChange()
    {
        Engine engine = engine();
        Session session = run(engine, "Vorkath");
        Transaction bones = gain(session, NOW + 1_000L, BONES, "Dragon bones", 4L, 1_000);
        String id = session.id();
        engine.finishCustom(NOW + 10_000L);
        long before = engine.historyMetrics(id, NOW + 60_000L).net;

        assertTrue(engine.splitItem(id, bones.id(), BONES, 1L, "Team share"));
        assertEquals(1L, session.lookup(bones.id()).quantity(BONES, true));
        assertEquals(before - 3_000L, engine.historyMetrics(id, NOW + 60_000L).net);

        assertTrue(engine.undoEdit(id));
        assertEquals(4L, session.lookup(bones.id()).quantity(BONES, true));
        assertEquals(before, engine.historyMetrics(id, NOW + 60_000L).net);
        assertFalse("one change has one undo", engine.undoEdit(id));
    }

    @Test
    public void theBasisGuardRefusesAFencedFinishedReceipt()
    {
        Engine engine = engine();
        Session session = run(engine, "Vorkath");
        Transaction bones = gain(session, NOW + 1_000L, BONES, "Dragon bones", 4L, 1_000);
        String id = session.id();
        engine.finishCustom(NOW + 10_000L);
        engine.basis.fenceRealized(BONES, NOW + 20_000L);
        long before = engine.historyMetrics(id, NOW + 60_000L).net;

        assertFalse("a later realization fences the split",
            engine.splitItem(id, bones.id(), BONES, 1L, "Team share"));
        assertEquals(4L, session.lookup(bones.id()).quantity(BONES, true));
        assertEquals(before, engine.historyMetrics(id, NOW + 60_000L).net);
    }

    @Test
    public void aPreEpochFinishedReviewCannotBackfillOwnership()
    {
        Session session = new Session("Old run", NOW, SessionMode.GENERAL);
        Transaction row = book(session, NOW - DAY, TransactionType.UNCERTAIN, Context.GENERIC, false,
            Confidence.UNCERTAIN, new Flow(BONES, "Dragon bones", 1L, 1_000, 1_000L,
                PriceSource.GRAND_EXCHANGE));
        session.close(NOW - DAY + 60_000L);
        SavedState state = new SavedState(null, null, Collections.singletonList(session));
        state.setTrackedBasis(null);
        Engine engine = engine();
        engine.restore(state, NOW);
        assertNotNull(engine.canonical(session.id()));

        assertFalse("a pre-epoch row may be displayed but not given ownership",
            engine.correctEntries(session.id(), List.of(row.id()), Correction.REVENUE, "Ledger correction"));
        assertFalse("no basis was created for it", engine.basis.stock.containsKey(BONES));
        assertEquals(Correction.AUTO, row.correction());
    }

    @Test
    public void aFinishedCorrectionSurvivesReloadAndKeepsItsUndo()
    {
        Engine engine = engine();
        Session session = run(engine, "Vorkath");
        Transaction bones = gain(session, NOW + 1_000L, BONES, "Dragon bones", 4L, 1_000);
        String id = session.id();
        engine.finishCustom(NOW + 10_000L);
        assertTrue(engine.splitItem(id, bones.id(), BONES, 2L, "Team share"));

        SavedState saved = SaveCopies.copy(engine.savedState());
        Engine restored = engine();
        restored.restore(saved, NOW + 120_000L);
        Session copy = restored.canonical(id);
        assertNotNull(copy);
        assertEquals(2L, copy.lookup(bones.id()).quantity(BONES, true));
        assertEquals(2_000L, restored.historyMetrics(id, NOW + 120_000L).net);

        assertTrue("the reloaded run keeps its one undo", restored.undoEdit(id));
        assertEquals(4L, copy.lookup(bones.id()).quantity(BONES, true));
        assertEquals(4_000L, restored.historyMetrics(id, NOW + 120_000L).net);
    }

    @Test
    public void aStaleDecisionPreviewNeverApplies()
    {
        Engine engine = engine();
        Session session = run(engine, "Vorkath");
        Transaction first = review(session, NOW + 1_000L, COINS, "Coins", 500L, 1);
        Transaction second = review(session, NOW + 2_000L, BONES, "Dragon bones", 1L, 1_000);
        String id = session.id();
        engine.finishCustom(NOW + 10_000L);
        Engine.DecisionPreview preview = engine.previewDecision(id, Decision.GAIN, row -> row != null
            && row.transaction.equals(first.id()), NOW + 60_000L);
        assertEquals(1, preview.rowCount());
        assertEquals(500L, preview.netDelta);

        assertTrue(engine.correctEntries(id, List.of(second.id()), Correction.IGNORE, "Ledger correction"));
        assertEquals("a revision change makes the preview stale", -1, engine.applyDecision(id, preview));
        assertEquals(Correction.AUTO, session.lookup(first.id()).correction());
    }

    @Test
    public void aFinishedRunsReviewRowsAreListedInItsLedger()
    {
        Engine engine = engine();
        Session session = run(engine, "Vorkath");
        review(session, NOW + 1_000L, COINS, "Coins", 500L, 1);
        String id = session.id();
        engine.finishCustom(NOW + 10_000L);

        LedgerData data = ledger(engine, LedgerData.Scope.HISTORY, id, "Vorkath");
        assertFalse(data.readonly);
        assertEquals("the finished run's Review row is in its own Ledger", 1, data.review.total);
        assertEquals(1, data.review.rows.size());
        assertEquals(id, data.review.rows.get(0).session);
    }

    @Test
    public void aFinishedReviewDecisionAppliesThroughItsPreviewAndUndoes()
    {
        Engine engine = engine();
        Session session = run(engine, "Vorkath");
        Transaction review = review(session, NOW + 1_000L, COINS, "Coins", 500L, 1);
        String id = session.id();
        engine.finishCustom(NOW + 10_000L);

        Engine.DecisionPreview preview = engine.previewDecision(id, Decision.GAIN,
            row -> row != null && row.transaction.equals(review.id()), NOW + 60_000L);
        assertEquals(1, preview.rowCount());
        assertEquals(500L, preview.netDelta);
        assertEquals(1, engine.applyDecision(id, preview));
        assertEquals(500L, engine.historyMetrics(id, NOW + 60_000L).net);
        assertTrue(engine.undoEdit(id));
        assertEquals(0L, engine.historyMetrics(id, NOW + 60_000L).net);
    }

    @Test
    public void aSessionIdNeverReachesAnotherRunsReceipt()
    {
        Engine engine = engine();
        Session first = run(engine, "First");
        Transaction firstRow = gain(first, NOW + 1_000L, BONES, "Dragon bones", 1L, 1_000);
        String firstId = first.id();
        engine.finishCustom(NOW + 10_000L);
        Session second = run(engine, "Second");
        Transaction secondRow = gain(second, NOW + 20_000L, BONES, "Dragon bones", 1L, 1_000);
        String secondId = second.id();

        assertFalse("a finished run cannot touch the live run's receipt",
            engine.correctEntries(firstId, List.of(secondRow.id()), Correction.IGNORE, "Ledger correction"));
        assertFalse("the live run cannot touch a finished run's receipt",
            engine.correctEntries(secondId, List.of(firstRow.id()), Correction.IGNORE, "Ledger correction"));
        assertEquals(Correction.AUTO, firstRow.correction());
        assertEquals(Correction.AUTO, secondRow.correction());
    }

    @Test
    public void aDeletedFinishedRunCannotBeCorrected()
    {
        Engine engine = engine();
        Session session = run(engine, "Vorkath");
        Transaction bones = gain(session, NOW + 1_000L, BONES, "Dragon bones", 2L, 1_000);
        String id = session.id();
        engine.finishCustom(NOW + 10_000L);
        Engine.DecisionPreview preview = engine.previewDecision(id, Decision.GAIN, row -> true, NOW + 60_000L);
        assertTrue(engine.deleteHistory(id));

        assertNull(engine.canonical(id));
        assertFalse(engine.correctEntries(id, List.of(bones.id()), Correction.IGNORE, "Ledger correction"));
        assertTrue("a vanished run never applies its old preview", engine.applyDecision(id, preview) < 0);
    }

    @Test
    public void savedCopiesRaidsAndTheMixedTodayViewStayReadOnly()
    {
        Engine engine = engine();
        Session session = run(engine, "Vorkath");
        Transaction bones = gain(session, NOW + 1_000L, BONES, "Dragon bones", 2L, 1_000);
        String id = session.id();
        engine.finishCustom(NOW + 10_000L);

        Session copy = SaveCopies.copy(engine.saved(id));
        engine.saved.add(new SavedState.SavedSession("saved:" + id, copy, Collections.emptyList()));
        LedgerData saved = ledger(engine, LedgerData.Scope.HISTORY, "saved:" + id, "Saved copy");
        assertTrue("a saved copy is frozen", saved.readonly);
        assertFalse(engine.correctEntries("saved:" + id, List.of(bones.id()), Correction.IGNORE, "Ledger correction"));
        assertEquals(Correction.AUTO, copy.lookup(bones.id()).correction());

        LedgerData today = ledger(engine, LedgerData.Scope.TODAY, null, null);
        assertTrue("Runs today mixes owners and stays read-only", today.readonly);
        assertNull("a mixed view has one correction target",
            LedgerData.correctionScope(engine, new LedgerData.Entry(LedgerData.Scope.TODAY, null, null)));

        LedgerData raid = ledger(engine, LedgerData.Scope.HISTORY, "raid:all", "Raid receipts");
        assertTrue("raid receipts are projections, never canonical sessions", raid.readonly);
        assertFalse(engine.correctEntries("raid:all", List.of(bones.id()), Correction.IGNORE, "Ledger correction"));
    }

    @Test
    public void aNewerFormatAndATodayMixCannotBeEdited()
    {
        Engine engine = engine();
        Session session = run(engine, "Vorkath");
        gain(session, NOW + 1_000L, BONES, "Dragon bones", 2L, 1_000);
        Session finished = SaveCopies.copy(session);
        finished.close(NOW + 10_000L);
        SavedState state = new SavedState(null, null, Collections.singletonList(finished));
        state.setFormatVersion(SavedState.CURRENT_FORMAT_VERSION + 1);
        engine.restore(state, NOW + 60_000L);

        assertTrue("a newer save format is display-only", engine.readOnly());
        assertTrue(ledger(engine, LedgerData.Scope.CURRENT_GRIND, null, null).readonly);
        assertFalse(engine.correctEntries(finished.id(), List.of(finished.transactions().get(0).id()),
            Correction.IGNORE, "Ledger correction"));
    }
}
