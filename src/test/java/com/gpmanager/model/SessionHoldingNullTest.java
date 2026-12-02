package com.gpmanager;

import org.junit.Test;

import static org.junit.Assert.assertNull;

/** A null settlement id has no holding session, matching transactionById's empty-id guard. */
public class SessionHoldingNullTest
{
    @Test
    public void aNullSettlementIdReturnsNullInsteadOfThrowing()
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Owner", 1_000L);
        engine.session().addTransaction(new Transaction(1_000L, TransactionType.GAIN, Context.GENERIC,
            "", "Owner", true, java.util.List.of(new Flow(995, "Coins", 1L, 1L, 1L)),
            Confidence.CONFIRMED, "", null), 2_000, false);
        engine.holders = null;

        assertNull(engine.sessionHolding(null));
        assertNull(engine.sessionHolding(""));
    }
}
