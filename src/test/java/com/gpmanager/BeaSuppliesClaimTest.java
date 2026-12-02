package com.gpmanager;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.ItemComposition;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** The Birds and the Wasps supply bag: zero until opened, then its contents book once. */
public class BeaSuppliesClaimTest
{
    private static final int BEA_SUPPLIES = 34791;
    private static final int COINS = 995;
    private static final int HEADLESS_ARROW = 53;
    private static final long START = 1_000_000L;
    private static final GpManagerConfig CONFIG = new GpManagerConfig()
    {
        @Override
        public int stabilizationTicks()
        {
            return 0;
        }
    };

    private final Map<Integer, Long> inventory = new HashMap<>();
    private final Engine engine = new Engine(ModelProbe.valuation(CONFIG, BeaSuppliesClaimTest::composition,
        id -> id == COINS ? 1 : id == HEADLESS_ARROW ? 4 : 0), new TransactionClassifier(), CONFIG);
    private long now = START;

    @Test
    public void anUnopenedBagIsZeroAndOpeningBooksItsContents()
    {
        engine.startCustom("Farming", now);
        engine.setBaseline(new Snapshot(new HashMap<>(inventory)));

        change(BEA_SUPPLIES, 1L);
        assertEquals("the bag is a claim until opened", 0L, net());
        assertEquals(0, reviews());

        change(BEA_SUPPLIES, -1L, COINS, 250L, HEADLESS_ARROW, 20L);
        assertEquals("the bag pays its contents once", 250L + 20L * 4L, net());
        assertEquals(0, reviews());
    }

    @Test
    public void destroyingAnUnopenedBagBooksNothing()
    {
        engine.startCustom("Farming", now);
        engine.setBaseline(new Snapshot(new HashMap<>(inventory)));

        change(BEA_SUPPLIES, 1L);
        change(BEA_SUPPLIES, -1L);
        assertEquals(0L, net());
        assertEquals(0, reviews());
    }

    private void change(Object... idsAndDeltas)
    {
        for (int index = 0; index < idsAndDeltas.length; index += 2)
        {
            inventory.merge((Integer) idsAndDeltas[index], (Long) idsAndDeltas[index + 1], Long::sum);
        }
        inventory.values().removeIf(quantity -> quantity == 0L);
        now += 3_000L;
        engine.processIfDirty(new Snapshot(new HashMap<>(inventory)), now, null);
        engine.processIfDirty(new Snapshot(new HashMap<>(inventory)), now + 600L, null);
    }

    private long net()
    {
        return engine.metrics(now + 60_000L).net;
    }

    private int reviews()
    {
        int count = 0;
        for (Transaction transaction : engine.session().transactions())
        {
            if (ReviewRules.needsReview(transaction))
            {
                count++;
            }
        }
        return count;
    }

    private static ItemComposition composition(int id)
    {
        String name = id == BEA_SUPPLIES ? "Bea's supplies"
            : id == HEADLESS_ARROW ? "Headless arrow"
            : id == COINS ? "Coins"
            : "Item " + id;
        return (ItemComposition) Proxy.newProxyInstance(ItemComposition.class.getClassLoader(),
            new Class<?>[] {ItemComposition.class}, (proxy, method, args) -> {
                if ("getName".equals(method.getName())) return name;
                if ("getId".equals(method.getName())) return id;
                if ("getHaPrice".equals(method.getName())) return 0;
                Class<?> type = method.getReturnType();
                if (type == boolean.class) return false;
                if (type == int.class) return 0;
                if (type == long.class) return 0L;
                return null;
            });
    }
}
