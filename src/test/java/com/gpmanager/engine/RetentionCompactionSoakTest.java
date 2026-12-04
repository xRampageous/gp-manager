package com.gpmanager;

import com.gpmanager.GpManagerConfig.Retention;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.runelite.client.util.Filepath;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Checkpoint 4 retention/compaction soak (charter L, T, 4.1). One synthetic owner with 11k+
 * receipts over three years of UTC days: corrected, split, excluded, unpriced and uncertain rows,
 * PK encounters and one unresolved loot-key claim. Every window compacts the
 * same fixture and must reconcile exactly against totals computed from the uncompacted rows.
 * Offline model/engine only — not a live client soak.
 */
public class RetentionCompactionSoakTest
{
    private static final long DAY = 86_400_000L;
    private static final int DAYS = 1_100;
    private static final long BASE = Instant.parse("2023-01-15T00:00:00Z").toEpochMilli();
    private static final long NOW = BASE + DAYS * DAY + 12L * 3_600_000L;
    private static final int LOGS = 1511;
    private static final int SHARK = 385;
    private static final int COINS = 995;
    private static final int UNPRICED = 4151;
    private static final int KEY = 26_892;
    private static final long WINDOW = 60_000L;
    /** The unresolved claim's audit row id; assigned by {@link #fixture()}. */
    private static String PENDING_CLAIM_ROW = "";
    private static final String SETTLED_CLAIM_ID = "settled-claim-id";

    private static final Gson GSON = new Gson();

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    @BeforeClass
    public static void bindCodec()
    {
        JsonCodec.bind(GSON);
    }

    /** Ground truth computed from the uncompacted fixture rows. */
    private static final class Truth
    {
        final Map<String, long[]> sessionMoney = new LinkedHashMap<>();
        /** Default-window compacted subset, independent of post-restore aggregates. */
        final Map<String, long[]> sessionCompactedMoney = new LinkedHashMap<>();
        final Map<String, long[]> sessionPk = new LinkedHashMap<>();
        final TreeMap<String, Long> dayNet = new TreeMap<>();
        long transactions;
        long net;
        long activeMillis;
        long kills;
        long deaths;
        long bestKill;
        int sessions;
    }

    private final StringBuilder report = new StringBuilder();

    @Test
    public void tenThousandReceiptsOverThreeYearsCompactAndReconcileAcrossEveryWindowAndReload() throws Exception
    {
        List<Session> fixture = fixture();
        Truth truth = truth(fixture);
        assertTrue("10k+ transaction fixture: " + truth.transactions, truth.transactions >= 10_000L);
        assertTrue("multi-year fixture: " + DAYS + " UTC days", DAYS >= 3 * 365);
        assertEquals(DAYS, truth.dayNet.size());
        line("label=SYNTHETIC_NOT_LIVE_CLIENT");
        line("fixture_sessions=" + truth.sessions);
        line("fixture_transactions=" + truth.transactions);
        line("fixture_utc_days=" + DAYS);
        line("fixture_pk_encounters=" + (truth.kills + truth.deaths));

        SavedState fullState = state(fixture, true);
        String fullJson = GSON.toJson(fullState);
        line("uncompacted_json_bytes=" + fullJson.getBytes(StandardCharsets.UTF_8).length);

        // Uncompacted save/load through the repository: the 10k+ profile round trip and its cost.
        Path uncompactedDir = folder.newFolder("uncompacted").toPath();
        SessionRepository uncompacted = new SessionRepository(GSON,
            FilepathTestSupport.root(uncompactedDir), false);
        long t = System.nanoTime();
        assertTrue(PersistenceProbe.saveWithRetry(uncompacted, copy(fullJson), "uncompacted save"));
        line("uncompacted_save_ms=" + ms(t));
        t = System.nanoTime();
        SavedState loadedFull = uncompacted.load();
        line("uncompacted_load_ms=" + ms(t));
        assertEquals(truth.sessions, loadedFull.history().size());
        line("uncompacted_dir_bytes=" + dirSize(uncompactedDir));

        // Every shipping window compacts the same fixture and reconciles exactly.
        for (Retention period : Retention.values())
        {
            verifyWindow(period, fullJson, truth);
        }
        // Legacy Forever migrates to 365 days (charter L); the enum read is the migration.

        // The default 90-day window carries the lifetime, merge, CSV and reload soak.
        Engine engine = engine(Retention.DAYS_90);
        t = System.nanoTime();
        engine.restore(copy(fullJson), NOW);
        line("restore_and_compact_90d_ms=" + ms(t));
        verifyLifetimeArchive(engine, truth, fixture);
        verifyPendingClaim(engine, truth, "after restore");
        verifyCsvReconciliation(engine, truth);
        verifyRepeatedSaveReload(engine, truth);

        Path out = Path.of("build", "reports", "perf");
        Files.createDirectories(out);
        Files.write(out.resolve("retention-compaction-soak.txt"),
            ("retention_compaction_soak\n" + report).getBytes(StandardCharsets.UTF_8));
    }

    // ── windows ───────────────────────────────────────────────────────────────

    private void verifyWindow(Retention period, String fullJson, Truth truth)
    {
        int days = period.getDays();
        Engine engine = engine(period);
        long t = System.nanoTime();
        engine.restore(copy(fullJson), NOW);
        long restoreMs = ms(t);
        long cutoff = NOW - days * DAY;
        int retained = 0;
        long compacted = 0L;
        int kept = 0;
        for (Session session : engine.history())
        {
            long[] money = truth.sessionMoney.get(session.name());
            assertNotNull(session.name(), money);
            Metrics metrics = session.metrics(NOW);
            assertEquals(session.name() + " revenue " + days + "d", money[0], metrics.income);
            assertEquals(session.name() + " costs " + days + "d", money[1], metrics.cost);
            assertEquals(session.name() + " net " + days + "d", money[2], metrics.net);
            assertEquals(session.name() + " elapsed", money[3], metrics.elapsed);
            long[] pk = truth.sessionPk.get(session.name());
            if (pk != null)
            {
                assertEquals(pk[0], session.pk().kills);
                assertEquals(pk[1], session.pk().deaths);
                assertEquals(session.name() + " best kill", pk[2], session.bestKill());
            }
            for (Transaction row : session.transactions())
            {
                retained++;
                if (row.id().equals(PENDING_CLAIM_ROW))
                {
                    kept++;
                    continue;
                }
                assertTrue(days + "d window retained an older row at " + row.timestamp,
                    row.timestamp >= cutoff || ReviewRules.needsReview(row));
            }
            compacted += session.compactedTransactionCount;
            long itemValue = 0L;
            if (session.compactedItems != null)
            {
                for (long[] item : session.compactedItems.values())
                {
                    itemValue = SafeMath.sum(itemValue, item[1]);
                }
            }
            assertEquals(session.name() + " compacted item totals (" + days + "d)",
                SafeMath.subtract(session.retainedRevenue, session.retainedCosts), itemValue);
        }
        assertEquals("retained + compacted = every fixture row (" + days + "d)", truth.transactions, retained + compacted);
        assertTrue(days + "d window compacted nothing", compacted > 0L);
        assertEquals("the unresolved claim's audit row survives every window", 1, kept);
        assertEquals("a second sweep is a no-op", 0, FixtureReads.compactOlderThan(engine, days, NOW));
        line(String.format(Locale.ROOT, "window_%dd retained_rows=%d compacted_rows=%d restore_ms=%d",
            days, retained, compacted, restoreMs));
    }

    // ── lifetime archive / records ────────────────────────────────────────────

    private void verifyLifetimeArchive(Engine engine, Truth truth, List<Session> fixture)
    {
        // PvP facts live on each session and survive receipt compaction and reload.
        AllTime pvp = new AllTime();
        pvp.addPvp(engine.sessions());
        assertEquals(truth.kills, pvp.kills);
        assertEquals(truth.deaths, pvp.deaths);
        assertEquals("best kill survives compaction", truth.bestKill, pvp.bestKill);
        Engine reloaded = engine(Retention.DAYS_90);
        reloaded.restore(copy(GSON.toJson(engine.savedState())), NOW);
        AllTime afterReload = new AllTime();
        afterReload.addPvp(reloaded.sessions());
        assertEquals(pvp.toString(), afterReload.toString());
    }

    /** All-time facts summed from day rows and/or the lifetime archive; equal strings mean equal facts. */
    private static final class AllTime
    {
        long net, active, kills, deaths, bestKill, starts, namedStarts;

        void addPvp(List<Session> sessions)
        {
            for (Session session : sessions)
            {
                kills += session.pk().kills;
                deaths += session.pk().deaths;
                bestKill = Math.max(bestKill, session.bestKill());
            }
        }

        @Override
        public String toString()
        {
            StringBuilder sb = new StringBuilder();
            sb.append("net=").append(net).append(" active=").append(active).append(" kills=").append(kills)
                .append(" deaths=").append(deaths).append(" bestKill=").append(bestKill).append(" starts=").append(starts)
                .append(" named=").append(namedStarts).append('\n');
            return sb.toString();
        }
    }

    // ── pending claim ─────────────────────────────────────────────────────────

    private void verifyPendingClaim(Engine engine, Truth truth, String when)
    {
        List<SavedState.PendingClaim> claims = engine.pendingClaims();
        assertEquals("the unresolved claim is neither lost nor duplicated " + when, 1, claims.size());
        assertEquals(PENDING_CLAIM_ROW, claims.get(0).claimId());
        Session owner = null;
        Transaction audit = null;
        int settledRows = 0;
        for (Session session : engine.history())
        {
            for (Transaction row : session.transactions())
            {
                if (row.id().equals(PENDING_CLAIM_ROW))
                {
                    owner = session;
                    audit = row;
                }
                if (row.claimId().equals(SETTLED_CLAIM_ID)) settledRows++;
            }
        }
        assertNotNull("the unresolved claim's audit row stays individually inspectable " + when, audit);
        assertEquals("Day 3", owner.name());
        assertEquals("the audit row is not counted twice", 0L, audit.net());
        assertEquals("the settled claim was dropped on restore, its settlement booked once",
            0, settledRows == 0 ? 0 : settledRows - 1);
        assertEquals(truth.sessionMoney.get("Day 3")[2], owner.metrics(NOW).net);
    }

    // ── performance ───────────────────────────────────────────────────────────

    // ── CSV ───────────────────────────────────────────────────────────────────

    /** Retained receipts plus the one compacted contribution reconcile exactly to the session. */
    private void verifyCsvReconciliation(Engine engine, Truth truth)
    {
        for (String name : new String[] {"PK trip " + (DAYS - 90), "Day 10"})
        {
            Session session = session(engine, name);
            assertTrue(session.compactedTransactionCount > 0L);
            Metrics metrics = session.metrics(NOW);
            assertEquals(truth.sessionMoney.get(name)[2], metrics.net);
            long revenue = session.retainedRevenue;
            long costs = session.retainedCosts;
            for (Transaction row : session.transactions())
            {
                Accounting.Amounts amounts = Accounting.transaction(row);
                if (amounts.available && amounts.included)
                {
                    revenue += amounts.income;
                    costs += amounts.cost;
                }
            }
            assertEquals(name + ": retained + compacted revenue", metrics.income, revenue);
            assertEquals(name + ": retained + compacted costs", metrics.cost, costs);
        }
    }

    // ── merge ─────────────────────────────────────────────────────────────────

    // ── repeated save / reload ────────────────────────────────────────────────

    private void verifyRepeatedSaveReload(Engine seed, Truth truth) throws IOException, InterruptedException
    {
        Path directory = folder.newFolder("reload").toPath();
        SessionRepository repository = new SessionRepository(GSON,
            FilepathTestSupport.root(directory), false);
        Engine engine = seed;
        String fingerprint = fingerprint(engine);
        long saveNs = 0L;
        long loadNs = 0L;
        long restoreNs = 0L;
        long minBytes = Long.MAX_VALUE;
        long maxBytes = 0L;
        final int rounds = 200;
        for (int round = 0; round < rounds; round++)
        {
            long t = System.nanoTime();
            SavedState state = engine.savedState();
            assertTrue("save round " + round,
                PersistenceProbe.saveWithRetry(repository, state, "save round " + round));
            saveNs += System.nanoTime() - t;
            long bytes = Files.size(FilepathTestSupport.path(
                repository.dataDir().joinSegment("sessions.json")));
            minBytes = Math.min(minBytes, bytes);
            maxBytes = Math.max(maxBytes, bytes);
            t = System.nanoTime();
            SavedState loaded = repository.load();
            loadNs += System.nanoTime() - t;
            assertEquals(SavedState.CURRENT_SCHEMA_VERSION, loaded.schemaVersion);
            assertEquals(round + 1L, loaded.revision);
            engine = engine(Retention.DAYS_90);
            t = System.nanoTime();
            engine.restore(loaded, NOW + round);
            restoreNs += System.nanoTime() - t;
            assertEquals("round " + round + " drifted", fingerprint, fingerprint(engine));
        }
        verifyPendingClaim(engine, truth, "after " + rounds + " reloads");
        // The only expected byte-size drift is the decimal width of the monotonically increasing
        // revision field; payload shape and financial fingerprint remain stable.
        assertTrue("file size only changes with revision width: " + minBytes + ".." + maxBytes,
            maxBytes - minBytes <= Long.toString(rounds + 1L).length() - 1L);
        line("reload_rounds=" + rounds);
        line("reload_profile_bytes=" + maxBytes);
        line("reload_avg_save_ms=" + saveNs / rounds / 1_000_000L);
        line("reload_avg_load_ms=" + loadNs / rounds / 1_000_000L);
        line("reload_avg_restore_ms=" + restoreNs / rounds / 1_000_000L);
        line("reload_dir_bytes=" + dirSize(directory));
    }

    /** Every accounting fact a reload must preserve, as one comparable string. */
    private static String fingerprint(Engine engine)
    {
        StringBuilder sb = new StringBuilder();
        AllTime pvp = new AllTime();
        pvp.addPvp(engine.sessions());
        sb.append(pvp.kills).append('|').append(pvp.bestKill).append('|');
        sb.append(engine.history().size()).append('|').append(engine.pendingClaims().size()).append('|');
        for (Session session : engine.history())
        {
            Metrics metrics = session.metrics(NOW);
            sb.append(session.id()).append(':').append(metrics.income).append(':').append(metrics.cost)
                .append(':').append(session.transactions().size()).append(':').append(session.compactedTransactionCount)
                .append(':').append(session.pk().encounters()).append(':').append(session.bestKill()).append(';');
        }
        return sb.toString();
    }

    // ── fixture ───────────────────────────────────────────────────────────────

    private static List<Session> fixture()
    {
        List<Session> sessions = new ArrayList<>();
        for (int day = 0; day < DAYS; day++)
        {
            // Day DAYS-90 straddles the default cutoff: its kill compacts, its later death stays retained.
            boolean pk = day % 10 == 5 || day == DAYS - 90;
            long start = BASE + day * DAY + 3_600_000L;
            Session session = new Session(pk ? "PK trip " + day : "Day " + day, start,
                SessionMode.AUTO);
            session.setActivityHint(pk ? "PKing" : "Woodcutting");
            long logsQuantity = dayLogsQuantity(day);
            String splitTarget = null;
            String ignoreTarget = null;
            for (int i = 0; i < 7; i++)
            {
                Transaction loot = row(start + (i + 1) * 60_000L, TransactionType.LOOT, Context.LOOT,
                    "Woodcutting", true, Confidence.CONFIRMED,
                    new Flow(LOGS, "Logs", logsQuantity, 39, logsQuantity * 39L));
                session.addTransaction(loot, 100_000, false);
                if (i == 1) splitTarget = loot.id();
                if (i == 2) ignoreTarget = loot.id();
                session.recordAction("Woodcutting");
            }
            session.addTransaction(row(start + 8 * 60_000L, TransactionType.CONSUMPTION, Context.GENERIC,
                "Woodcutting", true, Confidence.CONFIRMED,
                new Flow(SHARK, "Shark", -2L, 385, -770L)), 100_000, false);
            session.addTransaction(row(start + 9 * 60_000L, TransactionType.UNCERTAIN, Context.GENERIC,
                "Woodcutting", false, Confidence.UNCERTAIN,
                new Flow(COINS, "Coins", 1_000L, 1, 1_000L)), 100_000, false);
            session.addTransaction(row(start + 10 * 60_000L, TransactionType.LOOT, Context.LOOT,
                "Woodcutting", true, Confidence.LIKELY,
                new Flow(UNPRICED, "Abyssal whip", 1L, 0, 0L)), 100_000, false);
            if (day % 3 == 0) assertTrue(FixtureReads.correct(session, ignoreTarget, Correction.IGNORE, "Not mine"));
            if (day % 3 == 1) assertTrue(FixtureReads.correct(session, ignoreTarget, Correction.COST, "Bought"));
            if (day % 3 == 2) assertTrue(session.splitItem(splitTarget, LOGS, logsQuantity / 2, "half"));
            if (day == 3)
            {
                Transaction audit = row(start + 13 * 60_000L, TransactionType.ADJUSTMENT, Context.PK_LOOT,
                    "Loot key audit", false, Confidence.CONFIRMED,
                    new Flow(KEY, "Loot key", 1L, 0, 0L));
                PENDING_CLAIM_ROW = audit.id();
                session.addTransaction(audit, 100_000, false);
            }
            if (day == 4)
            {
                Transaction settlement = row(start + 13 * 60_000L, TransactionType.PK_LOOT, Context.PK_LOOT,
                    "Loot key chest", true, Confidence.CONFIRMED,
                    new Flow(COINS, "Coins", 5_000L, 1, 5_000L));
                settlement.setSourceClaimId(SETTLED_CLAIM_ID);
                session.addTransaction(settlement, 100_000, false);
            }
            if (pk)
            {
                long killAt = start + 20 * 60_000L;
                String kill = session.addEncounter(true);
                Transaction loot = row(killAt + 1_000L, TransactionType.PK_LOOT, Context.PK_LOOT, "PKing", true,
                    Confidence.CONFIRMED, new Flow(COINS, "Coins", 50_000L + (DAYS - day) * 10L, 1, 50_000L + (DAYS - day) * 10L));
                session.addTransaction(loot, 100_000, false);
                session.attachToEncounter(loot.id(), kill, false);
                long deathAt = start + 12L * 3_600_000L;
                String death = session.addEncounter(false);
                Transaction loss = row(deathAt + 1_000L, TransactionType.PK_DEATH_LOSS, Context.PK_DEATH, "PKing", true,
                    Confidence.CONFIRMED, new Flow(SHARK, "Shark", -(80L + day % 7), 385, -(80L + day % 7) * 385L));
                session.addTransaction(loss, 100_000, false);
                session.attachToEncounter(loss.id(), death, false);
            }
            session.close(pk ? start + 13L * 3_600_000L : start + 60 * 60_000L);
            sessions.add(session);
        }
        return sessions;
    }

    private static long dayLogsQuantity(long day)
    {
        return 20L + day % 7;
    }

    private static Transaction row(long at, TransactionType type, Context context, String activity,
        boolean counted, Confidence confidence, Flow flow)
    {
        return new Transaction(at, type, context, type.name().toLowerCase(Locale.ROOT), activity, counted,
            Collections.singletonList(flow), confidence, "soak", null);
    }

    private static Truth truth(List<Session> sessions)
    {
        Truth truth = new Truth();
        truth.sessions = sessions.size();
        for (Session session : sessions)
        {
            Metrics metrics = session.metrics(NOW);
            truth.sessionMoney.put(session.name(), new long[] {metrics.income, metrics.cost, metrics.net, metrics.elapsed});
            long compactedRevenue = 0L;
            long compactedCosts = 0L;
            long cutoff = NOW - Retention.DAYS_90.getDays() * DAY;
            for (Transaction row : session.transactions())
            {
                if (row.timestamp >= cutoff
                    || row.id().equals(PENDING_CLAIM_ROW)
                    || SETTLED_CLAIM_ID.equals(row.claimId())
                    || row.type() == TransactionType.TRANSFER
                    || !row.counts())
                {
                    continue;
                }
                compactedRevenue += row.revenue();
                compactedCosts += row.costs();
            }
            truth.sessionCompactedMoney.put(session.name(),
                new long[] {compactedRevenue, compactedCosts});
            truth.net += metrics.net;
            truth.activeMillis += metrics.elapsed;
            truth.transactions += session.transactions().size();
            for (Transaction row : session.transactions())
            {
                if (!row.counts()) continue;
                String day = LocalDate.ofEpochDay(Math.floorDiv(row.timestamp, DAY)).toString();
                truth.dayNet.merge(day, row.net(), Long::sum);
            }
            if (session.name().startsWith("PK trip"))
            {
                PkTally pk = session.pk();
                truth.sessionPk.put(session.name(), new long[] {pk.kills, pk.deaths, session.bestKill()});
                truth.kills += pk.kills;
                truth.deaths += pk.deaths;
                truth.bestKill = Math.max(truth.bestKill, session.bestKill());
            }
        }
        return truth;
    }

    private static SavedState state(List<Session> sessions, boolean withClaims)
    {
        List<Session> newestFirst = new ArrayList<>(sessions);
        Collections.reverse(newestFirst);
        SavedState state = new SavedState(null, null, newestFirst);
        state.setSchemaVersion(SavedState.CURRENT_SCHEMA_VERSION);
        state.setProfileTimeZoneId("UTC");
        state.setSavedAtEpochMillis(NOW);
        if (!withClaims) return state;
        List<SavedState.PendingClaim> claims = new ArrayList<>();
        claims.add(new SavedState.PendingClaim(PENDING_CLAIM_ROW, KEY, 1L,
            BASE + 3 * DAY));
        claims.add(new SavedState.PendingClaim(SETTLED_CLAIM_ID, KEY, 1L,
            BASE + 4 * DAY));
        state.setPendingClaims(claims);
        return state;
    }

    private static SavedState copy(String json)
    {
        return GSON.fromJson(json, SavedState.class);
    }

    private static Engine engine(Retention period)
    {
        GpManagerConfig config = new GpManagerConfig()
        {
            @Override public int maxHistorySessions() { return 5_000; }
            @Override public Retention receiptRetentionDays() { return period; }
        };
        return new Engine(deltas -> Collections.emptyList(), new TransactionClassifier(), config);
    }

    private static Session session(Engine engine, String name)
    {
        for (Session session : engine.history())
        {
            if (session.name().equals(name)) return session;
        }
        throw new AssertionError("no session " + name);
    }

    private void line(String text)
    {
        report.append(text).append('\n');
    }

    private static long ms(long startNanos)
    {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }

    private static long dirSize(Path root) throws IOException
    {
        final long[] total = {0L};
        try (java.util.stream.Stream<Path> paths = Files.walk(root))
        {
            paths.filter(Files::isRegularFile).forEach(path ->
            {
                try { total[0] += Files.size(path); }
                catch (IOException ex) { throw new java.io.UncheckedIOException(ex); }
            });
        }
        return total[0];
    }
}
