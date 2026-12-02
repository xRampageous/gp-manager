package com.gpmanager;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** One click from a Ledger row to its receipts; the selected receipt opens under them. */
public class LedgerDetailDisclosureTest
{
    private static final long T0 = 1_700_000_000_000L;
    private static final int DEATH = 560;
    private static final int CHAOS = 562;
    private static final int WATER = 555;
    private static final int SHARK = 385;
    private static final int ASTRAL = 9075;
    private static final int NATURE = 561;

    @Test
    public void oneClickListsOneRowPerCanonicalTransactionWithItsResources() throws Exception
    {
        Engine engine = session();
        Transaction first = iceBurst(T0 + 1_000L);
        engine.session().addTransaction(first, 2_000, false);
        engine.session().addTransaction(iceBurst(T0 + 2_000L), 2_000, false);
        engine.session().addTransaction(iceBurst(T0 + 3_000L), 2_000, false);
        // A Shark group whose transaction also carries an unrelated coin gain.
        Transaction mixed = new Transaction(T0 + 4_000L, TransactionType.CONSUMPTION,
            Context.GENERIC, "", "Vorkath", true, Arrays.asList(
                new Flow(SHARK, "Shark", -1L, 950, -950L, PriceSource.GRAND_EXCHANGE),
                new Flow(995, "Coins", 500L, 1, 500L, PriceSource.FACE_VALUE)),
            Confidence.CONFIRMED, "Loot and food", null);
        mixed.setAction(ActionKind.EAT);
        engine.session().addTransaction(mixed, 2_000, false);

        LedgerData data = capture(engine, T0 + 10_000L,
            entry(LedgerData.CostView.SUPPLIES, first.id()));
        assertNotNull(data.detail);
        assertEquals("the action total reconciles", -2_460L, data.detail.group.value);
        LedgerPage page = onEdt(() ->
        {
            LedgerPage created = new LedgerPage(new NoopActions(), id -> null);
            created.apply(data);
            return created;
        });

        List<String> cards = onEdt(() -> LedgerPageProbe.receiptCardTransactionIds(page));
        assertEquals("one row per canonical transaction, not per contribution", 3, cards.size());
        assertTrue(cards.contains(first.id()));
        List<String> cardTexts = onEdt(() -> TableRows.of(page.body(), "ENTRIES"));
        assertEquals(3, cardTexts.size());
        assertTrue("each row keeps the selected action total: " + cardTexts,
            cardTexts.stream().allMatch(text -> text.contains(Fmt.exactSigned(-820) + " gp")));
        assertTrue("each row keeps its compact resource summary: " + cardTexts,
            cardTexts.stream().allMatch(text -> text.contains("Chaos rune") && text.contains("Death rune")
                && text.contains("Water rune")));
        List<String> used = onEdt(() -> TableRows.of(page.body(), "USED"));
        assertEquals("the group sums what its casts used, item by item: " + used, 3, used.size());
        assertTrue(used.get(0), used.get(0).startsWith("Chaos rune|" + Fmt.times(12) + "|"));
        assertTrue(used.get(1), used.get(1).startsWith("Death rune|" + Fmt.times(6) + "|"));
        assertTrue(used.get(2), used.get(2).startsWith("Water rune|" + Fmt.times(12) + "|"));
        assertTrue(used.get(0), used.get(0).contains(Fmt.exactSigned(-1_272) + " gp"));
        assertTrue("rows hide canonical UUIDs",
            cardTexts.stream().noneMatch(text -> text.matches(".*[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}.*")));

        assertEquals("the linked receipt opens under the list", "EXACT", onEdt(() -> LedgerPageProbe.drill(page)));
        List<String> exactLabels = onEdt(() -> labels(page.body()));
        assertEquals("ids never show", 0, uuidLabels(exactLabels));
        assertTrue("one Correct menu", exactLabels.stream().anyMatch(label -> label.startsWith("Correct ⌄")));
        assertFalse("no technical or raw panels remain",
            exactLabels.stream().anyMatch(label -> label.startsWith("Technical details") || label.startsWith("Raw evidence")));
        assertEquals(Arrays.asList("Gain", "Loss", "Neutral", "Remove entry",
            "Undo latest correction"), onEdt(() -> LedgerPageProbe.correctMenu(page)));

        // Single-resource group: the row shows the group's contribution, never the transaction net.
        LedgerData sharkData = capture(engine, T0 + 10_000L,
            entry(LedgerData.CostView.SUPPLIES, mixed.id()));
        Semantics.Group shark = groupNamed(sharkData.cost.groups, "Shark");
        assertNotNull(shark);
        List<LedgerDetailProbe.Card> sharkCards = LedgerDetailProbe.cards(shark);
        assertEquals(1, sharkCards.size());
        assertEquals("a Shark row shows the Shark contribution, not the transaction Net",
            -950L, sharkCards.get(0).value);
    }

    @Test
    public void anUnpricedChildMakesItsReceiptRowIncomplete()
    {
        Engine engine = session();
        engine.session().addTransaction(unpricedDeathBurst(T0 + 1_000L), 2_000, false);
        engine.session().addTransaction(unpricedDeathBurst(T0 + 2_000L), 2_000, false);
        LedgerData data = capture(engine, T0 + 10_000L,
            entry(LedgerData.CostView.SUPPLIES, null));
        // Its runes are Ice Burst's exact cost, so the row reads as the spell (owner 2026-09-28).
        Semantics.Group group = groupNamed(data.cost.groups, "Ice Burst");
        assertNotNull(group);
        assertTrue(group.incomplete());
        for (LedgerDetailProbe.Card card : LedgerDetailProbe.cards(group))
        {
            assertTrue("an unpriced child makes the row incomplete", card.incomplete);
            assertEquals("the known subtotal counts only the priced children", -444L, card.knownSubtotal);
        }
    }

    @Test
    public void measuredContextsNeverShareAGroup()
    {
        Engine engine = session();
        engine.session().addTransaction(measuredLead(T0 + 1_000L, "Measured charge spend · Toxic blowpipe"), 2_000, false);
        engine.session().addTransaction(measuredLead(T0 + 2_000L, "Measured charge spend · Trident of the swamp"), 2_000, false);
        LedgerData data = capture(engine, T0 + 10_000L,
            entry(LedgerData.CostView.CHARGES, null));
        // Owner 2026-09-28: measured charge use has its own Charges chip, apart from Supplies.
        assertEquals(2, data.costCounts[LedgerData.CostView.CHARGES.ordinal()]);
        assertEquals(2, data.cost.groups.size());
        assertTrue("Supplies leaves charge use to Charges", capture(engine, T0 + 10_000L,
            entry(LedgerData.CostView.SUPPLIES, null)).cost.groups.stream().allMatch(group -> group.uses.isEmpty()));

        Semantics.Group blowpipe = null;
        for (Semantics.Group group : data.cost.groups)
        {
            if ("Zulrah's scales".equals(group.name) && "Toxic blowpipe".equals(group.uses))
            {
                blowpipe = group;
            }
        }
        assertNotNull(blowpipe);
        assertEquals("a different measured context never joins this group", 1, LedgerDetailProbe.cards(blowpipe).size());
        for (Semantics.Receipt receipt : blowpipe.entries)
        {
            assertEquals("Toxic blowpipe", receipt.uses);
        }
    }

    @Test
    public void ownerFenceAndLiveAnchoringClearOrPreserveTheRightState() throws Exception
    {
        Engine engine = session();
        Transaction first = iceBurst(T0 + 1_000L);
        engine.session().addTransaction(first, 2_000, false);
        LedgerData data = capture(engine, T0 + 2_000L,
            entry(LedgerData.CostView.SUPPLIES, first.id()));
        LedgerPage page = onEdt(() ->
        {
            LedgerPage created = new LedgerPage(new NoopActions(), id -> null);
            created.apply(data);
            return created;
        });
        assertEquals("EXACT", onEdt(() -> LedgerPageProbe.drill(page)));

        // A compatible new receipt keeps the open detail anchored and updates its totals.
        engine.session().addTransaction(iceBurst(T0 + 3_000L), 2_000, false);
        LedgerData updated = capture(engine, T0 + 4_000L,
            entry(LedgerData.CostView.SUPPLIES, first.id()));
        assertNotNull("the open group detail survives new compatible activity", updated.detail);
        onEdt(() ->
        {
            page.apply(updated);
            return null;
        });
        assertEquals("the open receipt stays anchored across compatible arrivals", "EXACT",
            onEdt(() -> LedgerPageProbe.drill(page)));
        assertEquals("the open receipt list grows with the compatible arrival", 2,
            onEdt(() -> LedgerPageProbe.receiptCardTransactionIds(page)).size());
        Semantics.Group group = updated.detail.group;
        assertEquals(2, group.count);
        assertEquals(-1_640L, group.value);
        assertTrue(updated.detail.group.containsTransaction(first.id()));

        // The owner fence clears every presentation transient.
        onEdt(() ->
        {
            page.resetOwner();
            return null;
        });
        assertEquals("OVERVIEW", onEdt(() -> LedgerPageProbe.drill(page)));
        assertTrue(onEdt(() -> LedgerPageProbe.receiptCardTransactionIds(page)).isEmpty());
    }

    /**
     * Owner 2026-12-02: Zorya's tome's charge row is named by the tome, and its opened detail names
     * the runes it spent ("Runes"), not the bare action. The total and both rune entries stay.
     */
    @Test
    public void aTomeChargeRowOpensUnderItsRunes() throws Exception
    {
        Engine engine = session();
        engine.session().addTransaction(tomeCast(T0 + 1_000L), 2_000, false);
        engine.session().addTransaction(tomeCast(T0 + 2_000L), 2_000, false);
        LedgerData overview = capture(engine, T0 + 10_000L,
            entry(LedgerData.CostView.SUPPLIES, null));
        Semantics.Group group = groupNamed(overview.cost.groups, "Zorya's tome");
        assertNotNull("the row names the consumed tome", group);
        assertEquals("both casts stay one row", 2, group.count);
        assertEquals("the booked total is unchanged", -1_528L, group.value);

        LedgerData data = capture(engine, T0 + 10_000L,
            entry(LedgerData.CostView.SUPPLIES, group.transaction));
        assertNotNull(data.detail);
        LedgerPage page = onEdt(() ->
        {
            LedgerPage created = new LedgerPage(new NoopActions(), id -> null);
            created.apply(data);
            return created;
        });
        List<String> texts = onEdt(() -> LedgerPageProbe.detailTexts(page));
        assertTrue("the detail names the runes: " + texts, texts.contains("Runes"));
        assertFalse("no bare Cast heading remains: " + texts, texts.contains("Cast"));
        List<String> used = onEdt(() -> TableRows.of(page.body(), "USED"));
        assertEquals("the same two rune entries: " + used, 2, used.size());
        assertTrue(used.get(0), used.get(0).startsWith("Astral rune|" + Fmt.times(6) + "|"));
        assertTrue(used.get(0), used.get(0).contains(Fmt.exactSigned(-876) + " gp"));
        assertTrue(used.get(1), used.get(1).startsWith("Nature rune|" + Fmt.times(4) + "|"));
        assertTrue(used.get(1), used.get(1).contains(Fmt.exactSigned(-652) + " gp"));
        assertEquals("both receipts stay listed", 2,
            onEdt(() -> TableRows.of(page.body(), "ENTRIES")).size());
    }

    // ── fixtures ───────────────────────────────────────────────────────────────────────────────

    /** Owner 1.2: one scythe hit spends only blood runes, and still names them. */
    @Test
    public void aChargedWeaponListsWhatItSpentEvenOneRuneType() throws Exception
    {
        Engine engine = session();
        Transaction hit = engine.bookEstimatedCharge("worn:scythe", "Scythe of vitur", ActionKind.SUPPLIES,
            List.of(new Flow(565, "Blood rune", -2L, 333, -666L, PriceSource.GRAND_EXCHANGE)), T0 + 1_000L);
        assertNotNull(hit);
        LedgerData data = capture(engine, T0 + 10_000L, entry(LedgerData.CostView.CHARGES, hit.id()));
        assertNotNull(data.detail);
        assertTrue("a charged weapon's row", data.detail.group.charge);
        LedgerPage page = onEdt(() ->
        {
            LedgerPage created = new LedgerPage(new NoopActions(), id -> null);
            created.apply(data);
            return created;
        });
        List<String> used = onEdt(() -> TableRows.of(page.body(), "USED"));
        assertEquals("one rune type is still listed: " + used, 1, used.size());
        assertTrue(used.get(0), used.get(0).startsWith("Blood rune|" + Fmt.times(2) + "|"));
        // Owner 1.5.2: one entry needs no ENTRIES list; USED already names the spend.
        List<String> entries = onEdt(() -> TableRows.of(page.body(), "ENTRIES"));
        assertTrue("no list of one: " + entries, entries.isEmpty());
    }

    private static Engine session()
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        return engine;
    }

    private static LedgerData capture(Engine engine, long now, LedgerData.Entry entry)
    {
        return LedgerData.capture(engine, now, entry);
    }

    private static LedgerData.Entry entry(LedgerData.CostView view, String highlight)
    {
        return new LedgerData.Entry(LedgerData.Scope.CURRENT_GRIND, null, null, view, "",
            highlight, null, null, null);
    }

    private static Semantics.Group groupNamed(
        List<Semantics.Group> groups, String name)
    {
        for (Semantics.Group group : groups)
        {
            if (name.equals(group.name))
            {
                return group;
            }
        }
        return null;
    }

    private static Transaction manyRunes(long at, String spell)
    {
        List<Flow> flows = new ArrayList<>();
        for (int i = 0; i < 8; i++)
        {
            flows.add(new Flow(554 + i, "Rune " + (554 + i), -1L, 100, -100L,
                PriceSource.GRAND_EXCHANGE));
        }
        Transaction transaction = new Transaction(at, TransactionType.CONSUMPTION,
            Context.GENERIC, "", "Vorkath", true, flows, Confidence.CONFIRMED, "Exact fixture", null);
        transaction.setAction(ActionKind.CAST);
        transaction.setActionLabel(ActionLabel.of(spell));
        return transaction;
    }

    /** The engine's per-attack tome charge: 3 astral + 2 nature, labelled by the tome. */
    private static Transaction tomeCast(long at)
    {
        Transaction transaction = new Transaction(at, TransactionType.CONSUMPTION,
            Context.GENERIC, "", "Vorkath", true, Arrays.asList(
                new Flow(ASTRAL, "Astral rune", -3L, 146, -438L, PriceSource.GRAND_EXCHANGE),
                new Flow(NATURE, "Nature rune", -2L, 163, -326L, PriceSource.GRAND_EXCHANGE)),
            Confidence.CONFIRMED, "Exact fixture", null);
        transaction.setAction(ActionKind.CAST);
        transaction.setActionLabel(ActionLabel.of("Zorya's tome"));
        return transaction;
    }

    private static Transaction iceBurst(long at)
    {
        Transaction transaction = new Transaction(at, TransactionType.CONSUMPTION,
            Context.GENERIC, "", "Vorkath", true, Arrays.asList(
                new Flow(CHAOS, "Chaos rune", -4L, 106, -424L, PriceSource.GRAND_EXCHANGE),
                new Flow(DEATH, "Death rune", -2L, 188, -376L, PriceSource.GRAND_EXCHANGE),
                new Flow(WATER, "Water rune", -4L, 5, -20L, PriceSource.GRAND_EXCHANGE)),
            Confidence.CONFIRMED, "Exact fixture", null);
        transaction.setAction(ActionKind.CAST);
        transaction.setActionLabel(ActionLabel.of("Ice Burst"));
        return transaction;
    }

    private static Transaction unpricedDeathBurst(long at)
    {
        Transaction transaction = new Transaction(at, TransactionType.CONSUMPTION,
            Context.GENERIC, "", "Vorkath", true, Arrays.asList(
                new Flow(CHAOS, "Chaos rune", -4L, 106, -424L, PriceSource.GRAND_EXCHANGE),
                new Flow(DEATH, "Death rune", -2L, 0, 0L, PriceSource.UNPRICED),
                new Flow(WATER, "Water rune", -4L, 5, -20L, PriceSource.GRAND_EXCHANGE)),
            Confidence.CONFIRMED, "Exact fixture", null);
        transaction.setAction(ActionKind.CAST);
        transaction.setActionLabel(ActionLabel.of("Cast"));
        return transaction;
    }

    private static Transaction measuredLead(long at, String note)
    {
        Transaction transaction = new Transaction(at, TransactionType.CONSUMPTION,
            Context.GENERIC, note, "Vorkath", true, Arrays.asList(
                new Flow(12934, "Zulrah's scales", -1L, 110, -110L, PriceSource.GRAND_EXCHANGE)),
            Confidence.CONFIRMED, "Measured Check difference.", null);
        transaction.setAction(ActionKind.FIRE);
        return transaction;
    }

    @Test
    public void estimatedChargeCastsLandInTheChargesChip()
    {
        Engine engine = session();
        engine.session().addTransaction(estimatedCharge(T0 + 1_000L), 2_000, false);
        LedgerData charges = capture(engine, T0 + 2_000L,
            entry(LedgerData.CostView.CHARGES, null));
        assertEquals(1, charges.costCounts[LedgerData.CostView.CHARGES.ordinal()]);
        assertEquals(1, charges.cost.groups.size());
        assertEquals("Trident of the Seas", charges.cost.groups.get(0).name);
        assertTrue("Supplies keeps only non-charge costs", capture(engine, T0 + 2_000L,
            entry(LedgerData.CostView.SUPPLIES, null)).cost.groups.isEmpty());
    }

    /** Owner 2026-10-01 (F11): a Charges receipt names its confidence and its captured price. */
    @Test
    public void aNewGroupVisitRestartsTheUsedPager() throws Exception
    {
        Engine engine = session();
        engine.session().addTransaction(manyRunes(T0 + 1_000L, "Ice Barrage"), 2_000, false);
        engine.session().addTransaction(manyRunes(T0 + 2_000L, "Blood Barrage"), 2_000, false);
        LedgerData overview = capture(engine, T0 + 10_000L, entry(LedgerData.CostView.SUPPLIES, null));
        Semantics.Group first = groupNamed(overview.cost.groups, "Ice Barrage");
        Semantics.Group second = groupNamed(overview.cost.groups, "Blood Barrage");
        assertNotNull(first);
        assertNotNull(second);
        LedgerData firstData = capture(engine, T0 + 10_000L,
            entry(LedgerData.CostView.SUPPLIES, null).withSelection(null, null, first.id));
        LedgerData secondData = capture(engine, T0 + 10_000L,
            entry(LedgerData.CostView.SUPPLIES, null).withSelection(null, null, second.id));

        LedgerPage page = onEdt(() ->
        {
            LedgerPage created = new LedgerPage(new NoopActions(), id -> null);
            created.apply(firstData);
            return created;
        });
        assertEquals("the USED table pages with the Ledger's five rows", 2L,
            (long) onEdt(() -> page.detailItems.pages()));
        onEdt(() ->
        {
            page.detailItems.showPage(1);
            return null;
        });
        assertEquals(1L, (long) onEdt(() -> page.detailItems.page));

        onEdt(() ->
        {
            page.apply(secondData);
            return null;
        });
        assertEquals("another group starts at the first page", 0L,
            (long) onEdt(() -> page.detailItems.page));
        onEdt(() ->
        {
            page.detailItems.showPage(1);
            page.apply(firstData);
            return null;
        });
        assertEquals("returning to the first group is a new visit", 0L,
            (long) onEdt(() -> page.detailItems.page));
    }

    /** Owner 2026-10-01 (F11): a Charges receipt names its confidence and its captured price. */
    @Test
    public void chargeReceiptsDiscloseTheirConfidenceAndPriceBasis() throws Exception
    {
        Engine engine = session();
        Transaction estimate = singleRuneEstimate(T0 + 1_000L);
        engine.session().addTransaction(estimate, 2_000, false);
        Transaction measured = measuredLead(T0 + 2_000L, "Measured charge spend \u00b7 Toxic blowpipe");
        engine.session().addTransaction(measured, 2_000, false);

        LedgerPage estimatePage = receiptPage(engine, estimate.id());
        List<String> estimateLabels = onEdt(() -> labels(estimatePage.body()));
        assertTrue("the estimate discloses its confidence: " + estimateLabels,
            estimateLabels.stream().anyMatch(label -> label.contains(
                "Estimated from the local cast or hit graphic; a measured Check reconciles it.")));
        assertTrue("the captured unit price and its source are disclosed: " + estimateLabels,
            estimateLabels.contains("100 gp each \u00b7 RuneLite market"));
        assertTrue("the price row is labelled", estimateLabels.contains("Price"));

        LedgerPage measuredPage = receiptPage(engine, measured.id());
        List<String> measuredLabels = onEdt(() -> labels(measuredPage.body()));
        assertTrue("the measured spend says where it came from: " + measuredLabels,
            measuredLabels.stream().anyMatch(label -> label.contains(
                "Measured from the exact charge Check difference.")));
        assertTrue("its captured unit price and source are disclosed",
            measuredLabels.contains("110 gp each \u00b7 RuneLite market"));
    }

    private static Transaction singleRuneEstimate(long at)
    {
        Transaction transaction = new Transaction(at, TransactionType.CONSUMPTION,
            Context.GENERIC, "Estimated charge use \u00b7 Trident of the Seas", "Vorkath", true,
            Arrays.asList(
                new Flow(DEATH, "Death rune", -1L, 100, -100L, PriceSource.GRAND_EXCHANGE)),
            Confidence.LIKELY, "Estimated", null);
        transaction.setAction(ActionKind.CAST);
        return transaction;
    }

    private static LedgerPage receiptPage(Engine engine, String transactionId) throws Exception
    {
        LedgerData data = capture(engine, T0 + 10_000L, entry(LedgerData.CostView.CHARGES, transactionId));
        LedgerPage page = onEdt(() ->
        {
            LedgerPage created = new LedgerPage(new NoopActions(), id -> null);
            created.apply(data);
            return created;
        });
        assertEquals("the receipt opens under the list", "EXACT", onEdt(() -> LedgerPageProbe.drill(page)));
        return page;
    }

    private static Transaction estimatedCharge(long at)
    {
        Transaction transaction = new Transaction(at, TransactionType.CONSUMPTION,
            Context.GENERIC, "Estimated charge use \u00b7 Trident of the Seas", "Vorkath", true,
            Arrays.asList(
                new Flow(DEATH, "Death rune", -1L, 100, -100L, PriceSource.GRAND_EXCHANGE),
                new Flow(CHAOS, "Chaos rune", -1L, 50, -50L, PriceSource.GRAND_EXCHANGE)),
            Confidence.LIKELY, "Estimated", null);
        transaction.setAction(ActionKind.CAST);
        return transaction;
    }

    private static int uuidLabels(List<String> labels)
    {
        int count = 0;
        for (String label : labels)
        {
            if (label.matches(".*[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}.*"))
            {
                count++;
            }
        }
        return count;
    }

    private static List<String> labels(Component component)
    {
        List<String> out = new ArrayList<>();
        walk(component, out);
        return out;
    }

    private static void walk(Component component, List<String> out)
    {
        if (component instanceof JLabel)
        {
            String text = ((JLabel) component).getText();
            if (text != null && !text.isEmpty())
            {
                out.add(text);
            }
        }
        if (component instanceof javax.swing.AbstractButton)
        {
            String text = ((javax.swing.AbstractButton) component).getText();
            if (text != null && !text.isEmpty())
            {
                out.add(text);
            }
        }
        if (component instanceof Container)
        {
            for (Component child : ((Container) component).getComponents())
            {
                walk(child, out);
            }
        }
    }

    private static <T> T onEdt(java.util.concurrent.Callable<T> callable) throws Exception
    {
        if (SwingUtilities.isEventDispatchThread())
        {
            return callable.call();
        }
        AtomicReference<T> value = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() ->
        {
            try { value.set(callable.call()); }
            catch (Throwable ex) { failure.set(ex); }
        });
        if (failure.get() != null)
        {
            throw new AssertionError(failure.get());
        }
        return value.get();
    }

    private static final class NoopActions implements LedgerPage.Actions
    {
        @Override public void openScopeMenu(javax.swing.JComponent anchor) { }
        @Override public void costViewChanged(LedgerData.CostView view) { }
        @Override public void searchChanged(String text) { }
        @Override public LedgerData.CorrectionPreview preview(String id,
            Correction correction) { return null; }
        @Override public LedgerPage.CorrectionOutcome correct(String id,
            Correction correction, long previewRevision)
        { return LedgerPage.CorrectionOutcome.REFUSED; }
        @Override public void split(String id, java.util.function.BiConsumer<long[], LedgerData.CorrectionPreview> previewed) { }
        @Override public void undoEdit() { }
        @Override public void refresh() { }
    }
}
