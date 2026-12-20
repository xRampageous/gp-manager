package com.gpmanager;

import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Manual GP value edits on one Ledger receipt: direction, basis guard, audit, preview and Undo. */
public class ManualValueEditTest
{
    private static final long T0 = 1_700_000_000_000L;

    private static Engine engine(Settings config)
    {
        return new Engine(deltas -> List.of(), new TransactionClassifier(), config);
    }

    private static String part(Transaction transaction)
    {
        return Part.project(transaction).get(0).id;
    }

    @Test
    public void manualValueEditChangesTheReceiptAndUndoes()
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction bones = Tx.of(T0 + 1_000L, Kind.LOOT, Context.LOOT, "Vorkath", true,
            List.of(new Flow(536, "Dragon bones", 2L, 1_500L, 3_000L, Quote.GRAND_EXCHANGE)));
        engine.session().addTransaction(bones, 2_000, false);
        String part = part(bones);
        Ledger.Preview preview = Ledger.valuePreview(engine, null, bones.id(), part, 5_000L, T0 + 5_000L);
        assertNotNull("eligible receipt previews", preview);
        assertEquals(3_000L, preview.currentNet);
        assertEquals(5_000L, preview.afterNet);
        assertEquals(2_000L, preview.change);

        assertTrue("the edit applies", engine.editValue(null, bones.id(), part, 5_000L));
        assertEquals(5_000L, bones.flows().get(0).value);
        assertEquals(2_500L, bones.flows().get(0).unitPrice);
        assertEquals(Quote.MANUAL_OVERRIDE, bones.flows().get(0).source());
        assertTrue(Part.isValueEdit(bones));
        assertEquals(5_000L, engine.metrics(T0 + 5_000L).net);

        var ledger = Ledger.capture(engine, T0 + 5_000L, Ledger.Entry.current());
        assertTrue("the edited receipt is in Corrected",
            ledger.corrected.stream().anyMatch(row -> bones.id().equals(row.transaction)));

        assertTrue("Undo restores the original flows", engine.undoEdit(null));
        assertEquals(3_000L, bones.flows().get(0).value);
        assertEquals(Quote.GRAND_EXCHANGE, bones.flows().get(0).source());
        assertFalse(Part.isValueEdit(bones));
        assertEquals(3_000L, engine.metrics(T0 + 5_000L).net);
    }

    @Test
    public void manualValueEditChangesOnlyOneFlowInAMultiItemReceipt()
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction cast = Tx.of(T0 + 1_000L, Kind.CONSUMPTION, Context.PRODUCTION, "", true,
            List.of(new Flow(562, "Chaos rune", -4L, 100L, -400L, Quote.GRAND_EXCHANGE),
                new Flow(560, "Death rune", -2L, 100L, -200L, Quote.GRAND_EXCHANGE)));
        engine.session().addTransaction(cast, 2_000, false);
        String chaos = Part.project(cast).stream()
            .filter(entry -> entry.item == 562).findFirst().orElseThrow().id;
        assertEquals(-600L, engine.metrics(T0 + 5_000L).net);

        assertTrue(engine.editValue(null, cast.id(), chaos, 1_000L));
        assertEquals(-1_000L, cast.flows().get(0).value);
        assertEquals(-200L, cast.flows().get(1).value);
        assertEquals(-1_200L, engine.metrics(T0 + 5_000L).net);
    }

    @Test
    public void manualValueEditKeepsANormalizedDosePairTogether()
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction drink = Tx.of(T0 + 1_000L, Kind.CONSUMPTION, Context.GENERIC, "Drank", true,
            List.of(new Flow(2434, "Prayer potion(4)", -1L, 1_000L, -1_000L, Quote.GRAND_EXCHANGE),
                new Flow(139, "Prayer potion(3)", 1L, 750L, 750L, Quote.GRAND_EXCHANGE)));
        drink.setAction(Verb.DRINK);
        engine.session().addTransaction(drink, 2_000, false);
        var rows = Part.project(drink);
        assertEquals(1, rows.size());
        String dose = rows.get(0).id;

        assertTrue(engine.editValue(null, drink.id(), dose, 400L));
        assertEquals(-1_150L, drink.flows().get(0).value);
        assertEquals(750L, drink.flows().get(1).value);
        assertEquals(Quote.MANUAL_OVERRIDE, drink.flows().get(0).source());
        assertEquals(Quote.MANUAL_OVERRIDE, drink.flows().get(1).source());
        assertEquals(1, Part.project(drink).size());
        assertEquals(-400L, Part.project(drink).get(0).value);
        assertEquals(-400L, engine.metrics(T0 + 5_000L).net);
    }

    @Test
    public void manualValueEditRefusesMarketNeutralAndReadOnlyScopes()
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction trade = Tx.of(T0 + 1_000L, Kind.TRADE, Context.MARKET, "Grand Exchange", true,
            List.of(new Flow(561, "Nature rune", 1L, 100L, 100L, Quote.GRAND_EXCHANGE),
                new Flow(995, "Coins", -100L, 1L, -100L, Quote.FACE_VALUE)));
        Transaction transfer = Tx.of(T0 + 2_000L, Kind.TRANSFER, Context.TRANSFER, "Bank", false,
            List.of(new Flow(536, "Dragon bones", 1L, 100L, 100L, Quote.GRAND_EXCHANGE)));
        engine.session().addTransaction(trade, 2_000, false);
        engine.session().addTransaction(transfer, 2_000, false);

        assertFalse(engine.editValue(null, trade.id(), part(trade), 500L));
        assertFalse(engine.editValue(null, transfer.id(), part(transfer), 500L));

        Transaction bones = Tx.of(T0 + 3_000L, Kind.LOOT, Context.LOOT, "Vorkath", true,
            List.of(new Flow(536, "Dragon bones", 1L, 100L, 100L, Quote.GRAND_EXCHANGE)));
        engine.session().addTransaction(bones, 2_000, false);
        String part = part(bones);
        engine.locked = true;
        assertFalse("a read-only profile refuses edits", engine.editValue(null, bones.id(), part, 500L));
        assertEquals(100L, bones.flows().get(0).value);
    }
}
