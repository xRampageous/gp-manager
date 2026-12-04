package com.gpmanager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;
import com.google.gson.Gson;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuAction;
import net.runelite.api.Player;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.AnimationChanged;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * Zorya's tome uncharge custody (owner report 2026-12-04).
 *
 * <p>Uncharging returns the tome's own stored runes: 3 astral and 2 nature per charge (OSRS Wiki
 * revision 15421736, "Players can uncharge the tome whenever and wherever they choose, getting all
 * of their runes back"; transcript revision 15395053, "Fully uncharge Zorya's tome?" then "You
 * uncharge Zorya's tome."). The returned stack is the player's own investment coming back, so it
 * must settle as a hard TRANSFER, never a counted GAIN, even when no Charge or Check line has told
 * the plugin the count since login.
 *
 * <p>These cases drive the real intake path one game tick at a time, in the same order as
 * {@code GpManagerPlugin.onGameTick}: bank evidence, {@code ChargeIntake.watchReturn}, then one
 * {@code Engine.processIfDirty}. Stabilization is 0 and every tick and timestamp is explicit, so a
 * window that only works because a harness auto-advanced time cannot pass.
 */
public class ZoryaUnchargeTest
{
    private static final long T0 = ReviewFixesTest.T0;
    private static final int ASTRAL = ItemID.ASTRALRUNE, NATURE = ItemID.NATURERUNE,
        CHARGES = 20, UNIT_ASTRAL = 146, UNIT_NATURE = 163;

    /** The recorded MESBOX charge line (OSRS Wiki transcript revision 15395053). */
    private static final String CHARGE_20 =
        "You charge your Zorya's tome with 60x Astral rune, 40x Nature rune. It now has 20 charges.";
    /** The recorded MESBOX uncharge line; the returned runes arrive in the inventory. */
    private static final String UNCHARGE = "You uncharge Zorya's tome.";
    private static final int ATTACK_ANIMATION = AnimationID.TFA_HUMAN_ZORYA_TOME_ATTACK;

    private LongSupplier previousClock;

    @Before public void fixedClock()
    {
        previousClock = SafeMath.clock;
        SafeMath.clock = () -> T0 + 1_000L;
    }

    @After public void restoreClock()
    {
        SafeMath.clock = previousClock;
    }

    /**
     * The owner's case: a login that already holds a charged tome has no chat count, so the
     * baseline carries no stored runes. Uncharging still returns the player's own runes, and the
     * per-attack charge cost must stay the same.
     */
    @Test public void unchargingAnUnknownCountTomeReturnsTheRunesWithoutARowAndKeepsTheAttackCost()
    {
        Fixture f = new Fixture();
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME));
        f.carry(InventoryID.INV);
        f.baseline();

        f.unchargeClick();
        f.idle(12);
        f.answerYes();
        f.returnTome(3 * CHARGES, 2 * CHARGES);
        f.chat(ChatMessageType.MESBOX, UNCHARGE);
        f.settle();

        assertEquals("the returned astral stack is carried", 3L * CHARGES,
            f.capture().quantity(ASTRAL));
        assertEquals("the returned nature stack is carried", 2L * CHARGES,
            f.capture().quantity(NATURE));
        assertEquals("the charged tome became uncharged", 1L,
            f.capture().quantity(ItemID.ZORYAS_TOME_UNCHARGED));
        assertNoBookedRow(f);

        f.attack();
        List<Transaction> rows = f.counted();
        assertEquals("the uncharge must not disturb the per-attack charge: " + describe(rows),
            1, rows.size());
        Transaction cast = rows.get(0);
        assertEquals(TransactionType.CONSUMPTION, cast.type());
        assertEquals(ActionKind.CAST, cast.action());
        assertEquals("the bare tome still spends three astral runes", 3L,
            cast.quantity(ASTRAL, false));
        assertEquals("the bare tome still spends two nature runes", 2L,
            cast.quantity(NATURE, false));
        assertEquals(-(3L * UNIT_ASTRAL + 2L * UNIT_NATURE), cast.net());
        assertEquals("one attack at the recorded prices", -764L, f.net());
    }

    /**
     * The returned runes can arrive in two callbacks. The astral stack alone must not consume the
     * return evidence: the nature stack five ticks later is still custody.
     */
    @Test public void aSplitUnchargeReturnStaysNeutralAcrossBothComponents()
    {
        Fixture f = charged();
        f.unchargeClick();
        f.idle(12);
        f.answerContinue();

        // The first callback: the tome is now uncharged and only the astral stack has landed.
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME_UNCHARGED));
        f.carry(InventoryID.INV, items(ASTRAL, 3 * CHARGES));
        f.chat(ChatMessageType.MESBOX, UNCHARGE);
        f.settle();
        assertNoBookedRow(f);

        f.idle(5);

        // The second callback: the nature stack lands on its own.
        f.carry(InventoryID.INV, items(ASTRAL, 3 * CHARGES, NATURE, 2 * CHARGES));
        f.settle();
        assertNoBookedRow(f);
    }

    /**
     * The uncharge is started with the bank open (a soft transfer) and the confirmation sits open
     * for twelve ticks. The bank closes before the returned runes land: the soft window is gone,
     * so only the tome's own return evidence can keep the stack neutral.
     */
    @Test public void unchargingWithTheBankOpenThenClosedStaysNeutral()
    {
        Fixture f = charged();
        f.bankOpen = true;
        f.unchargeClick();
        f.idle(12);
        f.answerYes();

        // The bank closes while the uncharge line and the runes are still on the way.
        f.bankOpen = false;
        f.tick();
        f.returnTome(3 * CHARGES, 2 * CHARGES);
        f.chat(ChatMessageType.MESBOX, UNCHARGE);
        f.settle();
        assertNoBookedRow(f);

        // Proof the return actually settled: an unrelated rune picked up now books on its own.
        f.carry(InventoryID.INV, items(ASTRAL, 3 * CHARGES + 1, NATURE, 2 * CHARGES));
        f.settle();
        List<Transaction> rows = f.counted();
        assertEquals("only the later unrelated astral rune books: " + describe(rows),
            1, rows.size());
        assertEquals(TransactionType.GAIN, rows.get(0).type());
        assertEquals(UNIT_ASTRAL, f.income());
        assertEquals(UNIT_ASTRAL, f.net());
    }

    /** A charge followed by an ordinary fast uncharge is conservation in both directions. */
    @Test public void aChargeThenUnchargeBooksNothing()
    {
        Fixture f = new Fixture();
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME_UNCHARGED));
        f.carry(InventoryID.INV, items(ASTRAL, 3 * CHARGES, NATURE, 2 * CHARGES));
        f.baseline();

        f.chargeClick();
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME));
        f.carry(InventoryID.INV);
        f.chat(ChatMessageType.MESBOX, CHARGE_20);
        f.settle();
        assertNoBookedRow(f);

        f.unchargeClick();
        f.returnTome(3 * CHARGES, 2 * CHARGES);
        f.chat(ChatMessageType.MESBOX, UNCHARGE);
        f.settle();
        assertNoBookedRow(f);
    }

    /**
     * The recorded 2026-12-04 shape: the 34725 tome in the pack, the bank closed, a
     * CC_OP_LOW_PRIORITY Uncharge, the "Yes." prompt answered by a WIDGET_CONTINUE "Continue"
     * two ticks later, and the uncharged tome plus both returned stacks in one combined inventory
     * update. The return watch alone must keep it neutral; no chat line is needed.
     */
    @Test public void theRecordedFastUnchargeKeepsTheCombinedReturnNeutral()
    {
        Fixture f = new Fixture();
        f.carry(InventoryID.WORN);
        f.carry(InventoryID.INV, items(ItemID.ZORYAS_TOME, 1));
        f.baseline();

        f.recordedUnchargeClick();
        f.idle(2);
        f.recordedContinue();

        // One combined update: 34725 -> 34727 with 15 astral and 10 nature (five charges).
        f.carry(InventoryID.INV, items(ItemID.ZORYAS_TOME_UNCHARGED, 1, ASTRAL, 15, NATURE, 10));
        f.settle();
        assertNoBookedRow(f);
    }

    /**
     * Additive loot while the return watch is open must not poison the shape test: one astral and
     * one nature picked up first are ordinary loot (and book), then the real 60/40 return must
     * still be custody, not a gain.
     */
    @Test public void additiveLootBeforeTheAnswerDoesNotMakeTheReturnBook()
    {
        Fixture f = charged();
        f.unchargeClick();
        f.idle(6);

        // One astral and one nature picked up: neither is a whole 3/2 return, so both book.
        f.carry(InventoryID.INV, items(ASTRAL, 1, NATURE, 1));
        f.settle();
        List<Transaction> rows = f.counted();
        assertEquals("the picked-up pair is ordinary loot: " + describe(rows), 1, rows.size());
        assertEquals(TransactionType.GAIN, rows.get(0).type());
        assertEquals(1L, rows.get(0).quantity(ASTRAL, true));
        assertEquals(1L, rows.get(0).quantity(NATURE, true));
        assertEquals(UNIT_ASTRAL + UNIT_NATURE, f.income());

        f.answerContinue();

        // The tome's own 60/40 lands additively on top of the carried pair.
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME_UNCHARGED));
        f.carry(InventoryID.INV, items(ASTRAL, 61, NATURE, 41));
        f.settle();

        rows = f.counted();
        assertEquals("the real return adds no row: " + describe(rows), 1, rows.size());
        assertEquals("the real return is not income", UNIT_ASTRAL + UNIT_NATURE, f.income());
        assertEquals(UNIT_ASTRAL + UNIT_NATURE, f.net());
    }

    /**
     * The uncharge confirmation can sit open well past the click's own four-tick context. When the
     * dialog is answered normally ("Continue"), the return watch alone must still carry the
     * custody across the gap.
     */
    @Test public void aLateUnchargeReturnBeyondTheClickContextStaysNeutral()
    {
        Fixture f = charged();
        f.unchargeClick();
        f.idle(12);
        f.answerContinue();
        f.returnTome(3 * CHARGES, 2 * CHARGES);
        f.chat(ChatMessageType.MESBOX, UNCHARGE);
        f.settle();
        assertNoBookedRow(f);
    }

    /**
     * The return watch must identify the tome's own returned stack, not swallow unrelated rune
     * gains in its window. A lone astral rune picked up before the uncharge goes in is ordinary
     * loot and must book; the real 3N/2N return afterwards must still be neutral.
     */
    @Test public void anUnrelatedRuneGainDuringTheReturnWindowStillBooks()
    {
        Fixture f = charged();
        f.unchargeClick();
        f.idle(6);

        // An unrelated astral rune gain while the return watch is open: not a 3N/2N return.
        f.carry(InventoryID.INV, items(ASTRAL, 1));
        f.settle();
        List<Transaction> rows = f.counted();
        assertEquals("unrelated loot during the return window still books: " + describe(rows),
            1, rows.size());
        assertEquals(TransactionType.GAIN, rows.get(0).type());
        assertEquals(1L, rows.get(0).quantity(ASTRAL, true));
        assertEquals(UNIT_ASTRAL, f.income());

        f.idle(5);
        f.answerContinue();
        f.returnTome(3 * CHARGES, 2 * CHARGES);
        f.chat(ChatMessageType.MESBOX, UNCHARGE);
        f.settle();

        rows = f.counted();
        assertEquals("the real return adds no second row: " + describe(rows), 1, rows.size());
        assertEquals(UNIT_ASTRAL, f.income());
        assertEquals(UNIT_ASTRAL, f.net());
    }

    /**
     * The literal owner order: the bank is open (a soft transfer) when the uncharge is confirmed
     * and stays open while the runes return. The soft window alone must not be needed, but it must
     * not corrupt the return either.
     */
    @Test public void unchargingWithTheBankOpenStaysNeutral()
    {
        Fixture f = charged();
        f.bankOpen = true;
        f.unchargeClick();
        f.idle(12);
        f.answerYes();
        f.returnTome(3 * CHARGES, 2 * CHARGES);
        f.chat(ChatMessageType.MESBOX, UNCHARGE);
        f.settle();
        assertNoBookedRow(f);

        // Proof the return actually settled: close the bank and book one unrelated rune.
        f.bankOpen = false;
        f.tick();
        f.carry(InventoryID.INV, items(ASTRAL, 3 * CHARGES + 1, NATURE, 2 * CHARGES));
        f.settle();
        List<Transaction> rows = f.counted();
        assertEquals("only the later unrelated astral rune books: " + describe(rows),
            1, rows.size());
        assertEquals(UNIT_ASTRAL, f.income());
        assertEquals(UNIT_ASTRAL, f.net());
    }

    /**
     * A declined uncharge returns nothing. The watch must end there, so runes that arrive later
     * are ordinary loot, never a swallowed transfer.
     */
    @Test public void aDeclinedUnchargeDoesNotSwallowLaterRunes()
    {
        Fixture f = charged();
        f.unchargeClick();
        f.idle(12);
        f.plugin.charges.onMenuClick(LootingBagMovementTest.menu("No.",
            MenuAction.CC_OP, null, ""), "no.", "");
        f.idle(5);

        f.carry(InventoryID.INV, items(ASTRAL, 3 * CHARGES, NATURE, 2 * CHARGES));
        f.settle();

        List<Transaction> rows = f.counted();
        assertEquals("runes after a declined uncharge still book: " + describe(rows),
            1, rows.size());
        assertEquals(TransactionType.GAIN, rows.get(0).type());
        assertEquals("the whole later stack is loot", 15_280L, f.income());
    }

    /** A charged tome with a known count: the state most uncharges start from. */
    private static Fixture charged()
    {
        Fixture f = new Fixture();
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME_UNCHARGED));
        f.carry(InventoryID.INV, items(ASTRAL, 3 * CHARGES, NATURE, 2 * CHARGES));
        f.baseline();
        f.chargeClick();
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME));
        f.carry(InventoryID.INV);
        f.chat(ChatMessageType.MESBOX, CHARGE_20);
        f.settle();
        return f;
    }

    private static void assertNoBookedRow(Fixture f)
    {
        List<Transaction> rows = f.counted();
        assertEquals("an uncharge books no counted row: " + describe(rows), 0, rows.size());
        assertEquals("an uncharge is never income: " + describe(rows), 0L, f.income());
        assertEquals("the returned runes replace the stored charges: " + describe(rows),
            0L, f.net());
    }

    private static String describe(List<Transaction> rows)
    {
        List<String> parts = new ArrayList<>();
        for (Transaction row : rows)
        {
            parts.add(row.type() + "/" + row.action() + "/" + row.net());
        }
        return parts.toString();
    }

    private static final class Fixture
    {
        final Map<Integer, ItemContainer> containers = new HashMap<>();
        final Map<Integer, Integer> varbits = new HashMap<>();
        final Engine engine = engine();
        final ItemLookup lookup = new ItemLookup(null)
        {
            @Override ItemComposition composition(int id)
            {
                return ReviewFixesTest.proxy(ItemComposition.class, Map.of("getName", name(id)));
            }
        };
        final Valuation valuation = new Valuation(ReviewFixesTest.CONFIG, lookup::composition,
            (id, active) -> unit(id), id -> false, Valuation.Economy.NORMAL);
        final Client client;
        final Player player;
        final ReviewFixesTest.Plugin plugin = new ReviewFixesTest.Plugin();
        int tick = 100, animation;
        long at = T0 + 2_000L;
        boolean bankOpen;

        Fixture()
        {
            player = LootingBagMovementTest.proxy(Player.class, (method, args) ->
            {
                switch (method)
                {
                    case "getWorldLocation": return new WorldPoint(3_000, 3_000, 0);
                    case "getAnimation": return animation;
                    default: return null;
                }
            });
            client = LootingBagMovementTest.proxy(Client.class, (method, args) ->
            {
                switch (method)
                {
                    case "getItemContainer": return containers.get((int) args[0]);
                    case "getVarbitValue": return varbits.getOrDefault((int) args[0], 0);
                    case "getTickCount": return tick;
                    case "getGameState": return GameState.LOGGED_IN;
                    case "getLocalPlayer": return player;
                    case "getAccountHash": return 1L;
                    case "isClientThread": return true;
                    default: return null;
                }
            });
            plugin.engine = engine;
            plugin.client = client;
            plugin.config = ReviewFixesTest.CONFIG;
            plugin.lookup = lookup;
            plugin.containers = new SnapshotFactory(client, lookup);
            plugin.charges = new ChargeIntake(client, lookup, ReviewFixesTest.CONFIG, engine, valuation);
        }

        void carry(int container, Item... items)
        {
            containers.put(container, box(items));
        }

        void baseline()
        {
            engine.setBaseline(capture());
        }

        Snapshot capture()
        {
            return plugin.containers.capture(true, true);
        }

        void chat(ChatMessageType type, String text)
        {
            ChatMessage event = new ChatMessage();
            event.setType(type);
            event.setMessage(text);
            plugin.onChatMessage(event);
        }

        /** The tome's own Uncharge option; the returned runes are custody, never income. */
        void unchargeClick()
        {
            plugin.charges.onMenuClick(LootingBagMovementTest.menu("Uncharge",
                MenuAction.ITEM_FIRST_OPTION, null, "Zorya's tome"), "uncharge", "zorya's tome");
        }

        /** The tome's own Charge option. */
        void chargeClick()
        {
            plugin.charges.onMenuClick(LootingBagMovementTest.menu("Charge",
                MenuAction.ITEM_FIRST_OPTION, null, "Zorya's tome"), "charge", "zorya's tome");
        }

        /** The game's dialog option "Yes." (a chatbox option, not a "click here to continue"). */
        void answerYes()
        {
            plugin.charges.onMenuClick(LootingBagMovementTest.menu("Yes.",
                MenuAction.CC_OP, null, ""), "yes.", "");
        }

        /** A plain "Continue" answer: the dialog's own continue control. */
        void answerContinue()
        {
            plugin.charges.onMenuClick(LootingBagMovementTest.menu("Continue",
                MenuAction.WIDGET_CONTINUE, null, ""), "continue", "");
        }

        /** The recorded click shape: CC_OP_LOW_PRIORITY on the 34725 tome in the pack. */
        void recordedUnchargeClick()
        {
            plugin.charges.onMenuClick(LootingBagMovementTest.menu("Uncharge",
                MenuAction.CC_OP_LOW_PRIORITY,
                LootingBagMovementTest.widget(ItemID.ZORYAS_TOME, 149 << 16), "Zorya's tome"),
                "uncharge", "zorya's tome");
        }

        /** The recorded answer shape: WIDGET_CONTINUE, option "Continue", widget text "Yes.". */
        void recordedContinue()
        {
            plugin.charges.onMenuClick(LootingBagMovementTest.menu("Continue",
                MenuAction.WIDGET_CONTINUE, null, "Yes."), "continue", "yes.");
        }

        /** The worn tome and the returned stack land in the inventory. */
        void returnTome(int astral, int nature)
        {
            carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME_UNCHARGED));
            carry(InventoryID.INV, items(ASTRAL, astral, NATURE, nature));
        }

        /** One game tick in the production order: bank evidence, return watch, one settle sample. */
        void tick()
        {
            if (bankOpen)
            {
                engine.bankOpened(6);
            }
            else
            {
                engine.bankClosed();
            }
            plugin.charges.watchReturn();
            engine.markDirty();
            engine.processIfDirty(capture(), at, null);
            at += 600L;
            tick++;
        }

        void idle(int count)
        {
            for (int i = 0; i < count; i++)
            {
                tick();
            }
        }

        /** Observe the change, then settle it on the next explicit tick. */
        void settle()
        {
            tick();
            tick();
        }

        /** One local attack: the animation, then the settle. */
        void attack()
        {
            animation = ATTACK_ANIMATION;
            AnimationChanged event = new AnimationChanged();
            event.setActor(player);
            plugin.onAnimationChanged(event);
            settle();
        }

        long net()
        {
            return engine.metrics(at + 600L).net;
        }

        long income()
        {
            return engine.metrics(at + 600L).income;
        }

        List<Transaction> counted()
        {
            List<Transaction> rows = new ArrayList<>();
            for (Transaction row : engine.session().transactions())
            {
                if (row.counts())
                {
                    rows.add(row);
                }
            }
            return rows;
        }
    }

    private static Engine engine()
    {
        JsonCodec.bind(new Gson());
        Engine engine = new Engine(deltas ->
        {
            List<Flow> flows = new ArrayList<>();
            deltas.forEach((id, quantity) -> flows.add(new Flow(id, name(id), quantity, unit(id),
                quantity * unit(id), PriceSource.GRAND_EXCHANGE)));
            return flows;
        }, new TransactionClassifier(), ReviewFixesTest.CONFIG);
        engine.ensureSession(T0);
        engine.setBaseline(FixtureReads.empty());
        return engine;
    }

    private static String name(int id)
    {
        switch (id)
        {
            case ASTRAL: return "Astral rune";
            case NATURE: return "Nature rune";
            case ItemID.ZORYAS_TOME: return "Zorya's tome";
            case ItemID.ZORYAS_TOME_UNCHARGED: return "Zorya's tome (uncharged)";
            default: return "Item " + id;
        }
    }

    private static int unit(int id)
    {
        return id == ASTRAL ? UNIT_ASTRAL : id == NATURE ? UNIT_NATURE : 100;
    }

    private static Item[] wornTome(int id)
    {
        Item[] slots = new Item[EquipmentInventorySlot.values().length];
        slots[EquipmentInventorySlot.WEAPON.getSlotIdx()] = new Item(id, 1);
        return slots;
    }

    private static Item[] items(int... idQuantity)
    {
        Item[] items = new Item[idQuantity.length / 2];
        for (int i = 0; i < items.length; i++)
        {
            items[i] = new Item(idQuantity[2 * i], idQuantity[2 * i + 1]);
        }
        return items;
    }

    private static ItemContainer box(Item[] items)
    {
        return LootingBagMovementTest.proxy(ItemContainer.class, (method, args) ->
        {
            switch (method)
            {
                case "getItems": return items;
                case "getItem":
                {
                    int slot = (int) args[0];
                    return slot >= 0 && slot < items.length ? items[slot] : null;
                }
                case "contains":
                {
                    int id = (int) args[0];
                    for (Item item : items)
                    {
                        if (item != null && item.getId() == id)
                        {
                            return true;
                        }
                    }
                    return false;
                }
                case "size": return items.length;
                default: return null;
            }
        });
    }
}




