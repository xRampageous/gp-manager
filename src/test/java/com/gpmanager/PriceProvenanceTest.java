package com.gpmanager;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Owner 1.9.0: a priced receipt names the provenance of its unit price. */
public class PriceProvenanceTest
{
    private static final long T0 = 1_700_000_000_000L;

    private static Model session()
    {
        Model engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        return engine;
    }

    private static Book capture(Model engine, String transactionId)
    {
        return capture(engine, transactionId, Book.Cost.SUPPLIES, null);
    }

    private static Book capture(Model engine, String transactionId, Book.Cost view,
        String receiptId)
    {
        return Book.capture(engine, T0 + 10_000L,
            new Book.Entry(Book.Scope.CURRENT_GRIND, null, null, view, "",
                transactionId, receiptId, null, null));
    }

    private static BookPage receiptPage(Book data) throws Exception
    {
        return edt(() ->
        {
            BookPage created = new BookPage(new NoopActions(), id -> null);
            created.apply(data);
            return created;
        });
    }

    private static List<String> detailLabels(Model engine, Transaction transaction, Book.Cost view)
        throws Exception
    {
        engine.session().addTransaction(transaction, 2_000, false);
        return labels(receiptPage(capture(engine, transaction.id(), view, null)));
    }

    private static List<String> labels(Model engine, String transactionId, Book.Cost view,
        String receiptId) throws Exception
    {
        return labels(receiptPage(capture(engine, transactionId, view, receiptId)));
    }

    private static Transaction priced(String name, long delta, long unit, Quote source)
    {
        return priced(526, name, delta, unit, source);
    }

    private static Transaction priced(int item, String name, long delta, long unit, Quote source)
    {
        return new Transaction(T0 + 1_000L, Kind.CONSUMPTION, Context.GENERIC,
            "", "Vorkath", true, Arrays.asList(
                new Flow(item, name, delta, unit, delta * unit, source)),
            Confidence.CONFIRMED, "Loot", null);
    }

    private static void assertSource(Model engine, Transaction transaction, Quote source)
        throws Exception
    {
        List<String> labels = detailLabels(engine, transaction, Book.Cost.SUPPLIES);
        assertTrue("Price source row present: " + labels, labels.contains("Price source"));
        assertTrue("source value present: " + labels, labels.contains(source.toString()));
    }

    @Test
    public void geQuoteShowsPriceSource() throws Exception
    {
        Transaction tx = priced("Chaos rune", -5L, 100L, Quote.GRAND_EXCHANGE);
        assertSource(session(), tx, Quote.GRAND_EXCHANGE);
    }

    @Test
    public void manualOverrideShowsManual() throws Exception
    {
        Transaction tx = priced("Bones", -1L, 100L, Quote.MANUAL_OVERRIDE);
        assertSource(session(), tx, Quote.MANUAL_OVERRIDE);
    }

    @Test
    public void highAlchemyShowsHighAlchemy() throws Exception
    {
        Transaction tx = priced("Old school bond (untradeable)", -1L, 1_200_000L, Quote.HIGH_ALCHEMY);
        assertSource(session(), tx, Quote.HIGH_ALCHEMY);
    }

    @Test
    public void faceValueShowsFaceValue() throws Exception
    {
        Transaction tx = priced(995, "Coins", -5L, 1L, Quote.FACE_VALUE);
        assertSource(session(), tx, Quote.FACE_VALUE);
    }

    @Test
    public void unpricedShowsUnpriced() throws Exception
    {
        Transaction tx = priced("Mystery token", -1L, 0L, Quote.UNPRICED);
        assertSource(session(), tx, Quote.UNPRICED);
    }

    @Test
    public void deferredClaimShowsClaimOnOpen() throws Exception
    {
        Model engine = session();
        Transaction claim = new Transaction(T0 + 1_000L, Kind.CONSUMPTION, Context.GENERIC,
            "Open clue box", "Clues", true, Arrays.asList(
                new Flow(1, "Clue box", -1L, 0, 0L, Quote.DEFERRED_CLAIM),
                new Flow(995, "Coins", 500_000L, 1, 500_000L, Quote.FACE_VALUE)),
            Confidence.CONFIRMED, "Claim", null);
        engine.session().addTransaction(claim, 2_000, false);

        Book data = capture(engine, claim.id(), Book.Cost.ALL, null);
        assertNotNull("claim detail opens", data.detail);
        var spend = data.detail.entries.stream()
            .filter(receipt -> receipt.priceSource == Quote.DEFERRED_CLAIM)
            .findFirst().orElse(null);
        assertNotNull("the deferred spend keeps its source: " + data.detail.entries, spend);

        List<String> labels = labels(engine, claim.id(), Book.Cost.ALL, spend.id);
        assertTrue("Price source row present: " + labels, labels.contains("Price source"));
        assertTrue("deferred label present: " + labels, labels.contains("Claim on open"));
    }

    @Test
    public void chargeReceiptKeepsOnlyItsPriceRow() throws Exception
    {
        Model engine = session();
        Transaction charge = new Transaction(T0 + 1_000L, Kind.CONSUMPTION, Context.GENERIC,
            "Estimated charge use \u00b7 Trident of the Seas", "Vorkath", true, Arrays.asList(
                new Flow(560, "Death rune", -1L, 100, -100L, Quote.GRAND_EXCHANGE)),
            Confidence.LIKELY, "Estimated", null);
        charge.setAction(Verb.CAST);

        List<String> labels = detailLabels(engine, charge, Book.Cost.CHARGES);
        assertTrue("the long-standing Price row stays: " + labels, labels.contains("Price"));
        assertTrue("its captured unit price stays: " + labels,
            labels.contains("100 gp each \u00b7 RuneLite market"));
        assertFalse("a charge receipt never gains the new row: " + labels,
            labels.contains("Price source"));
    }

    @Test
    public void noteReceiptShowsNoPriceSource() throws Exception
    {
        Transaction note = new Transaction(T0 + 1_000L, Kind.CONSUMPTION, Context.GENERIC,
            "Manual note", "Vorkath", true, List.of(),
            Confidence.CONFIRMED, "Note", null);
        List<String> labels = detailLabels(session(), note, Book.Cost.ALL);
        assertFalse("a flow-less note has no priced source: " + labels, labels.contains("Price source"));
    }

    private static <T> T edt(java.util.concurrent.Callable<T> callable) throws Exception
    {
        if (javax.swing.SwingUtilities.isEventDispatchThread()) return callable.call();
        java.util.concurrent.atomic.AtomicReference<T> value =
            new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicReference<Throwable> failure =
            new java.util.concurrent.atomic.AtomicReference<>();
        javax.swing.SwingUtilities.invokeAndWait(() ->
        {
            try { value.set(callable.call()); }
            catch (Throwable ex) { failure.set(ex); }
        });
        if (failure.get() != null) throw new AssertionError(failure.get());
        return value.get();
    }

    private static List<String> labels(BookPage page) throws Exception
    {
        return edt(() -> {
            List<String> out = new java.util.ArrayList<>();
            walk(page.body(), out);
            return out;
        });
    }

    private static void walk(java.awt.Component c, List<String> out)
    {
        if (c instanceof javax.swing.JLabel)
        {
            String t = ((javax.swing.JLabel) c).getText();
            if (t != null && !t.isEmpty()) out.add(t);
        }
        if (c instanceof java.awt.Container)
            for (java.awt.Component ch : ((java.awt.Container) c).getComponents()) walk(ch, out);
    }

    private static final class NoopActions implements BookPage.Actions
    {
        @Override public void openScopeMenu(javax.swing.JComponent anchor) { }
        @Override public void costViewChanged(Book.Cost view) { }
        @Override public void searchChanged(String text) { }
        @Override public Book.Preview preview(String id, Correction fix) { return null; }
        @Override public BookPage.CorrectionOutcome correct(String id, Correction fix, long previewRevision)
        { return BookPage.CorrectionOutcome.REFUSED; }
        @Override public void split(String id, java.util.function.BiConsumer<long[], Book.Preview> previewed) { }
        @Override public void undoEdit() { }
        @Override public void refresh() { }
    }
}
