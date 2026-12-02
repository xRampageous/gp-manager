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
        assertEquals(490_000_001L, GeCustodyLedger.net(sell(2, 500_000_001L))[0]);
        assertEquals(495_000_001L, GeCustodyLedger.net(sell(2, 500_000_001L))[1]);
    }

    @Test
    public void aStackWhoseAverageIsBelowTheCapKeepsZeroAsItsOnlyLowerBound()
    {
        assertEquals(294_000_001L, GeCustodyLedger.net(sell(100, 300_000_001L))[0]);
        assertEquals(300_000_001L, GeCustodyLedger.net(sell(100, 300_000_001L))[1]);
    }

    @Test
    public void oneCappedItemPaysExactlyFiveMillion()
    {
        assertEquals(295_000_000L, GeCustodyLedger.net(sell(1, 300_000_000L))[0]);
        assertEquals(295_000_000L, GeCustodyLedger.net(sell(1, 300_000_000L))[1]);
    }

    @Test
    public void aStraddlingPairContainsTheTrueNet()
    {
        long[] range = GeCustodyLedger.net(sell(2, 499_000_000L));
        assertEquals(489_020_000L, range[0]);
        assertEquals(499_000_000L, range[1]);
        assertTrue("400M + 99M nets 492,020,000", range[0] <= 492_020_000L && 492_020_000L <= range[1]);
    }

    @Test
    public void theSettlementMatcherAcceptsTheTrueCashAndRejectsZeroTaxCash()
    {
        long[][] nets = {GeCustodyLedger.net(sell(2, 500_000_001L))};
        assertFalse(GeCustodyLedger.matchingSubsets(nets, 490_000_001L, 4).isEmpty());
        assertTrue("the zero-tax cash is outside any possible range",
            GeCustodyLedger.matchingSubsets(nets, 500_000_001L, 4).isEmpty());
    }

    @Test
    public void anExactlyTwoFiftyMillionAverageStillUsesTheCappedRange()
    {
        long[] range = GeCustodyLedger.net(sell(2, 500_000_000L));
        assertEquals(490_000_000L, range[0]);
        assertEquals(495_000_000L, range[1]);
    }

    @Test
    public void theConservativeZeroTaxStackIsAcceptedAsOneWholeMatch()
    {
        long[][] nets = {GeCustodyLedger.net(sell(100, 300_000_001L))};
        assertFalse("the documented zero-tax cash is inside the range",
            GeCustodyLedger.matchingSubsets(nets, 300_000_001L, 4).isEmpty());
    }

    @Test
    public void aProvenZeroTaxSaleOverTwoFiftyMillionStaysExact()
    {
        GeOffer hardcore = sell(100, 300_000_001L);
        hardcore.economy = Valuation.Economy.HARDCORE;
        assertEquals(300_000_001L, GeCustodyLedger.net(hardcore)[0]);
        assertEquals(300_000_001L, GeCustodyLedger.net(hardcore)[1]);

        GeOffer exempt = sell(100, 300_000_001L);
        exempt.itemId = ItemID.OSRS_BOND;
        assertEquals(300_000_001L, GeCustodyLedger.net(exempt)[0]);
        assertEquals(300_000_001L, GeCustodyLedger.net(exempt)[1]);
    }

    private static GeOffer sell(long quantity, long gross)
    {
        GeOffer offer = new GeOffer();
        offer.side = GeOffer.Side.SELL;
        offer.itemId = ItemID.ABYSSAL_WHIP;
        offer.filledQty = quantity;
        offer.spentGp = gross;
        return offer;
    }
}
