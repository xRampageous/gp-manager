package com.gpmanager;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;
import net.runelite.api.GrandExchangeOfferState;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static com.gpmanager.MilestoneTest.onEdt;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Owner 2026-12-04: deleting the running run discards it - the Grind or Free play session stops,
 * its receipts leave Net, and nothing is added to Grinds history. Stop and the definition/history
 * deletes keep their existing meaning.
 */
public class DiscardLiveRunTest {
    static final long NOW = 1_800_000_000_000L;
    static final long MINUTE = 60_000L;
    static final int TICKET = 29460;
    LongSupplier clock;

    @Before public void setUp() {
        clock = SafeMath.clock; SafeMath.clock = () -> NOW;
    }

    @After public void tearDown() {
        SafeMath.clock = clock;
    }

    @Test public void discardingALiveGrindStopsItAndKeepsNoHistory() {
        Engine engine = TargetFreshStartTest.engine();
        SavedState.SavedGrind plan = engine.saveGrind("Vorkath", null, null, false);
        assertTrue(engine.startGrind("Vorkath", plan.id(), null, null, NOW));
        TargetFreshStartTest.coins(engine, NOW + 1_000L, 900L);
        Session grind = engine.session();
        assertEquals(900L, engine.metrics(NOW + 2_000L).net);
        assertEquals(900L, GrindsData.allTime(engine, NOW + 2_000L).net);

        assertTrue(engine.discardLive(NOW + 2_000L, grind));

        assertFalse("the Grind stops", engine.customActive());
        assertNotSame(grind, engine.session());
        assertSame("Free play is current again", engine.freePlay(), engine.session());
        assertFalse("Free play resumes", engine.session().paused);
        assertTrue("nothing is added to history", engine.history().isEmpty());
        assertEquals("the receipts leave Net", 0L, engine.metrics(NOW + 2_000L).net);
        assertEquals("and All Time", 0L, GrindsData.allTime(engine, NOW + 2_000L).net);
        assertNotNull("the reusable definition survives", engine.plan(plan.id()));
    }

    @Test public void discardingALiveFreePlayStartsAFreshBaseline() {
        Engine engine = TargetFreshStartTest.engine();
        TargetFreshStartTest.coins(engine, NOW + 1_000L, 1_000L);
        Session old = engine.session();
        assertEquals(1_000L, engine.metrics(NOW + 2_000L).net);

        assertTrue(engine.discardLive(NOW + 2_000L, old));

        Session fresh = engine.session();
        assertNotSame(old, fresh);
        assertSame("the fresh run is Free play", fresh, engine.freePlay());
        assertTrue("nothing is added to history", engine.history().isEmpty());
        assertEquals("the old receipts leave Net", 0L, engine.metrics(NOW + 2_000L).net);
        assertTrue(fresh.transactions().isEmpty());

        TargetFreshStartTest.coins(engine, NOW + 3_000L, 250L);
        assertEquals("the fresh baseline counts from zero", 250L, engine.metrics(NOW + 4_000L).net);
    }

    @Test public void discardIsOfferedOnlyForACurrentRunAndCancelChangesNothing() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        onEdt(() -> {
            engine.ensureSession(NOW);
            TargetFreshStartTest.coins(engine, NOW + 1_000L, 500L);
            engine.startCustom("Vorkath", NOW + 2_000L);
            TargetFreshStartTest.coins(engine, NOW + 3_000L, 400L);
            SidebarPanel panel = RateRestartTest.panel(engine);
            panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);

            new GrindsController(panel).newSession();
            assertEquals("Grind", ShellProbe.sheetTitle(panel.shell));
            assertTrue("the live Grind offers Discard",
                ShellProbe.sheetButtonTexts(panel.shell).contains("Discard"));
            ShellProbe.pressSheet(panel.shell, "Discard");
            assertEquals("Discard Grind?", ShellProbe.sheetTitle(panel.shell));
            assertTrue("the confirmation names the destructive result",
                String.join(" ", ShellProbe.sheetLabelTexts(panel.shell)).contains("nothing is saved"));
            ShellProbe.pressSheet(panel.shell, "Cancel");
            assertTrue("Cancel keeps the Grind", engine.customActive());
            assertEquals(400L, engine.metrics(NOW + 4_000L).net);
            assertTrue(engine.history().isEmpty());

            new GrindsController(panel).newSession();
            ShellProbe.pressSheet(panel.shell, "Discard");
            ShellProbe.pressSheet(panel.shell, "Discard");
            assertFalse("the Grind is gone", engine.customActive());
            assertTrue(engine.history().isEmpty());
            assertEquals("only the Grind's receipts leave Net", 500L, engine.metrics(NOW + 4_000L).net);
            new GrindsController(panel).newSession();
            assertEquals("the current run is Free play again", "Session", ShellProbe.sheetTitle(panel.shell));
            assertTrue("the fresh Free play is itself current",
                ShellProbe.sheetButtonTexts(panel.shell).contains("Discard"));
            return null;
        });
    }

    @Test public void freePlayOffersDiscardOnlyWhileItIsCurrentAndNeverOnHistoryRows() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        onEdt(() -> {
            SidebarPanel panel = RateRestartTest.panel(engine);
            panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);
            new GrindsController(panel).newSession();
            assertEquals("Session", ShellProbe.sheetTitle(panel.shell));
            assertFalse("no current run, no Discard",
                ShellProbe.sheetButtonTexts(panel.shell).contains("Discard"));
            ShellProbe.pressSheet(panel.shell, "Cancel");

            engine.ensureSession(NOW);
            TargetFreshStartTest.coins(engine, NOW + 1_000L, 700L);
            SidebarPanelProbe.refresh(panel);
            new GrindsController(panel).newSession();
            assertEquals("Session", ShellProbe.sheetTitle(panel.shell));
            assertTrue("the live session offers Discard",
                ShellProbe.sheetButtonTexts(panel.shell).contains("Discard"));
            ShellProbe.pressSheet(panel.shell, "Discard");
            assertEquals("Discard session?", ShellProbe.sheetTitle(panel.shell));
            assertTrue("the confirmation names the destructive result",
                String.join(" ", ShellProbe.sheetLabelTexts(panel.shell)).contains("fresh Free play"));
            ShellProbe.pressSheet(panel.shell, "Discard");
            assertTrue(engine.history().isEmpty());
            assertEquals(0L, engine.metrics(NOW + 2_000L).net);

            engine.startCustom("Old", NOW + 3_000L);
            engine.finishCustom(NOW + 4_000L);
            SidebarPanelProbe.refresh(panel);
            String id = engine.history().get(0).id();
            Table.Row row = SidebarPanelProbe.previousRow(panel, id);
            assertNotNull(row);
            List<String> labels = row.menu.stream().map(menu -> menu.label)
                .collect(java.util.stream.Collectors.toList());
            assertFalse("a history row never offers Discard: " + labels, labels.contains("Discard"));
            return null;
        });
    }

    /** HIGH: the sheet is not modal, so Stop can land while its confirmation is open. */
    @Test public void stopAfterTheConfirmOpensKeepsTheGrindAndTheFreePlay() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        onEdt(() -> {
            engine.ensureSession(NOW);
            TargetFreshStartTest.coins(engine, NOW + 1_000L, 500L);
            engine.startCustom("Vorkath", NOW + 2_000L);
            TargetFreshStartTest.coins(engine, NOW + 3_000L, 400L);
            SidebarPanel panel = RateRestartTest.panel(engine);
            panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);

            new GrindsController(panel).newSession();
            ShellProbe.pressSheet(panel.shell, "Discard");
            assertEquals("Discard Grind?", ShellProbe.sheetTitle(panel.shell));
            new GrindsController(panel).endGrind();
            assertFalse("the Grind was stopped", engine.customActive());
            Session free = engine.session();
            assertEquals("the stopped Grind stays in history", 1, engine.history().size());
            assertEquals("the Free play keeps its receipts", 500L, engine.metrics(NOW + 4_000L).net);

            ShellProbe.pressSheet(panel.shell, "Discard");
            assertSame("the stale confirmation must not discard Free play", free, engine.session());
            assertEquals("no receipt leaves", 500L, engine.metrics(NOW + 4_000L).net);
            assertEquals("the Grind stays in history", 1, engine.history().size());
            return null;
        });
    }

    /** HIGH: Stop can land between opening the Grind sheet and its first Discard press. */
    @Test public void stopBeforeTheFirstDiscardPressMakesTheSheetStale() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        onEdt(() -> {
            engine.ensureSession(NOW);
            TargetFreshStartTest.coins(engine, NOW + 1_000L, 500L);
            engine.startCustom("Vorkath", NOW + 2_000L);
            TargetFreshStartTest.coins(engine, NOW + 3_000L, 400L);
            SidebarPanel panel = RateRestartTest.panel(engine);
            panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);

            new GrindsController(panel).newSession();
            assertEquals("Grind", ShellProbe.sheetTitle(panel.shell));
            new GrindsController(panel).endGrind();
            Session free = engine.session();
            assertFalse("the Grind was stopped", engine.customActive());
            ShellProbe.pressSheet(panel.shell, "Discard");
            assertEquals("a stopped run opens no confirmation", "", ShellProbe.sheetTitle(panel.shell));
            assertSame("Free play is untouched", free, engine.session());
            assertEquals("the Grind stays in history", 1, engine.history().size());
            return null;
        });
    }

    /** MEDIUM: a paused Free play is current and must still offer Discard. */
    @Test public void pausedFreePlayStillOffersDiscard() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        onEdt(() -> {
            engine.ensureSession(NOW);
            TargetFreshStartTest.coins(engine, NOW + 1_000L, 700L);
            engine.togglePause(NOW + 2_000L);
            assertFalse("Free play is paused", engine.live());
            SidebarPanel panel = RateRestartTest.panel(engine);
            panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);

            new GrindsController(panel).newSession();
            assertEquals("Session", ShellProbe.sheetTitle(panel.shell));
            assertTrue("a paused Free play offers Discard",
                ShellProbe.sheetButtonTexts(panel.shell).contains("Discard"));
            ShellProbe.pressSheet(panel.shell, "Discard");
            assertEquals("Discard session?", ShellProbe.sheetTitle(panel.shell));
            ShellProbe.pressSheet(panel.shell, "Discard");
            assertTrue(engine.history().isEmpty());
            assertEquals(0L, engine.metrics(NOW + 3_000L).net);
            assertEquals(0L, GrindsData.allTime(engine, NOW + 3_000L).net);
            return null;
        });
    }

    /** A paused Grind is still current and must still offer Discard. */
    @Test public void pausedGrindStillOffersDiscard() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        onEdt(() -> {
            engine.ensureSession(NOW);
            TargetFreshStartTest.coins(engine, NOW + 1_000L, 500L);
            engine.startCustom("Vorkath", NOW + 2_000L);
            TargetFreshStartTest.coins(engine, NOW + 3_000L, 400L);
            engine.togglePause(NOW + 4_000L);
            assertFalse("the Grind is paused", engine.live());
            SidebarPanel panel = RateRestartTest.panel(engine);
            panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);

            new GrindsController(panel).newSession();
            assertEquals("Grind", ShellProbe.sheetTitle(panel.shell));
            assertTrue("a paused Grind offers Discard",
                ShellProbe.sheetButtonTexts(panel.shell).contains("Discard"));
            ShellProbe.pressSheet(panel.shell, "Discard");
            assertEquals("Discard Grind?", ShellProbe.sheetTitle(panel.shell));
            ShellProbe.pressSheet(panel.shell, "Discard");
            assertFalse("the Grind is gone", engine.customActive());
            assertTrue(engine.history().isEmpty());
            assertEquals("only the Grind's receipts leave Net", 500L,
                engine.metrics(NOW + 5_000L).net);
            return null;
        });
    }

    /** A raid hides Discard in the sheet too, and it returns once the raid ends. */
    @Test public void aRaidHidesDiscardUntilItEnds() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        onEdt(() -> {
            engine.ensureSession(NOW);
            TargetFreshStartTest.coins(engine, NOW + 1_000L, 500L);
            engine.raids.active = engine.raids.start(2, "Tombs of Amascut", NOW + 1_500L, false);
            SidebarPanel panel = RateRestartTest.panel(engine);
            panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);

            new GrindsController(panel).newSession();
            assertEquals("Session", ShellProbe.sheetTitle(panel.shell));
            assertFalse("a raid hides Discard",
                ShellProbe.sheetButtonTexts(panel.shell).contains("Discard"));

            engine.raids.end(NOW + 2_000L);
            new GrindsController(panel).newSession();
            assertTrue("after the raid Discard is offered again",
                ShellProbe.sheetButtonTexts(panel.shell).contains("Discard"));
            return null;
        });
    }

    /** The sheet takes its kind from the one captured current run, never a stale parameter. */
    @Test public void sheetKindFollowsTheCurrentRun() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        onEdt(() -> {
            engine.ensureSession(NOW);
            TargetFreshStartTest.coins(engine, NOW + 1_000L, 500L);
            SidebarPanel panel = RateRestartTest.panel(engine);
            panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);

            new GrindsController(panel).newSession();
            assertEquals("Free play opens the Session sheet", "Session",
                ShellProbe.sheetTitle(panel.shell));
            assertTrue("Free play offers Targets",
                ShellProbe.sheetButtonTexts(panel.shell).contains("Target\u2026"));
            assertTrue("Free play's help names Recent",
                String.join(" ", ShellProbe.sheetLabelTexts(panel.shell)).contains("Recent"));
            ShellProbe.pressSheet(panel.shell, "Cancel");

            engine.startCustom("Vorkath", NOW + 2_000L);
            SidebarPanelProbe.refresh(panel);
            new GrindsController(panel).newSession();
            assertEquals("the Grind opens the Grind sheet", "Grind",
                ShellProbe.sheetTitle(panel.shell));
            assertFalse("a Grind has no Free play Targets",
                ShellProbe.sheetButtonTexts(panel.shell).contains("Target\u2026"));
            assertTrue("the Grind help names GP/h",
                String.join(" ", ShellProbe.sheetLabelTexts(panel.shell)).contains("GP/h"));
            return null;
        });
    }

    /** Free play's All time and every saved copy survive a Discard correctly. */
    @Test public void freePlayDiscardResetsAllTimeAndKeepsSavedCopies() {
        Engine engine = TargetFreshStartTest.engine();
        TargetFreshStartTest.coins(engine, NOW + 1_000L, 1_000L);
        assertEquals(1_000L, GrindsData.allTime(engine, NOW + 2_000L).net);
        Session run = engine.session();
        SavedState.SavedSession copy = engine.captureLiveSession(run, null, NOW + 2_000L);
        String copyId = engine.saveLiveSession(null, copy);

        assertTrue(engine.discardLive(NOW + 2_000L, run));

        assertEquals("All time forgets the discarded receipts", 0L,
            GrindsData.allTime(engine, NOW + 2_000L).net);
        assertNotNull("a saved copy survives", engine.savedSession(copyId));
        TargetFreshStartTest.coins(engine, NOW + 3_000L, 250L);
        assertEquals("the fresh baseline counts from zero", 250L,
            GrindsData.allTime(engine, NOW + 4_000L).net);
    }

    /** A raid owns the live run's receipts, so Discard waits until the raid ends. */
    @Test public void discardIsRefusedWhileARaidIsActive() {
        Engine engine = TargetFreshStartTest.engine();
        Session run = engine.session();
        TargetFreshStartTest.coins(engine, NOW + 1_000L, 500L);
        engine.raids.active = engine.raids.start(2, "Tombs of Amascut", NOW + 1_500L, false);

        assertFalse("a raid refuses the discard", engine.discardLive(NOW + 2_000L, run));

        assertSame("the run is untouched", run, engine.session());
        assertEquals("its receipts stay booked", 500L, engine.metrics(NOW + 2_000L).net);
        assertTrue("nothing enters history", engine.history().isEmpty());

        engine.raids.end(NOW + 3_000L);
        assertTrue("Discard works again after the raid", engine.discardLive(NOW + 3_000L, run));
        assertFalse(engine.customActive());
        assertEquals("the receipts leave the fresh run", 0L, engine.metrics(NOW + 4_000L).net);
    }

    /** Pending dispenser/bank evidence belongs to the discarded run, never the fresh one. */
    @Test public void discardDropsAPendingBagAwardAndBankPaidFee() {
        Engine engine = ReviewFixesTest.engine();
        TargetFreshStartTest.coins(engine, NOW + 1_000L, 500L);
        engine.noteBagReward(Map.of(AgilityBagRewardTest.ANGLERFISH, 3L), NOW + 1_500L);
        var fee = engine.events.put(Inbox.FEE, -1, 500L, 10, "Reclaim fee (bank)");

        assertTrue(engine.discardLive(NOW + 2_000L, engine.session()));
        engine.setBaseline(FixtureReads.empty());

        engine.fee(fee, NOW + 3_000L);
        List<Transaction> published = new ArrayList<>();
        engine.settle(new Snapshot(Map.of(TICKET, 1L)), NOW + 3_000L, published::add);

        assertTrue("no old evidence books into the fresh run", engine.session().transactions().isEmpty());
        assertTrue("and nothing is published", published.isEmpty());
        assertEquals(0L, engine.metrics(NOW + 4_000L).net);
    }

    @Test public void discardRequiresTheCurrentRunAndADoubleDiscardRefuses() {
        Engine idle = PresentationLifecycleTest.engine();
        assertNull(idle.session());
        assertFalse("no current run", idle.discardLive(NOW, null));
        assertFalse("no current run", idle.discardLive(NOW,
            new Session("Ghost", NOW, SessionMode.GENERAL)));

        Engine engine = TargetFreshStartTest.engine();
        Session old = engine.session();
        TargetFreshStartTest.coins(engine, NOW + 1_000L, 300L);
        assertTrue(engine.discardLive(NOW + 2_000L, old));
        Session fresh = engine.session();
        assertNotSame(old, fresh);
        assertFalse("the same target cannot discard the fresh run",
            engine.discardLive(NOW + 3_000L, old));
        assertSame("the fresh run stays", fresh, engine.session());
        assertTrue(engine.history().isEmpty());
        assertEquals(0L, engine.metrics(NOW + 3_000L).net);

        Engine swapped = TargetFreshStartTest.engine();
        Session free = swapped.session();
        swapped.startCustom("Vorkath", NOW + 1_000L);
        Session grind = swapped.session();
        assertFalse("a stale Free play target cannot discard the Grind",
            swapped.discardLive(NOW + 2_000L, free));
        assertSame(grind, swapped.session());
    }

    @Test public void aClosedExpectedRunIsRefused() {
        Engine engine = TargetFreshStartTest.engine();
        Session run = engine.session();
        TargetFreshStartTest.coins(engine, NOW + 1_000L, 300L);
        run.close(NOW + 1_500L);

        assertFalse(engine.discardLive(NOW + 2_000L, run));

        assertSame("the closed run is untouched", run, engine.session());
        assertEquals(300L, engine.metrics(NOW + 2_000L).net);
        assertTrue(engine.history().isEmpty());
    }

    /** A restore can leave a closed custom behind; the live Free play must still discard. */
    @Test public void aLingeringClosedCustomDoesNotBlockTheFreePlayDiscard() {
        Engine engine = TargetFreshStartTest.engine();
        Session free = engine.freePlay();
        TargetFreshStartTest.coins(engine, NOW + 1_000L, 500L);
        Session closed = new Session("Closed Grind", NOW, SessionMode.AUTO);
        closed.grind = true; closed.close(NOW + 1_500L);
        engine.restore(new SavedState(free, closed, new ArrayList<>()), NOW + 2_000L);
        assertSame("the open Free play is current", free, engine.session());
        assertFalse(engine.customActive());

        assertTrue(engine.discardLive(NOW + 3_000L, free));

        Session fresh = engine.session();
        assertNotSame(free, fresh);
        assertSame("the fresh run is Free play", fresh, engine.freePlay());
        assertTrue(engine.history().isEmpty());
        assertEquals(0L, engine.metrics(NOW + 3_000L).net);
    }

    @Test public void discardDoesNotResurrectAfterSaveAndReload() {
        Engine engine = TargetFreshStartTest.engine();
        SavedState.SavedGrind plan = engine.saveGrind("Vorkath", null, null, false);
        assertTrue(engine.startGrind("Vorkath", plan.id(), null, null, NOW));
        TargetFreshStartTest.coins(engine, NOW + 1_000L, 900L);
        assertTrue(engine.discardLive(NOW + 2_000L, engine.session()));

        Engine restored = PresentationLifecycleTest.engine();
        restored.restore(Copy.copy(engine.savedState()), NOW + 3_000L);

        assertFalse(restored.customActive());
        assertSame("the restarted run is Free play", restored.freePlay(), restored.session());
        assertTrue("history does not resurrect the discarded run", restored.history().isEmpty());
        assertEquals(0L, restored.metrics(NOW + 4_000L).net);
        assertTrue("the discarded Grind's lineage is gone", restored.session().grindId().isEmpty());
        assertNotNull("the reusable definition survives", restored.plan(plan.id()));
    }

    /**
     * Residual (documented, owner approval needed before a fix): Discard removes the receipts but
     * not their durable tracked basis, exactly like an existing history Delete. A later sale still
     * spends that basis; this test characterizes today's Net rather than asserting a desired one.
     */
    @Test public void discardedAcquisitionLeavesTrackedBasisForALaterSale() {
        JsonCodec.bind(new Gson());
        final int item = 1203;
        Engine engine = new Engine(changes -> {
            var result = new ArrayList<Flow>();
            changes.forEach((id, quantity) -> result.add(new Flow(id,
                id == 995 ? "Coins" : "Iron dagger", quantity, id == 995 ? 1 : 100,
                quantity * (id == 995 ? 1 : 100),
                id == 995 ? PriceSource.FACE_VALUE : PriceSource.GRAND_EXCHANGE)));
            return result;
        }, new TransactionClassifier(), ReviewFixesTest.CONFIG);
        engine.startCustom("Residual basis", NOW);
        engine.session().addTransaction(Tx.of(NOW + 1, TransactionType.GAIN, Context.GENERIC, "",
            true, List.of(new Flow(item, "Iron dagger", 1, 0, 0, PriceSource.UNPRICED))), 2_000,
            false);
        engine.recheck();
        assertEquals(1, engine.basis.known(item).availableQty);
        assertEquals(100, engine.basis.known(item).availableBasisGp);

        assertTrue(engine.discardLive(NOW + 2, engine.session()));
        assertEquals("Discard does not reverse the durable basis pool", 1,
            engine.basis.known(item).availableQty);

        engine.setBaseline(new Snapshot(Map.of(item, 1L, 995, 10_000L)));
        var slots = new OfferSlots();
        slots.observe(new OfferSlots.Slot(0, GrandExchangeOfferState.EMPTY, 0, 0, 0, 0, 0));
        engine.noteGeOffer(slots.observe(new OfferSlots.Slot(0, GrandExchangeOfferState.SELLING,
            item, 1, 0, 150, 0)).get(), "Iron dagger", NOW + 600);
        settleSale(engine, Map.of(995, 10_000L), NOW + 1_200);
        engine.noteGeOffer(slots.observe(new OfferSlots.Slot(0, GrandExchangeOfferState.SOLD,
            item, 1, 1, 150, 147)).get(), "Iron dagger", NOW + 3_600);
        settleSale(engine, Map.of(995, 10_147L), NOW + 4_200);

        assertEquals("the later sale still spends the surviving basis", 100,
            engine.marketRows().get(0).basisUsed);
        assertEquals(47, engine.marketRows().get(0).realizedResultGp);
        assertEquals("the surviving basis still discounts the later sale", 47,
            engine.metrics(NOW + 6_000L).net);
    }

    private static void settleSale(Engine engine, Map<Integer, Long> inventory, long at) {
        engine.markDirty();
        for (int tick = 0; tick < 3; tick++)
            engine.processIfDirty(new Snapshot(inventory), at + tick * 600, null);
    }
}
