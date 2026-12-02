package com.gpmanager;

import java.util.Collections;
import java.util.EnumSet;
import net.runelite.api.WorldType;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** Ordinary main-game worlds, PvP and LMS included, price drops; only separate economies do not. */
public class LootDisplayModesTest
{
    private static final long T0 = 1_700_000_000_000L;

    @Test
    public void mainGameWorldsPriceDrops()
    {
        for (WorldType flag : EnumSet.complementOf(EnumSet.of(WorldType.DEADMAN, WorldType.SEASONAL,
            WorldType.HARDCORE_MAIN, WorldType.QUEST_SPEEDRUNNING, WorldType.BETA_WORLD,
            WorldType.TOURNAMENT_WORLD, WorldType.NOSAVE_MODE)))
        {
            Valuation valuation = new Valuation(new GpManagerConfig() {}, id -> null,
                (id, active) -> 52, id -> false,
                Valuation.economyFor(EnumSet.of(WorldType.MEMBERS, flag)));
            Flow drop = valuation.value(Collections.singletonMap(1420, 1L), T0).get(0);
            assertEquals(flag + " prices drops", PriceSource.GRAND_EXCHANGE, drop.source());
            assertEquals(52L, drop.value);
        }
    }
}
