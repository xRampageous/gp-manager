package com.gpmanager;

import java.lang.reflect.Proxy;
import java.util.*;
import net.runelite.api.*;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import org.junit.Test;

import static org.junit.Assert.*;

/** Approved irreversible-load policy: measured doses cost once; the ring remains owned. */
public class EnduranceCommittedLoadTest {
    static final long NOW = EngineTestFixtures.NOW;
    static final int EMPTY = ItemID.RING_OF_ENDURANCE_NOCHARGES, RING = ItemID.RING_OF_ENDURANCE;
    static final int[][] POTIONS = {
        {ItemID._4DOSESTAMINA, ItemID._3DOSESTAMINA, ItemID._2DOSESTAMINA, ItemID._1DOSESTAMINA},
        {ItemID._4DOSE2STAMINA, ItemID._3DOSE2STAMINA, ItemID._2DOSE2STAMINA, ItemID._1DOSE2STAMINA},
        {ItemID.BRUTAL_2DOSESTAMINA, ItemID.BRUTAL_1DOSESTAMINA}
    };
    static final GpManagerConfig CONFIG = new GpManagerConfig() {
        public int stabilizationTicks() { return 0; }
        public boolean keepTransferAuditRows() { return true; }
    };

    @Test public void eachPotionFamilyLoadsAtItsOwnMeasuredCostAndKeepsTheRingOwned() {
        for (int[] family : POTIONS) for (boolean reverse : new boolean[] {false, true}) {
            Harness h = new Harness();
            h.inventory.put(EMPTY, 1L); h.inventory.put(family[0], 1L); h.baseline();
            h.arm(family[0], EMPTY, reverse);
            h.inventory.clear(); h.inventory.put(RING, 1L); h.settle();
            assertEquals(name(family[0]), price(family[0]), h.cost());
            assertEquals(0, h.engine.metrics(NOW + 100_000).income);
            assertEquals(0, h.reviews());
            assertEquals(1, h.counted().size());
            assertEquals(ActionKind.SUPPLIES, h.counted().get(0).action());
        }
    }

    @Test public void aNearFullLoadCountsOnlyTheMissingDosesAndNoRemainderIncome() {
        for (int[] family : POTIONS) for (int index = 1; index < family.length; index++) {
            Harness h = new Harness();
            h.inventory.put(RING, 1L); h.inventory.put(family[0], 1L); h.baseline();
            h.arm(family[0], RING, false);
            h.inventory.remove(family[0]); h.inventory.put(family[index], 1L); h.settle();
            assertEquals(price(family[0]) - price(family[index]), h.cost());
            assertEquals(0, h.engine.metrics(NOW + 100_000).income);
            assertEquals(0, h.reviews());
            assertEquals(1, h.counted().size());
        }
    }

    @Test public void bulkLoadKeepsTheReturnedBottleAndReportsEverySpentDose() {
        Harness h = new Harness();
        h.inventory.put(RING, 1L); h.inventory.put(POTIONS[0][0], 20L); h.baseline();
        h.arm(POTIONS[0][0], RING, false);
        h.inventory.remove(POTIONS[0][0]); h.inventory.put(POTIONS[0][2], 1L); h.settle();
        assertEquals(7800, h.cost());
        assertEquals(0, h.engine.metrics(NOW + 100_000).income);
        Transaction load = h.counted().get(0);
        var projected = Contribution.project(load);
        assertEquals(1, projected.size());
        assertEquals(78, projected.get(0).normalizedQuantity);
        assertEquals(2, load.flows().size());
        Transaction restored = new com.google.gson.Gson().fromJson(new com.google.gson.Gson().toJson(load), Transaction.class);
        assertEquals(7800, Accounting.transaction(restored).cost);
        assertEquals(0, Accounting.transaction(restored).income);
        assertEquals(78, Contribution.project(restored).get(0).normalizedQuantity);
    }

    @Test public void aDifferentPotionGainedDuringALoadRemainsGenuineIncome() {
        Harness h = new Harness();
        h.inventory.put(RING, 1L); h.inventory.put(POTIONS[0][0], 1L); h.baseline();
        h.arm(POTIONS[0][0], RING, false);
        h.inventory.remove(POTIONS[0][0]); h.inventory.put(POTIONS[1][3], 1L); h.settle();
        assertEquals(400, h.cost());
        assertEquals(180, h.engine.metrics(NOW + 100_000).income);
    }

    @Test public void sourceConfirmedPotionLootCannotBecomeALoadRemainder() {
        Harness h = new Harness(); h.inventory.put(RING, 1L); h.inventory.put(POTIONS[0][0], 1L); h.baseline();
        h.arm(POTIONS[0][0], RING, false);
        h.engine.markLoot(Map.of(POTIONS[0][1], 1L), 8, "Loot from fixture", "Fixture");
        h.inventory.remove(POTIONS[0][0]); h.inventory.put(POTIONS[0][1], 1L); h.settle();
        assertEquals(400, h.cost());
        assertEquals(300, h.engine.metrics(NOW + 100_000).income);
    }

    @Test public void loadingThenDrinkingPaysForTheLoadAndTheActualSipOnly() {
        Harness h = new Harness();
        h.inventory.put(RING, 1L); h.inventory.put(POTIONS[0][0], 2L); h.baseline();
        h.arm(POTIONS[0][0], RING, false);
        h.inventory.put(POTIONS[0][0], 1L); h.settle();
        h.engine.clearChargeLoad();
        h.engine.noteConsume(POTIONS[0][0], 8, false, ActionKind.DRINK, null);
        h.inventory.remove(POTIONS[0][0]); h.inventory.put(POTIONS[0][1], 1L); h.settle();
        assertEquals(500, h.cost());
    }

    @Test public void checksAndPassiveOrActivationMessagesNeverExpensePrefilledCharges() {
        Harness h = new Harness(); h.inventory.put(RING, 1L); h.baseline();
        h.intake.observeCheck("Your Ring of endurance is charged with 500 stamina doses.", NOW);
        h.intake.observeCheck("Your Ring of endurance is charged with 498 stamina doses.", NOW + 600);
        h.intake.observeCheck("Your Ring of endurance doubles the duration of your stamina potion's effect.", NOW + 1200);
        h.settle();
        assertEquals(0, h.cost());
        assertTrue(h.counted().isEmpty());
    }

    @Test public void cancelledAndRepeatedLoadCallbacksNeverCreateMoney() {
        Harness h = new Harness(); h.inventory.put(RING, 1L); h.inventory.put(POTIONS[0][0], 1L); h.baseline();
        h.arm(POTIONS[0][0], RING, false); h.settle();
        assertEquals(0, h.cost());
        h.arm(POTIONS[0][0], RING, false); h.inventory.remove(POTIONS[0][0]); h.settle();
        h.settle(); h.settle();
        assertEquals(400, h.cost());
        assertEquals(1, h.counted().size());
    }

    @Test public void depletionAndUnchargeKeepTheRingAndNeverWatchForPotionRefunds() {
        for (boolean click : new boolean[] {false, true}) {
            Harness h = new Harness(); h.inventory.put(RING, 1L); h.baseline();
            if (click) h.intake.armCheck(ChargeLoadAnyItemTest.click(MenuAction.CC_OP, "Uncharge",
                widget(RING)), "uncharge", "Ring of endurance");
            assertNull(h.engine.events.peek(Inbox.UNCHARGE));
            h.inventory.clear(); h.inventory.put(EMPTY, 1L); h.settle();
            assertEquals(0, h.cost());
            assertEquals(0, h.engine.metrics(NOW + 100_000).income);
            assertEquals(0, h.reviews());
            h.inventory.put(POTIONS[0][0], 1L); h.intake.watchReturn(); h.settle();
            assertEquals(400, h.engine.metrics(NOW + 100_000).income);
        }
    }

    @Test public void bankConfigurationDoesNotInventAVisibleLoad() {
        Harness h = new Harness(); h.inventory.put(RING, 1L); h.baseline();
        h.intake.armCheck(ChargeLoadAnyItemTest.click(MenuAction.CC_OP, "Configure-Charges", widget(RING)),
            "configure-charges", "Ring of endurance");
        assertNull(h.engine.events.peek(Inbox.LOAD_TARGET));
        assertEquals(0, h.cost());
    }

    @Test public void chargedAndEmptyRingUseTheSameQuote() {
        Harness h = new Harness();
        assertEquals(1_000_000, h.valuation.valueComponent(RING, 1, NOW).unitPrice);
        assertEquals(1_000_000, h.valuation.valueComponent(EMPTY, 1, NOW).unitPrice);
        assertNull("the retired Activate item is not an equipped ring",
            ChargeCheck.supported(ItemID.RING_OF_ENDURANCE_UNCHARGED));
    }

    @Test public void anUnpricedLoadStaysUnpricedRatherThanBecomingFree() {
        Harness h = new Harness(); h.quotes.clear(); h.quotes.put(EMPTY, 1_000_000);
        h.inventory.put(RING, 1L); h.inventory.put(POTIONS[0][0], 1L); h.baseline();
        h.arm(POTIONS[0][0], RING, false); h.inventory.remove(POTIONS[0][0]); h.settle();
        assertTrue(h.engine.session().transactions().stream().flatMap(t -> t.flows().stream())
            .anyMatch(f -> f.item == POTIONS[0][0] && f.source() == PriceSource.UNPRICED));
    }

    static final class Harness {
        final Map<Integer, Long> inventory = new LinkedHashMap<>();
        final Map<Integer, Integer> quotes = new HashMap<>();
        final Client client;
        final Valuation valuation;
        final Engine engine;
        final SnapshotFactory factory;
        final ChargeIntake intake;
        Widget selected;
        int tick;

        Harness() {
            JsonCodec.bind(new com.google.gson.Gson());
            quotes.put(EMPTY, 1_000_000);
            for (int[] family : POTIONS) for (int item : family) quotes.put(item, price(item));
            client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getSelectedWidget": return selected;
                        case "getTickCount": return tick;
                        case "getGameState": return GameState.LOGGED_IN;
                        case "getItemDefinition": return composition((int) args[0]);
                        case "getItemContainer": return (int) args[0] == InventoryID.INV ? container() : null;
                        default: return zero(method.getReturnType());
                    }
                });
            ItemLookup lookup = new ItemLookup(null) {
                ItemComposition composition(int id) { return EnduranceCommittedLoadTest.composition(id); }
            };
            factory = new SnapshotFactory(client, lookup);
            valuation = ModelProbe.valuation(CONFIG, EnduranceCommittedLoadTest::composition, id -> quotes.getOrDefault(id, 0));
            engine = new Engine(valuation, new TransactionClassifier(), CONFIG); engine.ensureSession(NOW);
            intake = new ChargeIntake(client, lookup, CONFIG, engine, valuation);
        }

        void baseline() { engine.setBaseline(factory.capture(true, true)); }
        void arm(int potion, int ring, boolean reverse) {
            selected = widget(reverse ? ring : potion);
            MenuOptionClicked event = ChargeLoadAnyItemTest.click(MenuAction.WIDGET_TARGET_ON_WIDGET, "Use",
                widget(reverse ? potion : ring));
            intake.onMenuClick(event, "use", name(potion) + " -> " + name(ring));
        }
        void settle() {
            engine.markDirty();
            engine.processIfDirty(factory.capture(true, true), NOW + ++tick * 600L, null);
            engine.processIfDirty(factory.capture(true, true), NOW + ++tick * 600L, null);
        }
        long cost() { return engine.metrics(NOW + 100_000).cost; }
        long reviews() { return engine.session().transactions().stream().filter(ReviewRules::needsReview).count(); }
        List<Transaction> counted() {
            var result = new ArrayList<Transaction>();
            for (Transaction row : engine.session().transactions()) if (row.counts()) result.add(row);
            return result;
        }
        ItemContainer container() {
            return (ItemContainer) Proxy.newProxyInstance(ItemContainer.class.getClassLoader(), new Class<?>[]{ItemContainer.class},
                (proxy, method, args) -> method.getName().equals("getItems") ? inventory.entrySet().stream()
                    .map(e -> new Item(e.getKey(), Math.toIntExact(e.getValue()))).toArray(Item[]::new)
                    : zero(method.getReturnType()));
        }
    }

    static Widget widget(int item) { return ChargeLoadAnyItemTest.widget(item, InterfaceID.Inventory.ITEMS, 0); }
    static String name(int item) {
        if (item == RING) return "Ring of endurance";
        if (item == EMPTY) return "Ring of endurance (uncharged)";
        for (int family = 0; family < POTIONS.length; family++) for (int index = 0; index < POTIONS[family].length; index++)
            if (POTIONS[family][index] == item) return new String[]{"Stamina potion", "Extended stamina potion", "Stamina mix"}[family]
                + "(" + (POTIONS[family].length - index) + ")";
        return "Item " + item;
    }
    static int price(int item) {
        for (int family = 0; family < POTIONS.length; family++) for (int index = 0; index < POTIONS[family].length; index++)
            if (POTIONS[family][index] == item) return (POTIONS[family].length - index) * (family == 1 ? 180 : 100);
        return 0;
    }
    static ItemComposition composition(int item) {
        return (ItemComposition) Proxy.newProxyInstance(ItemComposition.class.getClassLoader(), new Class<?>[]{ItemComposition.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getId": return item;
                    case "getName": return name(item);
                    case "isTradeable": return item != RING;
                    case "getNote": case "getLinkedNoteId": case "getPlaceholderId": return -1;
                    default: return zero(method.getReturnType());
                }
            });
    }
    static Object zero(Class<?> type) {
        return type == int.class ? 0 : type == boolean.class ? false : type == long.class ? 0L : null;
    }
}
