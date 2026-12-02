package com.gpmanager;

import com.google.gson.Gson;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Activating the blackstone fragment swaps its id, and the swap must not swallow a pickup
 * beside it. Wiki "Blackstone fragment" revision 15367824 (fetched 2026-12-01): normal 28357,
 * glowing 28356, and Activate swaps them. RuneLite 1.13.3 client item_variations.json groups
 * them as "blackstone fragment": [28356, 28357], and ItemID names them
 * BLACKSTONE_FRAGMENT_ACTIVE (28356) and BLACKSTONE_FRAGMENT (28357). Both ids are
 * quest_junk.tsv rows, and a settle clears a batch containing quest junk wholesale, so without
 * the item_states.tsv pair a real pickup in the same change is lost.
 */
public class BlackstoneFragmentStateTest
{
    private static final int GLOWING = ItemID.BLACKSTONE_FRAGMENT_ACTIVE;
    private static final int NORMAL = ItemID.BLACKSTONE_FRAGMENT;
    private static final int COINS = ItemID.COINS;
    private static final int SHARK = ItemID.SHARK;
    private static final long SHARK_VALUE = 900L;
    private static final long T0 = ReviewFixesTest.T0;

    private static final GpManagerConfig CONFIG = new GpManagerConfig()
    {
        @Override public int stabilizationTicks() { return 0; }
        @Override public boolean autoStartSession() { return false; }
    };

    @Test
    public void aPickupBesideTheFragmentSwapBooksThePickup()
    {
        Engine engine = engine();
        engine.setBaseline(capture(Map.of(NORMAL, 1L, COINS, 100L)));
        Snapshot settled = capture(Map.of(GLOWING, 1L, COINS, 100L, SHARK, 1L));

        assertNull("the first stable sample only arms the settle",
            engine.processIfDirty(settled, T0 + 600L, null));
        Transaction pickup = engine.processIfDirty(settled, T0 + 1_200L, null);
        assertNotNull("the real pickup must settle, not be cleared with quest junk", pickup);

        List<Transaction> rows = engine.session().transactions();
        assertEquals("one row for the change", 1, rows.size());
        assertEquals(TransactionType.GAIN, pickup.type());
        assertEquals(1L, pickup.quantity(SHARK, true));
        assertEquals("the fragment state swap books no leg", 0L,
            pickup.quantity(NORMAL, false) + pickup.quantity(GLOWING, false));
        assertTrue("no Review", engine.getReviewRows().isEmpty());
        Metrics metrics = engine.metrics(T0 + 10_000L);
        assertEquals("only the shark is income", SHARK_VALUE, metrics.income);
        assertEquals("the fragment costs nothing", 0L, metrics.cost);
        assertEquals("net is the shark value", SHARK_VALUE, metrics.net);
    }

    @Test
    public void activatingAndRecallingTheFragmentBooksNothing()
    {
        Engine engine = engine();
        engine.setBaseline(capture(Map.of(NORMAL, 1L)));
        Snapshot glowing = capture(Map.of(GLOWING, 1L));
        assertNull(engine.processIfDirty(glowing, T0 + 600L, null));
        assertNull("activating is a pure state swap", engine.processIfDirty(glowing, T0 + 1_200L, null));

        Snapshot normal = capture(Map.of(NORMAL, 1L));
        assertNull(engine.processIfDirty(normal, T0 + 1_800L, null));
        assertNull("recalling is a pure state swap", engine.processIfDirty(normal, T0 + 2_400L, null));

        assertEquals("no receipt for either state", 0, engine.session().transactions().size());
        assertTrue("no Review", engine.getReviewRows().isEmpty());
        assertEquals(0L, engine.metrics(T0 + 10_000L).net);
    }

    @Test
    public void aLoneFragmentGrantStaysQuestJunk()
    {
        for (int fragment : new int[] {NORMAL, GLOWING})
        {
            Engine engine = engine();
            engine.setBaseline(capture(Map.of(COINS, 100L)));
            Snapshot granted = capture(Map.of(COINS, 100L, fragment, 1L));
            assertNull(engine.processIfDirty(granted, T0 + 600L, null));
            assertNull("a lone fragment is non-economic quest junk",
                engine.processIfDirty(granted, T0 + 1_200L, null));
            assertEquals("no row for " + fragment, 0, engine.session().transactions().size());
            assertTrue("no Review", engine.getReviewRows().isEmpty());
            assertEquals(0L, engine.metrics(T0 + 10_000L).net);
        }
    }

    private static Engine engine()
    {
        JsonCodec.bind(new Gson());
        Engine engine = new Engine(deltas ->
        {
            List<Flow> flows = new ArrayList<>();
            deltas.forEach((id, quantity) ->
            {
                long unit = id == SHARK ? SHARK_VALUE : id == COINS ? 1L : 0L;
                flows.add(new Flow(id, name(id), quantity, unit, quantity * unit));
            });
            return flows;
        }, new TransactionClassifier(), CONFIG);
        engine.ensureSession(T0);
        return engine;
    }

    private static String name(int id)
    {
        if (id == GLOWING || id == NORMAL) return "Blackstone fragment";
        if (id == SHARK) return "Shark";
        return "Item " + id;
    }

    /** Production capture: the client reports only the inventory it holds. */
    private static Snapshot capture(Map<Integer, Long> pack)
    {
        List<Item> items = new ArrayList<>();
        pack.forEach((id, quantity) -> items.add(new Item(id, quantity.intValue())));
        ItemContainer inventory = (ItemContainer) Proxy.newProxyInstance(
            ItemContainer.class.getClassLoader(), new Class<?>[]{ItemContainer.class},
            (proxy, method, args) -> "getItems".equals(method.getName()) ? items.toArray(new Item[0]) : null);
        Client client = (Client) Proxy.newProxyInstance(
            Client.class.getClassLoader(), new Class<?>[]{Client.class},
            (proxy, method, args) -> "getItemContainer".equals(method.getName())
                && (int) args[0] == InventoryID.INV ? inventory : null);
        return new SnapshotFactory(client, null).capture(false, false);
    }
}
