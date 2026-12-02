package com.gpmanager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The Motherlode sack claim books from the game's own loot event (owner recording
 * 20261119-071357: 73 exact events; inventory sampling booked only ~38-46%). The claim's
 * sampled arrivals retire against a short per-item credit so nothing double-books, and a
 * gem container's items stay with the chat path that already books them (owner: dropped
 * gems intentionally, so a second event leg would invent income).
 */
public class MlmClaimExactnessTest
{
    private static final int COAL = ItemID.COAL;
    private static final int GOLD_ORE = 444; // gameval GOLD_ORE, the recording's claim ore
    private static final int PAYDIRT = ItemID.PAYDIRT;
    private static final int GEM = 1625; // a gem_containers id (GEM_POUCH row)

    private static final Map<Integer, String> NAMES = Map.of(
        COAL, "Coal", GOLD_ORE, "Gold ore", PAYDIRT, "Pay-dirt", GEM, "Uncut gem");
    private static final Map<Integer, Integer> PRICES = Map.of(
        COAL, 100, GOLD_ORE, 200, PAYDIRT, 1, GEM, 300);

    private static final class Harness
    {
        final Engine engine;
        long now = 1_000_000_000L;

        Harness()
        {
            engine = new Engine(deltas ->
            {
                List<Flow> flows = new ArrayList<>();
                deltas.forEach((id, quantity) -> flows.add(
                    new Flow(id, NAMES.get(id), quantity, PRICES.get(id), quantity * PRICES.get(id))));
                return flows;
            }, new TransactionClassifier(), new GpManagerConfig()
            {
            });
            engine.ensureSession(1_000_000_000L);
            engine.setBaseline(new Snapshot(new HashMap<>()));
        }

        Transaction claim(Map<Integer, Long> items)
        {
            now += 600L;
            return engine.mlmClaimed(items, now);
        }

        /** The recorded order: the container change marks dirty, the event lands, the tick commits. */
        Transaction settleAfterClaim(Map<Integer, Long> after, boolean dirtyFirst)
        {
            if (dirtyFirst)
            {
                engine.markDirty();
                return claimThenCommit(after);
            }
            return claimThenCommit(after);
        }

        private Transaction claimThenCommit(Map<Integer, Long> after)
        {
            now += 600L;
            Transaction result = null;
            for (int tick = 1; tick <= 3; tick++)
            {
                now += 600L;
                Transaction settled = engine.processIfDirty(new Snapshot(new HashMap<>(after)), now, null);
                if (settled != null)
                {
                    result = settled;
                }
            }
            return result;
        }

        long net()
        {
            return engine.metrics(now).net;
        }

        List<Transaction> counted()
        {
            List<Transaction> out = new ArrayList<>();
            for (Transaction transaction : engine.session().transactions())
            {
                if (transaction != null && transaction.counts())
                {
                    out.add(transaction);
                }
            }
            return out;
        }
    }

    private static long quantity(Transaction transaction, int itemId)
    {
        for (Flow flow : transaction.flows())
        {
            if (flow.item == itemId)
            {
                return flow.quantity;
            }
        }
        return 0L;
    }

    @Test
    public void theSackClaimBooksExactContents()
    {
        Harness h = new Harness();
        Transaction claim = h.claim(Map.of(COAL, 22L, GOLD_ORE, 12L));

        assertTrue(claim != null && claim.counts());
        assertEquals(2, claim.flows().size());
        assertEquals(22L, quantity(claim, COAL));
        assertEquals(12L, quantity(claim, GOLD_ORE));
        assertEquals("the exact claim values", 22L * 100L + 12L * 200L, h.net());
    }

    @Test
    public void aSampledArrivalOfTheSameClaimNeverDoubleBooks()
    {
        Harness h = new Harness();
        h.claim(Map.of(COAL, 22L));

        Transaction settled = h.settleAfterClaim(new HashMap<>(Map.of(COAL, 22L)), true);

        assertEquals("the sampled arrival retires against the event's credit", 1, h.counted().size());
        assertEquals("no settle row joins the claim", settled, null);
        assertEquals(22L * 100L, h.net());
    }

    @Test
    public void coalescedClaimsAccumulateTheirCredit()
    {
        Harness h = new Harness();
        h.claim(Map.of(COAL, 10L));
        h.claim(Map.of(COAL, 8L));

        h.settleAfterClaim(new HashMap<>(Map.of(COAL, 18L)), false);

        assertEquals("both claims book, the combined arrival retires against both", 2, h.counted().size());
        assertEquals(18L * 100L, h.net());
    }

    @Test
    public void anUnsampledClaimCreditExpiresByItsWindow()
    {
        Harness h = new Harness();
        h.claim(Map.of(COAL, 22L));
        // The window passes with no sampled arrival (ore went straight to the deposit box):
        // idle game ticks sweep the expired credit without settling anything.
        for (int idle = 1; idle <= 8; idle++)
        {
            h.engine.processIfDirty(new Snapshot(new HashMap<>()), h.now += 600L, null);
        }

        h.settleAfterClaim(new HashMap<>(Map.of(COAL, 22L)), true);

        assertEquals("an expired credit never absorbs a later, unrelated gain", 2, h.counted().size());
        assertEquals(44L * 100L, h.net());
    }

    @Test
    public void anOwnerBoundaryDropsTheClaimCredit()
    {
        Harness h = new Harness();
        h.claim(Map.of(COAL, 5L));
        h.engine.resetSignals(false);
        h.engine.setBaseline(new Snapshot(new HashMap<>()));

        h.settleAfterClaim(new HashMap<>(Map.of(COAL, 5L)), true);

        assertEquals("a boundary-cleared credit never absorbs the next session's gain", 2, h.counted().size());
        assertEquals(10L * 100L, h.net());
    }

    @Test
    public void aRepeatedEventWithinOneTickBooksOnce()
    {
        Harness h = new Harness();
        h.claim(Map.of(COAL, 22L));
        // The same event replayed within one client tick is one claim.
        h.now += 200L;
        assertNull(h.engine.mlmClaimed(Map.of(COAL, 22L), h.now));
        // A later, identical legitimate claim is a second row (positive control).
        Transaction second = h.claim(Map.of(COAL, 22L));

        assertTrue(second != null && second.counts());
        assertEquals(2, h.counted().size());
        assertEquals(44L * 100L, h.net());
    }

    @Test
    public void aGemOnlyEventBooksNothing()
    {
        Harness h = new Harness();
        assertNull(h.claim(Map.of(GEM, 1L)));
        assertTrue("the chat path owns gems; the event path stays silent",
            h.engine.session().transactions().isEmpty());
    }

    @Test
    public void aClaimWithStripIdsAndGemsFiltersToTheOres()
    {
        Harness h = new Harness();
        Transaction claim = h.claim(new HashMap<>(Map.of(COAL, 22L, PAYDIRT, 28L, GEM, 1L)));

        assertTrue(claim != null && claim.counts());
        assertEquals("pay-dirt strips and the gem belongs to the chat path", 1, claim.flows().size());
        assertEquals(22L, quantity(claim, COAL));
        assertEquals(22L * 100L, h.net());
    }

    @Test
    public void marketAndTransferSettlesNeverAbsorbClaimCredit()
    {
        Harness h = new Harness();
        h.claim(Map.of(COAL, 22L));
        h.engine.markContext(Context.MARKET, 10, "market");
        h.settleAfterClaim(new HashMap<>(Map.of(COAL, 22L)), true);

        assertEquals("a market settle keeps its whole gain", 2, h.counted().size());
        assertEquals(44L * 100L, h.net());
    }

    @Test
    public void theClaimRowReachesRecentViews()
    {
        Harness h = new Harness();
        h.claim(Map.of(COAL, 22L));

        assertTrue("the claim is visible in Recent",
            LiveSnapshot.capture(h.engine, h.now, null).recent.stream()
                .anyMatch(row -> row.item == COAL));
    }

    @Test
    public void aClaimWithoutALiveSessionBooksNothing()
    {
        Engine engine = new Engine(deltas -> new ArrayList<>(), new TransactionClassifier(), new GpManagerConfig()
        {
        });
        assertNull(engine.mlmClaimed(Map.of(COAL, 22L), 1_000_000_000L));
    }

    @Test
    public void aFirstClaimWithoutAnyBaselineStillBooks()
    {
        Harness h = new Harness();
        // The first post-login collect must book even though no settle has primed anything yet.
        h.engine.resetSignals(false);
        Transaction claim = h.claim(Map.of(COAL, 22L));

        assertTrue(claim != null && claim.counts());
        assertEquals(22L * 100L, h.net());
    }
}
