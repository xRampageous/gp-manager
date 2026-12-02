package com.gpmanager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Skill;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** A coal bag has no varbit: only a confirmed count plus measured loose-coal movement can move it. */
public class CoalBagStockTest
{
    private static final long T0 = 1_800_000_000_000L;
    private static final Map<Integer, String> NAMES = Map.of(
            ItemID.COAL, "Coal", ItemID.IRON_ORE, "Iron ore", ItemID.STEEL_BAR, "Steel bar");
    private static final Map<Integer, Integer> PRICES = Map.of(
            ItemID.COAL, 100, ItemID.IRON_ORE, 50, ItemID.STEEL_BAR, 600);

    @Test
    public void aCheckedBagJoinsCarriedCoalAndFillOrEmptyIsNeutral()
    {
        State state = new State();
        state.inventory.put(ItemID.COAL_BAG, 1L);
        state.inventory.put(ItemID.COAL, 10L);
        state.factory.coalMessage("the coal bag contains 10 pieces of coal.");
        Snapshot before = state.capture();
        assertEquals("10 loose + 10 in the bag", 20L, before.quantity(ItemID.COAL));

        state.tick++;
        state.inventory.put(ItemID.COAL, 0L);
        state.factory.coalMessage("the coal bag contains 20 pieces of coal.");
        Snapshot filled = state.capture();
        assertEquals(20L, filled.quantity(ItemID.COAL));
        assertTrue("a fill only moves coal", filled.diff(before).isEmpty());

        state.tick++;
        state.inventory.put(ItemID.COAL, 10L);
        state.factory.coalMessage("the coal bag still contains 10 pieces of coal.");
        Snapshot emptied = state.capture();
        assertEquals(20L, emptied.quantity(ItemID.COAL));
        assertTrue("an empty only moves coal", emptied.diff(filled).isEmpty());
    }

    @Test
    public void anUnknownBagNeverAddsCoal()
    {
        State state = new State();
        state.inventory.put(ItemID.COAL_BAG, 1L);
        state.inventory.put(ItemID.COAL, 3L);
        assertEquals(3L, state.capture().quantity(ItemID.COAL));
    }

    @Test
    public void miningIntoAnOpenBagMovesTheKnownCount()
    {
        State state = new State();
        state.inventory.put(ItemID.COAL_BAG_OPEN, 1L);
        state.factory.coalMessage("the coal bag contains 10 pieces of coal.");
        Snapshot before = state.capture();
        state.tick++;
        state.factory.coalMessage("you manage to mine some coal.");
        Snapshot after = state.capture();
        assertEquals(11L, after.quantity(ItemID.COAL));
        assertEquals(Long.valueOf(1L), after.diff(before).get(ItemID.COAL));
    }

    @Test
    public void aBagFundedSmeltBooksTheWholeRecipeOnce()
    {
        State state = new State();
        state.inventory.put(ItemID.COAL_BAG, 1L);
        state.inventory.put(ItemID.COAL, 1L);
        state.inventory.put(ItemID.IRON_ORE, 1L);
        state.factory.coalMessage("the coal bag contains 27 pieces of coal.");
        Snapshot before = state.capture();
        assertEquals(28L, before.quantity(ItemID.COAL));

        Engine engine = engine();
        engine.startCustom("Smithing", T0);
        engine.setBaseline(before);
        engine.markContext(Context.PRODUCTION, 6, "Smelting");

        // One loose coal and one from the bag make the steel bar; the bag count must fall to 26.
        state.tick++;
        state.xp = 50;
        state.inventory.remove(ItemID.IRON_ORE);
        state.inventory.remove(ItemID.COAL);
        state.inventory.put(ItemID.STEEL_BAR, 1L);
        Snapshot after = state.capture();
        assertEquals(26L, after.quantity(ItemID.COAL));
        assertEquals(Long.valueOf(-2L), after.diff(before).get(ItemID.COAL));
        assertEquals(Long.valueOf(-1L), after.diff(before).get(ItemID.IRON_ORE));
        assertEquals(Long.valueOf(1L), after.diff(before).get(ItemID.STEEL_BAR));

        engine.markDirty();
        Transaction row = null;
        for (int i = 0; i < 3; i++) {
            Transaction settled = engine.processIfDirty(snapshot(after), T0 + 600L * (i + 1), null);
            if (settled != null) row = settled;
        }
        assertNotNull("the measured steel-bar recipe books", row);
        assertEquals(TransactionType.PROCESSING, row.type());
        assertTrue(row.flows().stream().anyMatch(f -> f.item == ItemID.COAL && f.quantity == -2L));
        assertTrue(row.flows().stream().anyMatch(f -> f.item == ItemID.IRON_ORE && f.quantity == -1L));
        assertTrue(row.flows().stream().anyMatch(f -> f.item == ItemID.STEEL_BAR && f.quantity == 1L));
    }

    @Test
    public void aCatalystHalvesTheMeasuredBagShare()
    {
        State state = new State();
        state.inventory.put(ItemID.COAL_BAG, 1L);
        state.inventory.put(ItemID.IRON_ORE, 1L);
        state.inventory.put(ItemID.SMITHING_CATALYST, 1L);
        state.factory.coalMessage("the coal bag contains 10 pieces of coal.");
        state.capture();
        state.tick++;
        state.xp = 50;
        state.inventory.remove(ItemID.IRON_ORE);
        state.inventory.remove(ItemID.SMITHING_CATALYST);
        state.inventory.put(ItemID.STEEL_BAR, 1L);
        assertEquals(9L, state.capture().quantity(ItemID.COAL));
    }

    private static Engine engine()
    {
        return new Engine(deltas ->
        {
            List<Flow> flows = new ArrayList<>();
            deltas.forEach((id, quantity) -> flows.add(new Flow(id, NAMES.getOrDefault(id, "Item"),
                    quantity, PRICES.getOrDefault(id, 1), quantity * PRICES.getOrDefault(id, 1),
                    PriceSource.GRAND_EXCHANGE)));
            return flows;
        }, new TransactionClassifier(), new GpManagerConfig()
        {
            @Override public int stabilizationTicks() { return 0; }
        });
    }

    private static Snapshot snapshot(Snapshot source)
    {
        return new Snapshot(new LinkedHashMap<>(source.items));
    }

    static final class State
    {
        final Map<Integer, Long> inventory = new LinkedHashMap<>();
        final SnapshotFactory factory;
        int tick = 1, xp;

        State()
        {
            Client client = LootingBagMovementTest.proxy(Client.class, (method, args) ->
            {
                switch (method)
                {
                    case "getItemContainer":
                        int id = (Integer) args[0];
                        return id == InventoryID.INV ? container(inventory)
                                : id == InventoryID.WORN ? container(Map.of()) : null;
                    case "getTickCount": return tick;
                    case "getSkillExperience": return args[0] == Skill.SMITHING ? xp : 0;
                    case "getGameState": return GameState.LOGGED_IN;
                    case "getAccountHash": return 1L;
                    default: return null;
                }
            });
            factory = new SnapshotFactory(client, null);
        }

        Snapshot capture() { return factory.capture(true, true); }

        static ItemContainer container(Map<Integer, Long> items)
        {
            return LootingBagMovementTest.proxy(ItemContainer.class, (method, args) ->
                    method.equals("getItems")
                            ? items.entrySet().stream()
                                    .map(entry -> new Item(entry.getKey(), entry.getValue().intValue()))
                                    .toArray(Item[]::new)
                            : null);
        }
    }
}
