package com.gpmanager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

import static com.gpmanager.EngineTestFixtures.mapOf;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Imbuing keeps an item's worth: X to X(i)/(ei)/(ri) swaps are neutral, the imbued leg prices
 * from its plain item where a quote exists, and lookalike pairs stay (Muse review, owner
 * 2026-10-12).
 */
public class ImbueSwapTest
{
    private static final int DAMNED = 12851;
    private static final int DAMNED_DUST = 12853;

    @Test
    public void everyImbuedFamilySwapIsNeutral()
    {
        assertSwapped(ItemID.NZONE_SALVE_AMULET, 4081);
        assertSwapped(ItemID.NZONE_SALVE_AMULET_E, 4081);
        assertSwapped(ItemID.NZONE_SALVE_AMULET, ItemID.NZONE_SALVE_AMULET_E);
        assertSwapped(ItemID.SW_SALVE_AMULET, ItemID.PVPA_SALVE_AMULET);
        assertSwapped(ItemID.NZONE_SEER_RING, ItemID.SEER_RING);
        assertSwapped(ItemID.SW_BERZERKER_RING, ItemID.BERZERKER_RING);
        assertSwapped(ItemID.PVPA_WARRIOR_RING, ItemID.WARRIOR_RING);
        assertSwapped(ItemID.NZONE_ROTG, ItemID.ROTG);
        assertSwapped(ItemID.SW_HEAVY_RING, ItemID.HEAVY_RING);
        assertSwapped(ItemID.PVPA_SHARP_RING, ItemID.SHARP_RING);
        assertSwapped(ItemID.SW_GRANITE_RING, ItemID.GRANITE_RING);
        assertSwapped(ItemID.RING_OF_WEALTH_I, ItemID.RING_OF_WEALTH);
        assertSwapped(ItemID.RING_OF_WEALTH_I5, ItemID.RING_OF_WEALTH_5);
        assertSwapped(ItemID.MAGIC_SHORTBOW_I, ItemID.MAGIC_SHORTBOW);
    }

    @Test
    public void theSufferingImbuedSwapStaysNeutralThroughItsChargeRow()
    {
        assertSwapped(ItemID.ZENYTE_RING_ENCHANTED, ItemID.NZONE_ZENYTE_RING_ENCHANTED);
        assertSwapped(ItemID.NZONE_ZENYTE_RING_ENCHANTED_RECOIL, ItemID.PVPA_ZENYTE_RING_ENCHANTED_RECOIL);
    }

    @Test
    public void lookalikePairsStay()
    {
        assertKept(ItemID.SEER_RING, ItemID.RANGER_RING);
        assertKept(ItemID.NZONE_SEER_RING, ItemID.NZONE_RANGER_RING);
    }

    @Test
    public void theImbuedLegPricesFromItsPlainItem()
    {
        Prices valuation = ModelProbe.valuation(new GpManagerConfig() { }, id -> null,
            id -> id == ItemID.BERZERKER_RING ? 2_800_000
                : id == ItemID.RING_OF_WEALTH_5 ? 400_000
                : id == ItemID.MAGIC_SHORTBOW ? 1_800 : 0);
        assertEquals(2_800_000, valuation.valueComponent(ItemID.NZONE_BERZERKER_RING, 1L, 0L).unitPrice);
        assertSame(Quote.CURRENCY_PROXY,
            valuation.valueComponent(ItemID.NZONE_BERZERKER_RING, 1L, 0L).source());
        assertEquals(400_000, valuation.valueComponent(ItemID.RING_OF_WEALTH_I5, 1L, 0L).unitPrice);
        assertEquals(1_800, valuation.valueComponent(ItemID.MAGIC_SHORTBOW_I, 1L, 0L).unitPrice);
        assertSame("a quoteless base leaves the imbued leg unpriced",
            Quote.UNPRICED, valuation.valueComponent(ItemID.NZONE_SALVE_AMULET, 1L, 0L).source());
    }

    @Test
    public void aPointsImbueDropsThePairButKeepsARealCost()
    {
        // The NMZ/Soul Wars imbues consume no items; a rune lost in the same settle still books.
        Engine engine = settle(mapOf(ItemID.RING_OF_WEALTH, 1L, ItemID.NATURERUNE, 1L),
            mapOf(ItemID.RING_OF_WEALTH_I, 1L));
        for (Transaction row : engine.session().transactions())
        {
            for (Flow flow : row.flows())
            {
                assertTrue("the imbue pair never books: " + flow.item,
                    flow.item != ItemID.RING_OF_WEALTH && flow.item != ItemID.RING_OF_WEALTH_I);
            }
        }
        assertEquals(-300L, engine.metrics(1_010_000L).net);
    }

    @Test
    public void theDamnedDegradeBooksNothing()
    {
        Engine engine = settle(mapOf(DAMNED, 1L), mapOf(DAMNED_DUST, 1L));
        assertTrue(engine.session().transactions().toString(),
            engine.session().transactions().isEmpty());
        assertEquals(0L, engine.metrics(1_010_000L).net);
    }

    @Test
    public void theSailorsAmuletStateSwapIsNeutral()
    {
        // Charging the sailors' amulet turns its inert state into the charged one; the pair is the
        // same worth. The armed use-on load books nothing (owner 2026-10-14: its charges measure
        // through the amulet's Check); this no-intent settle is the fail-safe where the runes
        // book rather than vanish.
        assertSwapped(ItemID.SAILORS_AMULET_EMPTY, ItemID.SAILORS_AMULET);

        Engine engine = settle(
            mapOf(ItemID.SAILORS_AMULET_EMPTY, 1L, ItemID.LAWRUNE, 1L, ItemID.WATERRUNE, 10L),
            mapOf(ItemID.SAILORS_AMULET, 1L));
        for (Transaction row : engine.session().transactions())
        {
            for (Flow flow : row.flows())
            {
                assertTrue("the amulet's states never book: " + flow.item,
                    flow.item != ItemID.SAILORS_AMULET
                        && flow.item != ItemID.SAILORS_AMULET_EMPTY);
            }
        }
        assertEquals(-(300L + 10L * 5L), engine.metrics(1_010_000L).net);
    }

    @Test
    public void theSailingBlowpipeChargeStatesAreOneItemInTheSnapshot()
    {
        // Loading or unloading darts swaps the sailing blowpipe's id. Capture canonicalises the
        // charged id to the empty form (item_states.tsv), so the pair legs vanish from the
        // snapshot before any settle runs; the dart flows themselves book at load/unload.
        Snapshots containers = new Snapshots(null, null);
        int[][] pipes = {
            {ItemID.CAMPHOR_BLOWPIPE, ItemID.CAMPHOR_BLOWPIPE_EMPTY},
            {ItemID.IRONWOOD_BLOWPIPE, ItemID.IRONWOOD_BLOWPIPE_EMPTY},
            {ItemID.ROSEWOOD_BLOWPIPE, ItemID.ROSEWOOD_BLOWPIPE_EMPTY}};
        for (int[] pipe : pipes)
        {
            assertEquals(pipe[0] + " -> " + pipe[1], pipe[1], containers.canonical(pipe[0]));
            assertEquals("the empty form is its own base: " + pipe[1], pipe[1], containers.canonical(pipe[1]));
        }
    }

    @Test
    public void theStuffedFishStatesAreOneItemInTheSnapshot()
    {
        // Stuffing a big fish swaps its id at the taxidermist; capture canonicalises the stuffed
        // id to the unstuffed fish (item_states.tsv), so only the taxidermist coins book.
        Snapshots containers = new Snapshots(null, null);
        int[][] fish = {
            {ItemID.POH_TROPHYDROP_BASS_STUFFED, ItemID.POH_TROPHYDROP_BASS},
            {ItemID.POH_TROPHYDROP_SWORDFISH_STUFFED, ItemID.POH_TROPHYDROP_SWORDFISH},
            {ItemID.POH_TROPHYDROP_HARPOONFISH_STUFFED, ItemID.POH_TROPHYDROP_HARPOONFISH},
            {ItemID.POH_TROPHYDROP_SHARK_STUFFED, ItemID.POH_TROPHYDROP_SHARK},
            {ItemID.POH_TROPHYDROP_GIANT_KRILL_STUFFED, ItemID.POH_TROPHYDROP_GIANT_KRILL},
            {ItemID.POH_TROPHYDROP_HADDOCK_STUFFED, ItemID.POH_TROPHYDROP_HADDOCK},
            {ItemID.POH_TROPHYDROP_YELLOWFIN_STUFFED, ItemID.POH_TROPHYDROP_YELLOWFIN},
            {ItemID.POH_TROPHYDROP_HALIBUT_STUFFED, ItemID.POH_TROPHYDROP_HALIBUT},
            {ItemID.POH_TROPHYDROP_BLUEFIN_STUFFED, ItemID.POH_TROPHYDROP_BLUEFIN},
            {ItemID.POH_TROPHYDROP_MARLIN_STUFFED, ItemID.POH_TROPHYDROP_MARLIN}};
        for (int[] pair : fish)
        {
            assertEquals(pair[0] + " -> " + pair[1], pair[1], containers.canonical(pair[0]));
            assertEquals("the unstuffed form is its own base: " + pair[1], pair[1], containers.canonical(pair[1]));
        }
    }

    @Test
    public void theStuffedCombatTrophyStatesAreOneItemInTheSnapshot()
    {
        // Stuffing a trophy head swaps its id at the taxidermist; capture canonicalises the
        // stuffed id to the unstuffed head (item_states.tsv), so only the taxidermist coins book.
        Snapshots containers = new Snapshots(null, null);
        int[][] trophies = {
            {ItemID.POH_TROPHYDROP_CRAWLINGHAND_STUFFED, ItemID.POH_TROPHYDROP_CRAWLINGHAND},
            {ItemID.POH_TROPHYDROP_COCKATRICE_STUFFED, ItemID.POH_TROPHYDROP_COCKATRICE},
            {ItemID.POH_TROPHYDROP_BASILISK_STUFFED, ItemID.POH_TROPHYDROP_BASILISK},
            {ItemID.POH_TROPHYDROP_KURASK_STUFFED, ItemID.POH_TROPHYDROP_KURASK},
            {ItemID.POH_TROPHYDROP_ABYSSALDEMON_STUFFED, ItemID.POH_TROPHYDROP_ABYSSALDEMON},
            {ItemID.POH_TROPHYDROP_KBD_STUFFED, ItemID.POH_TROPHYDROP_KBD},
            {ItemID.POH_TROPHYDROP_KALPHITEQUEEN_STUFFED, ItemID.POH_TROPHYDROP_KALPHITEQUEEN},
            {ItemID.POH_PITYDROP_KALPHITEQUEEN_STUFFED, ItemID.POH_PITYDROP_KALPHITEQUEEN},
            {ItemID.VORKATH_HEAD_STUFFED, ItemID.VORKATH_HEAD},
            {ItemID.POH_ALCHEMICAL_HYDRA_HEAD_STUFFED, ItemID.POH_ALCHEMICAL_HYDRA_HEAD}};
        for (int[] pair : trophies)
        {
            assertEquals(pair[0] + " -> " + pair[1], pair[1], containers.canonical(pair[0]));
            assertEquals("the unstuffed form is its own base: " + pair[1], pair[1], containers.canonical(pair[1]));
        }
    }

    private static void assertSwapped(int first, int second)
    {
        List<Flow> flows = new ArrayList<>();
        flows.add(flow(first, -1L));
        flows.add(flow(second, 1L));
        assertTrue(first + " -> " + second, FlowFilters.withoutSwaps(flows).isEmpty());
    }

    private static void assertKept(int first, int second)
    {
        List<Flow> flows = new ArrayList<>();
        flows.add(flow(first, -1L));
        flows.add(flow(second, 1L));
        assertEquals(first + " -> " + second, 2, FlowFilters.withoutSwaps(flows).size());
    }

    private static Flow flow(int itemId, long quantity)
    {
        return new Flow(itemId, "Item " + itemId, quantity, 100, quantity * 100);
    }

    private static Engine settle(Map<Integer, Long> before, Map<Integer, Long> after)
    {
        Engine engine = new Engine(deltas ->
        {
            List<Flow> flows = new ArrayList<>();
            deltas.forEach((id, quantity) ->
            {
                int price = id == ItemID.NATURERUNE ? 300
                    : id == ItemID.LAWRUNE ? 300
                    : id == ItemID.WATERRUNE ? 5 : 400_000;
                flows.add(new Flow(id, "Item " + id, quantity, price, quantity * price));
            });
            return flows;
        }, new TransactionClassifier(), new GpManagerConfig()
        {
        });
        engine.ensureSession(1_000_000L);
        engine.setBaseline(new Snapshot(new HashMap<>(before)));
        engine.markDirty();
        for (int tick = 1; tick <= 5; tick++)
        {
            engine.processIfDirty(new Snapshot(new HashMap<>(after)), 1_000_000L + tick * 600L, null);
        }
        return engine;
    }

}
