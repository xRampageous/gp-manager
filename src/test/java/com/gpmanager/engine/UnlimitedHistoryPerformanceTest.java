package com.gpmanager;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.experimental.categories.Category;
import org.junit.rules.TemporaryFolder;

/**
 * Opt-in ceiling probe for whole-state JSON persistence with an uncapped single session.
 *
 * <p>This is a measurement harness, not a budget: it asserts nothing and never runs in
 * {@code test}/{@code releaseCheck}. Run it with the dedicated {@code perfUnlimited} task on a
 * bounded 512 MiB heap:
 *
 * <pre>./gradlew perfUnlimited -Dgp.perf.rows=30000,50000,100000,200000,500000</pre>
 *
 * <p>The fixture keeps the established profile shape (2,000 historical sessions of 100 receipts,
 * 2,000 raid attempts, 72 G.E. records) and puts N uncapped receipts in the live custom session.
 * Production has no row cap and keeps 365 days of receipt detail by default; the fixture
 * deliberately keeps its established 90-day compaction shape instead, so these numbers stay
 * comparable with the earlier C0 measurements. The 90-day sweep is the fixture's shape, not the
 * production default. The cold save is the production {@code saveNow()} path
 * (the five-second assertion at {@code LongHistoryPerformanceTest:110}); warm saves measure the
 * same on-disk commit the writer performs, on this thread, so a warm OOM cannot leave a large
 * background parse running into the next case. A case that exhausts the heap is recorded and the
 * run continues with the next (smaller) requested size; every metric is flushed to the report
 * before the next phase, so an escaping {@link OutOfMemoryError} cannot erase earlier cases.
 */
@Category(PerformanceBudget.class)
public class UnlimitedHistoryPerformanceTest {
    private static final long DAY = 86_400_000L;
    private static final long NOW = Instant.parse("2026-10-24T00:00:00Z").toEpochMilli();
    private static final int SESSIONS = 2_000, ROWS = 100, GE_RECORDS = 72;
    /** The fixture's disabled row cap; production has no row cap, only detail retention. */
    private static final int UNCAPPED = Integer.MAX_VALUE;
    /** Default measured live-session size when {@code gp.perf.rows} is unset. */
    private static final int DEFAULT_ROWS = 30_000;
    private static final String ROWS_PROPERTY = "gp.perf.rows";
    private static final String REPORT_FILE = "unlimited-history.txt";
    private static final Gson GSON = new Gson();

    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void uncappedSingleSessionCeiling() throws Exception {
        Assume.assumeTrue("run the perfUnlimited task (GP_PERF=1)", System.getenv("GP_PERF") != null);
        JsonCodec.bind(GSON);
        Path report = Path.of("build", "reports", "perf", REPORT_FILE);
        Files.createDirectories(report.getParent());
        long runId = System.currentTimeMillis();
        Files.writeString(report, "", StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING);
        int[] sizes = requestedRows(System.getProperty(ROWS_PROPERTY, Integer.toString(DEFAULT_ROWS)));
        emit(report, "unlimited_history_performance");
        emit(report, "label=SYNTHETIC_NOT_LIVE_CLIENT");
        emit(report, "run_id=%d date=%s", runId, Instant.now());
        emit(report, "java_version=%s vm=%s", System.getProperty("java.version"),
                System.getProperty("java.vm.name"));
        emit(report, "heap_max_bytes=%d heap_max_mib=%.1f", Runtime.getRuntime().maxMemory(),
                Runtime.getRuntime().maxMemory() / 1048576d);
        emit(report, "fixture history_sessions=%d rows_per_session=%d "
                + "production_default_row_cap=none background_retention_days=365 "
                + "fixture_row_cap=%d fixture_history_retention_days=90", SESSIONS, ROWS, UNCAPPED);
        emit(report, "requested_rows=%s descending=true", java.util.Arrays.toString(sizes));
        for (int rows : sizes) {
            try {
                measure(rows, runId, report, folder.newFolder("unlimited-" + rows).toPath());
            } catch (OutOfMemoryError oom) {
                // An OOM that escaped the per-phase handler; keep the case marked and continue.
                emit(report, "case_end rows=%d run_id=%d oom=escaped", rows, runId);
            }
        }
        emit(report, "run_end run_id=%d", runId);
        System.out.println("report=" + report.toAbsolutePath());
    }

    /** One size: fresh profile and engine, intent/cold/warm commit and load/restore. */
    private static void measure(int rows, long runId, Path report, Path directory) {
        AtomicReference<String> phase = new AtomicReference<>("fixture");
        AtomicLong peak = new AtomicLong();
        AtomicReference<String> peakPhase = new AtomicReference<>("fixture");
        ScheduledExecutorService sampler = null;
        PersistenceWriter writer = null;
        Engine engine = null;
        SessionRepository repository = null;
        boolean payloadEmitted = false;
        String oomPhase = "none";
        // A writer-thread OOM never reaches this thread; record it instead of inferring it.
        Thread.UncaughtExceptionHandler priorHandler = Thread.getDefaultUncaughtExceptionHandler();
        AtomicReference<Throwable> background = new AtomicReference<>();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            background.compareAndSet(null, error);
            if (priorHandler != null) priorHandler.uncaughtException(thread, error);
        });
        try {
            // A previous case must not hand this one an almost-full heap.
            System.gc();
            emit(report, "case_start rows=%d run_id=%d used_after_gc_bytes=%d", rows, runId,
                    ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed());
            GpManagerConfig config = new GpManagerConfig() {
                @Override public int maxTransactionsPerSession() {
                    return UNCAPPED;
                }
            };
            engine = new Engine(deltas -> Collections.emptyList(), new TransactionClassifier(), config);
            MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
            sampler = heapSampler(memory, phase, peak, peakPhase);
            emit(report, "case rows=%d run_id=%d", rows, runId);
            long buildStart = System.nanoTime();
            for (int index = 0; index < SESSIONS; index++) {
                long at = NOW - (1L + (SESSIONS - 1L - index) * 1_095L / (SESSIONS - 1L)) * DAY;
                Session session = new Session("History " + index, at, SessionMode.GENERAL);
                var run = engine.raids.start(index % 4, "Observed", at, false);
                run.ended = at + 300_000L;
                run.complete = run.claimed = true;
                run.owners.add(session.id());
                for (int item = 0; item < ROWS; item++) {
                    Transaction row = receipt(at + item * 1_000L, item);
                    if (item == 1) row.flows.get(0).raid = run.id;
                    session.addTransaction(row, UNCAPPED, false);
                }
                session.close(at + 300_000L);
                engine.history.add(0, session);
            }
            engine.raids.prune();
            int compacted = FixtureReads.compactOlderThan(engine,
                    GpManagerConfig.Retention.DAYS_90.days, NOW);
            long retainedHistoryRows = engine.history.stream()
                    .mapToLong(session -> session.transactions().size()).sum();
            engine.startCustom("Current", NOW);
            for (int index = 0; index < GE_RECORDS; index++) {
                var offer = new GeOffer("perf-unlimited-" + index, index < 64 ? -1 : index - 64,
                        index % 2 == 0 ? GeOffer.Side.SELL : GeOffer.Side.BUY,
                        1_319, "Rune axe", 10, 7_202, NOW - index * 60_000L, engine.session().id());
                offer.stage = index < 64 ? GeOffer.Stage.CLOSED : GeOffer.Stage.OPEN;
                offer.settlementId = engine.history.get(index).transactions().get(0).id();
                engine.exchange.records.add(offer);
            }
            phase.set("fixture_insert");
            for (int item = 0; item < rows; item++) {
                engine.session().addTransaction(receipt(NOW + item, item), UNCAPPED, false);
            }
            int inserted = engine.session().transactions().size();
            emit(report, "fixture rows=%d run_id=%d build_ms=%.1f history_sessions=%d "
                            + "history_rows_retained=%d history_rows_compacted=%d raid_runs=%d "
                            + "ge_records=%d live_rows=%d row_cap=%d", rows, runId,
                    (System.nanoTime() - buildStart) / 1e6, engine.history.size(), retainedHistoryRows,
                    compacted, engine.raids.state.runs.size(), engine.exchange.records.size(), inserted,
                    UNCAPPED);

            System.gc();
            long usedAfterGc = memory.getHeapMemoryUsage().getUsed();
            peak.set(usedAfterGc);
            peakPhase.set("intent");
            emit(report, "heap rows=%d run_id=%d max_bytes=%d used_after_gc_bytes=%d", rows, runId,
                    Runtime.getRuntime().maxMemory(), usedAfterGc);

            SessionRepository repositoryBound = new SessionRepository(GSON,
                    FilepathTestSupport.root(directory), false);
            repository = repositoryBound;
            writer = new PersistenceWriter(repositoryBound);
            Persistence persistence = new Persistence(null, null, repositoryBound, writer, engine);

            phase.set("intent");
            long[] intents = new long[3];
            for (int sample = 0; sample < intents.length; sample++) {
                long before = System.nanoTime();
                persistence.currentIntent();
                intents[sample] = System.nanoTime() - before;
            }
            emit(report, "intent rows=%d run_id=%d median_ms=%.3f peak_ms=%.3f", rows, runId,
                    medianMs(intents), peakMs(intents));

            // The exact production assertion: submit, then flush for up to five seconds.
            phase.set("first_save");
            long coldStart = System.nanoTime();
            boolean coldOk = persistence.saveNow();
            long coldNanos = System.nanoTime() - coldStart;
            emit(report, "first_save rows=%d run_id=%d ms=%.3f ok=%s", rows, runId, coldNanos / 1e6,
                    coldOk);
            long coldEventualNanos = -1L;
            if (!coldOk) {
                // Stop the bounded retries, then observe whether the attempt still committed.
                writer.accept = false;
                coldEventualNanos = awaitColdCommit(writer, coldStart, Duration.ofSeconds(60));
            }
            long drainMs = quiesce(writer, Duration.ofSeconds(30));
            emit(report, "writer_rows=%d run_id=%d cold_ok=%s cold_eventual_ms=%s drain_ms=%d "
                            + "state=%s detail=%s", rows, runId, coldOk,
                    coldEventualNanos < 0 ? "not_committed" : String.format(Locale.ROOT, "%.3f",
                            coldEventualNanos / 1e6),
                    drainMs, writer.status().state, oneLine(writer.status().detail));

            // Steady-state save cost: the same fenced commit the writer runs, on this thread.
            phase.set("warm_save");
            long[] warm = new long[3];
            int warmOk = 0;
            boolean warmMeasured = false;
            if (coldOk) {
                warmMeasured = true;
                for (int sample = 0; sample < warm.length; sample++) {
                    long before = System.nanoTime();
                    try {
                        WriteIntent intent = persistence.currentIntent();
                        SessionRepository.ReplaceOutcome outcome = repository.commit(intent, false);
                        boolean ok = outcome.isCommitted();
                        warm[sample] = System.nanoTime() - before;
                        if (ok) warmOk++;
                        else emit(report, "warm_failure rows=%d run_id=%d sample=%d kind=%s message=%s",
                                rows, runId, sample, outcome.kind, oneLine(outcome.message));
                    } catch (RuntimeException ex) {
                        warm[sample] = System.nanoTime() - before;
                        emit(report, "warm_error rows=%d run_id=%d sample=%d error=%s", rows, runId,
                                sample, ex.getClass().getSimpleName() + ": " + oneLine(ex.getMessage()));
                    }
                }
                emit(report, "warm_save rows=%d run_id=%d median_ms=%.3f peak_ms=%.3f ok=%d/%d "
                                + "path=repository_commit", rows, runId, medianMs(warm), peakMs(warm),
                        warmOk, warm.length);
            } else {
                emit(report, "warm_save rows=%d run_id=%d median_ms=not_measured peak_ms=not_measured "
                        + "ok=0/0 reason=cold_save_did_not_commit", rows, runId);
            }

            phase.set("payload");
            long saveBytes = sizeOf(repository.bound.state);
            long nextBytes = sizeOf(repository.bound.next);
            long payloadBytes = saveBytes > 0 ? saveBytes : nextBytes;
            long backupBytes = sizeOf(repository.bound.backup);
            emit(report, "payload rows=%d run_id=%d json_bytes=%d save_bytes=%d backup_bytes=%d "
                            + "source=%s", rows, runId, payloadBytes, saveBytes, backupBytes,
                    saveBytes > 0 ? "validated_state" : nextBytes > 0 ? "unvalidated_next" : "none");
            payloadEmitted = true;

            // A commit validates the new payload by parsing it; Gson turns a parse OOM into a
            // JsonParseException, so reproduce that step to name the failure instead of guessing.
            if (nextBytes > 0 && (saveBytes == 0 || warmOk < warm.length)) {
                phase.set("validation_probe");
                if (probeValidation(persistence, repository, rows, runId, report, nextBytes))
                    oomPhase = "validation_parse";
            }

            phase.set("load");
            if (saveBytes > 0) {
                System.gc();
                long beforeLoad = System.nanoTime();
                boolean loadOk = false;
                int restoredRows = -1, restoredHistory = -1;
                try {
                    SavedState loaded = repository.load();
                    engine.restoreProfile(null, loaded, NOW);
                    loadOk = true;
                    restoredRows = engine.session() == null ? -1 : engine.session().transactions().size();
                    restoredHistory = engine.history.size();
                } catch (OutOfMemoryError oom) {
                    oomPhase = "load";
                    throw oom;
                } catch (RuntimeException ex) {
                    emit(report, "load_error rows=%d run_id=%d error=%s", rows, runId,
                            ex.getClass().getSimpleName() + ": " + oneLine(ex.getMessage()));
                }
                emit(report, "load rows=%d run_id=%d ms=%.3f ok=%s restored_history=%d restored_rows=%d",
                        rows, runId, (System.nanoTime() - beforeLoad) / 1e6, loadOk, restoredHistory,
                        restoredRows);
            } else {
                emit(report, "load rows=%d run_id=%d ms=not_measured ok=false "
                        + "restored_history=not_measured restored_rows=not_measured "
                        + "reason=no_validated_state", rows, runId);
            }

            // Mirrors LongHistoryPerformanceTest:110 exactly (cold saveNow true) and adds the
            // steady-state verdict the same five-second flush would apply to a warm save.
            String warmVerdict = !warmMeasured ? "not_measured"
                    : warmOk == warm.length && peakMs(warm) <= 5_000d ? "PASS" : "FAIL";
            emit(report, "boundary rows=%d run_id=%d five_second_cold=%s cold_ms=%.3f "
                            + "cold_under_5s=%s five_second_warm=%s", rows, runId,
                    coldOk ? "PASS" : "FAIL", coldNanos / 1e6, coldNanos <= 5_000_000_000L, warmVerdict);
        } catch (OutOfMemoryError oom) {
            if ("none".equals(oomPhase)) oomPhase = phase.get();
            String partial;
            try {
                partial = engine == null ? ""
                        : " partial_live_rows=" + engine.session().transactions().size();
            } catch (Throwable ignored) {
                partial = " partial_live_rows=unavailable";
            }
            emit(report, "oom rows=%d run_id=%d phase=%s%s message=%s", rows, runId, oomPhase,
                    partial, oneLine(oom.getMessage()));
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(priorHandler);
            if (repository != null && !payloadEmitted) {
                // A direct warm OOM can skip the normal payload line; the files still name it.
                long stateBytes = sizeOf(repository.bound.state);
                long nextBytes = sizeOf(repository.bound.next);
                emit(report, "payload_late rows=%d run_id=%d state_bytes=%d next_bytes=%d "
                                + "backup_bytes=%d", rows, runId, stateBytes, nextBytes,
                        sizeOf(repository.bound.backup));
            }
            emit(report, "peak rows=%d run_id=%d sampled_bytes=%d phase=%s", rows, runId, peak.get(),
                    peakPhase.get());
            Throwable escaped = background.get();
            emit(report, "background rows=%d run_id=%d uncaught=%s message=%s", rows, runId,
                    escaped == null ? "none" : escaped.getClass().getName(),
                    escaped == null ? "" : oneLine(escaped.getMessage()));
            if (sampler != null) {
                sampler.shutdownNow();
                try {
                    sampler.awaitTermination(2, TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }
            release(writer);
            emit(report, "case_end rows=%d run_id=%d oom=%s", rows, runId, oomPhase);
        }
    }

    /**
     * After a flush timeout, waits for the in-flight attempt to commit (returns elapsed nanos) or
     * for the writer to go idle without one (returns -1). Bounded by {@code timeout}.
     */
    private static long awaitColdCommit(PersistenceWriter writer, long startedNanos, Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (writer.appliedRevision() <= 0 && writer.scheduled.get() && System.nanoTime() < deadline) {
            synchronized (writer.monitor) {
                try {
                    writer.monitor.wait(25);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    return -1L;
                }
            }
        }
        return writer.appliedRevision() > 0 ? System.nanoTime() - startedNanos : -1L;
    }

    /** Waits until the writer has no running drain task, so it cannot overlap the next case. */
    private static long quiesce(PersistenceWriter writer, Duration timeout) {
        long started = System.nanoTime();
        long deadline = started + timeout.toNanos();
        while (writer != null && writer.scheduled.get() && System.nanoTime() < deadline) {
            synchronized (writer.monitor) {
                try {
                    writer.monitor.wait(25);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        return (System.nanoTime() - started) / 1_000_000L;
    }

    /**
     * Re-runs the commit's payload validation with a detached snapshot alive, which is the heap
     * condition that failed. The report names a parse OOM instead of leaving only the generic
     * "unreadable session state" outcome.
     */
    /** The retired measurement-only production helper, kept test-side with identical semantics. */
    private static com.google.gson.JsonObject wholeTreeHeader(net.runelite.client.util.Filepath path)
            throws IOException {
        if (!path.exists()) return null;
        try (var reader = path.openReader(StandardOpenOption.READ)) {
            return new com.google.gson.JsonParser().parse(reader).getAsJsonObject();
        } catch (RuntimeException ex) { return null; }
    }

    private static boolean probeValidation(Persistence persistence, SessionRepository repository,
            int rows, long runId, Path report, long bytes) {
        // The commit holds the parsed primary header tree while it validates the new payload, and
        // only needs the revision/schema from it. Reproduce that live set, not just the snapshot.
        com.google.gson.JsonObject primaryHeader;
        try {
            primaryHeader = wholeTreeHeader(repository.bound.state);
        } catch (IOException ex) {
            emit(report, "validation rows=%d run_id=%d bytes=%d result=header_failed root=%s", rows,
                    runId, bytes, rootCause(ex).getClass().getName());
            return false;
        }
        WriteIntent snapshot;
        try {
            snapshot = persistence.currentIntent();
        } catch (OutOfMemoryError oom) {
            emit(report, "validation rows=%d run_id=%d bytes=%d result=snapshot_oom header=%s", rows,
                    runId, bytes, primaryHeader != null);
            return true;
        }
        try {
            repository.readState(repository.bound.next);
            emit(report, "validation rows=%d run_id=%d bytes=%d result=ok snapshot=%s header=%s", rows,
                    runId, bytes, snapshot != null, primaryHeader != null);
            return false;
        } catch (OutOfMemoryError oom) {
            emit(report, "validation rows=%d run_id=%d bytes=%d result=oom_in_chain=true direct=true "
                    + "snapshot=%s header=%s", rows, runId, bytes, snapshot != null,
                    primaryHeader != null);
            return true;
        } catch (IOException ex) {
            Throwable root = rootCause(ex);
            emit(report, "validation rows=%d run_id=%d bytes=%d result=failed root=%s oom_in_chain=%s "
                    + "snapshot=%s header=%s", rows, runId, bytes, root.getClass().getName(), hasOom(ex),
                    snapshot != null, primaryHeader != null);
            return hasOom(ex);
        }
    }

    private static Throwable rootCause(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null && current.getCause() != current) current = current.getCause();
        return current;
    }

    private static boolean hasOom(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof OutOfMemoryError) return true;
            current = current.getCause() == current ? null : current.getCause();
        }
        return false;
    }

    /** One daemon sampler per case; a sampling failure must never cancel the schedule. */
    private static ScheduledExecutorService heapSampler(MemoryMXBean memory,
            AtomicReference<String> phase, AtomicLong peak, AtomicReference<String> peakPhase) {
        ScheduledExecutorService sampler = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "perf-unlimited-heap-sampler");
            thread.setDaemon(true);
            return thread;
        });
        sampler.scheduleAtFixedRate(() -> {
            try {
                long used = memory.getHeapMemoryUsage().getUsed();
                long previous = peak.getAndAccumulate(used, (left, right) -> Math.max(left, right));
                if (used > previous) peakPhase.set(phase.get());
            } catch (Throwable ignored) {
                // A sampler that cannot read the heap is not evidence about the measured save.
            }
        }, 0, 1, TimeUnit.MILLISECONDS);
        return sampler;
    }

    /**
     * Drops a failed or timed-out writer's retained snapshot before the next case so it cannot
     * keep a large graph alive (or repeat an OOM on the executor).
     */
    private static void release(PersistenceWriter writer) {
        if (writer == null) return;
        try {
            writer.accept = false;
            writer.merged.set(null);
            writer.stuck = null;
            writer.shutdown(Duration.ofMillis(1));
        } catch (Throwable ignored) {
            // Best-effort cleanup between measurement cases.
        }
    }

    private static int[] requestedRows(String value) {
        List<Integer> sizes = new ArrayList<>();
        for (String part : value.split(",")) {
            String clean = part.trim();
            if (clean.isEmpty()) continue;
            int size = Integer.parseInt(clean);
            if (size <= 0) throw new IllegalArgumentException("positive gp.perf.rows expected: " + size);
            if (!sizes.contains(size)) sizes.add(size);
        }
        if (sizes.isEmpty()) sizes.add(DEFAULT_ROWS);
        sizes.sort(Comparator.reverseOrder());
        int[] result = new int[sizes.size()];
        for (int index = 0; index < result.length; index++) result[index] = sizes.get(index);
        return result;
    }

    private static long sizeOf(net.runelite.client.util.Filepath file) {
        try {
            return file.exists() ? Files.size(FilepathTestSupport.path(file)) : 0L;
        } catch (IOException ex) {
            return 0L;
        }
    }

    private static double medianMs(long[] nanos) {
        long[] sorted = nanos.clone();
        java.util.Arrays.sort(sorted);
        return sorted[sorted.length / 2] / 1e6;
    }

    private static double peakMs(long[] nanos) {
        long max = 0L;
        for (long value : nanos) max = Math.max(max, value);
        return max / 1e6;
    }

    private static String oneLine(String value) {
        if (value == null) return "";
        String clean = value.replace('\r', ' ').replace('\n', ' ').trim();
        return clean.length() > 180 ? clean.substring(0, 180) : clean;
    }

    /** Flushes one metric immediately so a later OOM cannot erase earlier evidence. */
    private static void emit(Path report, String format, Object... arguments) {
        String line = String.format(Locale.ROOT, format, arguments);
        try {
            Files.writeString(report, line + System.lineSeparator(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        System.out.println(line);
    }

    /** The established synthetic receipt shape: one flow, alternating income and supply cost. */
    private static Transaction receipt(long at, int index) {
        boolean cost = index % 5 == 0;
        return Tx.of(at, cost ? TransactionType.CONSUMPTION : TransactionType.LOOT,
                cost ? Context.GENERIC : Context.LOOT, "History probe", true,
                Collections.singletonList(new Flow(cost ? 385 : 536, cost ? "Shark" : "Dragon bones",
                        cost ? -1 : 1, cost ? 1_000 : 2_000, cost ? -1_000L : 2_000L)));
    }
}
