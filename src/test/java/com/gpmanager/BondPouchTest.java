package com.gpmanager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Bond-pouch storage is custody, not a loss and a fresh gain. */
public class BondPouchTest
{
    private static final int BOND = ItemID.OSRS_BOND;
    private static final long T0 = 1_000_000_000_000L;

    private static ItemContainer container(Item... items)
    {
        return LootingBagMovementTest.proxy(ItemContainer.class,
            (method, args) -> method.equals("getItems") ? items : null);
    }

    private static ItemContainerChanged changed(ItemContainer contents)
    {
        return new ItemContainerChanged(InventoryID.BONDS_POUCH, contents);
    }

    private static Engine engine()
    {
        JsonCodec.bind(new com.google.gson.Gson());
        Engine engine = new Engine(deltas ->
        {
            List<Flow> flows = new ArrayList<>();
            deltas.forEach((id, quantity) -> flows.add(new Flow(id, "Old school bond", quantity, 1_200_000,
                quantity * 1_200_000, PriceSource.GRAND_EXCHANGE)));
            return flows;
        }, new TransactionClassifier(), new GpManagerConfig()
        {
            @Override
            public int stabilizationTicks()
            {
                return 0;
            }
        });
        engine.ensureSession(T0);
        return engine;
    }

    private static GpManagerPluginProbe plugin(Engine engine)
    {
        GpManagerPluginProbe plugin = new GpManagerPluginProbe();
        plugin.engine = engine;
        plugin.config = new GpManagerConfig() {};
        plugin.client = LootingBagMovementTest.proxy(Client.class, (method, args) ->
        {
            if (method.equals("getGameState")) return GameState.LOGGED_IN;
            if (method.equals("getTickCount")) return 100;
            return null;
        });
        plugin.containers = new SnapshotFactory(plugin.client, null);
        return plugin;
    }

    private static Transaction settle(Engine engine, long at, Map<Integer, Long> inventory)
    {
        engine.markDirty();
        return engine.processIfDirty(new Snapshot(inventory), at, null);
    }

    @Test
    public void depositingABondIsNeutral()
    {
        Engine engine = engine();
        engine.setBaseline(new Snapshot(Map.of(BOND, 1L)));
        GpManagerPluginProbe plugin = plugin(engine);

        plugin.onItemContainerChanged(changed(container()));
        plugin.onItemContainerChanged(changed(container(new Item(BOND, 1))));
        Transaction row = settle(engine, T0 + 600, Map.of());

        assertEquals(0L, engine.metrics(T0 + 601).net);
        assertTrue(row == null || !ReviewRules.needsReview(row));
        assertTrue(engine.session().transactions().stream().noneMatch(ReviewRules::needsReview));
    }

    @Test
    public void withdrawingABondIsNeutral()
    {
        Engine engine = engine();
        engine.setBaseline(new Snapshot(Map.of()));
        GpManagerPluginProbe plugin = plugin(engine);

        plugin.onItemContainerChanged(changed(container(new Item(BOND, 1))));
        plugin.onItemContainerChanged(changed(container()));
        Transaction row = settle(engine, T0 + 600, Map.of(BOND, 1L));

        assertEquals(0L, engine.metrics(T0 + 601).net);
        assertTrue(row == null || !ReviewRules.needsReview(row));
        assertFalse(engine.session().transactions().stream().anyMatch(ReviewRules::needsReview));
    }
}
