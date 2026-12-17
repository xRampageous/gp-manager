package com.gpmanager;

import java.util.Collections;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/** Appending one open-session row reuses the prior detached facts prefix; corrections rebuild it. */
public class SessionFactsCacheTest
{
    @Test
    public void appendingOneBookingReusesThePriorDetachedPrefix()
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = 1_700_000_000_000L;
        engine.startCustom("Cache probe", now);
        Session session = engine.session();
        Transaction first = Tx.of(now + 1_000L, null, Kind.GAIN, Context.GENERIC, "", "Cache probe",
            true, Collections.singletonList(new Flow(536, "Dragon bones", 1L, 3_200, 3_200L)));
        session.addTransaction(first, 2_000, false);
        Money before = engine.summary();
        Money.Facts firstFacts = before.fact(session);

        Transaction uncertain = new Transaction(now + 2_000L, Kind.UNCERTAIN, Context.GENERIC, "",
            "Cache probe", false, Collections.singletonList(new Flow(385, "Shark", -1L, 950, -950L)),
            Confidence.UNCERTAIN, "cache probe", null);
        session.addTransaction(uncertain, 2_000, false);
        Money after = engine.summary();
        Money.Facts secondFacts = after.fact(session);

        assertSame("prior detached receipt copies are reused", firstFacts.transactions.get(0),
            secondFacts.transactions.get(0));
        assertEquals(2, secondFacts.transactions.size());
        assertNotSame("the appended row is still detached", uncertain, secondFacts.transactions.get(1));
        assertEquals("review count follows the appended row", firstFacts.review + 1, secondFacts.review);
        assertEquals("net includes the appended row", firstFacts.money.net, secondFacts.money.net);
    }

    @Test
    public void correctionsAndUndoRebuildInsteadOfReusingAStalePrefix()
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = 1_700_000_000_000L;
        engine.startCustom("Correction probe", now);
        Session session = engine.session();
        Transaction gain = Tx.of(now + 1_000L, null, Kind.GAIN, Context.GENERIC, "", "Correction probe",
            true, Collections.singletonList(new Flow(536, "Dragon bones", 1L, 3_200, 3_200L)));
        session.addTransaction(gain, 2_000, false);
        long bookedNet = engine.summary().fact(session).money.net;
        Transaction priorCopy = engine.summary().fact(session).transactions.get(0);

        assertTrue(FixtureReads.correct(session, gain.id(), Correction.IGNORE, "probe"));
        Money.Facts corrected = engine.summary().fact(session);
        assertNotSame("a correction cannot reuse the stale receipt copy", priorCopy,
            corrected.transactions.get(0));
        assertEquals(Correction.IGNORE, corrected.transactions.get(0).correction());
        assertEquals(0L, corrected.money.net);

        assertTrue(session.undoEdit());
        Money.Facts undone = engine.summary().fact(session);
        assertEquals(Correction.AUTO, undone.transactions.get(0).correction());
        assertEquals(bookedNet, undone.money.net);
    }
}
