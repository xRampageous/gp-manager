package com.gpmanager;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.util.Text;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Owner 1.8.0 remove-rows rework: the Ledger group row owns Remove and Ignore. Remove is the
 * audited bulk correction; Ignore also persists the item so a later all-ignored booking is
 * audited instead of silently counted. Hide is not a Ledger intent: the Hidden items list and the existing
 * hidden-items display list cover hiding, while the Ledger shows every booked row.
 */
public class RemoveRowsFlowTest
{
    private static final long NOW = 1_700_000_000_000L;

    @Test public void removeOnceIgnoresCurrentReceiptsWithOneUndoAndFutureBookingsCount() throws Exception
    {
        Fixture f = new Fixture();
        Transaction first = f.book("Dragon bones", 536, 1L, 100L);
        Transaction second = f.book("Dragon bones", 536, 2L, 200L);
        f.book("Shark", 385, 1L, 900L);
        f.openLedger();

        Table.Row row = f.row("Dragon bones");
        assertEquals("the Ledger row offers exactly its intents",
            List.of("Open in Ledger", "Remove these 2 entries…", "Correct…", "Ignore this item completely"),
            labels(row));
        f.run(row, "Remove these 2 entries…");
        assertTrue("the removal asks first", f.panel.shell.sheet.isVisible());
        assertEquals("asking changes nothing", 1_400L, f.engine.metrics(NOW + 5_000L).net);
        f.confirm("Remove");

        assertEquals(Correction.IGNORE, first.fix());
        assertEquals(Correction.IGNORE, second.fix());
        assertEquals("the Shark stays", 900L, f.engine.metrics(NOW + 5_000L).net);
        assertEquals("both receipts stay visible in the Corrected audit", 2,
            f.engine.session().transactions().stream()
                .filter(transaction -> transaction.fix() == Correction.IGNORE).count());

        assertTrue("one Undo restores both entries", f.engine.undoEdit());
        assertEquals(1_400L, f.engine.metrics(NOW + 5_000L).net);

        Transaction later = f.book("Dragon bones", 536, 3L, 300L);
        assertEquals("a later booking of the item books normally", Correction.AUTO, later.fix());
        assertEquals("and its money counts", 2_300L, f.engine.metrics(NOW + 5_000L).net);
    }

    @Test public void ignoreCompletelyPinsTheAllIgnoredBoundaryAndUnIgnoreRestoresBooking() throws Exception
    {
        Fixture f = new Fixture();
        Transaction first = f.book("Dragon bones", 536, 1L, 100L);
        Transaction second = f.book("Dragon bones", 536, 2L, 200L);
        f.openLedger();
        f.run(f.row("Dragon bones"), "Ignore this item completely");
        f.confirm("Ignore");

        assertEquals("the current receipts are removed on the audited path",
            Correction.IGNORE, first.fix());
        assertEquals(Correction.IGNORE, second.fix());
        assertEquals("the item is saved in its own Settings list", "Dragon bones",
            f.config.ignoredItems());
        assertEquals(0L, f.engine.metrics(NOW + 5_000L).net);

        Transaction automatic = f.book("Dragon bones", 536, 1L, 100L);
        assertEquals("an all-ignored booking is audited, never silently counted",
            Correction.IGNORE, automatic.fix());
        assertEquals("the audit names the automatic reason, not a Ledger action",
            "Ignored item", f.engine.session().latestCorrection().reason());
        assertEquals("and it changes no money", 0L, f.engine.metrics(NOW + 5_000L).net);
        Ledger audit = Ledger.capture(f.engine, NOW + 5_000L, Ledger.Entry.current());
        assertTrue("the auto-ignored booking appears in Corrected",
            audit.corrected.stream().anyMatch(receipt -> automatic.id().equals(receipt.transaction)));

        Transaction mixed = f.engine.add(Tx.of(NOW + 3_000L, Kind.GAIN, Context.GENERIC, "",
            true, List.of(new Flow(536, "Dragon bones", 1L, 100L, 100L),
                new Flow(385, "Shark", 1L, 900L, 900L))), false);
        assertEquals("a mixed receipt books normally so nothing is silently dropped",
            Correction.AUTO, mixed.fix());
        assertEquals("its normal item counts", 1_000L, f.engine.metrics(NOW + 5_000L).net);

        f.manager.setConfiguration(Settings.GROUP, "ignoredItems", "");
        Transaction later = f.book("Dragon bones", 536, 1L, 100L);
        assertEquals("removing the item from Settings restores future booking",
            Correction.AUTO, later.fix());
        assertEquals(1_100L, f.engine.metrics(NOW + 5_000L).net);
    }

    @Test public void singleEntryGroupRowOpensTheEditValuePrompt() throws Exception
    {
        Fixture f = new Fixture();
        f.book("Dragon bones", 536, 1L, 100L);
        f.openLedger();
        Table.Row row = f.row("Dragon bones");
        assertTrue("an item row offers right-click Correct: " + labels(row), labels(row).contains("Correct…"));
        f.run(row, "Correct…");
        assertEquals("Correct entry", ShellProbe.sheetTitle(f.panel.shell));
        assertTrue(ShellProbe.sheetButtonTexts(f.panel.shell).contains("Edit value…"));
    }

    @Test public void eachRowActionKeepsItsOwnUndo() throws Exception
    {
        Fixture f = new Fixture();
        Transaction first = f.book("Dragon bones", 536, 1L, 100L);
        Transaction second = f.book("Dragon bones", 536, 2L, 200L);
        f.openLedger();
        f.run(f.row("Dragon bones"), "Ignore this item completely");
        f.confirm("Ignore");
        assertEquals("Dragon bones", f.config.ignoredItems());

        assertTrue("the bulk record undoes the two current receipts", f.engine.undoEdit());
        assertTrue(first.counts() && second.counts());
        assertEquals(500L, f.engine.metrics(NOW + 5_000L).net);
        Transaction stillIgnored = f.book("Dragon bones", 536, 1L, 100L);
        assertEquals("the persisted list still ignores new bookings after Undo",
            Correction.IGNORE, stillIgnored.fix());

        f.manager.setConfiguration(Settings.GROUP, "ignoredItems", "");
        Transaction booked = f.book("Dragon bones", 536, 1L, 100L);
        assertTrue(booked.counts());
    }

    @Test public void liveRecentKeepsItsExistingRowActionsAndOffersIgnore() throws Exception
    {
        Fixture f = new Fixture();
        f.book("Dragon bones", 536, 1L, 100L);
        f.book("Dragon bones", 536, 2L, 200L);
        f.refresh();
        Live.Recent recent = f.panel.snapshot.recent.stream()
            .filter(row -> "Dragon bones".equals(row.name)).findFirst().orElseThrow();
        List<String> labels = f.panel.live.rowOf(recent).menu.stream()
            .map(menu -> menu.label).collect(Collectors.toList());
        // Owner 2026-11-24: the gain also offers the GP-owned hide; the older entries stay.
        assertEquals(List.of("Open in Ledger", "Remove all 2 entries…", "Correct…",
            "Hide from Recent & HUD", "Ignore this item completely"), labels);
    }

    @Test public void liveRecentCorrectOpensTheCorrectionSheet() throws Exception
    {
        Fixture f = new Fixture();
        Transaction receipt = f.book("Dragon bones", 536, 1L, 100L);
        f.refresh();
        Live.Recent recent = f.recentOf(receipt);
        assertTrue("Recent row offers Correct: " + labels(f.panel.live.rowOf(recent)),
            labels(f.panel.live.rowOf(recent)).contains("Correct…"));
        f.runLive(recent, "Correct…");
        assertEquals("Correct entry", ShellProbe.sheetTitle(f.panel.shell));
        assertTrue(ShellProbe.sheetButtonTexts(f.panel.shell).contains("Edit value…"));
        onEdt(() -> { ShellProbe.pressSheet(f.panel.shell, "Edit value…"); return null; });
        assertEquals("Edit value", ShellProbe.sheetTitle(f.panel.shell));
    }

    /** Owner live 1.8.0: Live's Ignore is the Ledger action, confirmation and Settings write. */
    @Test public void liveRecentIgnoreUsesTheSameConfirmationAndSavedList() throws Exception
    {
        Fixture f = new Fixture();
        Transaction first = f.book("Dragon bones", 536, 1L, 100L);
        Transaction second = f.book("Dragon bones", 536, 2L, 200L);
        f.refresh();
        Live.Recent recent = f.panel.snapshot.recent.stream()
            .filter(row -> "Dragon bones".equals(row.name)).findFirst().orElseThrow();

        f.runLive(recent, "Ignore this item completely");
        assertTrue("the same confirmation as the Ledger row", f.panel.shell.sheet.isVisible());
        String question = f.question();
        assertTrue(question, question.contains("Ignore 2 entries and this item's future entries"));
        assertTrue(question, question.contains("−500"));
        assertEquals("asking changes nothing", 500L, f.engine.metrics(NOW + 5_000L).net);

        f.confirm("Ignore");
        assertEquals(Correction.IGNORE, first.fix());
        assertEquals(Correction.IGNORE, second.fix());
        assertEquals("the same post-success Settings write", "Dragon bones", f.config.ignoredItems());
        assertEquals(0L, f.engine.metrics(NOW + 5_000L).net);
    }

    /** Owner 2026-11-21: a dose row persists its family pattern, so later drinks match. */
    @Test public void liveIgnoreOnADoseRowPersistsTheFamilyPatternAndIgnoresALaterDrink() throws Exception
    {
        Fixture f = new Fixture();
        Transaction drink = f.engine.add(Tx.of(NOW + 1_000L, Kind.CONSUMPTION, Context.GENERIC,
            "Drank", true, List.of(new Flow(2434, "Prayer potion(4)", -1L, 1_000L, -1_000L),
                new Flow(139, "Prayer potion(3)", 1L, 750L, 750L))), false);
        drink.setAction(Verb.DRINK);
        f.refresh();
        Live.Recent recent = f.panel.snapshot.recent.stream()
            .filter(row -> "Prayer potion".equals(row.name)).findFirst().orElseThrow();
        assertTrue("the row is titled by its dose family", recent.dose);

        f.runLive(recent, "Ignore this supply completely");
        f.confirm("Ignore");
        assertEquals("Prayer potion*", f.config.ignoredItems());
        assertEquals(Correction.IGNORE, drink.fix());

        Transaction later = f.engine.add(Tx.of(NOW + 2_000L, Kind.CONSUMPTION, Context.GENERIC,
            "Drank", true, List.of(new Flow(2434, "Prayer potion(4)", -1L, 1_000L, -1_000L),
                new Flow(139, "Prayer potion(3)", 1L, 750L, 750L))), false);
        later.setAction(Verb.DRINK);
        assertEquals("a later drink is audited, never counted", Correction.IGNORE, later.fix());
        assertEquals(0L, f.engine.metrics(NOW + 5_000L).net);
    }

    /** Owner 2026-11-21: spells, fees and coins never get Ignore; charge rows now do. */
    @Test public void spellFeeAndCoinsRowsOfferNoIgnoreWhileChargesDo() throws Exception
    {
        Fixture f = new Fixture();
        Transaction cast = Tx.of(NOW + 1_000L, Kind.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(562, "Chaos rune", -4L, 100L, -400L),
                new Flow(560, "Death rune", -2L, 100L, -200L),
                new Flow(555, "Water rune", -4L, 4L, -16L)));
        cast.setAction(Verb.CAST);
        f.engine.add(cast, false);
        Transaction charge = new Transaction(NOW + 2_000L, Kind.CONSUMPTION, Context.GENERIC,
            GameData.msg("estimate") + "Trident of the Seas", "Vorkath", true,
            List.of(new Flow(560, "Death rune", -1L, 100L, -100L, Quote.GRAND_EXCHANGE)),
            Confidence.LIKELY, "Estimated", null);
        charge.setAction(Verb.CAST);
        f.engine.add(charge, false);
        Transaction fee = Tx.of(NOW + 3_000L, Kind.CONSUMPTION, Context.GENERIC,
            "Instance fee (bank)", true, List.of(new Flow(995, "Coins", -12_500L, 1L, -12_500L)));
        f.engine.add(fee, false);
        Transaction coins = Tx.of(NOW + 4_000L, Kind.GAIN, Context.GENERIC, "", true,
            List.of(new Flow(995, "Coins", 500L, 1L, 500L)));
        f.engine.add(coins, false);
        f.refresh();

        for (Transaction row : List.of(cast, fee, coins))
        {
            List<String> labels = f.labelsOf(row);
            assertFalse(row.id() + " offers no Ignore: " + labels,
                labels.stream().anyMatch(label -> label.startsWith("Ignore this")));
            assertTrue("Remove stays available on every receipt: " + labels,
                labels.stream().anyMatch(label -> label.startsWith("Remove")));
        }
        List<String> chargeLabels = f.labelsOf(charge);
        assertTrue("a charge row now offers Ignore: " + chargeLabels,
            chargeLabels.contains("Ignore this charge completely"));
        assertTrue("and Hide on Live: " + chargeLabels, chargeLabels.contains("Hide this charge"));
    }

    /** Owner live wording: Ignore names the kind of row it acts on, never a generic item. */
    @Test public void ignoreMenuNamesTheKindOfRowItActsOn() throws Exception
    {
        Fixture f = new Fixture();
        Transaction loot = f.book("Dragon bones", 536, 1L, 100L);
        Transaction supply = f.engine.add(Tx.of(NOW + 1_000L, Kind.CONSUMPTION,
            Context.GENERIC, "Drank", true, List.of(
                new Flow(2434, "Prayer potion(4)", -1L, 1_000L, -1_000L),
                new Flow(139, "Prayer potion(3)", 1L, 750L, 750L))), false);
        supply.setAction(Verb.DRINK);
        Transaction charge = f.engine.add(estimatedCharge(NOW + 2_000L, "Trident of the Seas",
            new Flow(560, "Death rune", -1L, 100L, -100L)), false);
        f.refresh();
        List<String> lootLabels = f.labelsOf(loot), supplyLabels = f.labelsOf(supply),
            chargeLabels = f.labelsOf(charge);

        assertTrue("a loot row stays an item: " + lootLabels,
            lootLabels.contains("Ignore this item completely"));
        assertTrue("a dose row is a supply: " + supplyLabels,
            supplyLabels.contains("Ignore this supply completely"));
        assertTrue("a charge row is a charge: " + chargeLabels,
            chargeLabels.contains("Ignore this charge completely"));

        f.openLedger();
        Meaning.Group dose = onEdt(() -> f.panel.ledger.data.cost.groups.stream()
            .filter(group -> group.table == Meaning.Table.COSTS_SUPPLIES && !group.charge)
            .findFirst().orElseThrow());
        Table.Row doseRow = onEdt(() -> f.panel.ledger.groupRow(dose, Kit.Tone.SUPPLY));
        assertTrue("the Ledger supply row says supply: " + labels(doseRow),
            labels(doseRow).contains("Ignore this supply completely"));
    }

    /** Owner 2026-11-21: charge rows now offer Ignore (weapon) and, on Live, Hide. */
    @Test public void measuredAndEstimatedChargeRowsOfferIgnoreAndHide() throws Exception
    {
        Fixture f = new Fixture();
        Transaction measured = f.engine.add(measuredCharge(NOW + 1_000L, "Toxic blowpipe",
            new Flow(560, "Death rune", -2L, 100L, -200L)), false);
        Transaction estimated = f.engine.add(estimatedCharge(NOW + 2_000L, "Trident of the Seas",
            new Flow(560, "Death rune", -1L, 100L, -100L)), false);
        f.refresh();

        for (Transaction row : List.of(measured, estimated))
        {
            List<String> labels = f.labelsOf(row);
            assertTrue(row.id() + " offers Ignore: " + labels,
                labels.contains("Ignore this charge completely"));
            assertTrue(row.id() + " offers Hide: " + labels, labels.contains("Hide this charge"));
        }

        f.openLedger();
        boolean sawCharge = false;
        for (Meaning.Group group : onEdt(() -> f.panel.ledger.data.cost.groups))
        {
            if (!group.charge) continue;
            sawCharge = true;
            Table.Row row = onEdt(() -> f.panel.ledger.groupRow(group, Kit.Tone.SUPPLY));
            List<String> labels = row.menu.stream().map(menu -> menu.label).collect(Collectors.toList());
            assertTrue("Ledger keeps Remove: " + labels,
                labels.stream().anyMatch(label -> label.startsWith("Remove")));
            assertTrue("Ledger offers Ignore: " + labels,
                labels.contains("Ignore this charge completely"));
            assertFalse("Hide stays Live-only: " + labels, labels.contains("Hide this charge"));
        }
        assertTrue("the Ledger lists the charge groups", sawCharge);
    }

    /** Owner 2026-11-21: Ignore on a measured charge persists the weapon and matches later charges. */
    @Test public void ignoreOnAMeasuredChargeRowPersistsTheWeaponAndIgnoresFutureCharges() throws Exception
    {
        Fixture f = new Fixture();
        Transaction measured = f.engine.add(measuredCharge(NOW + 1_000L, "Toxic blowpipe",
            new Flow(560, "Death rune", -2L, 100L, -200L)), false);
        f.refresh();
        Live.Recent row = f.recentOf(measured);
        assertEquals("Toxic blowpipe", row.target);

        f.runLive(row, "Ignore this charge completely");
        String question = f.question();
        assertTrue(question, question.contains("Toxic blowpipe"));
        f.confirm("Ignore");
        assertEquals("Toxic blowpipe", f.config.ignoredItems());
        assertEquals(Correction.IGNORE, measured.fix());
        assertEquals(0L, f.engine.metrics(NOW + 5_000L).net);

        Transaction later = f.engine.add(measuredCharge(NOW + 2_000L, "Toxic blowpipe",
            new Flow(560, "Death rune", -2L, 100L, -200L)), false);
        assertEquals("the weapon's later charge is audited", Correction.IGNORE, later.fix());
        assertEquals("the audit names the Settings rule", "Ignored item",
            f.engine.session().latestCorrection().reason());
        Transaction other = f.engine.add(measuredCharge(NOW + 3_000L, "Scythe of vitur",
            new Flow(560, "Death rune", -2L, 100L, -200L)), false);
        assertEquals("a different weapon still books", Correction.AUTO, other.fix());
        assertEquals(-200L, f.engine.metrics(NOW + 5_000L).net);

        f.manager.setConfiguration(Settings.GROUP, "ignoredItems", "");
        Transaction restored = f.engine.add(measuredCharge(NOW + 4_000L, "Toxic blowpipe",
            new Flow(560, "Death rune", -2L, 100L, -200L)), false);
        assertEquals("removing the weapon restores booking", Correction.AUTO, restored.fix());
    }

    /** Owner 2026-11-21: the weapon match corrects the whole multi-flow charge receipt. */
    @Test public void aMultiFlowMeasuredChargeIsIgnoredAsOneReceipt() throws Exception
    {
        Fixture f = new Fixture();
        f.manager.setConfiguration(Settings.GROUP, "ignoredItems", "Toxic blowpipe");
        Transaction charge = f.engine.add(measuredCharge(NOW + 1_000L, "Toxic blowpipe",
            new Flow(560, "Death rune", -2L, 100L, -200L),
            new Flow(562, "Chaos rune", -4L, 50L, -200L)), false);
        assertEquals(2, charge.flows().size());
        assertEquals(Correction.IGNORE, charge.fix());
        assertFalse(charge.counts());
        assertEquals(0L, f.engine.metrics(NOW + 5_000L).net);
    }

    /** Owner 2026-11-21: Hidden charges skips Recent only; the Live Costs view keeps the receipt. */
    @Test public void hiddenChargeLeavesTheLiveCostCategoryVisible() throws Exception
    {
        Fixture f = new Fixture();
        Transaction charge = f.engine.add(estimatedCharge(NOW + 1_000L, "Trident of the Seas",
            new Flow(560, "Death rune", -1L, 100L, -100L)), false);
        f.refresh();
        long net = f.engine.metrics(NOW + 5_000L).net;
        int ledgerCosts = ledgerCostGroups(f);

        f.manager.setConfiguration(Settings.GROUP, "hiddenCharges", "Trident of the Seas");
        f.refresh();
        assertFalse("Recent hides the charge", f.hasRecent(charge));

        onEdt(() ->
        {
            f.panel.live.actions.openCategory(Meaning.Table.COSTS_SUPPLIES);
            f.panel.refreshNow();
            return null;
        });
        LedgerPage category = onEdt(() -> LiveCategoryLayoutTest.focused(f.panel));
        assertNotNull(category.data);
        assertTrue("the Live Costs view still lists the charge",
            category.data.cost.groups.stream().anyMatch(group -> group.charge
                && "Trident of the Seas".equals(group.uses.isEmpty() ? group.name : group.uses)));
        assertEquals("Recent hiding changes no money", net, f.engine.metrics(NOW + 5_000L).net);
        assertEquals(ledgerCosts, category.data.cost.groups.size());
    }

    /** Owner 2026-11-21: Hidden charges and Ignored items share the wildcard/case matcher. */
    @Test public void hiddenChargeWildcardAndLowercaseIgnoreUseTheSharedRules() throws Exception
    {
        Fixture f = new Fixture();
        Transaction trident = f.engine.add(estimatedCharge(NOW + 1_000L, "Trident of the Seas",
            new Flow(560, "Death rune", -1L, 100L, -100L)), false);
        f.refresh();
        f.manager.setConfiguration(Settings.GROUP, "hiddenCharges", "Trident*");
        f.refresh();
        assertFalse("a wildcard hides the weapon", f.hasRecent(trident));

        f.manager.setConfiguration(Settings.GROUP, "hiddenCharges", "");
        f.manager.setConfiguration(Settings.GROUP, "ignoredItems", "trident of the seas");
        Transaction later = f.engine.add(estimatedCharge(NOW + 2_000L, "Trident of the Seas",
            new Flow(560, "Death rune", -1L, 100L, -100L)), false);
        assertEquals("the shared rule matcher is case-insensitive", Correction.IGNORE, later.fix());
    }

    /** Owner 2026-11-21: an estimated cast row uses the weapon in its note for the same match. */
    @Test public void ignoreOnAnEstimatedCastRowUsesTheWeapon() throws Exception
    {
        Fixture f = new Fixture();
        Transaction estimate = f.engine.add(estimatedCharge(NOW + 1_000L, "Trident of the Seas",
            new Flow(560, "Death rune", -1L, 100L, -100L)), false);
        f.refresh();
        Live.Recent row = f.recentOf(estimate);
        assertEquals("Trident of the Seas", row.target);
        f.runLive(row, "Ignore this charge completely");
        String question = f.question();
        assertTrue(question, question.contains("Trident of the Seas"));
        f.confirm("Ignore");
        assertEquals("Trident of the Seas", f.config.ignoredItems());

        Transaction later = f.engine.add(estimatedCharge(NOW + 2_000L, "Trident of the Seas",
            new Flow(560, "Death rune", -1L, 100L, -100L)), false);
        assertEquals(Correction.IGNORE, later.fix());
        Transaction other = f.engine.add(estimatedCharge(NOW + 3_000L, "Sanguinesti staff",
            new Flow(560, "Death rune", -1L, 100L, -100L)), false);
        assertEquals("a different weapon still books", Correction.AUTO, other.fix());
    }

    /** Owner 2026-11-21: Hide this charge is presentation-only and skips both charge shapes. */
    @Test public void hideThisChargeWritesTheSettingsListAndSkipsBothChargeShapes() throws Exception
    {
        Fixture f = new Fixture();
        Transaction visible = f.engine.add(measuredCharge(NOW + 1_000L, "Scythe of vitur",
            new Flow(560, "Death rune", -2L, 100L, -200L)), false);
        Transaction measured = f.engine.add(measuredCharge(NOW + 2_000L, "Toxic blowpipe",
            new Flow(560, "Death rune", -1L, 100L, -100L)), false);
        Transaction estimated = f.engine.add(estimatedCharge(NOW + 3_000L, "Trident of the Seas",
            new Flow(560, "Death rune", -1L, 100L, -100L)), false);
        f.refresh();
        int ledgerCosts = ledgerCostGroups(f);
        long net = f.engine.metrics(NOW + 5_000L).net;

        f.runLive(f.recentOf(measured), "Hide this charge");
        f.refresh();
        assertEquals("Toxic blowpipe", f.config.hiddenCharges());
        assertFalse("a resource-shaped charge hides", f.hasRecent(measured));
        assertTrue("a different weapon stays", f.hasRecent(estimated));
        assertTrue(f.hasRecent(visible));
        assertEquals(net, f.engine.metrics(NOW + 5_000L).net);
        assertEquals("the Ledger keeps every receipt", ledgerCosts, ledgerCostGroups(f));

        f.runLive(f.recentOf(estimated), "Hide this charge");
        f.refresh();
        assertEquals("Toxic blowpipe,Trident of the Seas", f.config.hiddenCharges());
        assertFalse("a cast-shaped charge hides too", f.hasRecent(estimated));

        // The hidden rows must not consume the row limit: one visible row still fits under 1.
        f.manager.setConfiguration(Settings.GROUP, "recentRows", "1");
        f.refresh();
        assertTrue("a skipped charge does not spend the limit", f.hasRecent(visible));

        f.manager.setConfiguration(Settings.GROUP, "hiddenCharges", "");
        f.manager.setConfiguration(Settings.GROUP, "recentRows", "15");
        f.refresh();
        assertTrue(f.hasRecent(measured));
        assertTrue(f.hasRecent(estimated));
    }

    /**
     * Owner 2026-11-21: a hand-edited Coins entry can never auto-ignore a coins-only fee; ordinary
     * item entries still ignore and a mixed receipt still books.
     */
    @Test public void ignoredCoinsEntryCannotAutoIgnoreACoinsOnlyFee() throws Exception
    {
        Fixture f = new Fixture();
        f.manager.setConfiguration(Settings.GROUP, "ignoredItems", "Coins");
        Transaction fee = f.engine.add(Tx.of(NOW + 1_000L, Kind.CONSUMPTION, Context.GENERIC,
            "Instance fee (bank)", true, List.of(new Flow(995, "Coins", -12_500L, 1L, -12_500L))), false);
        assertEquals("a Coins entry cannot hide a fee", Correction.AUTO, fee.fix());
        assertTrue(fee.counts());
        assertEquals(-12_500L, f.engine.metrics(NOW + 5_000L).net);

        f.manager.setConfiguration(Settings.GROUP, "ignoredItems", "Dragon bones");
        Transaction bones = f.book("Dragon bones", 536, 1L, 100L);
        assertEquals(Correction.IGNORE, bones.fix());

        Transaction mixed = f.engine.add(Tx.of(NOW + 2_000L, Kind.GAIN, Context.GENERIC, "", true,
            List.of(new Flow(536, "Dragon bones", 1L, 100L, 100L),
                new Flow(995, "Coins", 50L, 1L, 50L))), false);
        assertEquals("a mixed receipt still books normally", Correction.AUTO, mixed.fix());
    }

    /** Owner 2026-11-21: a refusal after the preview is not a stale-preview complaint. */
    @Test public void aNonStaleRefusalSaysNothingChanged() throws Exception
    {
        Fixture f = new Fixture();
        Transaction first = f.book("Dragon bones", 536, 1L, 100L);
        Transaction second = f.book("Dragon bones", 536, 1L, 100L);
        assertTrue(f.engine.correctEntries(List.of(first.id()), Correction.IGNORE));

        onEdt(() ->
        {
            f.panel.ignore("Dragon bones", "Dragon bones", Set.of(first.id(), second.id())).run();
            return null;
        });
        f.confirm("Ignore");
        String notice = ShellProbe.noticeText(f.panel.shell);
        assertTrue("refused: " + notice, notice.contains("refused"));
        assertFalse("not stale: " + notice, notice.contains("Entries changed"));
    }

    private static Transaction measuredCharge(long at, String weapon, Flow... flows)
    {
        Transaction transaction = new Transaction(at, Kind.CONSUMPTION, Context.GENERIC,
            GameData.msg("measured") + weapon, "Vorkath", true, List.of(flows),
            Confidence.CONFIRMED, "Measured Check difference for " + weapon + ".", null);
        transaction.setAction(Verb.CAST);
        return transaction;
    }

    private static Transaction estimatedCharge(long at, String weapon, Flow... flows)
    {
        Transaction transaction = new Transaction(at, Kind.CONSUMPTION, Context.GENERIC,
            GameData.msg("estimate") + weapon, "Vorkath", true, List.of(flows),
            Confidence.LIKELY, "Estimated", null);
        transaction.setAction(Verb.CAST);
        return transaction;
    }

    private static int ledgerCostGroups(Fixture fixture)
    {
        return Ledger.capture(fixture.engine, NOW + 5_000L, Ledger.Entry.current()).cost.groups.size();
    }

    private static List<String> labels(Table.Row row)
    {
        return row.menu.stream().map(menu -> menu.label).collect(Collectors.toList());
    }

    private static String text(Container root)
    {
        StringBuilder all = new StringBuilder();
        for (Component child : root.getComponents())
        {
            if (child instanceof javax.swing.JLabel) all.append(((javax.swing.JLabel) child).getText()).append(' ');
            if (child instanceof javax.swing.text.JTextComponent)
                all.append(((javax.swing.text.JTextComponent) child).getText()).append(' ');
            if (child instanceof Container) all.append(text((Container) child));
        }
        return all.toString();
    }

    private static JButton button(Container root, String text)
    {
        for (Component child : root.getComponents())
        {
            if (child instanceof JButton && text.equals(((JButton) child).getText())) return (JButton) child;
            if (child instanceof Container)
            {
                JButton found = button((Container) child, text);
                if (found != null) return found;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static <T> T onEdt(Callable<T> work) throws Exception
    {
        Object[] value = new Object[1];
        Exception[] failure = new Exception[1];
        SwingUtilities.invokeAndWait(() ->
        {
            try { value[0] = work.call(); } catch (Exception ex) { failure[0] = ex; }
        });
        if (failure[0] != null) throw failure[0];
        return (T) value[0];
    }

    /** A real proxy config, the panel's controller actions, and a filter writing the real keys. */
    private static final class Fixture
    {
        final ConfigManager manager = IsolatedConfigManager.create(null);
        final Settings config = manager.getConfig(Settings.class);
        final Engine engine = new Engine(deltas -> List.of(), new TransactionClassifier(), config);
        final Sidebar panel;

        Fixture() throws Exception
        {
            JsonCodec.bind(new com.google.gson.Gson());
            engine.startCustom("Remove rows", NOW);
            panel = onEdt(() -> new Sidebar(engine, config, null, null, null));
            panel.bindFilter(new RecentFilter()
            {
                public boolean isFlowIncluded(Flow flow) { return true; }
                public int recentRows() { return config.recentRows(); }
                public String version() { return config.hiddenCharges(); }
                public String hiddenCharges() { return config.hiddenCharges(); }
                public void hideCharge(String weapon)
                {
                    List<String> names = new ArrayList<>(Text.fromCSV(config.hiddenCharges()));
                    if (!names.contains(weapon)) names.add(weapon);
                    manager.setConfiguration(Settings.GROUP, "hiddenCharges", Text.toCSV(names));
                }
                public void ignoreItem(String name)
                {
                    List<String> names = new ArrayList<>(Text.fromCSV(config.ignoredItems()));
                    if (!names.contains(name)) names.add(name);
                    manager.setConfiguration(Settings.GROUP, "ignoredItems", Text.toCSV(names));
                }
            });
        }

        Transaction book(String name, int item, long quantity, long unitPrice)
        {
            return engine.add(Tx.of(NOW + 1_000L, Kind.GAIN, Context.GENERIC, "", true,
                List.of(new Flow(item, name, quantity, unitPrice, quantity * unitPrice))), false);
        }

        void openLedger() throws Exception
        {
            onEdt(() ->
            {
                panel.openEntry(Ledger.Entry.current());
                panel.refreshNow();
                return null;
            });
        }

        void refresh() throws Exception
        {
            onEdt(() -> { panel.refresh(); panel.refreshNow(); return null; });
        }

        Table.Row row(String name) throws Exception
        {
            return onEdt(() ->
            {
                Meaning.Group group = panel.ledger.data.income.groups.stream()
                    .filter(candidate -> name.equals(candidate.name)).findFirst().orElseThrow();
                return panel.ledger.groupRow(group, Kit.Tone.GAIN);
            });
        }

        void run(Table.Row row, String label) throws Exception
        {
            onEdt(() ->
            {
                row.menu.stream().filter(menu -> label.equals(menu.label)).findFirst().orElseThrow().action.run();
                return null;
            });
        }

        void runLive(Live.Recent recent, String label) throws Exception
        {
            onEdt(() ->
            {
                panel.live.rowOf(recent).menu.stream().filter(menu -> label.equals(menu.label))
                    .findFirst().orElseThrow(() -> new AssertionError("Missing " + label)).action.run();
                return null;
            });
        }

        List<String> labelsOf(Transaction row) throws Exception
        {
            return onEdt(() ->
            {
                Live.Recent recent = panel.snapshot.recent.stream()
                    .filter(candidate -> row.id().equals(candidate.receiptId)).findFirst().orElseThrow();
                return panel.live.rowOf(recent).menu.stream().map(menu -> menu.label)
                    .collect(Collectors.toList());
            });
        }

        Live.Recent recentOf(Transaction row) throws Exception
        {
            return onEdt(() ->
            {
                var rows = panel.snapshot.recent;
                return rows.stream()
                    .filter(candidate -> row.id().equals(candidate.receiptId)).findFirst()
                    .orElseThrow(() -> new AssertionError("no row for " + row.id() + " in "
                        + rows.stream().map(candidate -> candidate.receiptId + ":" + candidate.name
                            + ":" + candidate.target).collect(Collectors.toList())));
            });
        }

        boolean hasRecent(Transaction row) throws Exception
        {
            return onEdt(() -> panel.snapshot.recent.stream()
                .anyMatch(candidate -> row.id().equals(candidate.receiptId)));
        }

        String question() throws Exception
        {
            return onEdt(() -> text(panel.shell.sheet));
        }

        void confirm(String action) throws Exception
        {
            onEdt(() ->
            {
                JButton button = button(panel.shell.sheet, action);
                assertNotNull("Missing " + action + " control", button);
                button.doClick();
                panel.refreshNow();
                return null;
            });
        }
    }
}
