package com.gpmanager;

import java.util.*;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;
import static org.junit.Assert.*;

public class RecentVisibilityTest
{
    @Test
    public void hiddenGainsLeaveRecentWhileNetAndTheLedgerStayIntact()
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = 1_700_000_000_000L;
        engine.startCustom("Fishing", now);
        Transaction gain = Tx.of(now, TransactionType.GAIN, Context.GENERIC, "", true,
            List.of(new Flow(385, "Shark", 2L, 900, 1_800L)));
        engine.session().addTransaction(gain, 2_000, false);
        LiveSnapshot before = LiveSnapshot.capture(engine, now + 600L,
            hiddenContext(""));
        LiveSnapshot hidden = LiveSnapshot.capture(engine, now + 1_200L,
            hiddenContext("Shark"));
        assertEquals(1, before.recent.size());
        assertTrue("the Hidden items list removes the gain", hidden.recent.isEmpty());
        assertEquals(before.net, hidden.net);
        assertEquals(before.income, hidden.income);
        assertEquals(1, engine.session().transactions().size());
        assertNotNull(LedgerData.capture(engine, now + 1_200L,
            LivePage.entryFor(before.recent.get(0))).detail);
    }

    /** Owner 2026-11-24: an ordinary gain offers Hide from Recent & HUD; costs and offers do not. */
    @Test
    public void aGainOffersHideFromRecentAndHudAndOthersDoNot()
    {
        LivePage page = new LivePage(new LivePage.Actions()
        {
            public void togglePause() { }
            public void editTarget() { }
            public void openLedger(LedgerData.Entry entry) { }
        }, id -> null);
        LiveSnapshot.Recent gain = LiveProbe.recent(List.of(
            Tx.of(1L, TransactionType.GAIN, Context.GENERIC, "", true,
                List.of(new Flow(385, "Shark", 1L, 900, 900L)))), null).get(0);
        assertTrue("the gain offers the new hide",
            has(page, gain, "Hide from Recent & HUD"));
        for (LiveSnapshot.Recent row : List.of(
            recent(554, "Fire rune", true, false),
            recent(554, "Fire rune", true, true),
            recent(-21, "Fire Strike", false, false),
            supply(385, "Shark", false)))
        {
            List<String> labels = page.rowOf(row).menu.stream()
                .map(menu -> menu.label).collect(java.util.stream.Collectors.toList());
            assertTrue(row.name + " offers no item hide: " + labels,
                labels.stream().noneMatch(label -> label.startsWith("Hide from")));
        }
        assertFalse("an ordinary supply offers no charge Hide",
            has(page, supply(385, "Shark", false), "Hide this charge"));
        assertFalse("a spell offers no charge Hide",
            has(page, recent(-21, "Fire Strike", false, false), "Hide this charge"));
    }

    @Test
    public void aReviewRowOffersTheSameRemoveEntryShortcut()
    {
        List<String> calls = new ArrayList<>();
        LivePage page = new LivePage(new LivePage.Actions()
        {
            public void togglePause() { }
            public void editTarget() { }
            public void openLedger(LedgerData.Entry entry) { }
            public Runnable exclude(String name, Set<String> receipts)
            {
                calls.add("exclude");
                return () -> { };
            }
        }, id -> null);

        Table.Row review = page.rowOf(recent(34602, "Stuffed dog", false, false, true));
        assertTrue("Review rows can be removed without opening the Ledger",
            review.menu.stream().anyMatch(menu -> "Remove entry…".equals(menu.label)));
        assertEquals(1, calls.size());

        Table.Row open = page.rowOf(recent(34602, "Stuffed dog", false, true, true));
        assertFalse("an open row is still not removable",
            open.menu.stream().anyMatch(menu -> "Remove entry…".equals(menu.label)));
    }

    /**
     * Owner 2026-11-21: a cast is all costs, and costs are never hidden by the display filter, so a
     * spell row stays listed even when the Hidden items list covers every rune name.
     */
    @Test
    public void aSpellSpendStaysListedWhenHiddenItemsCoversItsRunes()
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = 1_700_000_000_000L;
        engine.startCustom("Nechryael", now);
        Transaction cast = Tx.of(now, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(562, "Chaos rune", -4L, 100, -400L),
                new Flow(560, "Death rune", -2L, 100, -200L), new Flow(555, "Water rune", -4L, 4, -16L)));
        cast.setAction(ActionKind.CAST);
        engine.session().addTransaction(cast, 2_000, false);
        LiveContext hidden = hiddenContext("Chaos rune,Death rune,Water rune");
        LiveSnapshot live = LiveSnapshot.capture(engine, now + 1_200L, hidden);
        assertEquals("the spell spend stays listed", 1, live.recent.size());
        LiveSnapshot.Recent spell = live.recent.get(0);
        assertEquals("Ice Burst", spell.name);
        assertEquals(-616L, live.net);
        assertNotNull(LedgerData.capture(engine, now + 1_200L, LivePage.entryFor(spell)).detail);
    }

    @Test
    public void anOrdinarySupplyNeverOffersTheChargeHide()
    {
        // The older charge label must not return for an ordinary resource.
        Transaction bones = Tx.of(1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "Buried", true,
            List.of(new Flow(526, "Bones", -1L, 90, -90L)));
        LiveContext context = new LiveContext(false, null, 0L, PvpState.NONE, "", false, "", false);
        List<LiveSnapshot.Recent> rows = LiveProbe.recent(List.of(bones), context);
        assertEquals(1, rows.size());
        LivePage page = new LivePage(new LivePage.Actions()
        {
            public void togglePause() { }
            public void editTarget() { }
            public void openLedger(LedgerData.Entry entry) { }
        }, id -> null);
        assertFalse("no hide label survives", has(page, rows.get(0), "Hide charge from recent")
            || has(page, rows.get(0), "Hide item from recent"));
    }

    /** Owner 2026-11-21: the meta already says Needs review; the tip must not repeat it. */
    @Test
    public void aReviewRowTipNamesTheStateOnce()
    {
        LiveSnapshot.Recent row = recent(34602, "Stuffed dog", false, false);
        row.tag = "review";
        assertEquals("Stuffed dog · Needs review", LivePage.tipOf(row));
    }

    static LiveContext context(RecentFilter filter)
    {
        return new LiveContext(false, filter, 0L, PvpState.NONE, "", false, "", false);
    }

    static LiveContext hiddenContext(String csv)
    {
        return context(flow -> flow == null || !ItemFilter.matches(csv, flow.name));
    }

    static LiveSnapshot.Recent recent(int itemId, String name, boolean market, boolean open)
    {
        return recent(itemId, name, market, open, false);
    }

    static LiveSnapshot.Recent recent(int itemId, String name, boolean market, boolean open, boolean review)
    {
        return new LiveSnapshot.Recent(itemId, name, null, 1_000L, false, false, market ? "market" : null, 1, "r", "c",
            "", name, 200L, true, market, true, null, review, 0L, market, market ? "Sold" : "", open, false,
            java.util.Set.of("r"));
    }

    static LiveSnapshot.Recent supply(int itemId, String name, boolean market)
    {
        return new LiveSnapshot.Recent(itemId, name, null, 1_000L, false, false, market ? "market" : null, 1, "r", "c",
            "", name, 200L, false, market, true, LedgerData.CostView.SUPPLIES, false, 0L, market, market ? "Sold" : "",
            false, false, java.util.Set.of("r"));
    }

    /**
     * Owner 2026-11-21: the Hidden items list hides the charge family's gain, but its spend rows are
     * costs and stay listed. Net and the Ledger's cost rows do not change.
     */
    @Test
    public void chargeSpendsStayListedWhileHiddenItemsHidesTheGain()
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = 1_700_000_000_000L;
        engine.startCustom("Teleports", now);
        engine.session().addTransaction(Tx.of(now, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(21173, "Burning amulet(2)", -1L, 828, -828L),
                new Flow(21175, "Burning amulet(1)", 1L, 414, 414L))), 2_000, false);
        engine.session().addTransaction(Tx.of(now + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(21171, "Burning amulet(3)", -1L, 1_242, -1_242L),
                new Flow(21173, "Burning amulet(2)", 1L, 828, 828L))), 2_000, false);
        engine.session().addTransaction(Tx.of(now + 2_000L, TransactionType.GAIN, Context.GENERIC, "", true,
            List.of(new Flow(21166, "Burning amulet(5)", 1L, 2_070, 2_070L))), 2_000, false);
        LiveSnapshot before = LiveSnapshot.capture(engine, now + 3_000L,
            hiddenContext(""));
        assertEquals("one merged charge row and one gain", 2, before.recent.size());
        LiveSnapshot after = LiveSnapshot.capture(engine, now + 3_600L,
            hiddenContext("Burning amulet*"));
        assertEquals("only the charge spend stays listed", 1, after.recent.size());
        assertTrue("it is the supply row", after.recent.get(0).cost == LedgerData.CostView.SUPPLIES);
        assertTrue("and it is still a cost", after.recent.get(0).value < 0L);
        assertEquals(before.net, after.net);
        assertEquals(LedgerData.capture(engine, now + 3_000L, LedgerData.Entry.current()).cost.groups.size(),
            LedgerData.capture(engine, now + 3_600L, LedgerData.Entry.current()).cost.groups.size());
    }

    @Test
    public void aChargeCastRowStaysListedUnderHiddenItems()
    {
        // Owner 1.3.4: charge rows are no longer hardcoded out of Recent. A charge cast is a cost,
        // so the Hidden items list leaves it listed.
        Transaction estimate = new Transaction(1_000L, TransactionType.CONSUMPTION, Context.GENERIC,
            GameData.msg("estimatedCharge") + "Trident of the Seas", "Vorkath", true,
            List.of(new Flow(560, "Death rune", -1L, 100, -100L, PriceSource.GRAND_EXCHANGE)),
            Confidence.LIKELY, "Estimated", null);
        estimate.setAction(ActionKind.CAST);
        List<LiveSnapshot.Recent> visible = LiveProbe.recent(List.of(estimate),
            hiddenContext("Death rune"));
        assertEquals("a charge cast stays listed", 1, visible.size());
        assertEquals("Trident of the Seas", visible.get(0).name);
        assertEquals(LedgerData.CostView.CHARGES, visible.get(0).cost);
    }

    /** Owner 1.5.0: Always show beats the Hidden items list on the real Recent path. */
    @Test
    public void alwaysShowBeatsHiddenItemsOnRecent()
    {
        Transaction bones = Tx.of(1_000L, TransactionType.LOOT, Context.LOOT, "Vorkath", true,
            List.of(new Flow(526, "Bones", 1L, 90, 90L)));
        RecentFilter hidden = flow -> !ItemFilter.matches("Bones", flow.name);
        RecentFilter always = new RecentFilter()
        {
            public boolean isFlowIncluded(Flow flow) {
                return !ItemFilter.matches("Bones", flow.name);
            }
            public boolean alwaysShows(Flow flow) {
                return ItemFilter.matches("Bones", flow.name);
            }
        };
        assertTrue("the Hidden items list hides the bones", LiveProbe.recent(List.of(bones), context(hidden)).isEmpty());
        assertEquals("Always show brings them back", 1, LiveProbe.recent(List.of(bones), context(always)).size());
    }

    private static boolean has(LivePage page, LiveSnapshot.Recent row, String label)
    {
        return page.rowOf(row).menu.stream().anyMatch(menu -> label.equals(menu.label));
    }

    @Test
    public void aSmeltingRunsOreIsOneRowOfFailedOverAll()
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = 1_700_000_000_000L;
        engine.startCustom("Smithing", now);
        engine.session().addTransaction(Tx.of(now, TransactionType.PROCESSING, Context.PRODUCTION, "Smithing", true,
            List.of(new Flow(2351, "Iron bar", 1L, 187, 187L), new Flow(440, "Iron ore", -1L, 72, -72L))), 2_000, false);
        engine.session().addTransaction(Tx.of(now + 3_000L, TransactionType.CONSUMPTION, Context.PRODUCTION, "Smelting", true,
            List.of(new Flow(440, "Iron ore", -1L, 72, -72L))), 2_000, false);
        LiveSnapshot live = LiveSnapshot.capture(engine, now + 3_600L, new LiveContext(false, null, 0L, PvpState.NONE, "", false, "", false));
        LivePage page = new LivePage(new LivePage.Actions()
        {
            public void togglePause() { }
            public void editTarget() { }
            public void openLedger(LedgerData.Entry entry) { }
        }, id -> null);
        var ore = new ArrayList<LiveSnapshot.Recent>();
        for (LiveSnapshot.Recent recent : live.recent) if (recent.item == 440) ore.add(recent);
        assertEquals("one ore row", 1, ore.size());
        assertEquals("Iron ore", page.rowOf(ore.get(0)).name);
        assertEquals("1 of the 2 ores failed", "1/2", ore.get(0).qty);
        assertEquals(-144L, ore.get(0).value);
        assertTrue(LivePage.tipOf(ore.get(0)), LivePage.tipOf(ore.get(0)).contains("1 of 2 failed"));

        // Before any bar, failed ore stands alone and says so.
        Engine alone = PresentationLifecycleTest.engine();
        alone.startCustom("Smithing", now);
        alone.session().addTransaction(Tx.of(now, TransactionType.CONSUMPTION, Context.PRODUCTION, "Smelting", true,
            List.of(new Flow(440, "Iron ore", -1L, 72, -72L))), 2_000, false);
        LiveSnapshot first = LiveSnapshot.capture(alone, now + 600L, new LiveContext(false, null, 0L, PvpState.NONE, "", false, "", false));
        assertEquals("Iron ore (failed)", page.rowOf(first.recent.get(0)).name);

        // The Ledger shows the same single row, and its detail keeps both kinds of receipt.
        Semantics.Result ledger = SemanticProbe.capture(engine.session().transactions(), List.of(), "", null);
        var oreGroups = new ArrayList<Semantics.Group>();
        for (Semantics.Group group : ledger.groups) if (group.item == 440) oreGroups.add(group);
        assertEquals("one Ledger ore row", 1, oreGroups.size());
        assertEquals("1/2", oreGroups.get(0).failedOf());
        assertEquals(2, oreGroups.get(0).entries.size());
        SidebarPanel panel = new SidebarPanel(PresentationLifecycleTest.engine(), PresentationLifecycleTest.config(), null, null, null);
        Table.Row row = panel.ledger.groupRow(oreGroups.get(0), Kit.Tone.SUPPLY);
        assertEquals("Iron ore", row.name);
        assertEquals("1/2", row.qty);
    }

    @Test
    public void coinPouchesMergeInRecentAndTheOpenCarriesItsNet()
    {
        Flow pouchPickup = new Flow(ItemID.PICKPOCKET_COIN_POUCH_ELF, "Coin pouch", 1L, 0, 0L,
            PriceSource.DEFERRED_CLAIM);
        Flow pouchSpend = new Flow(ItemID.PICKPOCKET_COIN_POUCH_ELF, "Coin pouch", -1L, 0, 0L,
            PriceSource.DEFERRED_CLAIM);
        List<Transaction> receipts = List.of(
            Tx.of(1_000L, TransactionType.GAIN, Context.GENERIC, "", true, List.of(pouchPickup)),
            Tx.of(2_000L, TransactionType.GAIN, Context.GENERIC, "", true, List.of(pouchPickup)),
            Tx.of(3_000L, TransactionType.GAIN, Context.GENERIC, "", true, List.of(pouchSpend,
                new Flow(995, "Coins", 300L, 1, 300L, PriceSource.FACE_VALUE))));
        LiveContext context = new LiveContext(false, flow -> true, 0L, PvpState.NONE, "", false, "", false);
        List<LiveSnapshot.Recent> visible = LiveProbe.recent(receipts, context);
        assertEquals("one merged pickup row and one merged open row", 2, visible.size());
        LiveSnapshot.Recent open = visible.stream().filter(row -> "Coin pouch".equals(row.name)
            && "\u22121".equals(row.qty)).findFirst().orElseThrow(AssertionError::new);
        assertEquals("the open's one row carries both the count and the net", 300L, open.value);
        assertFalse(open.neutral);
        LiveSnapshot.Recent pickups = visible.stream().filter(row -> "Coin pouch".equals(row.name)
            && "\u00d72".equals(row.qty)).findFirst().orElseThrow(AssertionError::new);
        assertEquals(2L, pickups.quantity);
        assertTrue(pickups.neutral);
        assertEquals(0L, pickups.value);
        assertEquals("\u2014", LivePage.valueText(pickups));
    }

    @Test
    public void openingCoinPouchesIsOneNetRowBeneathTheLootMinimum()
    {
        // The minimum loot value would hide a small coin gain; the open's net is the action's
        // income, so the merged row stays visible with both the count and the net.
        LiveContext context = new LiveContext(false, null, 100L, PvpState.NONE, "", false, "", false);
        List<Transaction> receipts = List.of(Tx.of(3_000L, TransactionType.GAIN, Context.GENERIC, "", true, List.of(
            new Flow(ItemID.PICKPOCKET_COIN_POUCH_ELF, "Coin pouch", -3L, 0, 0L, PriceSource.DEFERRED_CLAIM),
            new Flow(995, "Coins", 9L, 1, 9L, PriceSource.FACE_VALUE))));
        List<LiveSnapshot.Recent> visible = LiveProbe.recent(receipts, context);
        assertEquals(1, visible.size());
        LiveSnapshot.Recent row = visible.get(0);
        assertEquals("Coin pouch", row.name);
        assertEquals("\u22123", row.qty);
        assertEquals("the net is the action's gain", 9L, row.value);
        assertFalse(row.neutral);
    }

    @Test
    public void hiddenNameWildcardsStillFilterOnlyGains()
    {
        List<Transaction> receipts = List.of(
            Tx.of(1L, TransactionType.GAIN, Context.GENERIC, "", true,
                List.of(new Flow(536, "Dragon bones", 1L, 2_000, 2_000L))),
            Tx.of(2L, TransactionType.GAIN, Context.GENERIC, "", true,
                List.of(new Flow(385, "Shark", 2L, 900, 1_800L))),
            Tx.of(3L, TransactionType.CONSUMPTION, Context.GENERIC, "Dropped", true,
                List.of(new Flow(385, "Shark", -1L, 900, -900L))));
        LiveContext context = new LiveContext(false,
            flow -> !ItemFilter.matches("Dragon*,Shark", flow.name),
            0L, PvpState.NONE, "", false, "", false);
        List<LiveSnapshot.Recent> visible = LiveProbe.recent(receipts, context);
        assertEquals("hidden gains stay off Recent; costs remain discoverable", 1, visible.size());
        assertEquals(-900L, visible.get(0).value);
        assertEquals("Shark", visible.get(0).name);
        assertEquals("Dropped", visible.get(0).label);
    }

}
