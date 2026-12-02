package com.gpmanager;

import com.google.gson.Gson;
import java.util.function.LongSupplier;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static com.gpmanager.MilestoneTest.onEdt;
import static com.gpmanager.TargetFreshStartTest.*;
import static org.junit.Assert.*;

/** Optional saved Live sessions never become another owner of counted money. */
public class SavedSessionTest {
    LongSupplier clock;
    @Before public void setUp() { clock = SafeMath.clock; JsonCodec.bind(new Gson()); }
    @After public void tearDown() { SafeMath.clock = clock; }

    @Test public void laterBookingsCorrectionsAndWholeRunViewsCannotChangeTheSavedCopy() throws Exception {
        onEdt(() -> {
            Engine engine = window();
            coins(engine, MINUTE + 10L, -100L);
            Session source = engine.session();
            String cost = source.transactions().get(2).id();
            String id = EngineProbe.saveLiveSession(engine, source, source.sessionStartAt, 2L * MINUTE);
            Session saved = engine.saved(id);
            assertEquals(400L, saved.metrics(0L).net);
            assertNotSame(source.transactions().get(1), saved.transactions().get(0));
            assertTrue(FixtureReads.correct(engine, cost, Correction.IGNORE, "owner correction"));
            coins(engine, 2L * MINUTE + 5L, 600L);
            engine.showWholeRun();
            assertEquals(2_100L, engine.metrics(3L * MINUTE).net);
            assertEquals(400L, saved.metrics(3L * MINUTE).net);
            assertEquals(MINUTE, saved.elapsed(3L * MINUTE));
            FixtureReads.LedgerView ledger = FixtureReads.ledger(engine, 3L * MINUTE,
                    new LedgerData.Entry(LedgerData.Scope.HISTORY, id, saved.name()));
            assertEquals(400L, ledger.net);
            assertTrue(ledger.balanced);
            assertEquals(2_100L, GrindsData.allTime(engine, 3L * MINUTE).net);
            return null;
        });
    }

    @Test public void aLinkedSavedCopyKeepsItsGrindAfterReloadEvenIfTheTransientFlagIsCleared() throws Exception {
        onEdt(() -> {
            Engine engine = engine();
            engine.ensureSession(0L);
            SavedState.SavedGrind plan = engine.saveGrind("Test", null, null, false);
            engine.startGrind("Test", plan.id(), null, null, 5L);
            coins(engine, 6L, 1_700L);
            String id = EngineProbe.saveLiveSession(engine, engine.session(), null, 2L * MINUTE);
            engine.savedSession(id).session.grind = false;
            Gson gson = new Gson();
            SavedState disk = gson.fromJson(gson.toJson(engine.exportState()), SavedState.class);
            Engine loaded = engine();
            loaded.restoreProfile("linked-saved", disk, 3L * MINUTE);
            GrindsData data = GrindsData.capture(loaded, 3L * MINUTE);
            GrindsData.Activity linked = SidebarPanelProbe.activity(data, plan.id());
            assertNotNull("the Test plan keeps its saved row", linked);
            assertTrue("the saved row is under Test",
                linked.runs.stream().anyMatch(run -> run.session.equals(id) && run.saved && !run.general));
            assertNull("it is not in Free play",
                SidebarPanelProbe.activity(data, "free") == null ? null
                    : SidebarPanelProbe.activity(data, "free").runs.stream()
                        .filter(run -> run.session.equals(id)).findFirst().orElse(null));
            return null;
        });
    }

    @Test public void aSavedFreePlaySessionStaysFreePlayAfterReload() throws Exception {
        onEdt(() -> {
            Engine engine = window();
            String id = EngineProbe.saveLiveSession(engine, engine.session(), engine.session().sessionStartAt, 2L * MINUTE);
            engine.savedSession(id).session.grind = false;
            Gson gson = new Gson();
            SavedState disk = gson.fromJson(gson.toJson(engine.exportState()), SavedState.class);
            Engine loaded = engine();
            loaded.restoreProfile("free-saved", disk, 3L * MINUTE);
            GrindsData data = GrindsData.capture(loaded, 3L * MINUTE);
            assertTrue("the copy stays Free play",
                SidebarPanelProbe.activity(data, "free").runs.stream()
                    .anyMatch(run -> run.session.equals(id) && run.saved && run.general));
            assertNull("there is no Other bucket", SidebarPanelProbe.activity(data, "other"));
            return null;
        });
    }

    @Test public void anUnlinkedCustomSavedCopyStaysOtherAfterReload() throws Exception {
        onEdt(() -> {
            Engine engine = engine();
            engine.ensureSession(0L);
            engine.startCustom("Ad hoc", 5L);
            coins(engine, 6L, 900L);
            String id = EngineProbe.saveLiveSession(engine, engine.session(), null, 2L * MINUTE);
            assertTrue("the unlinked custom starts as a Grind", engine.saved(id).grind);
            Gson gson = new Gson();
            SavedState disk = gson.fromJson(gson.toJson(engine.exportState()), SavedState.class);
            Engine loaded = engine();
            loaded.restoreProfile("other-saved", disk, 3L * MINUTE);
            assertTrue("reload preserves the custom flag", loaded.saved(id).grind);
            GrindsData data = GrindsData.capture(loaded, 3L * MINUTE);
            assertTrue("the custom stays Other",
                SidebarPanelProbe.activity(data, "other").runs.stream()
                    .anyMatch(run -> run.session.equals(id) && run.saved && !run.general));
            assertTrue("and never enters Free play",
                SidebarPanelProbe.activity(data, "free").runs.stream()
                    .noneMatch(run -> run.session.equals(id)));
            return null;
        });
    }

    @Test public void aFreePlaySessionNamedTestStaysFreePlay() throws Exception {
        onEdt(() -> {
            Engine engine = engine();
            engine.ensureSession(0L);
            engine.session().rename("Test");
            coins(engine, 6L, 300L);
            String id = EngineProbe.saveLiveSession(engine, engine.session(), null, 2L * MINUTE);
            GrindsData data = GrindsData.capture(engine, 3L * MINUTE);
            assertTrue("the name alone never creates a Grind",
                SidebarPanelProbe.activity(data, "free").runs.stream()
                    .anyMatch(run -> run.session.equals(id) && run.general));
            assertNull("there is no Other bucket", SidebarPanelProbe.activity(data, "other"));
            return null;
        });
    }

    @Test public void aSavedFreePlayCopyIsNamedSession() throws Exception {
        onEdt(() -> {
            Engine engine = window();
            String id = EngineProbe.saveLiveSession(engine, engine.session(), engine.session().sessionStartAt, 2L * MINUTE);
            assertEquals("Session", engine.saved(id).name());
            GrindsData data = GrindsData.capture(engine, 2L * MINUTE);
            assertTrue("PREVIOUS rows use Session",
                SidebarPanelProbe.activity(data, "free").runs.stream()
                    .anyMatch(run -> run.saved && "Session".equals(run.name)));
            engine.savedSession(id).session.rename("Free play session");

            SavedState.SavedGrind plan = engine.saveGrind("Test", null, null, false);
            engine.showWholeRun();
            engine.startGrind("Test", plan.id(), null, null, 4L * MINUTE);
            coins(engine, 5L * MINUTE, 700L);
            String linked = EngineProbe.saveLiveSession(engine, engine.session(), null, 6L * MINUTE);
            engine.savedSession(linked).session.grind = false;
            engine.savedSession(linked).session.rename("Free play session");

            Gson gson = new Gson();
            SavedState disk = gson.fromJson(gson.toJson(engine.exportState()), SavedState.class);
            Engine loaded = engine();
            loaded.restoreProfile("session-name", disk, 7L * MINUTE);
            assertEquals("an older copy migrates to Session", "Session", loaded.saved(id).name());
            assertFalse("the linked guard fixture has no transient Grind flag",
                loaded.saved(linked).grind);
            assertTrue("the linked guard fixture stays linked", loaded.saved(linked).isLinked());
            assertEquals("a linked saved Grind copy keeps its name",
                "Free play session", loaded.saved(linked).name());
            return null;
        });
    }

    @Test public void savedEntriesRoundTripAndStayWithTheirProfile() throws Exception {
        onEdt(() -> {
            Engine engine = window();
            Session source = engine.session();
            String id = EngineProbe.saveLiveSession(engine, source, source.sessionStartAt, 2L * MINUTE);
            Gson gson = new Gson();
            SavedState disk = gson.fromJson(gson.toJson(engine.exportState()), SavedState.class);
            Engine loaded = engine();
            loaded.restoreProfile("saved-owner", disk, 3L * MINUTE);
            assertEquals(500L, loaded.saved(id).metrics(0L).net);
            assertEquals(1_500L, GrindsData.allTime(loaded, 3L * MINUTE).net);
            assertTrue(FixtureReads.ledger(loaded, 3L * MINUTE,
                    new LedgerData.Entry(LedgerData.Scope.HISTORY, id, "Saved")).balanced);
            loaded.restoreProfile("another-owner", new SavedState(), 4L * MINUTE);
            assertTrue(loaded.saved.isEmpty());
            assertNull(loaded.saved(id));
            loaded.restoreProfile("saved-owner", disk, 5L * MINUTE);
            assertEquals(500L, loaded.saved(id).metrics(0L).net);
            return null;
        });
    }

    @Test public void restoredCopiesCleanNullRowsAndFlowsWithoutChangingValidReceipts() throws Exception {
        onEdt(() -> {
            Engine original = window();
            Session source = original.session();
            String id = EngineProbe.saveLiveSession(original, source, source.sessionStartAt, 2L * MINUTE);
            Gson gson = JsonCodec.gson();
            String canonical = gson.toJson(source.transactions());
            String receipt = gson.toJson(original.saved(id).transactions().get(0));
            var json = gson.toJsonTree(original.exportState()).getAsJsonObject();
            var saved = json.getAsJsonArray("savedSessions").get(0).getAsJsonObject()
                    .getAsJsonObject("session");
            var rows = saved.getAsJsonArray("transactions");
            rows.add(com.google.gson.JsonNull.INSTANCE);
            rows.get(0).getAsJsonObject().getAsJsonArray("flows").add(com.google.gson.JsonNull.INSTANCE);
            Engine loaded = engine();
            loaded.restoreProfile("copy-cleanup", gson.fromJson(json, SavedState.class), 3L * MINUTE);
            Session copy = loaded.saved(id);
            FixtureReads.LedgerView ledger = FixtureReads.ledger(loaded, 3L * MINUTE,
                    new LedgerData.Entry(LedgerData.Scope.HISTORY, id, copy.name()));
            assertTrue(ledger.readonly);
            assertTrue(ledger.balanced);
            assertEquals(500L, ledger.net);
            assertEquals(1, copy.transactions().size());
            assertEquals(receipt, gson.toJson(copy.transactions().get(0)));
            assertEquals(canonical, gson.toJson(loaded.session().transactions()));
            assertEquals(1_500L, GrindsData.allTime(loaded, 3L * MINUTE).net);
            Engine reloaded = engine();
            reloaded.restoreProfile("copy-cleanup", loaded.exportState(), 4L * MINUTE);
            assertEquals(receipt, gson.toJson(reloaded.saved(id).transactions().get(0)));
            assertEquals(500L, FixtureReads.ledger(reloaded, 4L * MINUTE,
                    new LedgerData.Entry(LedgerData.Scope.HISTORY, id, copy.name())).net);
            reloaded.restoreProfile("other-owner", new SavedState(), 5L * MINUTE);
            assertNull(reloaded.saved(id));
            assertEquals(0L, GrindsData.allTime(reloaded, 5L * MINUTE).net);
            return null;
        });
    }

    @Test public void restoredCopiesWithMissingFlowsKeepTheirBookedAmounts() throws Exception {
        onEdt(() -> {
            Engine original = window();
            Session source = original.session();
            String id = EngineProbe.saveLiveSession(original, source, source.sessionStartAt, 2L * MINUTE);
            Gson gson = JsonCodec.gson();
            String canonical = gson.toJson(source.transactions());
            String receiptId = original.saved(id).transactions().get(0).id();
            for (boolean explicitNull : new boolean[]{false, true}) {
                var json = gson.toJsonTree(original.exportState()).getAsJsonObject();
                var receipt = json.getAsJsonArray("savedSessions").get(0).getAsJsonObject()
                        .getAsJsonObject("session").getAsJsonArray("transactions").get(0).getAsJsonObject();
                if (explicitNull) receipt.add("flows", com.google.gson.JsonNull.INSTANCE);
                else receipt.remove("flows");
                Engine loaded = engine();
                loaded.restoreProfile("missing-copy-flows", gson.fromJson(json, SavedState.class), 3L * MINUTE);
                Session copy = loaded.saved(id);
                assertEquals(500L, copy.metrics(3L * MINUTE).net);
                Transaction row = copy.transactions().get(0);
                assertEquals(receiptId, row.id());
                assertTrue(row.flows().isEmpty());
                assertEquals(500L, row.revenue());
                assertEquals(0L, row.costs());
                FixtureReads.LedgerView ledger = FixtureReads.ledger(loaded, 3L * MINUTE,
                        new LedgerData.Entry(LedgerData.Scope.HISTORY, id, copy.name()));
                assertTrue(ledger.readonly);
                assertTrue(ledger.balanced);
                assertEquals(500L, ledger.net);
                assertEquals(canonical, gson.toJson(loaded.session().transactions()));
                assertEquals(1_500L, GrindsData.allTime(loaded, 3L * MINUTE).net);
            }
            return null;
        });
    }

    @Test public void deletingACopyKeepsCanonicalBookingsAndProfileResetClearsCopies() throws Exception {
        onEdt(() -> {
            Engine engine = window();
            Session source = engine.session();
            String id = EngineProbe.saveLiveSession(engine, source, source.sessionStartAt, 2L * MINUTE);
            assertTrue(engine.deleteHistory(id));
            assertNull(engine.saved(id));
            assertEquals(1_500L, engine.metrics(2L * MINUTE).net);
            assertEquals(2, source.transactions().size());
            assertFalse(engine.deleteHistory(id));
            EngineProbe.saveLiveSession(engine, source, source.sessionStartAt, 2L * MINUTE);
            engine.resetData(3L * MINUTE);
            assertTrue(engine.saved.isEmpty());
            return null;
        });
    }

    @Test public void targetPauseAndRateRestartAreFrozenWithoutMutatingTheRunningTarget() throws Exception {
        onEdt(() -> {
            Engine engine = engine();
            engine.setTargets(10_000L, HOUR, MINUTE);
            coins(engine, MINUTE + 5L, 500L);
            engine.togglePause(2L * MINUTE);
            Session source = engine.session();
            LiveSnapshot before = live(engine, 3L * MINUTE);
            String id = EngineProbe.saveLiveSession(engine, source, source.sessionStartAt, 3L * MINUTE);
            assertEquals(MINUTE, engine.saved(id).elapsed(10L * MINUTE));
            assertEquals(before.goal.current, live(engine, 3L * MINUTE).goal.current);
            assertEquals(before.goal.remaining, live(engine, 3L * MINUTE).goal.remaining);
            assertTrue(source.paused);
            engine.togglePause(3L * MINUTE);
            EngineProbe.restartRate(engine, 4L * MINUTE, true);
            String rateId = EngineProbe.saveLiveSession(engine, source, source.sessionStartAt, 5L * MINUTE);
            assertEquals(MINUTE, engine.saved(rateId).elapsed(10L * MINUTE));
            assertEquals(30_000L, engine.saved(rateId).metrics(0L).rate);
            assertEquals(500L, GrindsData.allTime(engine, 5L * MINUTE).net);
            return null;
        });
    }

    @Test public void repeatedCopiesStayBoundedAndDoNotAffectGrindBestsOrAllTime() throws Exception {
        onEdt(() -> {
            Engine engine = new Engine(deltas -> java.util.Collections.emptyList(), new TransactionClassifier(),
                    new GpManagerConfig() { public int maxHistorySessions() { return 1; } });
            engine.startCustom("Vorkath", 0L);
            coins(engine, 5L, 500L);
            Session source = engine.session();
            String first = EngineProbe.saveLiveSession(engine, source, null, MINUTE);
            coins(engine, MINUTE + 5L, 200L);
            String second = EngineProbe.saveLiveSession(engine, source, null, 2L * MINUTE);
            assertNull(engine.saved(first));
            assertEquals(700L, engine.saved(second).metrics(0L).net);
            assertEquals(700L, GrindsData.allTime(engine, 2L * MINUTE).net);
            assertEquals("the retained copy is a row, never extra money", 700L,
                SidebarPanelProbe.activity(GrindsData.capture(engine, 2L * MINUTE), "other").runs.stream()
                    .filter(run -> !run.saved).mapToLong(run -> run.net).sum());
            assertTrue(engine.history().isEmpty());
            assertNull(GrindsData.allTime(engine, 2L * MINUTE).rateName);
            return null;
        });
    }

    @Test public void legacyAndMalformedOptionalListsCannotBecomeCanonicalHistory() throws Exception {
        onEdt(() -> {
            Engine engine = engine();
            SavedState state = engine.exportState();
            assertNull(state.savedSessions);
            state.savedSessions = java.util.Arrays.asList(null,
                    new SavedState.SavedSession("not-a-snapshot", engine.session(), java.util.List.of()));
            engine.restoreProfile("bad-optional-copy", state, MINUTE);
            assertTrue(engine.saved.isEmpty());
            assertTrue(engine.history().isEmpty());
            return null;
        });
    }

    @Test public void marketSnapshotsKeepOnlyTheirOwnSettlementsAndFreezeTheRecordedContext() throws Exception {
        onEdt(() -> {
            var markets = new java.util.ArrayList<MarketRows.Row>();
            Engine engine = new Engine(deltas -> java.util.List.of(), new TransactionClassifier(),
                    new GpManagerConfig() {}) {
                @Override synchronized java.util.List<MarketRows.Row> marketRows() { return markets; }
            };
            engine.ensureSession(0L);
            Session source = engine.session();
            Transaction earlier = trade(5L);
            source.addTransaction(earlier, 2000, false);
            engine.newLive(MINUTE);
            Transaction selected = trade(MINUTE + 5L);
            source.addTransaction(selected, 2000, false);
            MarketRows.Row row = new Gson().fromJson("{}", MarketRows.Row.class);
            row.scopeId = source.id();
            row.presentationId = "offer";
            row.itemId = 536;
            row.itemName = "Dragon bones";
            row.side = GeOffer.Side.SELL;
            row.coverage = MarketRows.Coverage.FULLY_KNOWN;
            row.lifecycle = MarketRows.Lifecycle.REALIZED;
            row.resultKnown = true;
            row.realizedResultGp = 200L;
            row.cashGp = 400L;
            row.basisUsed = 200L;
            row.eachGp = 200L;
            row.listedDuring = "";
            row.settledQty = 2L;
            row.settlementId = selected.id();
            row.earlierSettlements = " " + earlier.id();
            markets.add(row);
            String id = EngineProbe.saveLiveSession(engine, source, source.sessionStartAt, 2L * MINUTE);
            SavedState.SavedSession saved = engine.savedSession(id);
            assertNotSame(row, saved.market.get(0));
            assertEquals("offer context retains its captured lifetime result", 200L,
                    saved.market.get(0).realizedResultGp);
            assertEquals(2L, saved.market.get(0).settledQty);
            assertEquals(Long.valueOf(100L), saved.market.get(0).savedNet);
            assertEquals(1L, saved.market.get(0).savedQuantity);
            assertEquals(400L, saved.market.get(0).cashGp);
            assertTrue(MarketText.humanLines(saved.market.get(0), false).contains("Saved session|+100 gp"));
            assertTrue(MarketText.humanLines(saved.market.get(0), false).contains("Offer context|At save time"));
            assertTrue(MarketText.humanLines(saved.market.get(0), false).contains("Received|400 gp"));
            assertEquals(2L, row.settledQty);
            assertEquals(200L, row.realizedResultGp);
            assertEquals("", saved.market.get(0).earlierSettlements);
            row.realizedResultGp = 999L;
            row.itemName = "later live context";
            FixtureReads.LedgerView ledger = FixtureReads.ledger(engine, 3L * MINUTE,
                    new LedgerData.Entry(LedgerData.Scope.HISTORY, id, "Saved"));
            assertEquals(100L, ledger.net);
            assertTrue(ledger.balanced);
            assertEquals("Dragon bones", saved.market.get(0).itemName);
            return null;
        });
    }

    @Test public void normalAndQuickPersistenceSnapshotsKeepSavedBookingsAlongsideCanonicalHistory() throws Exception {
        onEdt(() -> {
            Engine engine = window();
            Session source = engine.session();
            String id = EngineProbe.saveLiveSession(engine, source, source.sessionStartAt, 2L * MINUTE);
            engine.startFreePlayOver(3L * MINUTE);
            FixtureReads.ledger(engine, 3L * MINUTE, new LedgerData.Entry(LedgerData.Scope.HISTORY, id, "Saved"));
            Gson gson = new Gson();
            SessionRepository repository = new SessionRepository(gson);
            Persistence persistence = new Persistence(null, null, repository, null, engine);
            for (boolean quick : new boolean[]{false, true, true, false}) {
                SavedState saved = gson.fromJson(repository.gson.toJson(persistence.snapshotState(null)), SavedState.class);
                assertEquals(1, saved.savedSessions.size());
                assertEquals(id, saved.savedSessions.get(0).id);
                assertEquals(500L, saved.savedSessions.get(0).session.metrics(0L).net);
                Engine loaded = engine();
                loaded.restoreProfile("writer-owner", saved, 4L * MINUTE);
                assertEquals(500L, loaded.saved(id).metrics(0L).net);
                assertEquals(1_500L, GrindsData.allTime(loaded, 4L * MINUTE).net);
            }
            return null;
        });
    }

    static Transaction trade(long at) {
        return new Transaction(at, TransactionType.TRADE, Context.MARKET, "Sell", "General", true,
                java.util.List.of(new Flow(536, "Dragon bones", -1L, 100, -100L, PriceSource.GRAND_EXCHANGE),
                        new Flow(995, "Coins", 200L, 1, 200L, PriceSource.FACE_VALUE)),
                Confidence.CONFIRMED, "", null);
    }

    static Engine window() {
        Engine engine = engine();
        coins(engine, 5L, 1_000L);
        engine.newLive(MINUTE);
        coins(engine, MINUTE + 5L, 500L);
        return engine;
    }

    static SidebarPanel panel(Engine engine) {
        SafeMath.clock = () -> 2L * MINUTE;
        SidebarPanel panel = RateRestartTest.panel(engine);
        panel.active = true;
        panel.refreshNow();
        return panel;
    }
}
