package com.gpmanager;

import java.util.Collections;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * A Grind's GP/h, live or closed, is the full-session rate; the
 * rate is Net over active time, so compaction never hides it.
 */
public class ClosedRateReadinessTest
{
    private static final long NOW = 1_700_000_000_000L;
    private static final long HOUR = 3_600_000L;

    @Test
    public void aCompactedClosedRunStillShowsItsFullRunRate()
    {
        Fixture fixture = new Fixture();
        fixture.engine.startCustom("Vorkath", NOW - HOUR);
        Session session = fixture.engine.session();
        String id = session.id();
        book(session, NOW - HOUR + 60_000L, 1_000_000L);
        book(session, NOW - 30_000L, 1_000_000L);
        fixture.engine.finishCustom(NOW);

        Session closed = fixture.engine.saved(id);
        closed.compactBefore(NOW - 30_000L, null);
        var run = fixture.engine.summary().run(fixture.engine, closed, NOW);
        assertNotNull("the closed detail rate is established", run.rate);
        assertEquals("on the full-session basis", 2_000_000L, run.rate.longValue());
        assertEquals("the money stays exact", 2_000_000L, run.metrics.net);
    }

    @Test
    public void theActiveRateSurvivesCompaction()
    {
        Fixture fixture = new Fixture();
        fixture.engine.startCustom("Vorkath", NOW - HOUR);
        Session session = fixture.engine.session();
        book(session, NOW - HOUR + 60_000L, 1_000_000L);
        book(session, NOW - 30_000L, 1_000_000L);
        session.compactBefore(NOW - 30_000L, null);
        Metrics metrics = fixture.engine.summary().metrics(session, NOW);
        assertTrue("compaction never hides the live rate: it is Net over active time",
            RateReadiness.isEstablished(metrics.elapsed));
        assertEquals(2_000_000L, metrics.rate);
    }

    @Test
    public void theClosedFloorIsSixtySecondsAndZeroIsHonest()
    {
        Engine under = engine();
        under.startCustom("Vorkath", NOW - 59_000L);
        book(under.session(), NOW - 58_000L, 60_000L);
        String underId = under.session().id();
        under.finishCustom(NOW);
        assertNull("under a minute has no rate",
            under.summary().run(under, under.saved(underId), NOW).rate);

        Engine exact = engine();
        exact.startCustom("Vorkath", NOW - 60_000L);
        book(exact.session(), NOW - 59_000L, 60_000L);
        String exactId = exact.session().id();
        exact.finishCustom(NOW);
        var closed = exact.summary().run(exact, exact.saved(exactId), NOW);
        assertNotNull("exactly a minute qualifies", closed.rate);
        assertEquals(3_600_000L, closed.rate.longValue());

        Engine zero = engine();
        zero.startCustom("Vorkath", NOW - 120_000L);
        String zeroId = zero.session().id();
        zero.finishCustom(NOW);
        var empty = zero.summary().run(zero, zero.saved(zeroId), NOW);
        assertNotNull("a real zero is not unavailable", empty.rate);
        assertEquals(0L, empty.rate.longValue());
    }

    private static void book(Session session, long at, long value)
    {
        session.addTransaction(new Transaction(at, TransactionType.LOOT, Context.LOOT, "", "Vorkath", true,
            Collections.singletonList(new Flow(536, "Dragon bones", 1L, (int) value, value)),
            Confidence.CONFIRMED, "fixture", null), 2_000, false);
    }

    private static Engine engine()
    {
        return new Engine(deltas -> Collections.emptyList(), new TransactionClassifier(),
            new GpManagerConfig()
            {
            });
    }

    private static final class Fixture
    {
        final Engine engine = engine();
    }
}
