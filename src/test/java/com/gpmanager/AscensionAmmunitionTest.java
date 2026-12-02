package com.gpmanager;

import com.google.gson.Gson;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.ParamID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Ascension crossbow ammunition accounting (OSRS Wiki revisions 15411492, 15402817, 15406621,
 * 15417605, 15406632 and 15406633, 2026-11-14 to 2026-11-27; bolt pouch revision 15403582;
 * RuneLite 1.13.3 ItemID/VarPlayerID gameval and ParamID.QUIVER_AMMO_AVAILABLE).
 *
 * <p>The six ids split into the weapon (34681, a plain 2H crossbow) and five ammunition items
 * (34684 plain, 34690/34696 diamond, 34702/34708 onyx). The plugin already has a generic,
 * name-driven ammunition path: patterns.tsv matches the "... bolts" / "... bolts (e)" names,
 * ActionReader.isAmmo excludes fletching parts, a loss-only ammunition batch books one FIRE row at
 * the observed quantity and market price, and a measured Ava's save simply produces no inventory
 * delta. These tests pin that generic path against the crossbow family; no production add is
 * expected. One fixture supplies the live Dizana's quiver varps and item param, so the quiver path
 * is pinned rather than assumed.
 *
 * <p>Hub PR #20452 (merged 2026-11-10) records the death case: the client strips equipped and
 * quiver ammo one or two ticks before ActorDeath. This plugin already keeps a six-tick quiver
 * history (QuiverSupportTest), so a death stays neutral rather than becoming a fired shot.
 *
 * <p>The bolt pouch is already registered as neutral custody. The client exposes no pouch contents
 * (InventoryID has no bolt-pouch container), so a shot fired from the pouch changes no observed
 * count and books nothing. This is the pre-existing gap for every bolt type, recorded here rather
 * than patched in src/main.
 */
public class AscensionAmmunitionTest
{
    private static final long T0 = 1_800_000_000_000L;
    private static final long TICK = 600L;

    private static final GpManagerConfig CONFIG = new GpManagerConfig()
    {
        @Override public int stabilizationTicks() { return 0; }
    };

    /** The five Ascension bolt ids; the crossbow is deliberately not in this list. */
    private static final int[] BOLTS = {
        ItemID.ASCENSION_BOLTS,
        ItemID.ASCENSION_BOLTS_DIAMOND_UNENCHANTED,
        ItemID.ASCENSION_BOLTS_DIAMOND_ENCHANTED,
        ItemID.ASCENSION_BOLTS_ONYX_UNENCHANTED,
        ItemID.ASCENSION_BOLTS_ONYX_ENCHANTED
    };

    @Test public void theSixIdsSplitTheCrossbowFromItsBolts()
    {
        assertEquals("the crossbow id from Wiki revision 15411492",
            34_681, ItemID.ASCENSION_CROSSBOWS);
        assertEquals(34_684, ItemID.ASCENSION_BOLTS);
        assertEquals(34_690, ItemID.ASCENSION_BOLTS_DIAMOND_UNENCHANTED);
        assertEquals(34_696, ItemID.ASCENSION_BOLTS_DIAMOND_ENCHANTED);
        assertEquals(34_702, ItemID.ASCENSION_BOLTS_ONYX_UNENCHANTED);
        assertEquals(34_708, ItemID.ASCENSION_BOLTS_ONYX_ENCHANTED);

        for (int bolt : BOLTS)
        {
            assertTrue(name(bolt) + " is ammunition", ActionReader.isAmmo(name(bolt)));
            assertNull(name(bolt) + " is not a charge counter", ChargeCheck.supported(bolt));
        }
        assertFalse("the crossbow is the weapon, not its ammunition",
            ActionReader.isAmmo(name(ItemID.ASCENSION_CROSSBOWS)));
        assertNull("the crossbow has no charge row to book",
            ChargeCheck.supported(ItemID.ASCENSION_CROSSBOWS));
    }

    @Test public void aLossOnlyAscensionBoltBatchBooksOneFireRow()
    {
        for (int bolt : BOLTS)
        {
            Harness h = new Harness(Map.of(bolt, 100L));
            Transaction fired = h.settle(Map.of(bolt, 60L));

            assertNotNull(name(bolt) + " settles a row", fired);
            assertEquals(name(bolt), TransactionType.CONSUMPTION, fired.type());
            assertEquals(name(bolt), ActionKind.FIRE, fired.action());
            assertTrue(name(bolt), fired.counts());
            assertEquals("the actual quantity fired", 40L, fired.quantity(bolt, false));
            assertEquals("40 bolts at the market unit price", -4_000L, fired.net());
            assertEquals(name(bolt) + " books exactly one row", 1, h.rows().size());
            assertEquals("the market price is kept", 100L, fired.flows().get(0).unitPrice);
            assertEquals(PriceSource.GRAND_EXCHANGE, fired.flows().get(0).priceSource);
        }
    }

    @Test public void aBoltPickupIsNeverFiredAmmo()
    {
        for (int bolt : BOLTS)
        {
            Harness h = new Harness(Map.of());
            Transaction gained = h.settle(Map.of(bolt, 12L));

            assertNotNull(name(bolt) + " is still a real gain", gained);
            assertEquals(name(bolt) + " is a gain", TransactionType.GAIN, gained.type());
            assertNull("a pickup has no firing verb", gained.action());
            assertTrue("no pickup may be booked as FIRE",
                h.rows().stream().noneMatch(row -> row.action() == ActionKind.FIRE));
            assertEquals(1_200L, h.engine.metrics(h.now).income);
            assertEquals(0L, h.engine.metrics(h.now).cost);
        }
    }

    @Test public void aMixedBatchKeepsTheNonAmmoItemClassification()
    {
        int bolt = ItemID.ASCENSION_BOLTS;
        Harness h = new Harness(Map.of(bolt, 100L, ItemID.SHARK, 10L));
        h.settle(Map.of(bolt, 95L, ItemID.SHARK, 9L));

        List<Transaction> rows = h.rows();
        assertFalse("the mixed batch still books", rows.isEmpty());
        long fired = rows.stream().filter(row -> row.action() == ActionKind.FIRE)
            .mapToLong(row -> row.quantity(bolt, false)).sum();
        assertEquals("the five bolts are a fired slice", 5L, fired);
        assertTrue("only ammunition may be named Fired", rows.stream()
            .filter(row -> row.action() == ActionKind.FIRE)
            .flatMap(row -> row.flows().stream())
            .allMatch(flow -> ActionReader.isAmmo(flow.name)));
        assertEquals("the shark keeps its own consumption row", 1L, rows.stream()
            .filter(row -> row.action() != ActionKind.FIRE)
            .mapToLong(row -> row.quantity(ItemID.SHARK, false)).sum());
        assertEquals("5 bolts at 100 plus one shark at 500", -1_000L,
            h.engine.metrics(h.now).net);

        // A batch with no ammunition is untouched by the ammo rule.
        Harness plain = new Harness(Map.of(ItemID.SHARK, 10L));
        plain.settle(Map.of(ItemID.SHARK, 8L));
        assertTrue(plain.rows().stream().noneMatch(row -> row.action() == ActionKind.FIRE));
    }

    @Test public void anAvasSaveLeavesNoRowAndTheNextLossBooksNormally()
    {
        int bolt = ItemID.ASCENSION_BOLTS;
        Harness h = new Harness(Map.of(bolt, 100L));

        assertNull("a fully saved volley changes nothing", h.settle(Map.of(bolt, 100L)));
        assertTrue("a save is never a row", h.rows().isEmpty());
        assertEquals(0L, h.engine.metrics(h.now).net);
        assertEquals("a save is never income", 0L, h.engine.metrics(h.now).income);

        Transaction first = h.settle(Map.of(bolt, 97L));
        assertNotNull("the next real loss books", first);
        assertEquals(ActionKind.FIRE, first.action());
        assertEquals("only the three unsaved bolts left the pack", 3L,
            first.quantity(bolt, false));
        assertEquals(-300L, first.net());
        assertEquals("the unsaved bolts are a cost", 300L, h.engine.metrics(h.now).cost);
        assertEquals("a save never becomes income", 0L, h.engine.metrics(h.now).income);

        Transaction second = h.settle(Map.of(bolt, 95L));
        assertNotNull(second);
        assertEquals("the following loss books only itself", 2L,
            second.quantity(bolt, false));
        assertEquals("two real losses, no phantom save row", 2, h.rows().size());
    }

    @Test public void ascensionBoltsInDizanasQuiverFireThroughTheLiveVarpPath()
    {
        int bolt = ItemID.ASCENSION_BOLTS;
        QuiverHarness h = new QuiverHarness(bolt, Map.of(), 250);

        h.ammo = 247;
        Transaction fired = h.settle();

        assertNotNull("a quiver-only volley settles", fired);
        assertEquals(ActionKind.FIRE, fired.action());
        assertEquals("the varp delta is the fired quantity", 3L,
            fired.quantity(bolt, false));
        assertEquals(-300L, fired.net());
        assertEquals(1, h.rows().size());
    }

    @Test public void loadingAscensionBoltsIntoTheQuiverIsNeutral()
    {
        int bolt = ItemID.ASCENSION_BOLTS;
        QuiverHarness h = new QuiverHarness(bolt, Map.of(bolt, 10L), 250);

        // Fill: ten bolts move from the pack into the quiver, so the combined count is unchanged.
        h.inventory.clear();
        h.ammo = 260;
        assertNull("loading is custody, not a shot", h.settle());
        assertTrue(h.rows().isEmpty());

        h.ammo = 258;
        Transaction fired = h.settle();
        assertNotNull("the next volley books normally", fired);
        assertEquals(ActionKind.FIRE, fired.action());
        assertEquals(2L, fired.quantity(bolt, false));
    }

    @Test public void theBoltPouchIsNeutralCustodyAndAnUnobservedPouchShotBooksNothing()
    {
        assertEquals("bolt_pouch", ContainerCatalogue.familyFor("Bolt pouch"));
        assertTrue(ContainerCatalogue.isNeutral(ContainerCatalogue.classify("Store", false)));

        // The pouch is not the quiver: with no quiver carried, stale quiver varps are ignored and
        // the pouch contents never enter the snapshot. A shot fired from the pouch therefore
        // changes no observed count and books nothing. This is the pre-existing gap for all bolts,
        // not an Ascension-crossbow regression.
        QuiverHarness h = new QuiverHarness(ItemID.ASCENSION_BOLTS,
            Map.of(ItemID.XBOWS_BOLT_POUCH, 1L), 100, false);
        assertEquals("pouch contents are not the quiver varps", 0L,
            h.capture().quantity(ItemID.ASCENSION_BOLTS));
        assertNull("an invisible pouch shot books nothing", h.settle());
        assertTrue(h.rows().isEmpty());
    }

    @Test public void theCrossbowAddsNoChargeRowTableOrSchema()
    {
        assertNull("the crossbow is a plain weapon", ChargeCheck.supported(ItemID.ASCENSION_CROSSBOWS));
        assertEquals("schema 110 stays", 110, SavedState.CURRENT_SCHEMA_VERSION);
        assertEquals("the saved action name is unchanged", "FIRE", ActionKind.FIRE.name());

        for (String[] row : GameData.rows("charged_items"))
            assertFalse("no Ascension charge row: " + String.join("\t", row),
                String.join("\t", row).toUpperCase().contains("ASCENSION"));
        for (String[] row : GameData.rows("production_recipes"))
            assertFalse("no production table add for the crossbow",
                row[0].equals("34681"));
        assertTrue("the generic ammunition rule already covers the family",
            GameData.rows("patterns").stream().anyMatch(row -> row[0].equals("ammunition")));
        assertTrue("the bolt pouch was already a neutral container",
            GameData.rows("utility_containers").stream()
                .anyMatch(row -> row[0].equals("bolt pouch")));
    }

    /**
     * One deterministic inventory settle: explicit timestamps, stabilizationTicks=0, no clock or
     * event auto-advance beyond the fixture's own ticks.
     */
    private static final class Harness
    {
        final Engine engine = engine();
        final Map<Integer, Long> inventory = new LinkedHashMap<>();
        long now = T0;

        Harness(Map<Integer, Long> baseline)
        {
            inventory.putAll(baseline);
            engine.setBaseline(new Snapshot(inventory));
        }

        Transaction settle(Map<Integer, Long> next)
        {
            inventory.clear();
            inventory.putAll(next);
            Snapshot snapshot = new Snapshot(inventory);
            engine.markDirty();
            Transaction booked = null;
            for (int attempt = 0; attempt < 4 && booked == null; attempt++)
            {
                now += TICK;
                booked = engine.processIfDirty(snapshot, now, null);
            }
            return booked;
        }

        List<Transaction> rows()
        {
            return engine.session().transactions();
        }
    }

    /**
     * The live Dizana's quiver path: the two temp varps plus the item's QUIVER_AMMO_AVAILABLE
     * param, captured through SnapshotFactory exactly as the plugin reads them.
     */
    private static final class QuiverHarness
    {
        final Map<Integer, Long> inventory = new LinkedHashMap<>();
        final Map<Integer, Item> worn = new LinkedHashMap<>();
        final Engine engine = engine();
        final SnapshotFactory factory;
        final int ammoId;
        int ammo;
        int tick = 10;
        long now = T0;

        QuiverHarness(int ammoId, Map<Integer, Long> inventory, int ammo)
        {
            this(ammoId, inventory, ammo, true);
        }

        QuiverHarness(int ammoId, Map<Integer, Long> inventory, int ammo, boolean equipQuiver)
        {
            this.ammoId = ammoId;
            this.ammo = ammo;
            this.inventory.putAll(inventory);
            JsonCodec.bind(new Gson());
            Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(),
                new Class<?>[]{Client.class}, (proxy, method, args) -> {
                    switch (method.getName())
                    {
                        case "getGameState": return GameState.LOGGED_IN;
                        case "getTickCount": return tick;
                        case "getItemDefinition": return composition((int) args[0]);
                        case "getItemContainer":
                            int container = (int) args[0];
                            return container == InventoryID.INV
                                ? container(false) : container == InventoryID.WORN ? container(true) : null;
                        case "getVarpValue":
                            int varp = (int) args[0];
                            return varp == VarPlayerID.DIZANAS_QUIVER_TEMP_AMMO ? this.ammoId
                                : varp == VarPlayerID.DIZANAS_QUIVER_TEMP_AMMO_AMOUNT ? this.ammo : 0;
                        default: return zero(method.getReturnType());
                    }
                });
            if (equipQuiver)
                worn.put(EquipmentInventorySlot.CAPE.getSlotIdx(),
                    new Item(ItemID.DIZANAS_QUIVER_CHARGED, 1));
            factory = new SnapshotFactory(client, null);
            engine.setBaseline(capture());
        }

        Snapshot capture()
        {
            return factory.capture(true, false);
        }

        Transaction settle()
        {
            Snapshot snapshot = capture();
            engine.markDirty();
            Transaction booked = null;
            for (int attempt = 0; attempt < 4 && booked == null; attempt++)
            {
                tick++;
                now += TICK;
                booked = engine.processIfDirty(snapshot, now, null);
            }
            return booked;
        }

        List<Transaction> rows()
        {
            return engine.session().transactions();
        }

        ItemContainer container(boolean equipment)
        {
            return (ItemContainer) Proxy.newProxyInstance(ItemContainer.class.getClassLoader(),
                new Class<?>[]{ItemContainer.class}, (proxy, method, args) -> {
                    switch (method.getName())
                    {
                        case "getItems":
                            return equipment ? worn.values().toArray(new Item[0])
                                : inventory.entrySet().stream().map(entry ->
                                    new Item(entry.getKey(), entry.getValue().intValue())).toArray(Item[]::new);
                        case "getItem":
                            return equipment ? worn.get((int) args[0]) : null;
                        case "size":
                            return equipment ? 14 : 28;
                        default:
                            return zero(method.getReturnType());
                    }
                });
        }
    }

    private static Engine engine()
    {
        JsonCodec.bind(new Gson());
        Engine engine = new Engine(AscensionAmmunitionTest::flows,
            new TransactionClassifier(), CONFIG);
        engine.ensureSession(T0);
        return engine;
    }

    private static List<Flow> flows(Map<Integer, Long> deltas)
    {
        List<Flow> flows = new ArrayList<>();
        deltas.forEach((id, quantity) -> flows.add(new Flow(id, name(id), quantity,
            price(id), quantity * price(id), PriceSource.GRAND_EXCHANGE)));
        return flows;
    }

    private static ItemComposition composition(int id)
    {
        return (ItemComposition) Proxy.newProxyInstance(ItemComposition.class.getClassLoader(),
            new Class<?>[]{ItemComposition.class}, (proxy, method, args) -> {
                switch (method.getName())
                {
                    case "getName": return name(id);
                    case "getIntValue":
                        return (int) args[0] == ParamID.QUIVER_AMMO_AVAILABLE
                            && id == ItemID.DIZANAS_QUIVER_CHARGED ? 1 : 0;
                    default: return zero(method.getReturnType());
                }
            });
    }

    private static Object zero(Class<?> type)
    {
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == boolean.class) return false;
        return null;
    }

    private static long price(int id)
    {
        return id == ItemID.SHARK ? 500L : 100L;
    }

    private static String name(int id)
    {
        switch (id)
        {
            case ItemID.ASCENSION_CROSSBOWS: return "Ascension crossbows";
            case ItemID.ASCENSION_BOLTS: return "Ascension bolts";
            case ItemID.ASCENSION_BOLTS_DIAMOND_UNENCHANTED: return "Diamond ascension bolts";
            case ItemID.ASCENSION_BOLTS_DIAMOND_ENCHANTED: return "Diamond ascension bolts (e)";
            case ItemID.ASCENSION_BOLTS_ONYX_UNENCHANTED: return "Onyx ascension bolts";
            case ItemID.ASCENSION_BOLTS_ONYX_ENCHANTED: return "Onyx ascension bolts (e)";
            case ItemID.DIZANAS_QUIVER_CHARGED: return "Dizana's quiver";
            case ItemID.SHARK: return "Shark";
            case ItemID.XBOWS_BOLT_POUCH: return "Bolt pouch";
            default: return "Item " + id;
        }
    }
}
