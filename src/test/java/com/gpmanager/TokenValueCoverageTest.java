package com.gpmanager;

import net.runelite.api.gameval.ItemID;
import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertTrue;

/** GP Per Hour's remaining reward-token remaps are present in our data paths. */
public class TokenValueCoverageTest
{
    @Test
    public void minnowReadsAsFortyToARawShark()
    {
        assertTrue(CurrencyProxyCatalogue.CURRENCIES.contains(ItemID.MINNOW));
        assertArrayEquals(new int[]{ItemID.RAW_SHARK, 40},
            CurrencyProxyCatalogue.PROXIES.get(ItemID.MINNOW));
    }

    @Test
    public void existingRewardKeysAndMinigameCurrenciesRemainCovered()
    {
        assertTrue(Catalogue.isMinigameOnly(ItemID.MOTHERLODE_NUGGET));
        assertTrue(KeyChestCatalogue.isDeferredKey(ItemID.KONAR_KEY));
    }
}
