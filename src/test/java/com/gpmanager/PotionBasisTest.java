package com.gpmanager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** A half-drunk potion keeps one dose-family price, never a Review or a lost basis. */
public class PotionBasisTest
{
    private static final int PRAYER_4 = ItemID._4DOSEPRAYERRESTORE;
    private static final int PRAYER_3 = ItemID._3DOSEPRAYERRESTORE;
    private static final int VIAL = ItemID.VIAL_EMPTY;

    @Test
    public void drinkingOneDoseUsesTheFamilyQuoteAndNeedsNoReview()
    {
        JsonCodec.bind(new com.google.gson.Gson());
        Engine engine = new Engine(deltas ->
        {
            List<Flow> flows = new ArrayList<>();
            deltas.forEach((id, quantity) -> {
                String name = id == PRAYER_4 ? "Prayer potion(4)"
                    : id == PRAYER_3 ? "Prayer potion(3)" : "Vial";
                long price = id == PRAYER_4 ? 9_800 : id == PRAYER_3 ? 7_400 : 3;
                flows.add(new Flow(id, name, quantity, price, quantity * price, PriceSource.GRAND_EXCHANGE));
            });
            return flows;
        }, new TransactionClassifier(), new GpManagerConfig()
        {
            @Override public int stabilizationTicks() { return 2; }
        });
        engine.ensureSession(1_000_000L);
        engine.setBaseline(new Snapshot(Map.of(PRAYER_4, 1L)));
        Transaction acquired = new Transaction(1_000_000L, TransactionType.GAIN, Context.GENERIC,
            "", "", true, List.of(new Flow(PRAYER_4, "Prayer potion(4)", 1, 9_800, 9_800,
            PriceSource.GRAND_EXCHANGE)), Confidence.CONFIRMED, "", null);
        engine.basis.onAdded(acquired, false);
        assertEquals(1L, engine.basis.known(PRAYER_4).availableQty);
        assertEquals(9_800L, engine.basis.known(PRAYER_4).availableBasisGp);
        engine.noteConsume(PRAYER_4, 6, false, ActionKind.DRINK, null);
        engine.markDirty();
        for (int tick = 1; tick <= 5; tick++)
            engine.processIfDirty(
                new Snapshot(Map.of(PRAYER_3, 1L, VIAL, 1L)),
                1_000_000L + tick * 600L, null);

        Transaction row = engine.session().transactions().get(0);
        assertEquals(TransactionType.CONSUMPTION, row.type());
        assertFalse(ReviewRules.needsReview(row));
        assertTrue(row.flows().stream().anyMatch(flow -> flow.item == PRAYER_4 && flow.cost()));
        assertEquals(0L, engine.basis.known(PRAYER_4).availableQty);
        assertEquals(1L, engine.basis.known(PRAYER_3).availableQty);
        assertEquals(0L, engine.session().transactions().stream()
            .filter(ReviewRules::needsReview).count());
    }
}
