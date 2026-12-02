package com.gpmanager;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.runelite.client.util.Filepath;

public final class GeneralProfitSimulation
{
    private GeneralProfitSimulation()
    {
    }

    public static void main(String[] args) throws Exception
    {
        Path output = args.length == 0
            ? Paths.get("build", "simulation", "general")
            : Paths.get(args[0]);
        SimulationSupport.Suite suite = new SimulationSupport.Suite(
            "General Profit Simulation",
            output);

        suite.run("Opening inventory is baseline-only", GeneralProfitSimulation::openingInventoryIsNotProfit);
        suite.run("Bank and equipment round trips are neutral", GeneralProfitSimulation::bankAndEquipmentTransfersAreNeutral);
        suite.run("NPC loot and consumed supplies calculate exact net", GeneralProfitSimulation::npcLootAndSupplies);
        suite.run("Production inputs and outputs calculate processing margin", GeneralProfitSimulation::processingMargin);
        suite.run("Uncertain mixed changes require correction and support undo", GeneralProfitSimulation::uncertainCorrectionAndUndo);
        suite.run("Pause freezes elapsed time and both rates", GeneralProfitSimulation::pauseFreezesRates);
        suite.run("Idle pause and Auto activity segments preserve active time", GeneralProfitSimulation::idlePauseAndAutoActivity);
        suite.run("Crash-safe state save and restore preserves accounting", () -> crashSafeRestore(output));
        suite.run("Session history summaries preserve financial totals", GeneralProfitSimulation::sessionHistorySummaries);
        suite.run("History renames, corrections, and deletion", GeneralProfitSimulation::historyManagement);
        suite.run("History keeps every finished session, newest first", GeneralProfitSimulation::sessionIntelligenceComplete);
        suite.run("General example keeps its receipts", GeneralProfitSimulation::exportGeneralExample);

        suite.finish();
    }

    private static void openingInventoryIsNotProfit()
    {
        Engine engine = SimulationSupport.newEngine(SessionMode.GENERAL);
        long start = 100_000L;
        engine.ensureSession(start);
        engine.beginPriming();

        SimulationSupport.equal(null, engine.processIfDirty(SimulationSupport.empty(), start + 600L, null), "warm-up tick 1");
        SimulationSupport.equal(null, engine.processIfDirty(SimulationSupport.snapshot(1265, 1L), start + 1_200L, null), "warm-up tick 2");
        SimulationSupport.equal(null, engine.processIfDirty(SimulationSupport.snapshot(1265, 1L), start + 1_800L, null), "warm-up tick 3");
        SimulationSupport.equal(null, engine.processIfDirty(SimulationSupport.snapshot(1265, 1L), start + 2_400L, null), "warm-up tick 4");

        SimulationSupport.equal(0L, engine.metrics(start + 2_400L).net, "opening inventory net");
        SimulationSupport.equal(0, engine.session().transactions().size(), "opening inventory transactions");

        engine.markDirty();
        Transaction consumed = SimulationSupport.settle(engine, SimulationSupport.empty(), start + 3_000L);
        SimulationSupport.equal(TransactionType.CONSUMPTION, consumed.type(), "post-baseline removal type");
        SimulationSupport.equal(-100L, consumed.net(), "post-baseline removal value");
    }

    private static void bankAndEquipmentTransfersAreNeutral()
    {
        Engine engine = SimulationSupport.newEngine(SessionMode.GENERAL);
        long start = 200_000L;
        engine.ensureSession(start);
        engine.setBaseline(SimulationSupport.snapshot(1265, 1L));

        engine.markContext(Context.TRANSFER, 8, "Bank transfer");
        engine.markDirty();
        SimulationSupport.equal(null, engine.processIfDirty(SimulationSupport.empty(), start + 600L, null), "temporary removal tick 1");
        SimulationSupport.equal(null, engine.processIfDirty(SimulationSupport.empty(), start + 1_200L, null), "temporary removal tick 2");

        engine.markDirty();
        SimulationSupport.equal(null, engine.processIfDirty(SimulationSupport.snapshot(1265, 1L), start + 1_800L, null), "restore tick 1");
        SimulationSupport.equal(null, engine.processIfDirty(SimulationSupport.snapshot(1265, 1L), start + 2_400L, null), "restore tick 2");
        SimulationSupport.equal(null, engine.processIfDirty(SimulationSupport.snapshot(1265, 1L), start + 3_000L, null), "restore settle");

        SimulationSupport.equal(0, engine.session().transactions().size(), "round-trip transaction count");
        SimulationSupport.equal(0L, engine.metrics(start + 3_000L).net, "round-trip net");
    }

    private static void npcLootAndSupplies()
    {
        Engine engine = SimulationSupport.newEngine(SessionMode.GENERAL);
        long start = 300_000L;
        engine.ensureSession(start);
        engine.setBaseline(SimulationSupport.snapshot(379, 4L, 892, 100L, 555, 50L));

        engine.markDirty();
        Transaction supplies = SimulationSupport.settle(
            engine,
            SimulationSupport.snapshot(379, 3L, 892, 90L, 555, 45L),
            start + 600L);
        SimulationSupport.equal(TransactionType.CONSUMPTION, supplies.type(), "supply transaction type");
        SimulationSupport.equal(875L, engine.metrics(start + 2_400L).cost, "all settled supply costs");

        Map<Integer, Long> loot = new LinkedHashMap<>();
        loot.put(526, 1L);
        loot.put(555, 6L);
        engine.recordAction("Goblin");
        engine.markLoot(loot, 50, "Loot from Goblin", "Goblin");
        engine.markDirty();
        Transaction drop = SimulationSupport.settle(
            engine,
            SimulationSupport.snapshot(379, 3L, 892, 90L, 555, 51L, 526, 1L),
            start + 3_000L);

        SimulationSupport.equal(TransactionType.LOOT, drop.type(), "loot transaction type");
        SimulationSupport.equal(Confidence.CONFIRMED, drop.confidence(), "loot confidence");
        SimulationSupport.equal(61L, drop.revenue(), "loot revenue");
        Metrics metrics = engine.metrics(start + 6_000L);
        SimulationSupport.equal(61L, metrics.income, "session revenue");
        SimulationSupport.equal(875L, metrics.cost, "session costs");
        SimulationSupport.equal(-814L, metrics.net, "session net");
    }

    private static void processingMargin()
    {
        Engine engine = SimulationSupport.newEngine(SessionMode.GENERAL);
        long start = 400_000L;
        engine.ensureSession(start);
        engine.setBaseline(SimulationSupport.snapshot(1511, 10L));

        engine.markContext(Context.PRODUCTION, 8, "Fletching logs");
        engine.markDirty();
        Transaction processing = SimulationSupport.settle(
            engine,
            SimulationSupport.snapshot(1511, 5L, 50, 5L),
            start + 600L);

        SimulationSupport.equal(TransactionType.PROCESSING, processing.type(), "processing type");
        SimulationSupport.equal(600L, processing.revenue(), "output value");
        SimulationSupport.equal(250L, processing.costs(), "input value");
        SimulationSupport.equal(350L, processing.net(), "processing margin");
    }

    private static void uncertainCorrectionAndUndo()
    {
        Engine engine = SimulationSupport.newEngine(SessionMode.GENERAL);
        long start = 500_000L;
        engine.ensureSession(start);
        engine.setBaseline(SimulationSupport.snapshot(995, 100L));

        engine.markDirty();
        Transaction uncertain = SimulationSupport.settle(
            engine,
            SimulationSupport.snapshot(995, 50L, 526, 2L),
            start + 600L);

        SimulationSupport.equal(TransactionType.UNCERTAIN, uncertain.type(), "automatic uncertain type");
        SimulationSupport.check(!uncertain.counts(), "uncertain transaction should be excluded");
        SimulationSupport.equal(0L, engine.metrics(start + 3_000L).net, "uncertain net before correction");

        SimulationSupport.check(
            SimulationSupport.correct(engine, uncertain.id(), Correction.REVENUE,
                "Manual revenue correction"),
            "manual revenue correction should apply");
        SimulationSupport.equal(112L, engine.metrics(start + 4_000L).net, "corrected gross revenue");

        Transaction removed = engine.undoTransaction();
        SimulationSupport.equal(uncertain.id(), removed.id(), "undo transaction id");
        SimulationSupport.equal(0, engine.session().transactions().size(), "transactions after undo");
        SimulationSupport.equal(0L, engine.metrics(start + 5_000L).net, "net after undo");
    }

    private static void pauseFreezesRates()
    {
        Session session = new Session("Pause simulation", 0L, SessionMode.GENERAL);
        session.addTransaction(
            Tx.of(
                1_000L,
                1_000L,
                TransactionType.GAIN,
                Context.GENERIC,
                "Synthetic gain",
                "General",
                true,
                Collections.singletonList(SimulationSupport.valuedFlow(20001, "Test gain", 1L, 1_000))),
            100, false);

        session.pause(2_000L, PauseReason.MANUAL);
        Metrics atPause = session.metrics(2_000L);
        Metrics oneMinuteLater = session.metrics(62_000L);
        SimulationSupport.equal(atPause.elapsed, oneMinuteLater.elapsed, "paused elapsed time");
        SimulationSupport.equal(atPause.rate, oneMinuteLater.rate, "paused session rate");

        session.resume(62_000L);
        SimulationSupport.equal(3_000L, session.metrics(63_000L).elapsed, "resumed active time");
    }

    private static void idlePauseAndAutoActivity()
    {
        Engine engine = SimulationSupport.newEngine(SessionMode.AUTO);
        engine.ensureSession(0L);
        engine.setActivity("PvM");
        engine.setActivity("Skilling");

        SimulationSupport.equal("Skilling", engine.metrics(1_000L).activity, "auto activity hint");

        engine.session().pause(2_000L, PauseReason.IDLE);
        SimulationSupport.check(engine.isIdlePaused(), "engine must record idle pause reason");
        long frozenElapsed = engine.metrics(8_000L).elapsed;
        SimulationSupport.equal(2_000L, frozenElapsed, "idle pause frozen elapsed");

        engine.resume(8_000L, PauseReason.IDLE);
        SimulationSupport.check(!engine.isIdlePaused(), "idle pause must clear after activity");
        SimulationSupport.equal(3_000L, engine.metrics(9_000L).elapsed, "active time after idle resume");
    }

    private static void crashSafeRestore(Path output) throws IOException
    {
        // Each run saves into a directory only that run can have written. Reusing one directory
        // would leave a newer revision on disk, and the repository would correctly refuse a save
        // that still expects base 0: the case would pass on the previous run's file.
        String runId = Long.toHexString(System.nanoTime());
        Path stateDirectory = output.resolve("state-recovery").resolve("run-" + runId);
        clearRunDirectory(stateDirectory);
        Files.createDirectories(stateDirectory);
        SessionRepository repository = new SessionRepository(new Gson(), Filepath.Unchecked.getRooted(stateDirectory), false);
        Session session = new Session("Recovered session " + runId, 1_000L, SessionMode.GENERAL);
        session.addTransaction(
            Tx.of(
                2_000L,
                TransactionType.LOOT,
                Context.LOOT,
                "Recovered loot",
                true,
                Collections.singletonList(SimulationSupport.gain(526, 2L))),
            100, false);
        SimulationSupport.check(repository.save(new WriteIntent(null, repository.generation,
            repository.revision, new SavedState(session, null, Collections.emptyList()), null)),
            "crash-recovery save must commit on this run's fresh directory");

        SavedState restored = repository.load();
        SimulationSupport.equal("", repository.recovery, "restored state must load from this run's primary");
        SimulationSupport.check(SimulationSupport.currentSession(restored) != null, "active session should restore");
        SimulationSupport.equal("Recovered session " + runId, SimulationSupport.currentSession(restored).name(),
            "restored session name");
        SimulationSupport.equal(62L, SimulationSupport.currentSession(restored).metrics(3_000L).net, "restored session net");

        Engine engine = SimulationSupport.newEngine(SessionMode.GENERAL);
        engine.restore(restored, SafeMath.now());
        SimulationSupport.equal(PauseReason.RECOVERY, engine.session().pauseReason(),
            "interrupted active session waits paused for recovery");
    }

    /**
     * Clears only the directory this run owns. Never delete a parent path: a stale save elsewhere
     * under build/simulation must not decide whether this case can pass.
     */
    private static void clearRunDirectory(Path directory) throws IOException
    {
        if (!Files.exists(directory))
        {
            return;
        }
        List<Path> paths = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(directory))
        {
            walk.forEach(paths::add);
        }
        paths.sort(Comparator.reverseOrder());
        for (Path path : paths)
        {
            Files.delete(path);
        }
    }

    private static void sessionHistorySummaries()
    {
        Session profitable = new Session("Profitable", 0L, SessionMode.GENERAL);
        profitable.addTransaction(
            Tx.of(
                1_000L,
                1_000L,
                TransactionType.GAIN,
                Context.GENERIC,
                "Historical profit",
                "General",
                true,
                Collections.singletonList(SimulationSupport.valuedFlow(20010, "Profit", 1L, 1_000))),
            100, false);
        profitable.close(3_600_000L);

        Session loss = new Session("Loss", 0L, SessionMode.GENERAL);
        loss.addTransaction(
            Tx.of(
                1_000L,
                1_000L,
                TransactionType.CONSUMPTION,
                Context.GENERIC,
                "Historical loss",
                "General",
                true,
                Collections.singletonList(SimulationSupport.valuedFlow(20011, "Cost", -1L, 500))),
            100, false);
        loss.close(3_600_000L);

        Session current = new Session("Current", 0L, SessionMode.GENERAL);
        current.addTransaction(
            Tx.of(
                1_000L,
                1_000L,
                TransactionType.GAIN,
                Context.GENERIC,
                "Current profit",
                "General",
                true,
                Collections.singletonList(SimulationSupport.valuedFlow(20012, "Current", 1L, 600))),
            100, false);

        Engine engine = SimulationSupport.newEngine(SessionMode.GENERAL);
        engine.restore(new SavedState(current, null, Arrays.asList(profitable, loss)), 3_600_000L);

        SimulationSupport.equal(2, engine.history().size(), "compared session count");
        SimulationSupport.equal(600L, engine.metrics(3_600_000L).net, "current net");
        SimulationSupport.equal(1_000L, engine.historyMetrics(profitable.id(), 3_600_000L).net, "best historical net");
        SimulationSupport.equal(-500L, engine.historyMetrics(loss.id(), 3_600_000L).net, "worst historical net");
    }

    private static void historyManagement()
    {
        Session pvm = new Session("Bossing", 0L, SessionMode.GENERAL);
        pvm.addTransaction(
            Tx.of(
                1_000L,
                1_000L,
                TransactionType.LOOT,
                Context.LOOT,
                "Boss loot",
                "Bossing",
                true,
                Collections.singletonList(SimulationSupport.valuedFlow(21000, "Boss drop", 1L, 1_000))),
            100, false);
        pvm.close(3_600_000L);

        Session skilling = new Session("Fletching", 0L, SessionMode.GENERAL);
        skilling.addTransaction(
            Tx.of(
                1_000L,
                1_000L,
                TransactionType.PROCESSING,
                Context.PRODUCTION,
                "Fletching",
                "Fletching",
                true,
                Collections.singletonList(SimulationSupport.valuedFlow(21001, "Bow", 1L, 500))),
            100, false);
        skilling.close(3_600_000L);

        Session trading = new Session("Flipping", 0L, SessionMode.GENERAL);
        Transaction tradeLoss = Tx.of(
            1_000L,
            1_000L,
            TransactionType.TRADE,
            Context.MARKET,
            "Trade loss",
            "Market",
            true,
            Collections.singletonList(SimulationSupport.valuedFlow(21002, "Trade", -1L, 200)));
        trading.addTransaction(tradeLoss, 100, false);
        trading.close(3_600_000L);

        Engine engine = SimulationSupport.newEngine(SessionMode.GENERAL);
        engine.restore(new SavedState(null, null, Arrays.asList(pvm, skilling, trading)), 3_600_000L);

        engine.saved(pvm.id()).rename("Vorkath");
        SimulationSupport.equal("Vorkath", engine.saved(pvm.id()).name(), "renamed history session name");

        Metrics before = engine.historyMetrics(trading.id(), 3_600_000L);
        SimulationSupport.equal(-200L, before.net, "historical net before correction");
        SimulationSupport.check(
            SimulationSupport.correct(engine.saved(trading.id()), 
                tradeLoss.id(), Correction.REVENUE, "Manual correction"),
            "historical correction");
        Metrics after = engine.historyMetrics(trading.id(), 4_000_000L);
        SimulationSupport.equal(200L, after.net, "historical net after correction");

        SimulationSupport.check(engine.deleteHistory(skilling.id()), "history deletion");
        SimulationSupport.equal(2, engine.history().size(), "history size after deletion");
        SimulationSupport.check(
            engine.history().stream().noneMatch(session -> skilling.id().equals(session.id())),
            "deleted history session id must be gone");
    }

    private static void sessionIntelligenceComplete()
    {
        long day = 24L * 60L * 60L * 1000L;
        long now = 100L * day;
        Session pvm = completedSession("Vorkath", now - day, Context.LOOT, TransactionType.LOOT, 1_000L);
        Session skilling = completedSession("Fletching", now - 10L * day, Context.PRODUCTION, TransactionType.PROCESSING, 500L);
        Session trading = completedSession("Flipping", now - 40L * day, Context.MARKET, TransactionType.TRADE, -200L);

        Engine engine = SimulationSupport.newEngine(SessionMode.GENERAL);
        engine.restore(new SavedState(null, null, Arrays.asList(pvm, skilling, trading)), now);

        SimulationSupport.equal(3, engine.history().size(), "history retained");
        SimulationSupport.equal("Vorkath", engine.history().get(0).name(), "newest first");
    }

    private static Session completedSession(
        String name, long start, Context context, TransactionType type, long value)
    {
        Session session = new Session(name, start, SessionMode.GENERAL);
        long quantity = value < 0L ? -1L : 1L;
        session.addTransaction(Tx.of(
            start + 1_000L, 1_000L, type, context, name, name, true,
            Collections.singletonList(new Flow(31_000, "Item", quantity, (int) Math.abs(value), value))), 100, false);
        session.close(start + 3_600_000L);
        return session;
    }

    private static void exportGeneralExample()
    {
        Session session = new Session("General-Simulation", 1_000L, SessionMode.GENERAL);
        session.recordAction("Goblin");
        session.addTransaction(
            new Transaction(
                2_000L,
                TransactionType.LOOT,
                Context.LOOT,
                "Loot from Goblin",
                "Goblin",
                true,
                Arrays.asList(SimulationSupport.gain(526, 1L), SimulationSupport.gain(555, 6L)),
                Confidence.CONFIRMED,
                "Offline simulation of confirmed NPC loot.",
                null),
            100, false);
        session.addTransaction(
            Tx.of(
                3_000L,
                2_000L,
                TransactionType.CONSUMPTION,
                Context.GENERIC,
                "Supplies consumed",
                "Goblin",
                true,
                Collections.singletonList(SimulationSupport.cost(379, 1L))),
            100, false);
        session.close(61_000L);

        SimulationSupport.check(!session.transactions().isEmpty(), "the Grind keeps its receipts");
    }
}
