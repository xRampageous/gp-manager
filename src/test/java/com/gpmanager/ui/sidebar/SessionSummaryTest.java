package com.gpmanager;

import com.google.gson.Gson;
import java.util.function.LongSupplier;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static com.gpmanager.TargetFreshStartTest.*;
import static org.junit.Assert.*;

/** Session sharing copies presentation facts locally and cannot mutate booked money. */
public class SessionSummaryTest
{
    LongSupplier clock;
    @Before public void setUp() { clock = SafeMath.clock; JsonCodec.bind(new Gson()); }
    @After public void tearDown() { SafeMath.clock = clock; }

    @Test public void supplyTooltipShowsTheUncappedShareOfBookedGains()
    {
        assertTrue(Hero.money(1_000, 180, 20, 200, true, null).get(1).tip.contains("18.0% of booked Gains"));
        assertTrue(Hero.money(100, 150, 0, 150, true, null).get(1).tip.contains("150.0% of booked Gains"));
        assertTrue(Hero.money(1_000, 0, 0, 0, true, null).get(1).tip.contains("0.0% of booked Gains"));
    }

    @Test public void unavailableDenominatorsAndCostSplitsNeverInventAPercentage()
    {
        assertFalse(Hero.money(0, 50, 0, 50, true, null).get(1).tip.contains("%"));
        assertFalse(Hero.money(-1, 50, 0, 50, true, null).get(1).tip.contains("%"));
        assertFalse(Hero.money(100, -1, 0, 50, true, null).get(1).tip.contains("%"));
        assertEquals("COSTS", Hero.money(100, -1, -1, 50, false, null).get(1).label);
        assertFalse(Hero.money(100, -1, -1, 50, false, null).get(1).tip.contains("%"));
    }

    @Test public void supplyShareUsesFloatingPointBeforeMultiplicationAndKeepsValuesUnchanged()
    {
        Hero.Cell supply = Hero.money(Long.MAX_VALUE, Long.MAX_VALUE, 0, Long.MAX_VALUE, true, null).get(1);
        assertTrue(supply.tip, supply.tip.contains("100.0% of booked Gains"));
        assertEquals(Fmt.signed(-Long.MAX_VALUE), supply.value);
    }

    @Test public void summariesKeepUnavailableCostSplitsUnsplit()
    {
        String text = GrindsController.summary("Old run", 50, 100, 50, -1, -1, false, MINUTE);
        assertTrue(text.contains("Costs: 50 gp"));
        assertFalse(text.contains("Supplies:"));
        assertFalse(text.contains("Losses:"));
    }
}
