package com.gpmanager;

import net.runelite.api.gameval.ItemID;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** The 5M GE tax cap binds per item; the cash range never inverts. */
public class GeNetCapTest
{
    @Test
    public void aCappedPairUsesBothTheFiveMillionMinimumAndTheStackMaximum()
    {
        assertEquals(490_000_001L, Custody.net(sell(2, 500_000_001L))[0]);
        assertEquals(495_000_001L, Custody.net(sell(2, 500_000_001L))[1]);
    }

    @Test
    public void aStackWhoseAverageIsBelowTheCapKeepsZeroAsItsOnlyLowerBound()
    {
        assertEquals(294_000_001L, Custody.net(sell(100, 300_000_001L))[0]);
        assertEquals(300_000_001L, Custody.net(sell(100, 300_000_001L))[1]);
    }

    @Test
    public void oneCappedItemPaysExactlyFiveMillion()
    {
        assertEquals(295_000_000L, Custody.net(sell(1, 300_000_000L))[0]);
        assertEquals(295_000_000L, Custody.net(sell(1, 300_000_000L))[1]);
    }

    @Test
    public void aStraddlingPairContainsTheTrueNet()
    {
        long[] range = Custody.net(sell(2, 499_000_000L));
        assertEquals(489_020_000L, range[0]);
        assertEquals(499_000_000L, range[1]);
        assertTrue("400M + 99M nets 492,020,000", range[0] <= 492_020_000L && 492_020_000L <= range[1]);
    }

    @Test
    public void theSettlementMatcherAcceptsTheTrueCashAndRejectsZeroTaxCash()
    {
        long[][] nets = {Custody.net(sell(2, 500_000_001L))};
        assertFalse(Custody.matchingSubsets(nets, 490_000_001L, 4).isEmpty());
        assertTrue("the zero-tax cash is outside any possible range",
            Custody.matchingSubsets(nets, 500_000_001L, 4).isEmpty());
    }

    @Test
    public void anExactlyTwoFiftyMillionAverageStillUsesTheCappedRange()
    {
        long[] range = Custody.net(sell(2, 500_000_000L));
        assertEquals(490_000_000L, range[0]);
        assertEquals(495_000_000L, range[1]);
    }

    @Test
    public void theConservativeZeroTaxStackIsAcceptedAsOneWholeMatch()
    {
        long[][] nets = {Custody.net(sell(100, 300_000_001L))};
        assertFalse("the documented zero-tax cash is inside the range",
            Custody.matchingSubsets(nets, 300_000_001L, 4).isEmpty());
    }

    @Test
    public void aProvenZeroTaxSaleOverTwoFiftyMillionStaysExact()
    {
        Order hardcore = sell(100, 300_000_001L);
        hardcore.economy = Prices.Economy.HARDCORE;
        assertEquals(300_000_001L, Custody.net(hardcore)[0]);
        assertEquals(300_000_001L, Custody.net(hardcore)[1]);

        Order exempt = sell(100, 300_000_001L);
        exempt.itemId = ItemID.OSRS_BOND;
        assertEquals(300_000_001L, Custody.net(exempt)[0]);
        assertEquals(300_000_001L, Custody.net(exempt)[1]);
    }

    private static Order sell(long quantity, long gross)
    {
        Order offer = new Order();
        offer.side = Order.Side.SELL;
        offer.itemId = ItemID.ABYSSAL_WHIP;
        offer.filled = quantity;
        offer.spent = gross;
        return offer;
    }
}
