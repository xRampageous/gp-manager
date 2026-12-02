package com.gpmanager;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nullable;
import org.junit.Test;
import static com.gpmanager.MilestoneTest.onEdt;
import static org.junit.Assert.*;

/** The 1.8.0 Ledger upgrade: rows carry their unit economics. */
public class LedgerUpgradeTest {
    private static final long T0 = 1_700_000_000_000L;

    static Transaction booked(long at, TransactionType type, int itemId, String name, long quantity, int price) {
        return new Transaction(at, type, Context.GENERIC, "", "General", true,
            Collections.singletonList(new Flow(itemId, name, quantity, price, quantity * price)),
            Confidence.CONFIRMED, "test", null);
    }

    /** Costs book negative quantities; a positive sip or bite is a gain. */
    static Transaction spent(long at, int itemId, String name, long quantity, int price) {
        return booked(at, TransactionType.CONSUMPTION, itemId, name, -quantity, price);
    }

    static final class Noop implements LedgerPage.Actions {
        @Override public void openScopeMenu(javax.swing.JComponent anchor) { }
        @Override public void costViewChanged(LedgerData.CostView view) { }
        @Override public void searchChanged(String text) { }
        @Override public LedgerData.CorrectionPreview preview(String id, Correction decision) { return null; }
        @Override public LedgerPage.CorrectionOutcome correct(String id, Correction decision, long revision) { return LedgerPage.CorrectionOutcome.REFUSED; }
        @Override public void split(String id, java.util.function.BiConsumer<long[], LedgerData.CorrectionPreview> previewed) { }
        @Override public void undoEdit() { }
        @Override public void refresh() { }
        public void select(@Nullable String identifier, @Nullable String id, @Nullable String group) { }
    }

    static LedgerPage page(Engine engine, long at) throws Exception {
        return onEdt(() -> {
            LedgerPage created = new LedgerPage(new Noop(), id -> null);
            created.apply(LedgerData.capture(engine, at, LedgerData.Entry.current()));
            return created;
        });
    }

    @Test public void groupRowsCarryTheirCapturedAverage() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        engine.session().addTransaction(booked(T0 + 1_000L, TransactionType.LOOT, 536, "Dragon bones", 5, 2_000), 2_000, false);
        LedgerPage page = page(engine, T0 + 5_000L);
        String tip = page.income.rows.get(0).tip;
        assertTrue("the captured average rides the row: " + tip, tip.contains("avg +2,000 gp"));

        engine.session().addTransaction(booked(T0 + 8_000L, TransactionType.LOOT, 1753, "Green dragonhide", 1, 1_500), 2_000, false);
        LedgerPage two = page(engine, T0 + 9_000L);
        String single = two.income.rows.stream().filter(row -> row.name.equals("Green dragonhide"))
            .findFirst().orElseThrow().tip;
        assertFalse("a single unit never averages: " + single, single.contains("avg"));
    }
}
