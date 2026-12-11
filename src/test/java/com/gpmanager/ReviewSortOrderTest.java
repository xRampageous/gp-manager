package com.gpmanager;

import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** Owner 1.9.0: Review rows read alphabetically; the engine's newest-first order stays intact. */
public class ReviewSortOrderTest
{
    private static final long T0 = 1_700_000_000_000L;

    @Test
    public void reviewRowsSortByFirstItemCaseInsensitiveAndStayNewestFirstWithinAName() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Review sort", T0);
        Transaction zebra = uncertain("Zebra", null, T0 - 4_000L);
        Transaction olderApple = uncertain("apple", "Aaa", T0 - 3_000L);
        Transaction banana = uncertain("Banana", null, T0 - 2_000L);
        Transaction newerApple = uncertain("apple", "Zzz", T0 - 1_000L);
        for (Transaction transaction : Arrays.asList(zebra, olderApple, banana, newerApple))
            engine.session().addTransaction(transaction, 2_000, false);

        LedgerData data = LedgerData.capture(engine, T0 + 10_000L,
            new LedgerData.Entry(LedgerData.Scope.CURRENT_GRIND, null, null,
                LedgerData.CostView.ALL, "", null, null, null, null));
        LedgerPage page = onEdt(() ->
        {
            LedgerPage created = new LedgerPage(new NoopActions(), id -> null);
            created.apply(data);
            return created;
        });

        assertEquals("case-insensitive by first item; equal names keep newest first",
            Arrays.asList(newerApple.id(), olderApple.id(), banana.id(), zebra.id()),
            onEdt(() -> TableRows.keys(page.body(), "(!) REVIEW")));
        assertEquals("the engine's newest-first review order is untouched",
            Arrays.asList(newerApple.id(), banana.id(), olderApple.id(), zebra.id()),
            engine.getReviewRows().stream().map(row -> row.transaction).collect(Collectors.toList()));
    }

    private static Transaction uncertain(String item, String second, long at)
    {
        java.util.List<Flow> flows = new java.util.ArrayList<>();
        flows.add(new Flow(item.hashCode(), item, 1L, 0, 0L, PriceSource.UNPRICED));
        // A second item proves only the first names the sort key.
        if (second != null) flows.add(new Flow(second.hashCode(), second, 1L, 0, 0L, PriceSource.UNPRICED));
        return new Transaction(at, TransactionType.UNCERTAIN, Context.GENERIC,
            "Uncertain item change", "Testing", false, flows,
            Confidence.UNCERTAIN, "why", null);
    }

    private static <T> T onEdt(Callable<T> callable) throws Exception
    {
        if (javax.swing.SwingUtilities.isEventDispatchThread()) return callable.call();
        AtomicReference<T> value = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        javax.swing.SwingUtilities.invokeAndWait(() ->
        {
            try { value.set(callable.call()); }
            catch (Throwable ex) { failure.set(ex); }
        });
        if (failure.get() != null) throw new AssertionError(failure.get());
        return value.get();
    }

    private static final class NoopActions implements LedgerPage.Actions
    {
        @Override public void openScopeMenu(javax.swing.JComponent anchor) { }
        @Override public void costViewChanged(LedgerData.CostView view) { }
        @Override public void searchChanged(String text) { }
        @Override public LedgerData.CorrectionPreview preview(String id, Correction correction) { return null; }
        @Override public LedgerPage.CorrectionOutcome correct(String id, Correction correction, long previewRevision)
        { return LedgerPage.CorrectionOutcome.REFUSED; }
        @Override public void split(String id, java.util.function.BiConsumer<long[], LedgerData.CorrectionPreview> previewed) { }
        @Override public void undoEdit() { }
        @Override public void refresh() { }
    }
}
