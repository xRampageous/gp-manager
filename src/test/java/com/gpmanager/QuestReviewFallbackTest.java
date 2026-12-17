package com.gpmanager;

import java.util.List;
import java.util.Map;

import net.runelite.api.ItemComposition;
import org.junit.Test;

import static com.gpmanager.Context.GENERIC;
import static com.gpmanager.Context.MARKET;
import static com.gpmanager.Context.PRODUCTION;
import static com.gpmanager.Kind.LOOT;
import static com.gpmanager.Kind.PROCESSING;
import static com.gpmanager.Kind.TRADE;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Non-economic quest junk never books; an ordinary mixed change still needs Review. */
public class QuestReviewFallbackTest
{
    private static final int AVA_ASSEMBLER = 10499;
    private static final int SHELL_COLLECTION = 34589;
    private static final int CURRENT_DUCK = 31805;
    private static final int PROP_SWORD = 29911;
    private static final int BUTLER_TOP = 29914;
    private static final int BUTLER_TRAY = 29912;
    private static final int GROATS_BOOK = 33126;
    private static final int TEST_KEBAB = 29898;
    private static final int COINS = 995;
    private static final int ZULRAHS_SCALES = 12934;
    private static final int SOGGY_NOTE = 35074;
    private static final int SALT_CRUSTED_LAMP = 35071;
    private static final int ANL_LAMP = 34812;
    private static final int PERFECT_STEW = 34831;
    private static final int SEED_OF_GROWTH = 34813;
    private static final int RUBY = 1603;
    private static final long START = 1_000_000L;

    private long now = START;
    private final TransactionClassifier classifier = new TransactionClassifier();

    @Test
    public void trackedQuestGearMixedChangeStaysNeutral()
    {
        Engine engine = engine();
        engine.setBaseline(new Snapshot(Map.of(COINS, 199L)));
        settle(engine, Map.of(AVA_ASSEMBLER, 1L));

        assertTrue("no Review", engine.getReviewRows().isEmpty());
        assertEquals("the full-catalogue fallback makes the ambiguous change neutral", 0L,
                engine.metrics(now + 1_000).net);
    }

    @Test
    public void questJunkIsRecognisedBeyondTheExample()
    {
        Engine engine = engine();
        engine.setBaseline(new Snapshot(Map.of(COINS, 100L)));
        settle(engine, Map.of(SHELL_COLLECTION, 1L));

        assertTrue("no Review", engine.getReviewRows().isEmpty());
        assertEquals("the whole quest batch is neutral", 0L, engine.metrics(now + 1_000).net);
    }

    @Test
    public void aScrambledCupBowlSwapCannotLeaveAnOrdinaryReview()
    {
        Engine engine = engine();
        int emptyCup = 1980, bowl = 1923, damianaTea = 30981;
        engine.setBaseline(new Snapshot(Map.of(emptyCup, 1L, damianaTea, 1L)));
        settle(engine, Map.of(bowl, 1L));
        assertTrue(engine.getReviewRows().isEmpty());
        assertEquals(0L, engine.metrics(now + 1_000).net);
    }

    @Test
    public void anOrdinaryMixedChangeStillNeedsReview()
    {
        Engine engine = engine();
        engine.setBaseline(new Snapshot(Map.of(COINS, 100L)));
        settle(engine, Map.of(ZULRAHS_SCALES, 1L));

        assertEquals(1, engine.getReviewRows().size());
    }

    @Test
    public void fallenFromGraceQuestJunkNeverBooks()
    {
        Engine gain = engine();
        gain.setBaseline(new Snapshot(Map.of(COINS, 1L)));
        settle(gain, Map.of(COINS, 1L, 34032, 1L));
        assertTrue(gain.getReviewRows().isEmpty());
        assertEquals(0L, gain.metrics(now + 1_000).net);

        Engine loss = engine();
        loss.setBaseline(new Snapshot(Map.of(COINS, 1L, 34055, 1L)));
        settle(loss, Map.of(COINS, 1L));
        assertTrue(loss.getReviewRows().isEmpty());
        assertEquals(0L, loss.metrics(now + 1_000).net);
    }

    @Test
    public void waspActivityRecipesAndDropsNeverBook()
    {
        int waspSting = 34779, killerSting = 34781, waspDart = 34787, killerDart = 34789, feather = 314;
        Engine wasp = engine();
        wasp.setBaseline(new Snapshot(Map.of(waspSting, 10L, feather, 10L)));
        settle(wasp, Map.of(waspDart, 10L));
        assertTrue("wasp darts never Review", wasp.getReviewRows().isEmpty());
        assertEquals(0L, wasp.metrics(now + 1_000).net);

        Engine killer = engine();
        killer.setBaseline(new Snapshot(Map.of(killerSting, 10L, feather, 10L)));
        settle(killer, Map.of(killerDart, 10L));
        assertTrue("killer wasp darts never Review", killer.getReviewRows().isEmpty());
        assertEquals(0L, killer.metrics(now + 1_000).net);

        Engine drop = engine();
        drop.setBaseline(new Snapshot(Map.of(COINS, 1L)));
        settle(drop, Map.of(COINS, 1L, waspSting, 1L));
        assertTrue("wasp stings are non-economic junk", drop.getReviewRows().isEmpty());
        assertEquals(0L, drop.metrics(now + 1_000).net);
    }

    @Test
    public void pureQuestJunkRowsNeverBook()
    {
        Engine gain = engine();
        gain.setBaseline(new Snapshot(Map.of(COINS, 1L)));
        settle(gain, Map.of(COINS, 1L, SHELL_COLLECTION, 1L));
        assertTrue(gain.getReviewRows().isEmpty());
        assertEquals(0L, gain.metrics(now + 1_000).net);

        Engine loss = engine();
        loss.setBaseline(new Snapshot(Map.of(COINS, 1L, SHELL_COLLECTION, 1L)));
        settle(loss, Map.of(COINS, 1L));
        assertTrue(loss.getReviewRows().isEmpty());
        assertEquals(0L, loss.metrics(now + 1_000).net);
    }

    @Test
    public void saltCrustedLampPureGainAndLossNeverBook()
    {
        Engine gain = engine();
        gain.setBaseline(new Snapshot(Map.of(COINS, 1L)));
        settle(gain, Map.of(COINS, 1L, SALT_CRUSTED_LAMP, 1L));
        assertTrue(gain.getReviewRows().isEmpty());
        assertEquals(0L, gain.metrics(now + 1_000).net);

        Engine loss = engine();
        loss.setBaseline(new Snapshot(Map.of(COINS, 1L, SALT_CRUSTED_LAMP, 1L)));
        settle(loss, Map.of(COINS, 1L));
        assertTrue(loss.getReviewRows().isEmpty());
        assertEquals(0L, loss.metrics(now + 1_000).net);
    }

    @Test
    public void aNewLeafAntiqueLampPureGainAndLossNeverBook()
    {
        Engine gain = engine();
        gain.setBaseline(new Snapshot(Map.of(COINS, 1L)));
        settle(gain, Map.of(COINS, 1L, ANL_LAMP, 1L));
        assertTrue(gain.getReviewRows().isEmpty());
        assertEquals(0L, gain.metrics(now + 1_000).net);

        Engine loss = engine();
        loss.setBaseline(new Snapshot(Map.of(COINS, 1L, ANL_LAMP, 1L)));
        settle(loss, Map.of(COINS, 1L));
        assertTrue(loss.getReviewRows().isEmpty());
        assertEquals(0L, loss.metrics(now + 1_000).net);
    }

    @Test
    public void aNewLeafMixedStewBatchStaysNeutral()
    {
        Engine engine = engine();
        engine.setBaseline(new Snapshot(Map.of(COINS, 199L)));
        settle(engine, Map.of(PERFECT_STEW, 1L));

        assertTrue("no Review", engine.getReviewRows().isEmpty());
        assertEquals("a batch containing quest junk is neutral", 0L,
                engine.metrics(now + 1_000).net);
    }

    @Test
    public void seedOfGrowthMixedChangeStaysNeutralViaQuestFallback()
    {
        Engine engine = engine();
        engine.setBaseline(new Snapshot(Map.of(COINS, 199L)));
        settle(engine, Map.of(SEED_OF_GROWTH, 1L));

        assertTrue("no Review", engine.getReviewRows().isEmpty());
        assertEquals("the quest-item fallback makes the ambiguous change neutral", 0L,
                engine.metrics(now + 1_000).net);
    }

    @Test
    public void christmasEventItemsNeverBook()
    {
        Engine gain = engine();
        gain.setBaseline(new Snapshot(Map.of(COINS, 1L)));
        settle(gain, Map.of(COINS, 1L, 35078, 1L, 35081, 1L));
        assertTrue("no Review", gain.getReviewRows().isEmpty());
        assertEquals(0L, gain.metrics(now + 1_000).net);

        Engine loss = engine();
        loss.setBaseline(new Snapshot(Map.of(COINS, 1L, 35080, 1L)));
        settle(loss, Map.of(COINS, 1L));
        assertTrue(loss.getReviewRows().isEmpty());
        assertEquals(0L, loss.metrics(now + 1_000).net);
    }

    @Test
    public void deathOnTheIslePropsAndIdesBookNeverBook()
    {
        Engine engine = engine();
        engine.setBaseline(new Snapshot(Map.of(COINS, 1L, PROP_SWORD, 1L,
                BUTLER_TOP, 1L, BUTLER_TRAY, 1L, GROATS_BOOK, 1L, TEST_KEBAB, 1L)));
        settle(engine, Map.of(COINS, 1L));
        assertTrue(engine.getReviewRows().isEmpty());
        assertEquals(0L, engine.metrics(now + 1_000).net);
    }

    @Test
    public void theCurrentDuckNeverBooksEvenWhenDismissed()
    {
        Engine engine = engine();
        engine.setBaseline(new Snapshot(Map.of(COINS, 1L, CURRENT_DUCK, 1L)));
        settle(engine, Map.of(COINS, 1L));
        assertTrue(engine.getReviewRows().isEmpty());
        assertEquals(0L, engine.metrics(now + 1_000).net);
    }

    @Test
    public void soggyOwnershipNotePlusRubiesBooksRubiesOnly()
    {
        Engine engine = engine();
        engine.setBaseline(new Snapshot(Map.of()));
        settle(engine, Map.of(RUBY, 2L, SOGGY_NOTE, 1L));

        assertTrue("no Review", engine.getReviewRows().isEmpty());
        assertEquals("rubies book, note books 0", 600L, engine.metrics(now + 1_000).net);
    }

    @Test
    public void contextStillOwnsMarketLootAndProductionRows()
    {
        List<Flow> mixedQuest = List.of(
                new Flow(AVA_ASSEMBLER, "Ava's assembler", 1, 600, 600),
                new Flow(COINS, "Coins", -199, 1, -199));
        assertEquals(TRADE, classifier.classify(MARKET, mixedQuest));
        assertEquals(LOOT, classifier.classify(Context.LOOT, mixedQuest));
        assertEquals(PROCESSING, classifier.classify(PRODUCTION, mixedQuest));
    }

    private Engine engine()
    {
        JsonCodec.bind(new com.google.gson.Gson());
        var config = new GpManagerConfig()
        {
            @Override public int stabilizationTicks() { return 0; }
        };
        var values = new Prices(config, this::definition, (id, active) -> price(id),
                id -> false, Prices.Economy.NORMAL);
        var engine = new Engine(values, classifier, config);
        engine.startCustom("Quest", START);
        return engine;
    }

    private void settle(Engine engine, Map<Integer, Long> contents)
    {
        engine.processIfDirty(new Snapshot(contents), now += 3_000, null);
        engine.processIfDirty(new Snapshot(contents), now += 600, null);
    }

    private ItemComposition definition(int id)
    {
        return ReviewFixesTest.proxy(ItemComposition.class, Map.of(
                "getName", name(id),
                "getId", id,
                "getHaPrice", price(id),
                "isTradeable", id != AVA_ASSEMBLER));
    }

    private static String name(int id)
    {
        if (id == AVA_ASSEMBLER) return "Ava's assembler";
        if (id == SHELL_COLLECTION) return "Shell collection";
        if (id == COINS) return "Coins";
        if (id == ZULRAHS_SCALES) return "Zulrah's scales";
        if (id == RUBY) return "Ruby";
        if (id == SALT_CRUSTED_LAMP) return "Salt-crusted lamp";
        if (id == ANL_LAMP) return "Antique lamp (A New Leaf)";
        if (id == PERFECT_STEW) return "Perfect cabbage stew";
        if (id == SEED_OF_GROWTH) return "Seed of growth";
        if (id == SOGGY_NOTE) return "Soggy ownership note";
        return "Item " + id;
    }

    private static int price(int id)
    {
        if (id == AVA_ASSEMBLER) return 600;
        if (id == SHELL_COLLECTION) return 0;
        if (id == COINS) return 1;
        if (id == SALT_CRUSTED_LAMP) return 60; // priced proxy: an unstripped lamp gain/loss would book
        if (id == ANL_LAMP) return 60; // priced proxy: an unstripped lamp gain/loss would book
        if (id == PERFECT_STEW) return 60; // priced proxy: an unstripped stew gain would book
        if (id == SEED_OF_GROWTH) return 250;
        if (id == ZULRAHS_SCALES) return 119;
        if (id == RUBY) return 300;
        return 0;
    }
}
