package com.gpmanager;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nullable;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static com.gpmanager.SwingTestSupport.onEdt;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** The final Live surface: status, Net hero, breakdown, compact target, Recent Loot, Review. */
public class LivePresentationTest
{
    @Test
    public void multiRuneCastDoesNotAssignWholeNetToLeadRune() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now);
        Transaction cast = new Transaction(now + 1_000L,
            Kind.CONSUMPTION, Context.GENERIC, "Cast Ice Burst", "Vorkath", true,
            List.of(new Flow(1, "Death rune", -1, 400, -400L),
                new Flow(2, "Chaos rune", -1, 300, -300L),
                new Flow(3, "Water rune", -1, 124, -124L)),
            Confidence.CONFIRMED, "Cast evidence.", null);
        cast.setAction(Verb.CAST);
        engine.session().addTransaction(cast, 2_000, false);

        Live.Recent live = LiveProbe.toRecent(cast);
        assertEquals("Cast", live.name);
        assertEquals("3 rune types", live.qty);
        assertEquals(-824L, live.value);
    }

    @Test
    public void liveSnapshotReadsTheCurrentSessionFacts() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis() - 5 * 60_000L;
        engine.startCustom("Vorkath", now);
        engine.session().addTransaction(booked(now + 1_000L, "Dragon bones", 1, 2, 3_200, 6_400), 2_000, false);
        engine.session().setNetTarget(1_000_000L, 0, 0);
        Live snapshot = Live.capture(engine, now + 60_000L, LiveContext.NONE);

        assertTrue(snapshot.present);
        assertFalse(snapshot.general);
        assertEquals("Vorkath", snapshot.ownerLabel);
        assertEquals(6_400L, snapshot.income);
        assertEquals(6_400L, snapshot.net);
        assertNotNull("the current target is a supported read-only fact", snapshot.goal);
        assertEquals(1_000_000L, snapshot.goal.target);
        assertEquals(1, snapshot.recent.size());
        assertEquals("Dragon bones", snapshot.recent.get(0).name);
        assertEquals("×2", snapshot.recent.get(0).qty);
        assertFalse(snapshot.recent.get(0).unknown);
    }

    @Test
    public void recentRowTooltipAddsThePerItemHourlyRate() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis() - 600_000L;
        engine.startCustom("Vorkath", now);
        engine.session().addTransaction(booked(now + 1_000L, "Dragon bones", 1, 2, 3_200, 6_400), 2_000, false);
        Live snapshot = Live.capture(engine, now + 600_000L, LiveContext.NONE);
        onEdt(() ->
        {
            LivePage page = MilestoneTest.page();
            page.apply(snapshot);
            assertTrue("the item row tooltip includes its GP/h contribution",
                tips(page.recent.body).stream().anyMatch(tip -> tip.contains("Dragon bones") && tip.contains("38.4k/h")));
            return null;
        });
    }

    @Test
    public void repeatedEquivalentChangesCoalesceIntoOneTruthfulRow() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now);
        engine.session().addTransaction(booked(now + 1_000L, "Dragon bones", 1, 1, 3_200, 3_200), 2_000, false);
        engine.session().addTransaction(booked(now + 2_000L, "Dragon bones", 1, 1, 3_200, 3_200), 2_000, false);
        engine.session().addTransaction(booked(now + 3_000L, "Dragon bones", 1, 1, 3_200, 3_200), 2_000, false);
        Live snapshot = Live.capture(engine, now + 4_000L, LiveContext.NONE);

        assertEquals("three equivalent receipts render as one row", 1, snapshot.recent.size());
        Live.Recent row = snapshot.recent.get(0);
        assertEquals("Dragon bones", row.name);
        assertEquals("the row counts the receipts it speaks for", 3, row.entries);
        assertEquals("quantity is summed truthfully", "\u00d73", row.qty);
        assertEquals("value is summed truthfully", 9_600L, row.value);
        assertEquals("the canonical receipts stay untouched", 3,
            engine.session().transactions().size());
        assertEquals("the canonical net still counts every receipt", 9_600L, snapshot.net);
    }

    @Test
    public void coalescingNeverErasesASemanticDistinction() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now);
        engine.session().addTransaction(booked(now + 1_000L, "Dragon bones", 1, 2, 3_200, 6_400), 2_000, false);
        engine.session().addTransaction(consumed(now + 2_000L, "Dragon bones", 1, -1, 3_200, -3_200), 2_000, false);
        engine.session().addTransaction(booked(now + 3_000L, "Unidentified mineral", 4, 1, 50, 50), 2_000, false);
        engine.session().addTransaction(unpriced(now + 4_000L, "Unidentified mineral", 4), 2_000, false);
        engine.session().addTransaction(review(now + 5_000L, "Unidentified mineral", 4, 1L), 2_000, false);
        Live snapshot = Live.capture(engine, now + 6_000L, LiveContext.NONE);

        assertEquals("the three priced rows stay separate while unpriced rows wait in Ledger", 3, snapshot.recent.size());
        var ledger = Ledger.capture(engine, now + 6_000L, Ledger.Entry.current());
        assertEquals("the classification decision remains in Review", 1, ledger.review.rows.size());
        assertTrue("the unpriced acquisition remains in Ledger", ledger.income.groups.stream().anyMatch(Semantics.Group::incomplete));
        assertEquals(5, engine.session().transactions().size());
        long valueSum = 0L;
        for (Live.Recent row : snapshot.recent)
        {
            assertEquals("every visible row is a single receipt", 1, row.entries);
            valueSum += row.value;
        }
        assertEquals("the visible rows still sum to session net", snapshot.net, valueSum);
    }

    @Test
    public void unpricedReceiptWaitsInLedgerAndNeverShowsZeroInRecent() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now);
        engine.session().addTransaction(unpriced(now + 1_000L, "Unidentified mineral", 8), 2_000, false);
        Live snapshot = Live.capture(engine, now + 2_000L, LiveContext.NONE);

        assertTrue("unloaded prices wait outside Recent", snapshot.recent.isEmpty());
        var flow = engine.session().transactions().get(0).flows().get(0);
        assertEquals("the booked value stays unknown", 0L, flow.value);
        assertEquals("the legacy source is unchanged", Quote.UNKNOWN, flow.source());
        assertTrue(Ledger.capture(engine, now + 2000, Ledger.Entry.current()).income.groups.get(0).incomplete());
    }

    @Test
    public void uncertainReceiptIsTaggedReviewAndCountedForTheRail() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now);
        engine.session().addTransaction(review(now + 1_000L, "Unidentified mineral", 8, 1L), 2_000, false);
        Live snapshot = Live.capture(engine, now + 2_000L, LiveContext.NONE);

        assertEquals(1, snapshot.reviews);
        assertTrue("an unpriced Review waits outside Recent", snapshot.recent.isEmpty());
        assertEquals(1, Ledger.capture(engine, now + 2_000L, Ledger.Entry.current()).review.rows.size());
    }

    @Test
    public void heroShowsOneNetAndTheRateNeverFakesZero() throws Exception
    {
        assertEquals("2.03M/h", LivePage.rateText(true, 2_030_000L));
        assertEquals("an unestablished rate is never 0", "Calculating\u2026", LivePage.rateText(false, 0L));

        LivePage page = pageWithSession(6_400L, null, false);
        assertEquals("the big line is the canonical Net", Fmt.signed(6_400L), onEdt(() -> HeroProbe.netText(page.hero)));
        assertFalse("TOTAL is gone", anyContains(labels(page), "TOTAL"));
        assertEquals("GP/h is not a strip cell", "", onEdt(() -> HeroProbe.cell(page.hero, "GP/H")));
    }

    @Test
    public void stripShowsTheVouchedSplit() throws Exception
    {
        LivePage page = pageWithSession(6_400L, null, false);
        assertEquals(Fmt.signed(6_500L), onEdt(() -> HeroProbe.cell(page.hero, "GAINS")));
        assertFalse("supplies show", onEdt(() -> HeroProbe.cell(page.hero, "SUPPLY")).isEmpty());
        assertFalse("losses show", onEdt(() -> HeroProbe.cell(page.hero, "LOSS")).isEmpty());
        assertEquals("no aggregate cell when the split is vouched for", "", onEdt(() -> HeroProbe.cell(page.hero, "COSTS")));
        assertEquals("no Trade cell without Trade activity", "", onEdt(() -> HeroProbe.cell(page.hero, "TRADE")));
    }

    @Test
    public void suppliesAndLossesNeverUseTheReviewAmber()
    {
        assertFalse(Kit.Tone.SUPPLY.color.equals(Kit.Tone.REVIEW.color));
        assertFalse(Kit.Tone.LOSS.color.equals(Kit.Tone.REVIEW.color));
    }

    @Test
    public void ribbonAndSparklineAreNotRenderedOnLive() throws Exception
    {
        LivePage page = pageWithSession(6_400L, null, false);
        assertFalse("no default sparkline", anyClassContains(page, "Sparkline"));
        assertFalse("no chart wall", anyClassContains(page, "Chart"));
    }

    @Test
    public void targetCardShowsProgressButTheHeroIsReadOnly() throws Exception
    {
        LivePage without = pageWithSession(6_400L, null, false);
        assertFalse("no target row or card", anyContains(labels(without), "TARGET"));
        assertTrue("no goal shows the Set goal button", labels(without).contains("Set goal"));
        assertFalse("Net no longer opens a target", clickable(without.hero.net));
        assertFalse("the ACTIVE clock no longer opens Session controls", clickable(without.hero.clock));

        LivePage with = pageWithSession(6_400L, 1_000_000L, false);
        assertFalse("a goal hides the Set goal button", labels(with).contains("Set goal"));
        assertTrue("the target is clearly labelled", anyContains(labels(with), "TARGET · 1.00M"));
        assertTrue("the Net pair rides the hero",
            onEdt(() -> HeroProbe.netText(with.hero)).equals(Fmt.signed(6_400L) + "/1.00M"));
        assertEquals("the pair is never duplicated on the card",
            1, Collections.frequency(labels(with), Fmt.signed(6_400L) + "/1.00M"));
        assertFalse("the target card is display-only", clickable(with.target));
        assertFalse("the live clock stays read-only", clickable(with.hero.clock));

        LivePage big = pageWithSession(11_600_000L, 1_000_000L, false);
        assertEquals("a long pair uses the tight form",
            Fmt.signed(11_600_000L) + "/1.00M", onEdt(() -> HeroProbe.netText(big.hero)));
        assertTrue("the hero names the exact aim on hover",
            onEdt(() -> with.hero.net.getToolTipText()).contains("of 1,000,000 gp"));

        Engine engine = PresentationLifecycleTest.engine();
        engine.ensureSession(System.currentTimeMillis());
        Sidebar panel = onEdt(() ->
        {
            Sidebar created = new Sidebar(engine, PresentationLifecycleTest.config(), null, null, null);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        LivePage free = (LivePage) SidebarPanelProbe.livePage(panel);
        engine.setTargets(500_000L, null, System.currentTimeMillis());
        onEdt(() ->
        {
            SidebarPanelProbe.refresh(panel);
            return null;
        });
        assertTrue("a Free play target shows its card", anyContains(labels(free), "TARGET · 500k"));
        assertFalse("Free play is display-only too", clickable(free.hero.net));
    }

    /** The hero status-line Set goal button opens the existing Targets sheet, then leaves with a goal. */
    @Test
    public void setGoalButtonOpensTargetsOnlyWithoutAGoal() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", System.currentTimeMillis());
        Sidebar panel = onEdt(() ->
        {
            Sidebar created = new Sidebar(engine, PresentationLifecycleTest.config(), null, null, null);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        LivePage page = (LivePage) SidebarPanelProbe.livePage(panel);
        assertTrue("visible with no goal", labels(page).contains("Set goal"));
        onEdt(() ->
        {
            javax.swing.AbstractButton setGoal = DirectHeaderControlsTest.find(page.body(), "Set goal");
            assertNotNull("the Set goal button is in the hero status line", setGoal);
            setGoal.doClick();
            assertEquals("Set goal opens the Targets sheet", "Set a Target", ShellProbe.sheetTitle(panel.shell));
            ShellProbe.pressSheet(panel.shell, "Cancel");
            return null;
        });
        engine.setTargets(500_000L, null, System.currentTimeMillis());
        onEdt(() ->
        {
            SidebarPanelProbe.refresh(panel);
            return null;
        });
        assertFalse("hidden once a goal is set", labels(page).contains("Set goal"));
    }

    /** Owner 2026-12-11 (choice B): Set goal lives in the hero status line, not the signals row. */
    @Test
    public void setGoalLivesInHeroStatusLineNotTheSignalsRow() throws Exception
    {
        LivePage without = pageWithSession(6_400L, null, false);
        onEdt(() ->
        {
            assertTrue("Set goal is visible with no goal", without.setGoal.isVisible());
            assertTrue("Set goal is in the hero status line",
                SwingUtilities.isDescendingFrom(without.setGoal, without.hero.statusRight));
            assertFalse("Set goal is not in the signals row",
                SwingUtilities.isDescendingFrom(without.setGoal, without.signals));
            return null;
        });
        LivePage with = pageWithSession(6_400L, 1_000_000L, false);
        assertFalse("hidden once a goal is set", onEdt(() -> with.setGoal.isVisible()));
    }

    /** Owner 2026-12-11: End goal in Free play ends the goal and returns to the previous whole run. */
    @Test
    public void endGoalButtonReturnsToWholeRunInFreePlay() throws Exception
    {
        java.util.function.LongSupplier savedClock = SafeMath.clock;
        SafeMath.clock = () -> 2L * TargetFreshStartTest.MINUTE;
        try
        {
            Engine engine = TargetFreshStartTest.engine();
            TargetFreshStartTest.coins(engine, 5L, 1_000L);
            engine.setTargets(5_000_000L, 2L * 3_600_000L, TargetFreshStartTest.MINUTE);
            TargetFreshStartTest.coins(engine, TargetFreshStartTest.MINUTE + 5L, 500L);
            Long started = engine.session().sessionStartAt;
            assertNotNull("a goal opens a session window", started);
            Sidebar panel = RateRestartTest.panel(engine);
            LivePage page = (LivePage) SidebarPanelProbe.livePage(panel);
            onEdt(() ->
            {
                SidebarPanelProbe.refresh(panel);
                return null;
            });
            assertTrue("End goal is offered while a goal runs", labels(page).contains("End goal"));
            onEdt(() ->
            {
                javax.swing.AbstractButton endGoal = DirectHeaderControlsTest.find(page.body(), "End goal");
                assertNotNull("the End goal button is on the Live page", endGoal);
                assertTrue("End goal is visible with a goal", endGoal.isVisible());
                endGoal.doClick();
                return null;
            });
            onEdt(() ->
            {
                SidebarPanelProbe.refresh(panel);
                return null;
            });
            assertNull("the Net goal ends", engine.session().targetGp());
            assertNull("the Active goal ends", engine.session().timeTargetMillis());
            assertNull("no goal card", TargetFreshStartTest.live(engine, 2L * TargetFreshStartTest.MINUTE).goal);
            assertNull("End goal returns Free play to the previous whole run", engine.session().sessionStartAt);
            assertTrue("no window copy is saved", engine.saved.isEmpty());
            assertEquals("the whole run counts again", 1_500L,
                TargetFreshStartTest.live(engine, 2L * TargetFreshStartTest.MINUTE).net);
            assertEquals("the whole run is unchanged", 1_500L,
                TargetFreshStartTest.live(engine, 2L * TargetFreshStartTest.MINUTE).run);
            TargetFreshStartTest.coins(engine, 2L * TargetFreshStartTest.MINUTE + 5L, 250L);
            assertEquals("free play keeps counting in the whole run", 1_750L,
                TargetFreshStartTest.live(engine, 3L * TargetFreshStartTest.MINUTE).net);
            onEdt(() ->
            {
                SidebarPanelProbe.refresh(panel);
                return null;
            });
            assertFalse("End goal leaves with the goal", labels(page).contains("End goal"));
            assertFalse("no target card remains", anyContains(labels(page), "TARGET"));
            assertTrue("Set goal is offered again", labels(page).contains("Set goal"));
        }
        finally
        {
            SafeMath.clock = savedClock;
        }
    }

    /** Owner 2026-12-11: on a named Grind, End goal finishes the Grind; history and definition keep their targets. */
    @Test
    public void endGoalFinishesTheGrindAndKeepsItsSavedDefinition() throws Exception
    {
        java.util.function.LongSupplier savedClock = SafeMath.clock;
        SafeMath.clock = () -> 2L * TargetFreshStartTest.MINUTE;
        try
        {
            Engine engine = TargetFreshStartTest.engine();
            TargetFreshStartTest.coins(engine, 5L, 1_000L);
            assertTrue(engine.startGrind("Vorkath", null, 5_000_000L, 2L * 3_600_000L,
                TargetFreshStartTest.MINUTE));
            TargetFreshStartTest.coins(engine, TargetFreshStartTest.MINUTE + 5L, 500L);
            Long started = engine.session().sessionStartAt;
            Sidebar panel = RateRestartTest.panel(engine);
            LivePage page = (LivePage) SidebarPanelProbe.livePage(panel);
            onEdt(() ->
            {
                SidebarPanelProbe.refresh(panel);
                return null;
            });
            assertTrue("End goal is offered while the Grind goal runs", labels(page).contains("End goal"));
            onEdt(() ->
            {
                javax.swing.AbstractButton endGoal = DirectHeaderControlsTest.find(page.body(), "End goal");
                assertNotNull("the End goal button is on the Live page", endGoal);
                assertTrue("End goal is visible with a goal", endGoal.isVisible());
                endGoal.doClick();
                return null;
            });
            onEdt(() ->
            {
                SidebarPanelProbe.refresh(panel);
                return null;
            });
            assertFalse("End goal finishes the Grind", engine.customActive());
            assertNotEquals("the running session is the retained Free play", "Vorkath", engine.session().name());
            assertEquals("Free play behind the Grind is whole again", 1_000L,
                TargetFreshStartTest.live(engine, 2L * TargetFreshStartTest.MINUTE).net);
            assertEquals("the finished run is in history", 1, engine.history().size());
            var finished = engine.history().get(0);
            assertEquals("Vorkath", finished.name());
            assertEquals("the finished run keeps its Net target", Long.valueOf(5_000_000L), finished.targetGp());
            assertEquals("the finished run keeps its Active target", Long.valueOf(2L * 3_600_000L),
                finished.timeTargetMillis());
            assertEquals("the finished run keeps its session window", started, finished.sessionStartAt);
            assertEquals(500L, finished.metrics(2L * TargetFreshStartTest.MINUTE).net);
            var plan = engine.grindNamed("Vorkath");
            assertNotNull("the saved Grind definition survives", plan);
            assertEquals("the definition keeps its Net target", Long.valueOf(5_000_000L), plan.targetGp());
            assertEquals("the definition keeps its Active target", Long.valueOf(2L * 3_600_000L),
                plan.timeTargetMillis());
            new GrindsController(panel).endGrind();
            assertFalse("hero End has nothing left to finish", engine.customActive());
            assertEquals("hero End does not finish the run twice", 1, engine.history().size());
            assertEquals("definition keeps its Net target after hero End",
                Long.valueOf(5_000_000L), engine.grindNamed("Vorkath").targetGp());
            assertEquals("definition keeps its Active target after hero End",
                Long.valueOf(2L * 3_600_000L), engine.grindNamed("Vorkath").timeTargetMillis());
        }
        finally
        {
            SafeMath.clock = savedClock;
        }
    }

    /** End goal shows only while a goal runs: the same gate as the target card. */
    @Test
    public void endGoalButtonIsAbsentWithoutAGoal() throws Exception
    {
        java.util.function.LongSupplier savedClock = SafeMath.clock;
        SafeMath.clock = () -> 2L * TargetFreshStartTest.MINUTE;
        try
        {
            Engine engine = TargetFreshStartTest.engine();
            TargetFreshStartTest.coins(engine, 5L, 1_000L);
            Sidebar panel = RateRestartTest.panel(engine);
            LivePage page = (LivePage) SidebarPanelProbe.livePage(panel);
            onEdt(() ->
            {
                SidebarPanelProbe.refresh(panel);
                return null;
            });
            assertTrue("the page rendered with no goal", labels(page).contains("Set goal"));
            assertFalse("no End goal without a goal", labels(page).contains("End goal"));
            onEdt(() ->
            {
                javax.swing.AbstractButton endGoal = DirectHeaderControlsTest.find(page.body(), "End goal");
                assertTrue("any End goal button stays hidden without a goal",
                    endGoal == null || !endGoal.isVisible());
                return null;
            });
        }
        finally
        {
            SafeMath.clock = savedClock;
        }
    }

    /** Owner 2026-12-11: the lower Milestone field surfaces as the Live goal, counting the whole run. */
    @Test
    public void milestoneOnlyFromTheTargetsSheetShowsWholeRunGoalWithoutAWindow() throws Exception
    {
        java.util.function.LongSupplier savedClock = SafeMath.clock;
        SafeMath.clock = () -> 2L * TargetFreshStartTest.MINUTE;
        try
        {
            Engine engine = TargetFreshStartTest.engine();
            TargetFreshStartTest.coins(engine, 5L, 1_000L);
            Sidebar panel = RateRestartTest.panel(engine);
            LivePage page = (LivePage) SidebarPanelProbe.livePage(panel);
            onEdt(() ->
            {
                SidebarPanelProbe.refresh(panel);
                return null;
            });
            assertTrue("Set goal is offered with no goal", labels(page).contains("Set goal"));
            onEdt(() ->
            {
                new GrindsController(panel).openTargets();
                assertEquals("Set a Target", ShellProbe.sheetTitle(panel.shell));
                assertTrue("the lower field is relabelled Milestone",
                    ShellProbe.sheetLabelTexts(panel.shell).contains("Milestone"));
                PolishInteractionTest.field(panel.shell, "milestoneField").setText("500k");
                ShellProbe.pressSheet(panel.shell, "Save");
                return null;
            });
            onEdt(() ->
            {
                SidebarPanelProbe.refresh(panel);
                return null;
            });
            assertEquals(Long.valueOf(500_000L), engine.freePlay().milestoneGp);
            assertNull("a milestone alone sets no Net target", engine.session().targetGp());
            assertNull("a milestone alone sets no Time target", engine.session().timeTargetMillis());
            assertNull("a milestone alone opens no window", engine.session().sessionStartAt);
            Live live = TargetFreshStartTest.live(engine, 2L * TargetFreshStartTest.MINUTE);
            assertNotNull("the milestone surfaces as the Live goal", live.goal);
            assertEquals(500_000L, live.goal.target);
            assertEquals("it counts the whole run", 1_000L, live.goal.current);
            assertFalse(live.goal.time);
            assertTrue("the card names the milestone target",
                anyContains(labels(page), "TARGET · " + Fmt.compact(500_000L)));
            assertFalse("Set goal hides behind the milestone goal", labels(page).contains("Set goal"));
            assertTrue("End goal is offered for the milestone goal", labels(page).contains("End goal"));
        }
        finally
        {
            SafeMath.clock = savedClock;
        }
    }

    /** Owner 2026-12-11: End goal on a milestone-only goal clears the milestone and nothing else. */
    @Test
    public void endGoalClearsAMilestoneOnlyGoalAndReturnsSetGoal() throws Exception
    {
        java.util.function.LongSupplier savedClock = SafeMath.clock;
        SafeMath.clock = () -> 2L * TargetFreshStartTest.MINUTE;
        try
        {
            Engine engine = TargetFreshStartTest.engine();
            TargetFreshStartTest.coins(engine, 5L, 1_000L);
            engine.setMilestone(500_000L);
            Sidebar panel = RateRestartTest.panel(engine);
            LivePage page = (LivePage) SidebarPanelProbe.livePage(panel);
            onEdt(() ->
            {
                SidebarPanelProbe.refresh(panel);
                return null;
            });
            assertTrue("End goal is offered for the milestone goal", labels(page).contains("End goal"));
            onEdt(() ->
            {
                javax.swing.AbstractButton endGoal = DirectHeaderControlsTest.find(page.body(), "End goal");
                assertNotNull(endGoal);
                endGoal.doClick();
                return null;
            });
            onEdt(() ->
            {
                SidebarPanelProbe.refresh(panel);
                return null;
            });
            assertNull("the milestone ends", engine.freePlay().milestoneGp);
            assertNull("no return window is opened", engine.session().sessionStartAt);
            assertTrue("End goal on a milestone saves no copy", engine.saved.isEmpty());
            Live live = TargetFreshStartTest.live(engine, 2L * TargetFreshStartTest.MINUTE);
            assertNull("no goal remains", live.goal);
            assertEquals("the run is intact", 1_000L, live.net);
            assertTrue("Set goal returns", labels(page).contains("Set goal"));
            assertFalse("End goal leaves with the milestone", labels(page).contains("End goal"));
        }
        finally
        {
            SafeMath.clock = savedClock;
        }
    }

    /** Owner 2026-12-11: a top target wins over the milestone; End goal clears the top, then it surfaces. */
    @Test
    public void topTargetWinsAndEndGoalThenSurfacesTheMilestone() throws Exception
    {
        java.util.function.LongSupplier savedClock = SafeMath.clock;
        SafeMath.clock = () -> 2L * TargetFreshStartTest.MINUTE;
        try
        {
            Engine engine = TargetFreshStartTest.engine();
            TargetFreshStartTest.coins(engine, 5L, 1_000L);
            engine.setMilestone(500_000L);
            engine.setTargets(5_000_000L, null, TargetFreshStartTest.MINUTE);
            TargetFreshStartTest.coins(engine, TargetFreshStartTest.MINUTE + 5L, 500L);
            Sidebar panel = RateRestartTest.panel(engine);
            LivePage page = (LivePage) SidebarPanelProbe.livePage(panel);
            onEdt(() ->
            {
                SidebarPanelProbe.refresh(panel);
                return null;
            });
            Live top = TargetFreshStartTest.live(engine, 2L * TargetFreshStartTest.MINUTE);
            assertEquals("the top target wins", 5_000_000L, top.goal.target);
            assertEquals("the top counts fresh", 500L, top.goal.current);
            onEdt(() ->
            {
                javax.swing.AbstractButton endGoal = DirectHeaderControlsTest.find(page.body(), "End goal");
                assertNotNull(endGoal);
                endGoal.doClick();
                return null;
            });
            onEdt(() ->
            {
                SidebarPanelProbe.refresh(panel);
                return null;
            });
            assertNull("the top target ends", engine.session().targetGp());
            assertEquals("the milestone survives a top-first End", Long.valueOf(500_000L),
                engine.freePlay().milestoneGp);
            assertNull("the window returns to the whole run", engine.session().sessionStartAt);
            assertTrue("no window copy is saved", engine.saved.isEmpty());
            Live live = TargetFreshStartTest.live(engine, 2L * TargetFreshStartTest.MINUTE);
            assertEquals("the milestone surfaces next", 500_000L, live.goal.target);
            assertEquals("counting the whole run", 1_500L, live.goal.current);
            assertEquals(1_500L, live.net);
            assertTrue("End goal stays for the milestone goal", labels(page).contains("End goal"));
            assertFalse("Set goal stays hidden", labels(page).contains("Set goal"));
        }
        finally
        {
            SafeMath.clock = savedClock;
        }
    }

    /** Owner 2026-12-11: End goal on a Grind finishes it behind retained Free play, whose milestone surfaces. */
    @Test
    public void endGoalOnAGrindFinishesItAndSurfacesTheFreePlayMilestone() throws Exception
    {
        java.util.function.LongSupplier savedClock = SafeMath.clock;
        SafeMath.clock = () -> 2L * TargetFreshStartTest.MINUTE;
        try
        {
            Engine engine = TargetFreshStartTest.engine();
            TargetFreshStartTest.coins(engine, 5L, 1_000L);
            engine.setMilestone(2_000L);
            assertTrue(engine.startGrind("Vorkath", null, 5_000_000L, 2L * 3_600_000L,
                TargetFreshStartTest.MINUTE));
            TargetFreshStartTest.coins(engine, TargetFreshStartTest.MINUTE + 5L, 500L);
            Sidebar panel = RateRestartTest.panel(engine);
            LivePage page = (LivePage) SidebarPanelProbe.livePage(panel);
            onEdt(() ->
            {
                SidebarPanelProbe.refresh(panel);
                return null;
            });
            assertTrue("End goal is offered on the Grind", labels(page).contains("End goal"));
            onEdt(() ->
            {
                javax.swing.AbstractButton endGoal = DirectHeaderControlsTest.find(page.body(), "End goal");
                assertNotNull(endGoal);
                endGoal.doClick();
                return null;
            });
            onEdt(() ->
            {
                SidebarPanelProbe.refresh(panel);
                return null;
            });
            assertFalse("the Grind is finished", engine.customActive());
            assertEquals(1, engine.history().size());
            var finished = engine.history().get(0);
            assertEquals(Long.valueOf(5_000_000L), finished.targetGp());
            assertEquals(Long.valueOf(2L * 3_600_000L), finished.timeTargetMillis());
            assertEquals(Long.valueOf(5_000_000L), engine.grindNamed("Vorkath").targetGp());
            assertEquals(Long.valueOf(2_000L), engine.freePlay().milestoneGp);
            Live live = TargetFreshStartTest.live(engine, 2L * TargetFreshStartTest.MINUTE);
            assertEquals("Free play is retained whole", 1_000L, live.net);
            assertEquals("its pre-set milestone surfaces", 2_000L, live.goal.target);
            assertEquals("counting Free play whole", 1_000L, live.goal.current);
            assertTrue("End goal stays for the milestone goal", labels(page).contains("End goal"));
            assertFalse("Set goal stays hidden", labels(page).contains("Set goal"));
        }
        finally
        {
            SafeMath.clock = savedClock;
        }
    }

    /** Owner 2026-10-01 (F10): a time-only target keeps its card, with tracked-time progress. */
    @Test
    public void timeOnlyTargetShowsTrackedTimeProgress() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now - 20L * 60_000L);
        engine.session().addTransaction(booked(now - 15L * 60_000L, "Dragon bones", 1, 2,
            100_000, 200_000L), 2_000, false);
        engine.session().setTimeTarget(5L * 3_600_000L, System.currentTimeMillis());
        Sidebar panel = onEdt(() ->
        {
            Sidebar created = new Sidebar(engine, PresentationLifecycleTest.config(), null, null, null);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        LivePage page = (LivePage) SidebarPanelProbe.livePage(panel);
        // Owner 1.5.2: the time is said once, "5h 00m left of 5h 00m · 0%".
        assertTrue("the time target keeps its card", labels(page).contains("TARGET"));
        assertTrue("a fresh set starts its own count at zero", anyContains(labels(page),
            " left of " + Fmt.shortMs(5L * 3_600_000L) + " · 0%"));
        assertEquals("a time target leaves the hero on the plain Net",
            Fmt.signed(200_000L), onEdt(() -> HeroProbe.netText(page.hero)));
        // Owner live 2026-10-13: the window counts from the set moment, not the run's start.
        engine.session().activeTimeTargetSetMillis =
            engine.session().elapsed(System.currentTimeMillis()) - 20L * 60_000L;
        onEdt(() ->
        {
            SidebarPanelProbe.refresh(panel);
            return null;
        });
        assertTrue("the window counts from when it was set", anyContains(labels(page),
            " left of " + Fmt.shortMs(5L * 3_600_000L) + " · " + Fmt.percent(20L * 60_000L / (double) (5L * 3_600_000L))));
        assertTrue("one line says it", labels(page).stream().noneMatch(label -> label.endsWith(" left")));
        assertFalse("with no projected Net", anyContains(labels(page), "projected"));
    }

    /** Owner live 2026-10-13: both targets set keep the Net read and add the Active Time timer. */
    @Test
    public void bothTargetsShowTheNetReadAndActiveTimeTimer() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now - 20L * 60_000L);
        engine.session().addTransaction(
            booked(now - 15L * 60_000L, "Dragon bones", 1, 1, 100_000, 100_000L), 2_000, false);
        engine.setTargets(200_000L, 5L * 3_600_000L, System.currentTimeMillis());
        // The fixtures show aims set at the run's start: baseline zero.
        engine.session().profitTargetSetNet = 0L;
        engine.session().sessionStartAt = null;
        engine.session().profitTargetSetActiveMillis = 0L;
        // The Timer window is the run's last 20m: the count starts when the target is set.
        engine.session().activeTimeTargetSetMillis =
            engine.session().elapsed(System.currentTimeMillis()) - 20L * 60_000L;
        Sidebar panel = onEdt(() ->
        {
            Sidebar created = new Sidebar(engine, PresentationLifecycleTest.config(), null, null, null);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        LivePage page = (LivePage) SidebarPanelProbe.livePage(panel);
        List<String> labels = labels(page);
        assertTrue("the Net target keeps its header",
            anyContains(labels, "TARGET · " + Fmt.compact(200_000L)));
        assertEquals("the hero carries the live Net pair",
            Fmt.signed(100_000L) + " / " + Fmt.compact(200_000L),
            onEdt(() -> HeroProbe.netText(page.hero)));
        assertEquals("the pair is never duplicated on the card",
            1, Collections.frequency(labels, Fmt.signed(100_000L) + " / " + Fmt.compact(200_000L)));
        assertTrue("the time line rides under it", anyContains(labels,
            " left of " + Fmt.shortMs(5L * 3_600_000L) + " · " + Fmt.percent(20L * 60_000L / (double) (5L * 3_600_000L))));
        assertTrue("said once, with no projection", labels.stream().noneMatch(label -> label.endsWith(" left"))
            && !anyContains(labels, "projected"));
    }

    /** A completed aim swaps the pace line for the Again / Done / Edit row (owner live 2026-10-13). */
    /** Owner 1.5.2: a reached aim adds no projection; the hero's GP/h already says the pace. */
    @Test
    public void aReachedAimAddsNoProjection() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now - 20L * 60_000L);
        engine.session().addTransaction(
            booked(now - 15L * 60_000L, "Dragon bones", 1, 1, 100_000, 100_000L), 2_000, false);
        engine.setTargets(10_000L, null, System.currentTimeMillis());
        // The aim counts the run's net (baseline at zero), not from this mid-test save.
        engine.session().profitTargetSetNet = 0L;
        engine.session().sessionStartAt = null;
        engine.session().profitTargetSetActiveMillis = 0L;
        Sidebar panel = onEdt(() ->
        {
            Sidebar created = new Sidebar(engine, PresentationLifecycleTest.config(), null, null, null);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        LivePage page = (LivePage) SidebarPanelProbe.livePage(panel);
        assertTrue("the header still says reached", anyContains(labels(page), "reached"));
        assertFalse("no next-hour projection", anyContains(labels(page), "in 1h"));

        // An immature rate keeps the line blank rather than fabricating an hour.
        Engine fresh = PresentationLifecycleTest.engine();
        fresh.startCustom("Vorkath", System.currentTimeMillis() - 5_000L);
        fresh.session().addTransaction(
            booked(System.currentTimeMillis() - 2_000L, "Dragon bones", 1, 1, 5_000, 5_000L),
            2_000, false);
        fresh.setTargets(1L, null, System.currentTimeMillis());
        fresh.session().profitTargetSetNet = 0L;
        fresh.session().sessionStartAt = null;
        fresh.session().profitTargetSetActiveMillis = 0L;
        Sidebar freshPanel = onEdt(() ->
        {
            Sidebar created = new Sidebar(fresh, PresentationLifecycleTest.config(), null, null, null);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        LivePage freshPage = (LivePage) SidebarPanelProbe.livePage(freshPanel);
        assertFalse("no established rate, no projection",
            anyContains(labels(freshPage), "in 1h"));
    }

    /** Owner live 2026-10-14: a Net aim counts what the run earns after it is set. */
    @Test
    public void aNetAimCountsFromWhenItWasSet() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now - 20L * 60_000L);
        engine.session().addTransaction(
            booked(now - 15L * 60_000L, "Dragon bones", 1, 1, 100_000, 100_000L), 2_000, false);
        long set = System.currentTimeMillis();
        engine.setTargets(200_000L, null, set);
        Sidebar panel = onEdt(() ->
        {
            Sidebar created = new Sidebar(engine, PresentationLifecycleTest.config(), null, null, null);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        LivePage page = (LivePage) SidebarPanelProbe.livePage(panel);
        assertEquals("the aim starts at zero", "0 / " + Fmt.compact(200_000L),
            onEdt(() -> HeroProbe.netText(page.hero)));

        engine.session().addTransaction(
            booked(set + 1L, "Zulrah's scales", 12934, 1, 50_000, 50_000L), 2_000, false);
        onEdt(() ->
        {
            SidebarPanelProbe.refresh(panel);
            return null;
        });
        assertEquals("and counts what came after",
            Fmt.signed(50_000L) + "/" + Fmt.compact(200_000L),
            onEdt(() -> HeroProbe.netText(page.hero)));
    }

    /** Owner 2026-10-01 (F12): the Live hero names the rate window and the Active time policy. */
    @Test
    public void liveHeroNamesItsRateBasisAndActiveTimePolicy() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now - 5L * 60_000L);
        engine.session().addTransaction(booked(now - 4L * 60_000L, "Dragon bones", 1, 2,
            100_000, 200_000L), 2_000, false);
        Sidebar panel = onEdt(() ->
        {
            Sidebar created = new Sidebar(engine, PresentationLifecycleTest.config(), null, null, null);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        LivePage page = (LivePage) SidebarPanelProbe.livePage(panel);
        assertEquals("GP/h over active time",
            onEdt(() -> page.hero.rate.getToolTipText()));
        assertTrue("the clock names the policy: " + onEdt(() -> page.hero.clock.getToolTipText()),
            onEdt(() -> page.hero.clock.getToolTipText()).startsWith("Tracked active time"));
    }

    /**
     * Owner 2026-11-03: a GE offer still on the exchange shows only as the GE count icon, whose
     * tooltip names it; it moves into Recent once it settles. There is no Offers table.
     */
    @Test
    public void openGeOffersShowOnlyInTheGeIconWhileOnTheExchange() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Flipping", now);
        engine.session().addTransaction(booked(now + 1_000L, "Dragon bones", 1, 2, 2_000, 4_000L), 2_000, false);
        LivePage before = page(engine);
        assertTrue("no offers, no GE icon", onEdt(() -> tips(before.recent.header).stream().noneMatch(tip -> tip.contains("Grand Exchange"))));

        Slots ledger = new Slots();
        ledger.observe(new Slots.Slot(0, net.runelite.api.GrandExchangeOfferState.EMPTY, 0, 0, 0, 0, 0));
        engine.noteGeOffer(ledger.observe(new Slots.Slot(0,
            net.runelite.api.GrandExchangeOfferState.SELLING, 560, 100, 0, 180, 0)).get(), "Death rune", now + 2_000L);
        LivePage open = page(engine);
        assertTrue("the GE icon's tooltip names the offer", onEdt(() -> tips(open.recent.header).stream()
            .anyMatch(tip -> tip.contains("Grand Exchange offers still open: 1") && tip.contains("Death rune"))));
        assertTrue("and not in Recent", TableRows.of(open.recent, "RECENT").stream()
            .noneMatch(row -> row.startsWith("Death rune")));
    }

    private static java.util.List<String> tips(java.awt.Container root)
    {
        var out = new java.util.ArrayList<String>();
        for (var child : root.getComponents())
        {
            if (child instanceof javax.swing.JComponent && ((javax.swing.JComponent) child).getToolTipText() != null)
                out.add(((javax.swing.JComponent) child).getToolTipText());
            if (child instanceof java.awt.Container) out.addAll(tips((java.awt.Container) child));
        }
        return out;
    }

    /** Direct controls: Live retains rename in running/paused Grinds; Start and End are on Grinds. */
    @Test
    public void heroControlsFollowFreePlayAndGrindStates() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.ensureSession(now);
        LivePage free = page(engine);
        assertNull("Free play has no duplicate toolbar", onEdt(free::pageBar));
        assertNull("Free play's name is not renamed", onEdt(() -> free.hero.name.getToolTipText()));

        engine.startCustom("Vorkath", now + 1_000L);
        LivePage grind = page(engine);
        assertNull("Grind commands stay on Grinds", onEdt(grind::pageBar));
        assertEquals("Click to rename", onEdt(() -> grind.hero.name.getToolTipText()));

        engine.togglePause(now + 2_000L);
        LivePage paused = page(engine);
        assertEquals("a paused Grind can still be renamed", "Click to rename", onEdt(() -> paused.hero.name.getToolTipText()));
    }

    private static LivePage page(Engine engine) throws Exception
    {
        Sidebar panel = onEdt(() ->
        {
            Sidebar created = new Sidebar(engine, PresentationLifecycleTest.config(), null, null, null);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        return (LivePage) SidebarPanelProbe.livePage(panel);
    }

    @Test
    public void recentListHeaderCountsRowsWithoutADuplicateLedgerShortcut() throws Exception
    {
        LivePage page = pageWithSession(6_400L, null, false);
        List<String> labels = labels(page);
        assertTrue("header copy: " + labels, labels.contains("RECENT \u00b7 2"));
        assertFalse("Ledger is already a tab", labels.contains("Ledger"));
        assertFalse("Recent keeps its total", page.recent.total.getText().isEmpty());
        assertTrue("rows show their names", labels.contains("Dragon bones"));
    }

    @Test
    public void reviewIsAQuietCountIconNeverABanner() throws Exception
    {
        LivePage clean = pageWithSession(6_400L, null, false);
        assertFalse("no review icon when nothing needs a decision", anyContains(labels(clean), "(!)"));
        assertFalse(anyContains(labels(clean), "needs review"));

        LivePage review = pageWithSession(6_400L, null, true);
        assertTrue("the review icon carries the count", labels(review).contains("(!)1"));
        assertFalse("no review banner row", anyContains(labels(review), "item needs review"));
    }

    @Test
    public void logoutShowsLoggedOutWithoutAResumeAction() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now);
        engine.pauseForLifecycle(now + 1_000L);
        Sidebar panel = onEdt(() ->
        {
            Sidebar created = new Sidebar(engine, PresentationLifecycleTest.config(), null, null, null);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        Live out = SidebarPanelProbe.live(panel);
        assertTrue(out.offline);
        assertEquals("LOGGED OUT", LivePage.wordOf(out));
        assertTrue(LivePage.statusTooltip(out).startsWith("Logged out"));

        engine.resume(now + 2_000L, Pause.LIFECYCLE);
        onEdt(() ->
        {
            SidebarPanelProbe.refresh(panel);
            return null;
        });
        assertEquals("the resume cue replaces the logged-out word (F28)", "CALIBRATING",
            LivePage.wordOf(SidebarPanelProbe.live(panel)));
    }

    @Test
    public void factoryResetStartsFromTheStatusGemLikeANewInstall() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now);
        engine.resetData(now + 1_000L);
        Sidebar panel = onEdt(() ->
        {
            Sidebar created = new Sidebar(engine, PresentationLifecycleTest.config(), null, null, null);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        Live fresh = SidebarPanelProbe.live(panel);
        assertFalse("no session after a reset", fresh.present);
        assertTrue("a reset shows the pending resume countdown",
            LivePage.wordOf(fresh).startsWith("RESUMING"));
        assertTrue(LivePage.statusTooltip(fresh).startsWith("Not tracking"));

        LivePage page = (LivePage) SidebarPanelProbe.livePage(panel);
        assertTrue("the gem starts tracking", onEdt(() -> HeroProbe.dotClickable(page.hero)));
        assertFalse("the gem is the start control; no Start button below the hero",
            onEdt(() -> LivePageProbe.hasTrackingButton(page.body())));
        onEdt(() ->
        {
            page.hero.onDot.run();
            return null;
        });
        assertTrue("the gem begins Free play", engine.session() != null && !engine.session().paused);
    }

    @Test
    public void aManualPauseResumesFromTheGemWithoutATrackingButton() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now);
        engine.togglePause(now + 1_000L);
        Sidebar panel = onEdt(() ->
        {
            Sidebar created = new Sidebar(engine, PresentationLifecycleTest.config(), null, null, null);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        LivePage page = (LivePage) SidebarPanelProbe.livePage(panel);
        assertTrue(engine.session().paused);
        assertTrue(onEdt(() -> HeroProbe.dotClickable(page.hero)));
        assertFalse(onEdt(() -> LivePageProbe.hasTrackingButton(page.body())));
        onEdt(() ->
        {
            page.hero.onDot.run();
            return null;
        });
        assertFalse("the gem resumes the same Grind", engine.session().paused);
        assertEquals("Vorkath", engine.session().name());
    }

    @Test
    public void liveNamesTheRunAndFreePlayKeepsItsActivity() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now);

        LiveContext target = new LiveContext(false, null, 0L, PvpState.NONE, "Woodcutting", false, "Goblin", false);
        assertEquals("the named run, never the activity", "Vorkath",
            LivePage.identityOf(Live.capture(engine, now + 1_000L, target)));

        Engine free = PresentationLifecycleTest.engine();
        free.ensureSession(now);
        // Owner live 2026-10-14: free play shows the detected activity label ("Trade").
        LiveContext trade = new LiveContext(false, null, 0L, PvpState.NONE, "Trade", false, "", false);
        assertEquals("Trade", LivePage.identityOf(Live.capture(free, now + 1_000L, trade)));
        LiveContext quiet = new LiveContext(false, null, 0L, PvpState.NONE, "", false, "", false);
        assertEquals("", LivePage.identityOf(Live.capture(free, now + 1_000L, quiet)));
    }

    @Test
    public void idleKeepsTheGrindIdentity() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now);
        Sidebar panel = onEdt(() ->
        {
            Sidebar created = new Sidebar(engine, PresentationLifecycleTest.config(), null, null, null);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        assertEquals("plain running shows no status word", "", LivePage.wordOf(SidebarPanelProbe.live(panel)));
        engine.session().pause(now + 1_000L, Pause.IDLE);
        onEdt(() ->
        {
            SidebarPanelProbe.refresh(panel);
            return null;
        });
        Live idle = SidebarPanelProbe.live(panel);
        assertTrue(idle.idle);
        assertEquals("AWAY", LivePage.wordOf(idle));
        assertEquals("idle never destroys the grind identity", "Vorkath", LivePage.identityOf(idle));
        assertTrue(LivePage.statusTooltip(idle).startsWith("Waiting for activity"));
    }

    @Test
    public void noSessionShowsDashesNeverZeros() throws Exception
    {
        LivePage page = onEdt(() ->
        {
            Sidebar panel = new Sidebar(PresentationLifecycleTest.engine(),
                PresentationLifecycleTest.config(), null, null, null);
            SidebarPanelProbe.refresh(panel);
            return (LivePage) SidebarPanelProbe.livePage(panel);
        });
        List<String> labels = labels(page);
        assertFalse("nothing going on shows no name", anyContains(labels, "Free play") || labels.contains("Just play."));
        assertEquals("\u2014", onEdt(() -> HeroProbe.netText(page.hero)));
        assertEquals("\u2014", onEdt(() -> HeroProbe.cell(page.hero, "GAINS")));
        assertTrue("the empty card names the tracking trigger (F13)",
            labels.contains("Tracking starts with your first gameplay"));
        assertFalse("no fake goal state", anyContains(labels, "TARGET"));
        assertFalse("no fake review state", anyContains(labels, "(!)"));
    }

    @Test
    public void loggedOutWithoutAGrindJustSaysLoggedOut() throws Exception
    {
        LivePage page = onEdt(() ->
        {
            Sidebar panel = new Sidebar(PresentationLifecycleTest.engine(),
                PresentationLifecycleTest.config(), null, null, null);
            panel.bindLoggedIn(() -> false);
            SidebarPanelProbe.refresh(panel);
            assertEquals("LOGGED OUT", LivePage.wordOf(SidebarPanelProbe.live(panel)));
            return (LivePage) SidebarPanelProbe.livePage(panel);
        });
        List<String> labels = labels(page);
        assertFalse("no status name beside the word", anyContains(labels, "Free play"));
        assertFalse(labels.contains("Log in to start tracking"));
    }

    @Test
    public void pvpFactsStayAvailableAndSafeStateNeverRestructuresTheSurface() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Wilderness", now);
        engine.session().addTransaction(booked(now + 1_000L, "Dragon bones", 1, 1, 3_200, 3_200), 2_000, false);
        engine.session().addEncounter(false);

        Sidebar panel = onEdt(() -> new Sidebar(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() ->
        {
            panel.bindPvp(() -> new PvpState(true, true, true, 0L));
            SidebarPanelProbe.refresh(panel);
            return null;
        });
        Live dangerous = SidebarPanelProbe.live(panel);
        assertTrue("client-thread sample reaches presentation", dangerous.skulled);
        assertTrue(dangerous.protectItem);
        assertTrue("a session with a fight keeps its PvP grind context", dangerous.pvp);
        assertEquals("kills/deaths facts stay readable", 0, dangerous.kills);

        onEdt(() ->
        {
            panel.bindPvp(() -> new PvpState(false, false, false, 0L));
            SidebarPanelProbe.refresh(panel);
            return null;
        });
        Live safe = SidebarPanelProbe.live(panel);
        assertFalse(safe.skulled);
        assertTrue("entering a safe boundary never reclassifies the grind", safe.pvp);
        assertEquals("net is stable across the boundary", dangerous.net, safe.net);
    }

    // ---- helpers ----

    private static boolean clickable(java.awt.Component component)
    {
        return java.util.Arrays.stream(component.getMouseListeners())
            .anyMatch(listener -> listener instanceof java.awt.event.MouseAdapter
                && !(listener instanceof javax.swing.ToolTipManager));
    }

    private static LivePage pageWithSession(long net, @Nullable Long target, boolean review) throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now);
        long gains = Math.abs(net) + 100L;
        engine.session().addTransaction(booked(now + 1_000L, "Dragon bones", 1, 2,
            (int) Math.max(1L, gains / 2), gains), 2_000, false);
        engine.session().addTransaction(consumed(now + 2_000L, "Prayer potion(4)", 3, -1, 100, -100L), 2_000, false);
        if (target != null)
        {
            engine.session().setNetTarget(target, 0, 0);
        }
        if (review)
        {
            engine.session().addTransaction(review(now + 3_000L, "Unidentified mineral", 8, 1L), 2_000, false);
        }
        Sidebar panel = onEdt(() ->
        {
            Sidebar created = new Sidebar(engine, PresentationLifecycleTest.config(), null, null, null);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        return (LivePage) SidebarPanelProbe.livePage(panel);
    }


    private static Transaction booked(long at, String name, int itemId, long quantity, int unitPrice, long value)
    {
        return new Transaction(at, Kind.GAIN, Context.GENERIC, "", "Vorkath", true,
            Collections.singletonList(new Flow(itemId, name, quantity, unitPrice, value)),
            Confidence.LIKELY, "Test sample.", null);
    }

    private static Transaction consumed(long at, String name, int itemId, long quantity, int unitPrice, long value)
    {
        return new Transaction(at, Kind.CONSUMPTION, Context.GENERIC, "", "Vorkath",
            true, Collections.singletonList(new Flow(itemId, name, quantity, unitPrice, value)),
            Confidence.LIKELY, "Test sample.", null);
    }

    private static Transaction review(long at, String name, int itemId, long quantity)
    {
        return new Transaction(at, Kind.UNCERTAIN, Context.GENERIC, "", "Vorkath",
            true, Collections.singletonList(new Flow(itemId, name, quantity, 0, 0L)),
            Confidence.UNCERTAIN, "Test sample: awaiting a decision.", null);
    }

    private static Transaction unpriced(long at, String name, int itemId)
    {
        return new Transaction(at, Kind.GAIN, Context.GENERIC, "", "Vorkath", true,
            Collections.singletonList(new Flow(itemId, name, 8, 0, 0L)),
            Confidence.LIKELY, "Test sample.", null);
    }

    /** Both painted regions of a Live page: its bar and its body. */
    private static List<Component> roots(LivePage page)
    {
        List<Component> roots = new ArrayList<>();
        if (page.pageBar() != null)
        {
            roots.add(page.pageBar());
        }
        roots.add(page.body());
        return roots;
    }

    private static List<String> labels(LivePage page)
    {
        List<String> out = new ArrayList<>();
        for (Component root : roots(page))
        {
            walkLabels(root, out);
        }
        return out;
    }

    private static void walkLabels(Component component, List<String> out)
    {
        if (!component.isVisible())
        {
            return;
        }
        if (component instanceof JLabel || component instanceof javax.swing.AbstractButton)
        {
            String text = component instanceof JLabel ? ((JLabel) component).getText()
                : ((javax.swing.AbstractButton) component).getText();
            if (text != null && !text.isEmpty())
            {
                out.add(text);
            }
        }
        if (component instanceof Container)
        {
            for (Component child : ((Container) component).getComponents())
            {
                walkLabels(child, out);
            }
        }
    }

    private static boolean contains(LivePage page, Class<?> type)
    {
        for (Component root : roots(page))
        {
            if (containsIn(root, type))
            {
                return true;
            }
        }
        return false;
    }

    private static boolean containsIn(Component root, Class<?> type)
    {
        if (type.isInstance(root))
        {
            return true;
        }
        if (root instanceof Container)
        {
            for (Component child : ((Container) root).getComponents())
            {
                if (containsIn(child, type))
                {
                    return true;
                }
            }
        }
        return false;
    }

    private static <T> T findIn(Component root, Class<T> type)
    {
        if (type.isInstance(root))
        {
            return type.cast(root);
        }
        if (root instanceof Container)
        {
            for (Component child : ((Container) root).getComponents())
            {
                T found = findIn(child, type);
                if (found != null)
                {
                    return found;
                }
            }
        }
        return null;
    }

    private static int count(LivePage page, Class<?> type)
    {
        int total = 0;
        for (Component root : roots(page))
        {
            total += countIn(root, type);
        }
        return total;
    }

    private static int countIn(Component root, Class<?> type)
    {
        int total = type.isInstance(root) ? 1 : 0;
        if (root instanceof Container)
        {
            for (Component child : ((Container) root).getComponents())
            {
                total += countIn(child, type);
            }
        }
        return total;
    }

    private static boolean anyClassContains(LivePage page, String needle)
    {
        for (Component root : roots(page))
        {
            if (anyClassContainsIn(root, needle))
            {
                return true;
            }
        }
        return false;
    }

    private static boolean anyClassContainsIn(Component root, String needle)
    {
        if (root.getClass().getSimpleName().contains(needle))
        {
            return true;
        }
        if (root instanceof Container)
        {
            for (Component child : ((Container) root).getComponents())
            {
                if (anyClassContainsIn(child, needle))
                {
                    return true;
                }
            }
        }
        return false;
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

    private static boolean anyAccessibleContainsIn(Component root, String needle)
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
                if (anyAccessibleContainsIn(child, needle))
                {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    public void activityNamesUseTheCuratedShortForms()
    {
        assertEquals("KBD", Fmt.activity("King Black Dragon"));
        assertEquals("GE Clerk", Fmt.activity("Grand Exchange Clerk"));
        assertEquals("KQ", Fmt.activity("kalphite queen"));
        assertEquals("ToB (HM)", Fmt.activity("Theatre of Blood (Hard Mode)"));
        assertEquals("CoX (CM)", Fmt.activity("Chambers of Xeric (Challenge Mode)"));
        assertEquals("ToA (Expert)", Fmt.activity("Tombs of Amascut (Expert Mode)"));
        assertEquals("GotR", Fmt.activity("Guardians of the Rift"));
        assertEquals("Nightmare", Fmt.activity("The Nightmare"));
        assertEquals("Hofuthand", Fmt.activity("Hofuthand (weapons and armor)"));
        assertEquals("Vorkath", Fmt.activity("Vorkath"));
    }

    @Test
    public void genericSkillsAndNpcsStayButMagicNeverTitlesFreePlay() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.ensureSession(1_000L);
        Sidebar panel = onEdt(() -> new Sidebar(engine, PresentationLifecycleTest.config(), null, null, null));
        engine.setActivity("Magic");
        assertEquals("", onEdt(panel::activityLabel));
        for (String name : List.of("Woodcutting", "Fishing", "Mining", "Vorkath", "Theatre of Blood"))
        {
            engine.setActivity(name);
            assertEquals("keep generic skills and named activities", name, onEdt(panel::activityLabel));
        }
        engine.startCustom("Magic", 3_000L);
        assertEquals("Magic", LivePage.identityOf(Live.capture(engine, 4_000L, null)));
    }
}
