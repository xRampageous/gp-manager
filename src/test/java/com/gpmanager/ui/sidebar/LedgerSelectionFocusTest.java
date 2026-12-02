package com.gpmanager;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * A Ledger navigation selection carries only what was clicked. A Corrected or Review deep link
 * lands its audit section once; the next ordinary row never inherits it, and a review choice
 * never outlives the row that showed it.
 */
public class LedgerSelectionFocusTest {
    private static final long T0 = 1_700_000_000_000L;

    /** State before the fix: the corrected table stays forced after Back, so Hide does nothing. */
    @Test public void aCorrectedVisitLeavesNoCorrectedFocusBehind() throws Exception {
        var engine = session();
        var removed = gain(T0 + 1_000, "Willow logs", 1519, 1, 100, 120);
        removed.applyCorrection(Correction.IGNORE, "excluded");
        engine.session().addTransaction(removed, 2_000, false);
        engine.session().addTransaction(gain(T0 + 2_000, "Dragon bones", 536, 1, 100, 100), 2_000, false);
        var harness = new Harness(engine, T0 + 50_000, entry());
        var page = harness.attach();

        onEdt(() -> { clickItem(page.moreMenu(), "Show corrected"); return null; });
        assertTrue("Show corrected opens the audit table",
                onEdt(() -> labels(page.body())).stream().anyMatch(label -> label.startsWith("CORRECTED \u00b7 1")));

        onEdt(() -> { page.corrected.rows.get(0).open.run(); return null; });
        assertEquals("the corrected deep link still opens its removed receipt", removed.id(),
                onEdt(() -> page.data.detail.exact.transaction));

        onEdt(() -> { harness.back(); return null; });
        assertFalse(onEdt(() -> page.data.detail != null));
        onEdt(() -> { clickItem(page.moreMenu(), "Hide corrected"); return null; });
        assertFalse("a corrected visit must not keep the audit table forced",
                onEdt(() -> labels(page.body())).stream().anyMatch(label -> label.startsWith("CORRECTED")));
    }

    /** A stale Corrected focus would resolve an ordinary group against the audit projection. */
    @Test public void anOrdinaryRowAfterACorrectedVisitListsOnlyItsOrdinaryReceipts() throws Exception {
        var engine = session();
        var removed = gain(T0 + 1_000, "Dragon bones", 536, 2, 100, 200);
        removed.applyCorrection(Correction.IGNORE, "excluded");
        engine.session().addTransaction(removed, 2_000, false);
        engine.session().addTransaction(gain(T0 + 2_000, "Dragon bones", 536, 1, 100, 100), 2_000, false);
        var harness = new Harness(engine, T0 + 50_000, entry());
        var page = harness.attach();

        onEdt(() -> { clickItem(page.moreMenu(), "Show corrected"); return null; });
        onEdt(() -> { page.corrected.rows.get(0).open.run(); return null; });
        assertEquals("the audit row opens the removed booking", removed.id(),
                onEdt(() -> page.data.detail.exact.transaction));
        onEdt(() -> { harness.back(); return null; });

        onEdt(() -> { page.income.rows.get(0).open.run(); return null; });
        assertNull("an ordinary row never inherits the audit focus",
                onEdt(() -> page.data.entry.focusAudit));
        assertEquals("an ordinary row resolves from the ordinary projection only", 1,
                (int) onEdt(() -> page.data.detail.entries.size()));
        assertTrue("the removed sibling must not reappear in a normal detail",
                onEdt(() -> page.data.detail.entries).stream()
                        .noneMatch(receipt -> receipt.transaction.equals(removed.id())));
    }

    /** The Live review deep link opens its row once; the next scope starts on ordinary tables. */
    @Test public void aReviewDeepLinkDoesNotForceReviewOntoTheNextScope() throws Exception {
        var engine = session();
        var uncertain = uncertain(T0 + 1_000);
        engine.session().addTransaction(uncertain, 2_000, false);
        engine.session().addTransaction(gain(T0 + 2_000, "Dragon bones", 536, 1, 100, 100), 2_000, false);
        var recent = LiveSnapshot.capture(engine, T0 + 50_000, LiveContext.NONE).recent.stream()
                .filter(row -> row.ledgerReview).findFirst().orElseThrow();
        var harness = new Harness(engine, T0 + 50_000, LivePage.entryFor(recent));
        var page = harness.attach();

        assertEquals("the review deep link still opens its row", uncertain.id(),
                onEdt(() -> page.data.detail.exact.transaction));

        onEdt(() -> { harness.back(); return null; });
        assertNull("leaving the review row clears its audit focus", onEdt(() -> page.data.entry.focusAudit));
        onEdt(() -> { engine.finishCustom(T0 + 40_000); engine.startCustom("Next", T0 + 45_000); return null; });
        onEdt(() -> { harness.back(); return null; });
        assertFalse("Review is a deep link, not a sticky mode",
                onEdt(() -> labels(page.body())).stream().anyMatch(label -> label.contains("REVIEW")));
    }

    /** A review decision panel belongs to its selected row, not to the page forever. */
    @Test public void aReviewChoiceDoesNotSurviveLeavingTheRow() throws Exception {
        var engine = session();
        engine.session().addTransaction(uncertain(T0 + 1_000), 2_000, false);
        engine.session().addTransaction(gain(T0 + 2_000, "Dragon bones", 536, 1, 100, 100), 2_000, false);
        var harness = new Harness(engine, T0 + 50_000, entry());
        var page = harness.attach();

        onEdt(() -> { page.review.rows.get(0).open.run(); return null; });
        assertTrue("selecting the review row shows its decision panel",
                onEdt(() -> labels(page.body())).contains("Loss"));

        onEdt(() -> { page.income.rows.get(0).open.run(); return null; });
        onEdt(() -> { harness.back(); return null; });

        assertEquals("leaving the row clears its review choice", "", onEdt(() -> page.reviewSelected));
        assertFalse("the decision panel must not reappear after Back",
                onEdt(() -> labels(page.body())).contains("Loss"));
    }

    private static final class Harness implements LedgerPage.Actions {
        final Engine engine; final long now; LedgerData.Entry entry; LedgerPage page;

        Harness(Engine engine, long now, LedgerData.Entry entry) {
            this.engine = engine; this.now = now; this.entry = entry;
        }

        LedgerPage attach() throws Exception {
            return onEdt(() -> { page = new LedgerPage(this, id -> null); page.apply(data()); return page; });
        }

        LedgerData data() {
            return LedgerData.capture(engine, now, entry);
        }

        void back() {
            select(null, null, null);
        }

        @Override public void select(String transactionId, String contribId, String groupId) {
            choose(transactionId, contribId, groupId, null);
        }

        @Override public void select(String transactionId, String contribId, String groupId,
                LedgerData.Audit focusAudit) {
            choose(transactionId, contribId, groupId, focusAudit);
        }

        private void choose(String transactionId, String contribId, String groupId,
                LedgerData.Audit focusAudit) {
            entry = entry.withSelection(transactionId, contribId, groupId);
            if (focusAudit != null) entry = entry.withAudit(focusAudit);
            page.apply(data());
        }

        @Override public void openScopeMenu(JComponent anchor) { }
        @Override public void costViewChanged(LedgerData.CostView view) { }
        @Override public void searchChanged(String text) { }
        @Override public LedgerData.CorrectionPreview preview(String id, Correction correction) { return null; }
        @Override public LedgerPage.CorrectionOutcome correct(String id, Correction correction, long revision) {
            return LedgerPage.CorrectionOutcome.REFUSED;
        }
        @Override public void split(String id, java.util.function.BiConsumer<long[], LedgerData.CorrectionPreview> previewed) { }
        @Override public void undoEdit() { }
        @Override public void refresh() { }
    }

    private static Engine session() {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        return engine;
    }

    private static LedgerData.Entry entry() {
        return new LedgerData.Entry(LedgerData.Scope.CURRENT_GRIND, null, null,
                LedgerData.CostView.SUPPLIES, "", null, null, null, null);
    }

    private static Transaction gain(long at, String name, int itemId, long quantity, int unitPrice, long value) {
        return new Transaction(at, TransactionType.GAIN, Context.GENERIC, "", "Vorkath", true,
                List.of(new Flow(itemId, name, quantity, unitPrice, value, PriceSource.GRAND_EXCHANGE)),
                Confidence.LIKELY, "Test gain", null);
    }

    private static Transaction uncertain(long at) {
        return new Transaction(at, TransactionType.UNCERTAIN, Context.GENERIC, "", "Vorkath", true,
                List.of(new Flow(777, "Unknown rune", -1L, 50, -50L)),
                Confidence.UNCERTAIN, "Awaiting a decision", null);
    }

    private static boolean clickItem(JPopupMenu menu, String textPrefix) {
        for (Component item : menu.getComponents())
            if (item instanceof JMenuItem && ((JMenuItem) item).getText().startsWith(textPrefix)) {
                ((JMenuItem) item).doClick(); return true;
            }
        return false;
    }

    private static List<String> labels(Component component) {
        List<String> out = new ArrayList<>(); walk(component, out); return out;
    }

    private static void walk(Component component, List<String> out) {
        if (component instanceof JLabel) {
            String text = ((JLabel) component).getText(); if (text != null && !text.isEmpty()) out.add(text);
        }
        if (component instanceof AbstractButton) {
            String text = ((AbstractButton) component).getText(); if (text != null && !text.isEmpty()) out.add(text);
        }
        if (component instanceof Container)
            for (Component child : ((Container) component).getComponents()) walk(child, out);
    }

    private static <T> T onEdt(java.util.concurrent.Callable<T> callable) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) return callable.call();
        AtomicReference<T> value = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            try { value.set(callable.call()); } catch (Throwable ex) { failure.set(ex); }
        });
        if (failure.get() != null) throw new AssertionError(failure.get());
        return value.get();
    }
}
