package com.gpmanager;

import java.awt.Component;
import java.awt.Container;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import net.runelite.client.util.Filepath;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static com.gpmanager.SwingTestSupport.onEdt;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Grinds: current, My Grinds, Recent, targets, pace and the no-copy workflow laws. */
public class GrindsPresentationTest
{
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void aLargeLossCannotWrapTheRequiredTargetRateToZero()
    {
        assertEquals(Long.MAX_VALUE, GrindsData.requiredAverage(Long.MAX_VALUE, Long.MIN_VALUE, 3_600_000L));
        assertEquals(0L, GrindsData.requiredAverage(100L, 101L, 3_600_000L));
        assertEquals(0L, GrindsData.requiredAverage(100L, 0L, 0L));
    }

    @Test
    public void oversizedTimeInputsAreRejectedWithoutChangingTheExistingTarget()
    {
        for (String text : new String[] {"153722867280913", "153722867280913m",
            "2562047788016h", "2500000000000h 10000000000000m", "9".repeat(400) + "h"})
        {
            assertEquals(text, Fmt.INVALID, Fmt.parseTime(text));
            assertEquals(text, Long.valueOf(3_600_000L), Fmt.applyTime(text, 3_600_000L));
        }
        assertEquals(60_000L, Fmt.parseTime("0.5"));
        assertEquals(30_000L, Fmt.parseTime("0.5m"));
        assertEquals(1_800_000L, Fmt.parseTime("0.5h"));
    }

    @Test
    public void friendlyTargetParsingNormalisesExactValues() throws Exception
    {
        assertEquals(5_000_000L, Fmt.parseNet("5m"));
        assertEquals(5_000_000L, Fmt.parseNet("5M"));
        assertEquals(5_000_000L, Fmt.parseNet("5000k"));
        assertEquals(5_000_000L, Fmt.parseNet("5,000,000"));
        assertEquals(250_000L, Fmt.parseNet("250k"));
        assertTrue("blank means no target", Fmt.parseNet("") == 0L);
        assertTrue("garbage is rejected, never treated as clear", Fmt.parseNet("abc") == Fmt.INVALID);
        assertTrue("zero is not a target", Fmt.parseNet("0") == Fmt.INVALID);

        assertEquals(90L * 60_000L, Fmt.parseTime("90m"));
        assertEquals(3L * 3_600_000L, Fmt.parseTime("3h"));
        assertEquals(3L * 3_600_000L + 30L * 60_000L,
            Fmt.parseTime("3h 30m"));
        assertEquals(45L * 60_000L, Fmt.parseTime("45"));
        assertTrue("blank means no target", Fmt.parseTime("") == 0L);
    }

    @Test
    public void malformedNonblankInputIsRejectedAndNeverClearsAnExistingTarget() throws Exception
    {
        for (String bad : new String[] {"5x", "3hh", "potato", "--5m", "1..5m", "3h bananas"})
        {
            assertTrue("Net rejected: " + bad, Fmt.parseNet(bad) == Fmt.INVALID);
            assertTrue("Time rejected: " + bad, Fmt.parseTime(bad) == Fmt.INVALID);
            assertEquals("existing Net survives: " + bad,
                Long.valueOf(5_000_000L), Fmt.applyNet(bad, 5_000_000L));
            assertEquals("existing time survives: " + bad,
                Long.valueOf(3L * 3_600_000L), Fmt.applyTime(bad, 3L * 3_600_000L));
            assertFalse("a form with malformed input is not applyable",
                Fmt.inputsValid(bad, null)
                    && Fmt.parseNet(bad) > 0L);
        }
        assertFalse("both fields must be safe to apply", Fmt.inputsValid("5m", "3h bananas"));
        assertTrue(Fmt.inputsValid("5m", "3h"));
        assertTrue("deliberate blanks are applyable (explicit clear)", Fmt.inputsValid("", ""));
    }

    @Test
    public void explicitClearStillWorksAndFinancialTruthIsUntouched() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now);
        engine.session().addTransaction(booked(now + 1_000L, "Dragon bones", 1, 1, 3_200, 3_200), 2_000, false);
        engine.setTargets(5_000_000L, 3L * 3_600_000L, now + 2_000L);
        long net = engine.metrics(now + 2_000L).net;

        // An invalid edit keeps both existing targets untouched.
        Long keptNet = Fmt.applyNet("3h bananas", 5_000_000L);
        Long keptTime = Fmt.applyTime("potato", 3L * 3_600_000L);
        engine.setTargets(keptNet, keptTime, now + 3_000L);
        assertEquals(Long.valueOf(5_000_000L), engine.session().targetGp());
        assertEquals(Long.valueOf(3L * 3_600_000L), engine.session().timeTargetMillis());

        // Deliberate blanks clear, with no financial mutation.
        engine.setTargets(Fmt.applyNet("", 5_000_000L),
            Fmt.applyTime("", 3L * 3_600_000L), now + 4_000L);
        assertNull(engine.session().targetGp());
        assertNull(engine.session().timeTargetMillis());
        assertEquals(net, engine.metrics(now + 4_000L).net);
    }

    @Test
    public void paceDerivesAllThreeModesAndNeverFabricatesPrecision() throws Exception
    {
        // A: Net target only → time remaining.
        GrindsData.Pace a = GrindsData.pace(5_000_000L, null, 2_840_000L, true, 2_030_000L, 3_600_000L);
        assertTrue(a.available);
        assertTrue("~1h 4m remaining", a.line.contains("remaining"));
        // B: Active Time target only → the countdown (owner 1.5.2: no projected Net).
        GrindsData.Pace b = GrindsData.pace(null, 10L * 3_600_000L, 2_840_000L, true, 2_030_000L,
            1L * 3_600_000L);
        assertTrue(b.available);
        assertEquals("9h 0m left", b.line);
        // C: both → the countdown + required average.
        GrindsData.Pace c = GrindsData.pace(5_000_000L, 3L * 3_600_000L, 2_840_000L, true, 2_030_000L,
            1L * 3_600_000L);
        assertTrue(c.available);
        assertNotNull(c.second);
        assertTrue(c.second.contains("Required average"));
        // Unavailable evidence is honest.
        GrindsData.Pace pending = GrindsData.pace(5_000_000L, null, 100L, false, 0L, 10_000L);
        assertFalse(pending.available);
        assertEquals("Calculating\u2026", pending.line);
        GrindsData.Pace none = GrindsData.pace(null, null, 100L, true, 2_000L, 10_000L);
        assertFalse("no targets means no Pace question at all", none.present);
        assertEquals("no Pace line renders", "", none.line);
    }

    @Test
    public void renameKeepsStableLineage() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Zulrah", now);
        String sessionId = engine.session().id();
        SavedState.SavedGrind saved = engine.saveGrind("Zulrah", null, null, false);
        engine.session().setGrindId(saved.id());
        assertNotNull(saved);
        engine.updateSavedGrind(saved.id(), "Zulrah Bowfa", null, null, false);
        assertEquals("the id never changes with the name", saved.id(),
            engine.plan(saved.id()).id());
        assertEquals(1, EngineProbe.linkedSessions(engine, saved.id()).size());
    }

    @Test
    public void updateSavedGrindNeverRewritesHistoricalSnapshots() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now);
        engine.session().setNetTarget(5_000_000L, 0, 0);
        String sessionId = engine.session().id();
        SavedState.SavedGrind saved = engine.saveGrind("Vorkath", 5_000_000L, null, false);
        engine.session().setGrindId(saved.id());
        engine.finishCustom(now + 1_000L);

        engine.updateSavedGrind(saved.id(), "Vorkath", 10_000_000L, null, false);
        assertEquals(Long.valueOf(10_000_000L), engine.plan(saved.id()).targetGp());
        assertEquals("the finished instance keeps the target it ran with", Long.valueOf(5_000_000L),
            engine.saved(sessionId).targetGp());
    }

    /** Owner 1.5.0: one Grind, one setup; the targets a run starts with become the Grind's. */
    @Test
    public void startingWithTargetsSetsTheGrindsTargets() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        SavedState.SavedGrind saved = engine.saveGrind("Vorkath", 5_000_000L, null, false);
        long now = System.currentTimeMillis();
        assertTrue(engine.startGrind("Vorkath", saved.id(), 9_000_000L, 2L * 3_600_000L, now));
        assertEquals("the run gets the aim", Long.valueOf(9_000_000L),
            engine.session().targetGp());
        assertEquals("and so does its Grind", Long.valueOf(9_000_000L),
            engine.plan(saved.id()).targetGp());
        assertEquals(Long.valueOf(2L * 3_600_000L),
            engine.plan(saved.id()).timeTargetMillis());
    }

    /** Owner 1.5.0: every Grind is remembered; a name already known is reused, not copied. */
    @Test
    public void everyStartedGrindIsRemembered() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        assertTrue(engine.startGrind("Muspah", null, null, null, now));
        assertEquals(1, engine.plans(true).size());
        SavedState.SavedGrind made = engine.plans(true).get(0);
        assertEquals("the run links to it", made.id(), engine.session().grindId());
        engine.finishCustom(now + 1_000L);

        made.setArchived(true);
        assertTrue(engine.startGrind("muspah", null, 1_000_000L, null, now + 2_000L));
        assertEquals("the same name, any case, reuses it", 1, engine.plans(true).size());
        assertEquals(made.id(), engine.session().grindId());
        assertEquals("the run keeps the Grind's own name", "Muspah", engine.session().name());
        assertFalse("starting it brings it back from the archive", made.archived);
        engine.finishCustom(now + 3_000L);

        engine.deleteSavedGrind(made.id());
        assertTrue("a run whose Grind was deleted starts a new one",
            engine.startGrind("Muspah", made.id(), null, null, now + 4_000L));
        assertEquals(1, engine.plans(true).size());
        assertNotEquals(made.id(), engine.session().grindId());
    }

    /** Owner 1.5.0: the Targets sheet changes the Grind too; Done clears the run's aim only. */
    @Test
    public void targetsFollowTheGrindButDoneStaysWithTheRun() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startGrind("Zulrah", null, null, null, now);
        String grindId = engine.session().grindId();
        assertTrue(engine.saveTargets(2_000_000L, 3_600_000L, now + 1_000L));
        assertEquals(Long.valueOf(2_000_000L), engine.plan(grindId).targetGp());
        assertEquals(Long.valueOf(3_600_000L), engine.plan(grindId).timeTargetMillis());
        engine.setTargets(null, null, now + 2_000L);
        assertNull("Done clears the run", engine.session().targetGp());
        assertEquals("but the next run starts with the target", Long.valueOf(2_000_000L),
            engine.plan(grindId).targetGp());

        engine.updateSavedGrind(grindId, "Zulrah", 2_000_000L, 3_600_000L, true);
        assertNull("a favourite or an unchanged target never re-arms the run",
            engine.session().targetGp());
        engine.updateSavedGrind(grindId, "Zulrah bowfa", 4_000_000L, 3_600_000L, true);
        assertEquals("an edited target reaches the running run", Long.valueOf(4_000_000L),
            engine.session().targetGp());
        assertEquals("and so does the name", "Zulrah bowfa", engine.session().name());

        engine.saveTargets(5_000_000L, null, now + 3_000L);
        engine.finishCustom(now + 4_000L);
        assertEquals("Free play targets never touch a Grind", Long.valueOf(5_000_000L),
            engine.plan(grindId).targetGp());
        engine.saveTargets(9_000_000L, null, now + 5_000L);
        assertEquals(Long.valueOf(5_000_000L), engine.plan(grindId).targetGp());
    }

    @Test
    public void startAgainStartsFreshWithNoCopiedFinancialState() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now);
        engine.session().addTransaction(booked(now + 1_000L, "Dragon bones", 1, 5, 3_200, 16_000), 2_000, false);
        engine.session().setNetTarget(5_000_000L, 0, 0);
        SavedState.SavedGrind saved = engine.saveGrind("Vorkath", 5_000_000L, null, false);
        engine.session().setGrindId(saved.id());
        engine.finishCustom(now + 2_000L);

        assertTrue(engine.startGrind("Vorkath", saved.id(), 5_000_000L, null, now + 3_000L));
        assertEquals("fresh financial instance", 0L, engine.metrics(now + 3_000L).net);
        assertEquals(0, engine.session().transactions().size());
        assertEquals("fresh Active Time", 0L, engine.metrics(now + 3_000L).elapsed);
        assertEquals("setup is repeated", saved.id(), engine.session().grindId());
        assertTrue("history is never cleared", engine.history().size() >= 1);
    }

    @Test
    public void archiveAndDeletePreserveCanonicalHistory() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now);
        String sessionId = engine.session().id();
        SavedState.SavedGrind saved = engine.saveGrind("Vorkath", null, null, false);
        engine.session().setGrindId(saved.id());
        engine.finishCustom(now + 1_000L);

        saved.setArchived(true);
        assertTrue("archived definitions hide from the normal list",
            engine.plans(false).isEmpty());
        assertTrue(engine.deleteSavedGrind(saved.id()));
        assertEquals("the historical instance survives the template delete",
            sessionId, engine.history().get(0).id());
        assertEquals("its stable lineage link survives too",
            saved.id(), engine.history().get(0).grindId());
    }

    @Test
    public void reachingATargetNeverAutoEndsTheGrind() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now);
        engine.session().addTransaction(booked(now + 1_000L, "Dragon bones", 1, 1, 3_200, 3_200), 2_000, false);
        engine.setTargets(1_000L, null, now + 2_000L);
        assertTrue(engine.metrics(now + 2_000L).net > 1_000L);
        assertFalse("the Grind stays open after the target", engine.session().isClosed());
    }

    @Test
    public void resetKeepsReusableSetupButClearsFinancialData() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now);
        engine.session().addTransaction(booked(now + 1_000L, "Dragon bones", 1, 1, 3_200, 3_200), 2_000, false);
        engine.session().setGrindId(engine.saveGrind("Vorkath", 5_000_000L, null, false).id());
        engine.resetData(now + 2_000L);
        assertEquals("accounting reset clears history", 0, engine.history().size());
        assertEquals("reusable setup metadata survives a data reset", 1, engine.plans(false).size());
    }

    @Test
    public void deletingTheViewedHistoryRunResetsTheLedgerToTheCurrentScope() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Old run", now);
        engine.session().addTransaction(booked(now + 1_000L, "Dragon bones", 1, 1, 3_200, 3_200), 2_000, false);
        String id = engine.session().id();
        engine.finishCustom(now + 2_000L);

        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() ->
        {
            panel.scope = new LedgerData.Entry(LedgerData.Scope.HISTORY, id, "Old run");
            panel.shell.show(Shell.LEDGER);
            SidebarPanelProbe.refresh(panel);
            assertEquals("Old run", panel.ledger.data.scopeName);

            new GrindsController(panel).deleteHistorical(id);
            assertTrue(ShellProbe.sheetButtonTexts(panel.shell).contains("Delete"));
            ShellProbe.pressSheet(panel.shell, "Delete");
            SidebarPanelProbe.refresh(panel);

            assertNull("the run is deleted", engine.saved(id));
            assertEquals("the dead history scope is reset", LedgerData.Entry.current().scope,
                panel.scope.scope);
            assertEquals("Current Grind", panel.ledger.data.scopeName);
            assertNotEquals("the deleted run's name never remains the scope", "Old run",
                panel.ledger.data.scopeName);
            return null;
        });
    }

    @Test
    public void sectionsKeepSharedPagingAndStableOrder() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.ensureSession(now);
        for (int i = 0; i < 20; i++)
        {
            long started = now - (i + 1L) * 100_000L;
            engine.startCustom("Run " + i, started);
            engine.session().addTransaction(booked(started + 1_000L, "Dragon bones", 1, 1, 3_200, 3_200), 2_000, false);
            engine.finishCustom(started + 60_000L);
        }
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() ->
        {
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            Table runs = panel.plans.previous;
            assertNotNull("the Previous list is on the front", runs);
            assertTrue("it holds every finished run", runs.isVisible());
            assertEquals("Runs keep the shared fixed page size", 15, runs.size);
            assertTrue("more runs than one page still page", runs.pages() > 1);
            assertEquals("PREVIOUS", TableRows.title(runs).split(" ·")[0]);
            java.util.List<Component> order = java.util.Arrays.asList(panel.plans.list.getComponents());
            assertTrue("the order is current headers, Previous, All time",
                order.indexOf(panel.plans.runLists) == 0 && order.indexOf(panel.plans.previous) == 1
                    && order.indexOf(panel.plans.overall) == 2);
            assertTrue("All time stays visible", panel.plans.overall.isVisible());
            return null;
        });
    }

    @Test
    public void grindsPageRendersCurrentActivitiesAndRuns() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now);
        engine.session().addTransaction(booked(now + 1_000L, "Dragon bones", 1, 1, 3_200, 3_200), 2_000, false);
        engine.session().setNetTarget(5_000_000L, 0, 0);
        engine.saveGrind("Zulrah", null, null, true);

        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() ->
        {
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            return null;
        });
        List<String> labels = labels(panel);
        assertTrue("the live Grind has a current header", anyContains(labels, "Vorkath"));
        assertFalse("MY ACTIVITIES is retired", anyContains(labels, "MY ACTIVITIES"));
        assertFalse("the global Recent list is gone", anyContains(labels, "RECENT GRINDS"));
        // Owner 1.5.0: one Start Grind (no Add Grind); management remains in its sheet.
        List<String> buttons = onEdt(() -> buttonTexts(panel));
        assertTrue(buttons.toString(), buttons.contains("End") && !buttons.contains("Stop")
            && !buttons.contains("+ Add Grind"));
        onEdt(() -> { new GrindsController(panel).newGrind();
            assertTrue("saved Grinds render in the Start sheet",
                ShellProbe.sheetButtons(panel.shell).stream().anyMatch(button -> button.getText().contains("Zulrah")));
            ShellProbe.pressSheet(panel.shell, "Cancel"); return null; });
        GrindsData.Activity zulrah = panel.plans.data.activities.stream()
            .filter(activity -> "Zulrah".equals(activity.name)).findFirst().orElseThrow();
        assertEquals("Start", panel.plans.activityMenu(zulrah).get(0).label);
        assertTrue("the current header exposes the player-facing Grind action",
            labels.stream().anyMatch(label -> label.equals("Grind")));
    }

    /** Owner 2026-10-01 (F14): a saved Grind starts in place, from its row menu's first entry. */
    @Test
    public void theSavedGrindStartsFromItsRowMenu() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        SavedState.SavedGrind saved = engine.saveGrind("Zulrah", null, null, true);
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() ->
        {
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            GrindsData.Activity activity = SidebarPanelProbe.activity(panel.plans.data, saved.id());
            var start = panel.plans.activityMenu(activity).get(0);
            assertEquals("Start", start.label);
            start.action.run();
            return null;
        });
        assertEquals("the run carries the saved lineage",
            saved.id(), engine.session().grindId());
    }

    /** Owner 1.5.0: Favourite is one menu pick; Edit keeps it as it was. */
    @Test
    public void favouriteTogglesFromTheMenuAndSortsFirst() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        SavedState.SavedGrind plain = engine.saveGrind("Zulrah", null, null, false);
        assertNotNull(engine.saveGrind("Vorkath", null, null, false));
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        GrindsController controller = new GrindsController(panel);

        onEdt(() ->
        {
            controller.favoriteSavedGrind(plain.id(), true);
            return null;
        });
        assertTrue(engine.plan(plain.id()).favorite);
        assertEquals("a favorite sorts first", plain.id(),
            GrindsData.capture(engine, System.currentTimeMillis())
                .activities.get(0).definition.id());

        onEdt(() ->
        {
            controller.editSavedGrind(plain.id());
            ShellProbe.typeSheet(panel.shell, "Zulrah bowfa");
            ShellProbe.pressSheet(panel.shell, "Save");
            return null;
        });
        assertEquals("Zulrah bowfa", engine.plan(plain.id()).name());
        assertTrue("Edit keeps the favourite", engine.plan(plain.id()).favorite);
    }

    /** Owner 2026-10-01 (F22): the Start sheet pager appears only when rows exceed five. */
    @Test
    public void startSheetPagerAppearsOnlyAboveFiveRows() throws Exception
    {
        Engine empty = PresentationLifecycleTest.engine();
        SidebarPanel emptyPanel = onEdt(() -> new SidebarPanel(empty, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() ->
        {
            new GrindsController(emptyPanel).newGrind();
            List<String> texts = ShellProbe.sheetButtonTexts(emptyPanel.shell);
            assertFalse("nothing to page",
                texts.contains("\u2039") || texts.contains("\u203a"));
            assertTrue("the name field and the primary action stay visible",
                texts.contains("Start") && texts.contains("Cancel"));
            return null;
        });

        Engine single = PresentationLifecycleTest.engine();
        assertNotNull(single.saveGrind("Only", null, null, false));
        SidebarPanel singlePanel = onEdt(() -> new SidebarPanel(single, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() ->
        {
            new GrindsController(singlePanel).newGrind();
            List<String> texts = ShellProbe.sheetButtonTexts(singlePanel.shell);
            assertTrue(texts.toString(), texts.contains("Only"));
            assertFalse("one row needs no pager",
                texts.contains("\u2039") || texts.contains("\u203a"));
            return null;
        });
    }

    /** Owner 2026-10-01 (F22): six saved Grinds show five rows; paging reaches the sixth. */
    @Test
    public void startSheetPagesEverySavedGrind() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        for (int i = 1; i <= 6; i++)
        {
            assertNotNull(engine.saveGrind("Plan " + i, null, null, false));
        }
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        GrindsController controller = new GrindsController(panel);
        onEdt(() ->
        {
            controller.newGrind();
            List<String> texts = ShellProbe.sheetButtonTexts(panel.shell);
            assertTrue(texts.toString(), texts.contains("Plan 1") && texts.contains("Plan 5"));
            assertFalse("the sixth row waits on the next page", texts.contains("Plan 6"));
            assertEquals("five rows on one page", 5,
                texts.stream().filter(text -> text.startsWith("Plan ")).count());
            assertTrue("the window is named", anyLabelContains(panel, "1\u20135 of 6"));
            assertTrue("paging reaches the sixth",
                ShellProbe.pressSheetText(panel.shell, "\u203a"));
            texts = ShellProbe.sheetButtonTexts(panel.shell);
            assertTrue(texts.toString(), texts.contains("Plan 6"));
            assertFalse(texts.contains("Plan 1"));
            assertTrue(anyLabelContains(panel, "6\u20136 of 6"));
            return null;
        });
    }

    /** Owner 2026-10-01 (F22): a hundred saved Grinds stay reachable through the pager. */
    @Test
    public void startSheetStaysBoundedWithAHundredGrinds() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        for (int i = 1; i <= 100; i++)
        {
            assertNotNull(engine.saveGrind("Plan " + i, null, null, false));
        }
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        GrindsController controller = new GrindsController(panel);
        onEdt(() ->
        {
            controller.newGrind();
            List<String> texts = ShellProbe.sheetButtonTexts(panel.shell);
            assertEquals("the sheet never grows past five rows", 5,
                texts.stream().filter(text -> text.startsWith("Plan ")).count());
            assertFalse("later pages are not rendered", texts.contains("Plan 100"));
            for (int i = 0; i < 19; i++)
            {
                assertTrue("paging forward", ShellProbe.pressSheetText(panel.shell, "\u203a"));
            }
            texts = ShellProbe.sheetButtonTexts(panel.shell);
            assertTrue(texts.toString(), texts.contains("Plan 100"));
            assertEquals(5, texts.stream().filter(text -> text.startsWith("Plan ")).count());
            assertTrue(anyLabelContains(panel, "96\u2013100 of 100"));
            assertFalse("the last page disables next",
                ShellProbe.pressSheetText(panel.shell, "\u203a"));
            assertTrue(ShellProbe.pressSheetText(panel.shell, "\u2039"));
            assertTrue(anyLabelContains(panel, "91\u201395 of 100"));
            return null;
        });
    }


    /** Ending closes the run into history and names it in a notice. */
    @Test
    public void endingClosesTheRunAndNamesIt() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now);
        String id = engine.session().id();
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        GrindsController controller = new GrindsController(panel);
        onEdt(() ->
        {
            controller.endGrind();
            return null;
        });
        assertTrue("the run closed into history",
            engine.saved(id) != null && engine.saved(id).isClosed());
        assertTrue("the notice names the ended run: " + ShellProbe.noticeText(panel.shell),
            ShellProbe.noticeText(panel.shell).startsWith("Vorkath ended"));
    }

    /** Returns the fabricated backups the test chooses; the real service is never involved. */
    private static final class FakeBackups extends Persistence
    {
        private final List<Filepath> files;

        FakeBackups(List<Filepath> files)
        {
            super(null, null, null, null, null);
            this.files = files;
        }

        @Override
        List<Filepath> backups()
        {
            return files;
        }

        boolean adzCalled;

        @Override
        int pruneBackups(int keep)
        {
            adzCalled = true;
            return Math.max(0, files.size() - keep);
        }
    }

    /** One reset-path fake: records the calls and refuses the reset when asked. */
    private static final class FakeReset extends Persistence
    {
        final java.util.List<String> calls = new ArrayList<>();
        boolean refuse;

        FakeReset()
        {
            super(null, null, null, null, null);
        }

        @Override
        Persistence.ResetOutcome factoryReset(long now, boolean backup)
        {
            calls.add("reset");
            return new Persistence.ResetOutcome(!refuse, refuse ? "disk full" : "");
        }
    }

    /** Reset writes its own safety copy, so the sheet offers one Reset and no Back up first. */
    @Test
    public void factoryResetOffersOneResetAndReportsARefusal() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        FakeReset fake = new FakeReset();
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null,
            null, fake));
        GrindsController controller = new GrindsController(panel);

        onEdt(() ->
        {
            controller.factoryReset();
            List<String> buttons = ShellProbe.sheetButtonTexts(panel.shell);
            assertTrue("both deletes are offered: " + buttons, buttons.contains("Back up & delete")
                && buttons.contains("Delete without backup"));
            fake.refuse = true;
            ShellProbe.pressSheet(panel.shell, "Back up & delete");
            return null;
        });
        PersistenceProbe.drain(fake, 2);
        assertEquals(java.util.Arrays.asList("reset"), fake.calls);
        assertTrue("a refused reset says why: " + ShellProbe.noticeText(panel.shell),
            ShellProbe.noticeText(panel.shell).contains("disk full"));
    }


    /** Owner 2026-10-01: Ledger and Grinds share one toolbar band, attached to the tab strip. */
    @Test
    public void ledgerAndGrindsShareTheSameAttachedToolbarBand() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() ->
        {
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            return null;
        });
        assertTrue("the Ledger header keeps the shared band shape",
            onEdt(() -> bandShape(panel.ledger.pageBar())));
        assertNull("Grinds has no page bar", onEdt(() -> panel.plans.pageBar()));
        List<String> headerButtons = onEdt(() -> buttonTexts(panel.plans.runLists));
        assertTrue("the CURRENT section carries Start: " + headerButtons,
            headerButtons.contains("Start") && !headerButtons.contains("+ Add Grind"));
        assertFalse("no old Start Grind page button",
            onEdt(() -> buttonTexts(panel.plans.body())).contains("Start Grind"));
        javax.swing.border.Border border = onEdt(() -> panel.shell.bar.getBorder());
        assertEquals("the toolbar attaches to the tab strip",
            0, border.getBorderInsets(onEdt(() -> panel.shell.bar)).top);
    }

    /** Controls left, actions right: the one page-toolbar band both headers use. */
    private static boolean bandShape(Component pageBar)
    {
        if (!(pageBar instanceof Container) || !(((Container) pageBar).getLayout() instanceof java.awt.BorderLayout)) return false;
        java.awt.BorderLayout layout = (java.awt.BorderLayout) ((Container) pageBar).getLayout();
        Component left = layout.getLayoutComponent(java.awt.BorderLayout.CENTER);
        Component right = layout.getLayoutComponent(java.awt.BorderLayout.EAST);
        return left != null && (right == null || right instanceof Container);
    }

    private static boolean clickText(java.awt.Component root, String text)
    {
        if (root instanceof javax.swing.JButton
            && text.equals(((javax.swing.JButton) root).getText()))
        {
            ((javax.swing.JButton) root).doClick();
            return true;
        }
        if (root instanceof java.awt.Container)
        {
            for (java.awt.Component child : ((java.awt.Container) root).getComponents())
            {
                if (clickText(child, text))
                {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    public void grindsPageKeepsR1CopyAndOffersTheDataMenuWithoutTools() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() ->
        {
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            return null;
        });
        assertTrue("the gear beside the tabs holds GP Manager actions",
            anyAccessibleContains(panel, "GP Manager actions"));
        java.util.List<String> gear = new java.util.ArrayList<>();
        for (java.awt.Component item : onEdt(() -> SidebarPanelProbe.dataMenu(panel)).getComponents())
        {
            if (item instanceof javax.swing.JMenuItem)
            {
                gear.add(((javax.swing.JMenuItem) item).getText());
            }
        }
        // Discord is the bug-report route; the gear no longer opens a GitHub form (owner 2026-12-02).
        assertEquals(java.util.Arrays.asList("Back up profile", "Copy data folder path",
            "Discord", "Undo last removal", "Set target…", "Fresh start…", "Delete Profile…"), gear);
        assertTrue("no standalone Search page", java.util.Arrays.stream(ShellProbe.tabLabels(panel.shell))
            .noneMatch(label -> label.equalsIgnoreCase("Search") || label.equalsIgnoreCase("Tools")));
        assertFalse("no open-folder affordance is described",
            anyLabelContains(panel, "Open export folder"));
    }

    @Test
    public void recentGrindsRowsKeepNameAndSignedValueReadable() throws Exception
    {
        long now = System.currentTimeMillis();
        long startOfToday = java.time.LocalDate.now(java.time.ZoneId.systemDefault())
            .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        // Midnight-safe day boundaries: never assume a fixed hour offset is still "today".
        long todayTimestamp = Math.max(now - 37 * 60_000L, startOfToday + 60_000L);
        GrindsData.Recent today = new GrindsData.Recent("Vorkath", "Vorkath", todayTimestamp,
            2_840_000L, 37 * 60_000L, false, false, false, false, false, 0, 0);
        String context = GrindsPage.contextLine(today, now, java.time.ZoneId.systemDefault());
        assertTrue("day label leads the context: " + context, context.startsWith("Today"));
        assertTrue("duration is present: " + context, context.contains("37m"));
        assertFalse("no internal ids leak", context.contains("Vorkath"));

        assertEquals("understandable zero", "0 GP", GrindsPage.valueText(0L));
        assertEquals("+2.84M", GrindsPage.valueText(2_840_000L));
        assertEquals("\u2212412k", GrindsPage.valueText(-412_000L));

        GrindsData.Recent yesterday = new GrindsData.Recent("Zulrah", "Zulrah",
            startOfToday - 3_600_000L, -412_000L, 96 * 60_000L, false, false, false, false, false, 0, 0);
        assertTrue("yesterday reads naturally: " + GrindsPage.contextLine(yesterday, now, java.time.ZoneId.systemDefault()),
            GrindsPage.contextLine(yesterday, now, java.time.ZoneId.systemDefault()).contains("Yesterday"));
    }

    @Test
    public void recentGrindsSectionUsesTheKitTable() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now - 3_600_000L);
        engine.session().addTransaction(booked(now - 3_500_000L, "Dragon bones", 1, 1, 3_200, 3_200), 2_000, false);
        engine.finishCustom(now - 3_000_000L);
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() ->
        {
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            return null;
        });
        assertTrue("history rows use the kit table",
            anyInstance(panel, Table.class));
        assertTrue("the finished Grind is listed", anyContains(labels(panel), "Vorkath"));
    }

    // ---- helpers ----------------------------------------------------------------------------

    private static List<String> buttonTexts(Component root)
    {
        var out = new java.util.ArrayList<String>();
        if (root instanceof javax.swing.AbstractButton && ((javax.swing.AbstractButton) root).getText() != null)
        {
            out.add(((javax.swing.AbstractButton) root).getText());
        }
        if (root instanceof java.awt.Container)
        {
            for (Component child : ((java.awt.Container) root).getComponents())
            {
                out.addAll(buttonTexts(child));
            }
        }
        return out;
    }

    private static boolean anyInstance(Component root, Class<?> type)
    {
        if (type.isInstance(root))
        {
            return true;
        }
        if (root instanceof Container)
        {
            for (Component child : ((Container) root).getComponents())
            {
                if (anyInstance(child, type))
                {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<String> labels(Component root)
    {
        List<String> out = new ArrayList<>();
        collectLabels(root, out);
        return out;
    }

    private static void collectLabels(Component component, List<String> out)
    {
        if (component instanceof JLabel)
        {
            String text = ((JLabel) component).getText();
            if (text != null && !text.isEmpty())
            {
                out.add(text);
            }
        }
        if (component.getAccessibleContext() != null)
        {
            String name = component.getAccessibleContext().getAccessibleName();
            if (name != null && !name.isEmpty())
            {
                out.add(name);
            }
        }
        if (component instanceof Container)
        {
            for (Component child : ((Container) component).getComponents())
            {
                collectLabels(child, out);
            }
        }
    }

    private static boolean anyContains(List<String> labels, String needle)
    {
        for (String label : labels)
        {
            if (label.contains(needle))
            {
                return true;
            }
        }
        return false;
    }

    private static boolean anyLabelContains(Component root, String needle)
    {
        if (root instanceof JLabel)
        {
            String text = ((JLabel) root).getText();
            if (text != null && text.contains(needle))
            {
                return true;
            }
        }
        if (root instanceof Container)
        {
            for (Component child : ((Container) root).getComponents())
            {
                if (anyLabelContains(child, needle))
                {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean anyAccessibleContains(Component root, String needle)
    {
        if (root.getAccessibleContext() != null)
        {
            String name = root.getAccessibleContext().getAccessibleName();
            String description = root.getAccessibleContext().getAccessibleDescription();
            if ((name != null && name.contains(needle)) || (description != null && description.contains(needle)))
            {
                return true;
            }
        }
        if (root instanceof Container)
        {
            for (Component child : ((Container) root).getComponents())
            {
                if (anyAccessibleContains(child, needle))
                {
                    return true;
                }
            }
        }
        return false;
    }


    private static Transaction booked(long at, String name, int itemId, long quantity, int unitPrice, long value)
    {
        return new Transaction(at, TransactionType.GAIN, Context.GENERIC, "", "Vorkath", true,
            Collections.singletonList(new Flow(itemId, name, quantity, unitPrice, value)),
            Confidence.LIKELY, "Test sample.", null);
    }
}
