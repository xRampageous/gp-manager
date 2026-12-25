package com.gpmanager;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import net.runelite.api.ItemComposition;
import net.runelite.api.WorldType;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.config.ConfigItem;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Owner 2026-11-07: a Hardcore Worlds character only ever plays Hardcore Worlds, so GP Manager
 * tracks it with that economy's own prices. Owner 2026-12-10 (superseding the 2026-11-07/14
 * learned-first policy): the public HCM wiki quote via RuneLite's explicit active route wins
 * first on RuneLite >=1.13.7; a positive price learned from that player's own Hardcore GE fills
 * is only the fallback where that quote is unavailable/zero/failing; with neither, the existing
 * alch/known-zero fallback applies. Main worlds never read learned prices, and Deadman, Leagues
 * and the other special worlds stay paused.
 */
public class HardcoreWorldPricesTest
{
    static final int WHIP = 4151, TRINKET = 1234, MAIN_QUOTE = 2_000_000;

    static ItemComposition definition(int id)
    {
        return (ItemComposition) Proxy.newProxyInstance(ItemComposition.class.getClassLoader(),
            new Class<?>[]{ItemComposition.class}, (proxy, method, args) -> {
                switch (method.getName())
                {
                    case "getName": return id == WHIP ? "Abyssal whip" : "Trinket";
                    case "getId": return id;
                    case "getHaPrice": return id == WHIP ? 72_000 : 0;
                    case "isTradeable": return true;
                    default: return method.getReturnType() == boolean.class ? false
                        : method.getReturnType() == int.class ? 0 : null;
                }
            });
    }

    static Prices valuation(Prices.Economy economy)
    {
        return valuation(economy, (id, active) -> MAIN_QUOTE);
    }

    static Prices valuation(Prices.Economy economy, long quote)
    {
        return valuation(economy, (id, active) -> quote);
    }

    static Prices valuation(Prices.Economy economy, Prices.MarketQuote quotes)
    {
        return new Prices(new Settings() {}, HardcoreWorldPricesTest::definition,
            quotes, id -> false, economy);
    }

    static Flow value(Prices valuation, int id)
    {
        return valuation.value(Map.of(id, 1L), 1_000L).get(0);
    }

    @Test
    public void hardcoreWorldsAreTheirOwnEconomyWhileOtherModesStayPaused()
    {
        assertEquals(Prices.Economy.HARDCORE,
            Prices.economyFor(EnumSet.of(WorldType.MEMBERS, WorldType.HARDCORE_MAIN)));
        for (WorldType paused : new WorldType[] {WorldType.DEADMAN, WorldType.SEASONAL, WorldType.QUEST_SPEEDRUNNING,
            WorldType.BETA_WORLD, WorldType.TOURNAMENT_WORLD, WorldType.NOSAVE_MODE})
        {
            assertEquals(paused.name(), Prices.Economy.UNSUPPORTED_SPECIAL,
                Prices.economyFor(EnumSet.of(WorldType.MEMBERS, paused)));
        }
        assertEquals(Prices.Economy.NORMAL, Prices.economyFor(EnumSet.of(WorldType.MEMBERS)));
    }

    @Test
    public void anUntradedHardcoreItemUsesTheEstimateWithTheExistingFallback()
    {
        Prices estimated = valuation(Prices.Economy.HARDCORE);
        Flow whip = value(estimated, WHIP);
        assertEquals("a positive RuneLite quote estimates the acquisition", MAIN_QUOTE, whip.unitPrice);
        assertEquals(Quote.GRAND_EXCHANGE, whip.source());
        Flow trinket = value(estimated, TRINKET);
        assertEquals(MAIN_QUOTE, trinket.unitPrice);
        assertEquals(Quote.GRAND_EXCHANGE, trinket.source());

        Prices unquoted = valuation(Prices.Economy.HARDCORE, 0L);
        Flow alchWhip = value(unquoted, WHIP);
        assertEquals("no estimate keeps the alch value", 72_000L, alchWhip.unitPrice);
        assertEquals(Quote.HIGH_ALCHEMY, alchWhip.source());
        Flow nothing = value(unquoted, TRINKET);
        assertEquals("no alch value and no estimate: worth nothing", 0L, nothing.unitPrice);
        assertEquals(Quote.NO_VALUE, nothing.source());

        Prices failing = valuation(Prices.Economy.HARDCORE, (id, active) ->
        {
            throw new IllegalStateException("quote unavailable");
        });
        assertEquals("a failing quote also keeps the existing fallback",
            72_000L, value(failing, WHIP).unitPrice);
        assertEquals(Quote.HIGH_ALCHEMY, value(failing, WHIP).source());
    }

    @Test
    public void aHardcoreGeFillTeachesThatItemsPriceForLaterDrops()
    {
        Prices valuation = valuation(Prices.Economy.HARDCORE);
        assertTrue(valuation.learn(WHIP, 5_000_000L, 2));
        Flow whip = value(valuation, WHIP);
        assertEquals("the wiki quote wins over a learned fill (owner 2026-12-10)", MAIN_QUOTE, whip.unitPrice);
        assertEquals(Quote.GRAND_EXCHANGE, whip.source());
        assertTrue(valuation.learn(WHIP, 2_400_000L, 1));
        assertEquals("the wiki quote still wins over the latest learned fill", MAIN_QUOTE,
            value(valuation, WHIP).unitPrice);

        Prices unquoted = valuation(Prices.Economy.HARDCORE, 0L);
        assertTrue(unquoted.learn(WHIP, 5_000_000L, 2));
        assertEquals("with no wiki quote the learned fill is the fallback", 2_500_000L,
            value(unquoted, WHIP).unitPrice);
        assertEquals(Quote.GRAND_EXCHANGE, value(unquoted, WHIP).source());
        assertTrue(unquoted.learn(WHIP, 2_400_000L, 1));
        assertEquals("the latest fill wins as the fallback", 2_400_000L, value(unquoted, WHIP).unitPrice);

        Prices failing = valuation(Prices.Economy.HARDCORE, (id, active) ->
        {
            throw new IllegalStateException("quote unavailable");
        });
        assertTrue(failing.learn(WHIP, 5_000_000L, 2));
        assertEquals("a failing wiki quote also falls back to the learned fill", 2_500_000L,
            value(failing, WHIP).unitPrice);
    }

    @Test
    public void aMissingOrZeroLearnedPriceFallsBackToTheEstimate()
    {
        Prices valuation = valuation(Prices.Economy.HARDCORE);
        valuation.learned.put(WHIP, 0L);
        assertEquals("a zero learned price is no evidence", MAIN_QUOTE, value(valuation, WHIP).unitPrice);
        assertEquals(Quote.GRAND_EXCHANGE, value(valuation, WHIP).source());
        valuation.learned.remove(WHIP);
        assertTrue("a fill with no spend stores no usable price", valuation.learn(WHIP, 0L, 3));
        assertEquals(0L, (long) valuation.learned.get(WHIP));
        assertEquals(MAIN_QUOTE, value(valuation, WHIP).unitPrice);
    }

    @Test
    public void mainWorldsNeverReadHardcorePricesAndOnlyHardcoreFillsTeach()
    {
        Prices valuation = valuation(Prices.Economy.HARDCORE);
        valuation.learn(WHIP, 5_000_000L, 2);
        valuation.setEconomy(Prices.Economy.NORMAL);
        assertEquals((long) MAIN_QUOTE, value(valuation, WHIP).unitPrice);
        assertFalse("a main-world fill teaches nothing", valuation.learn(TRINKET, 900L, 1));
        valuation.setEconomy(Prices.Economy.UNSUPPORTED_SPECIAL);
        assertFalse("a Deadman fill teaches nothing", valuation.learn(TRINKET, 900L, 1));
        valuation.setEconomy(Prices.Economy.HARDCORE);
        assertFalse("an empty slot teaches nothing", valuation.learn(TRINKET, 0L, 0));
        assertEquals(Map.of(WHIP, 2_500_000L), valuation.learned);

        Prices normalUnquoted = valuation(Prices.Economy.NORMAL, 0L);
        normalUnquoted.learned.put(WHIP, 2_500_000L);
        assertEquals("main worlds never consult a learned price, even with no quote",
            Quote.UNPRICED, value(normalUnquoted, WHIP).source());
        assertEquals(0L, value(normalUnquoted, WHIP).value);
    }

    @Test
    public void explicitValuationGuardsOutrankTheHardcoreEstimate()
    {
        Settings override = new Settings()
        {
            @Override public String manualPriceOverrides()
            {
                return "4151=5000000";
            }
        };
        Prices manual = new Prices(override, HardcoreWorldPricesTest::definition,
            (id, active) -> MAIN_QUOTE, id -> false, Prices.Economy.HARDCORE);
        Flow whip = value(manual, WHIP);
        assertEquals(5_000_000L, whip.unitPrice);
        assertEquals(Quote.MANUAL_OVERRIDE, whip.source());

        Prices coins = valuation(Prices.Economy.HARDCORE, (id, active) ->
        {
            throw new AssertionError("face value must not ask for a quote");
        });
        Flow cash = value(coins, ItemID.COINS);
        assertEquals(1L, cash.unitPrice);
        assertEquals(Quote.FACE_VALUE, cash.source());
        assertEquals(0L, value(coins, ItemID.KONAR_KEY).value);
        assertEquals(Quote.DEFERRED_CLAIM, value(coins, ItemID.KONAR_KEY).source());

        Prices blocked = new Prices(new Settings() {}, HardcoreWorldPricesTest::definition,
            (id, active) -> MAIN_QUOTE, id -> true, Prices.Economy.HARDCORE);
        Flow mapped = value(blocked, TRINKET);
        assertEquals("an unsupported mapping never inherits the estimate", 0L, mapped.value);
        assertEquals(Quote.NO_VALUE, mapped.source());
    }

    @Test
    public void theHardcoreEstimateUsesTheExplicitActiveQuoteRoute()
    {
        List<Boolean> active = new ArrayList<>();
        List<Integer> asked = new ArrayList<>();
        Prices valuation = valuation(Prices.Economy.HARDCORE, (id, flag) ->
        {
            active.add(flag);
            asked.add(id);
            return MAIN_QUOTE;
        });
        value(valuation, WHIP);
        assertEquals(Collections.singletonList(true), active);
        assertEquals(Collections.singletonList(WHIP), asked);
    }

    @Test
    public void unknownAndSpecialWorldsNeverUseTheEstimate()
    {
        for (Prices.Economy economy : new Prices.Economy[] {
            Prices.Economy.UNKNOWN, Prices.Economy.UNSUPPORTED_SPECIAL})
        {
            List<Integer> asked = new ArrayList<>();
            Prices valuation = valuation(economy, (id, active) ->
            {
                asked.add(id);
                return MAIN_QUOTE;
            });
            valuation.learned.put(WHIP, 2_500_000L);
            Flow flow = value(valuation, WHIP);
            assertEquals(economy.name(), Quote.UNPRICED, flow.source());
            assertEquals(0L, flow.value);
            assertTrue(economy + " never asks for a quote", asked.isEmpty());
        }
    }

    @Test
    public void learningLaterOrChangingWorldNeverRepricesACapturedValue()
    {
        Prices valuation = valuation(Prices.Economy.HARDCORE);
        Flow captured = value(valuation, WHIP);
        assertEquals(MAIN_QUOTE, captured.unitPrice);

        assertTrue(valuation.learn(WHIP, 5_000_000L, 1));
        assertEquals("the booked flow keeps its frozen estimate", MAIN_QUOTE, captured.unitPrice);
        assertEquals(MAIN_QUOTE * 1L, captured.value);
        assertEquals("the wiki quote wins over a later learned fill", MAIN_QUOTE,
            value(valuation, WHIP).unitPrice);

        Prices restarted = valuation(Prices.Economy.HARDCORE);
        restarted.learned.putAll(ItemRuleParser.parsePriceOverrides(valuation.learned()));
        assertEquals("the wiki quote still wins after a restart", MAIN_QUOTE,
            value(restarted, WHIP).unitPrice);
        Prices restartedUnquoted = valuation(Prices.Economy.HARDCORE, 0L);
        restartedUnquoted.learned.putAll(ItemRuleParser.parsePriceOverrides(valuation.learned()));
        assertEquals("the learned price survives a restart as the fallback", 5_000_000L,
            value(restartedUnquoted, WHIP).unitPrice);

        valuation.setEconomy(Prices.Economy.NORMAL);
        assertEquals("a world change never rewrites history", MAIN_QUOTE, captured.unitPrice);
        assertEquals("normal worlds use their own quote", MAIN_QUOTE, value(valuation, WHIP).unitPrice);
        assertEquals(Map.of(WHIP, 5_000_000L), valuation.learned);
    }

    /** The same measured death wipe: deleted (a counted loss) on a Hardcore World, gravestone storage elsewhere. */
    @Test
    public void aHardcoreDeathBooksWhatTheGravestoneDeletedAsALoss()
    {
        for (Prices.Economy economy : new Prices.Economy[] {Prices.Economy.HARDCORE, Prices.Economy.NORMAL})
        {
            Prices valuation = valuation(economy, 0L);
            Model engine = new Model(valuation, new TransactionClassifier(), new Settings() {});
            engine.ensureSession(1_000L);
            Flow whip = valuation.value(Map.of(WHIP, -1L), 1_000L).get(0);
            engine.death.onPvmDeath(Map.of(WHIP, 1L), valuation.hardcore());
            Transaction row = engine.deathWipeTransfer(new java.util.ArrayList<>(java.util.List.of(whip)), Map.of(WHIP, 1L), 2_000L);
            boolean hardcore = economy == Prices.Economy.HARDCORE;
            assertEquals(economy.name(), hardcore, row.counts());
            if (hardcore)
            {
                assertEquals("Death: PvE", row.note());
                assertEquals(GameData.msg("hardcoreDeleted"), row.explanation());
                assertEquals("the whip at its alch value is gone", -72_000L, engine.metrics(3_000L).net);
            }
            else
            {
                assertEquals("main-world gravestone items stay owned", 0L, engine.metrics(3_000L).net);
            }
        }
    }

    @Test
    public void aHardcoreDeathUsesAKnownEstimateForTheDeletedItems()
    {
        Prices valuation = valuation(Prices.Economy.HARDCORE);
        Model engine = new Model(valuation, new TransactionClassifier(), new Settings() {});
        engine.ensureSession(1_000L);
        Flow whip = valuation.value(Map.of(WHIP, -1L), 1_000L).get(0);
        engine.death.onPvmDeath(Map.of(WHIP, 1L), true);
        Transaction row = engine.deathWipeTransfer(new java.util.ArrayList<>(java.util.List.of(whip)),
            Map.of(WHIP, 1L), 2_000L);
        assertTrue(row.counts());
        assertEquals(-2_000_000L, engine.metrics(3_000L).net);
    }

    @Test
    public void anUnchangedHardcoreFillLearnsNothingNew()
    {
        Prices valuation = valuation(Prices.Economy.HARDCORE);
        assertTrue("the first fill teaches a price", valuation.learn(WHIP, 5_000_000L, 2));
        assertFalse("an unchanged learned price needs no config write", valuation.learn(WHIP, 5_000_000L, 2));
        assertTrue("a changed learned price is accepted", valuation.learn(WHIP, 6_000_000L, 2));
        assertFalse("the non-hardcore economy learns nothing", valuation(Prices.Economy.NORMAL)
            .learn(WHIP, 5_000_000L, 2));
    }

    @Test
    public void learnedPricesRoundTripThroughTheHiddenSetting() throws Exception
    {
        Prices valuation = valuation(Prices.Economy.HARDCORE);
        valuation.learn(WHIP, 5_000_000L, 2);
        valuation.learn(TRINKET, 900L, 3);
        assertEquals(valuation.learned, ItemRuleParser.parsePriceOverrides(valuation.learned()));
        ConfigItem item = Settings.class.getMethod("hardcorePrices").getAnnotation(ConfigItem.class);
        assertEquals("the key the plugin writes", "hardcorePrices", item.keyName());
        assertTrue(item.hidden());
    }
}
