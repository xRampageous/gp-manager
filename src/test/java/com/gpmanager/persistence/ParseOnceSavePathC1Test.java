package com.gpmanager;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import net.runelite.client.util.Filepath;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * C1 parse-once save path: the streamed header stays the CAS authority, a damaged primary is
 * preserved, and every durable field still round-trips at the 30,000-row cap.
 */
public class ParseOnceSavePathC1Test {
    private static final long DAY = 86_400_000L;
    private static final long NOW = 1_700_000_000_000L;

    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    static {
        JsonCodec.bind(new Gson());
    }

    /** The established synthetic receipt shape: one flow, alternating income and supply cost. */
    private static Transaction receipt(long at, int index) {
        boolean cost = index % 5 == 0;
        return Tx.of(at, cost ? TransactionType.CONSUMPTION : TransactionType.LOOT,
                cost ? Context.GENERIC : Context.LOOT, "Parse-once probe", true,
                Collections.singletonList(new Flow(cost ? 385 : 536, cost ? "Shark" : "Dragon bones",
                        cost ? -1 : 1, cost ? 1_000 : 2_000, cost ? -1_000L : 2_000L)));
    }

    /** Every durable field named by the checkpoint, with 30,000 live rows. */
    private static SavedState fullState() {
        Session general = new Session("Overall", NOW, SessionMode.GENERAL);
        Session custom = new Session("Current", NOW, SessionMode.GENERAL);
        for (int index = 0; index < 30_000; index++) custom.transactions.add(receipt(NOW + index, index));

        custom.compactedItems = new HashMap<>();
        custom.compactedItems.put("loot:536:Dragon bones", new long[] {2L, 4_000L});
        custom.correctionHistory.add(new CorrectionRecord("owner fix", Collections.singletonList(
                new CorrectionRecord.Change(custom.transactions.get(0).id(), Correction.AUTO,
                        Correction.IGNORE, null, "why"))));

        Session history = new Session("Finished", NOW - DAY, SessionMode.GENERAL);
        history.transactions.add(receipt(NOW - DAY, 1));
        history.close(NOW - DAY + 60_000L);
        SavedState state = new SavedState(general, custom,
                new ArrayList<>(Collections.singletonList(history)));

        GeOffer offer = new GeOffer("offer-1", 3, GeOffer.Side.SELL, 536, "Dragon bones",
                10L, 2_000L, NOW, custom.id());
        offer.filledQty = 4L; offer.settledQty = 2L; offer.settledExecutionGp = 4_000L;

        Session copy = new Session("Copy", NOW, SessionMode.GENERAL);
        copy.transactions.add(receipt(NOW, 2));
        state.savedSessions = new ArrayList<>();
        state.savedSessions.add(new SavedState.SavedSession("copy-1", copy,
                MarketRows.rows(Collections.singletonList(offer), id -> null, null)));
        state.geCustody().add(offer);
        state.setProfileTimeZoneId("Europe/London");
        state.setSavedAtEpochMillis(NOW - 5_000L);

        TrackedBasisState basis = state.trackedBasis();
        basis.basisEpochMillis = NOW;
        BasisPool pool = new BasisPool(536);
        pool.availableQty = 5L; pool.availableBasisGp = 1_000L;
        pool.fencedAt = NOW - 1L; pool.acquiredAt = NOW - 2L;
        pool.fenceOwners = new HashSet<>(Collections.singletonList("review-1"));
        basis.pools().add(pool);

        RaidHistory.State raids = new RaidHistory.State();
        RaidHistory.Run run = new RaidHistory.Run();
        run.id = "1:run"; run.mode = "Observed"; run.started = NOW; run.ended = NOW + 1_000L;
        run.complete = run.claimed = true; run.owners.add(custom.id());
        raids.runs.add(run); raids.seen = 1; raids.supplies.put(536, 3L);
        state.raidHistory = raids;

        state.setPendingClaims(Collections.singletonList(new SavedState.PendingClaim("claim-1", 536, 2L, NOW)));
        state.lootingBag = new HashMap<>();
        state.lootingBag.put(536, 3L);
        return state;
    }

    private static SavedState state(String name) {
        return new SavedState(null, new Session(name, NOW, SessionMode.GENERAL),
                Collections.emptyList());
    }

    private static void seed(SessionRepository repository) {
        assertTrue(repository.save(new WriteIntent(null, repository.generation,
                repository.revision, state("Older"), null)));
        assertTrue(repository.save(new WriteIntent(null, repository.generation,
                repository.revision, state("Newer"), null)));
    }

    private static Path primary(Path directory) {
        return directory.resolve("sessions.json");
    }

    private static int corruptCopies(Path directory) throws IOException {
        try (var files = Files.list(directory)) {
            return (int) files.filter(path -> path.getFileName().toString()
                    .startsWith("sessions.corrupt-")).count();
        }
    }

    @Test
    public void thirtyThousandRowsRoundTripTheCheckpointDurableFields() throws Exception {
        Path directory = temporary.newFolder().toPath();
        SessionRepository repository = new SessionRepository(new Gson(),
                FilepathTestSupport.root(directory), false);
        SavedState saved = fullState();
        assertTrue(repository.save(new WriteIntent(null, repository.generation,
                repository.revision, saved, null)));

        SavedState loaded = repository.load();
        assertEquals(SavedState.CURRENT_SCHEMA_VERSION, loaded.schemaVersion);
        assertEquals(1L, loaded.revision);
        assertEquals(30_000, loaded.customSession.transactions().size());
        assertEquals("Current", loaded.customSession.name());
        assertEquals(1, loaded.history.size());
        assertEquals("Finished", loaded.history.get(0).name());

        long[] compacted = loaded.customSession.compactedItems.get("loot:536:Dragon bones");
        assertEquals(2L, compacted[0]);
        assertEquals(4_000L, compacted[1]);
        assertEquals(1, loaded.customSession.correctionHistory.size());
        assertEquals("owner fix", loaded.customSession.correctionHistory.get(0).reason());
        assertEquals(Correction.IGNORE,
                loaded.customSession.correctionHistory.get(0).changes().get(0).newCorrection);

        assertEquals("Europe/London", loaded.profileTimeZoneId());
        assertEquals(NOW - 5_000L, loaded.savedAtEpochMillis);
        assertEquals(1, loaded.savedSessions.size());
        assertEquals("copy-1", loaded.savedSessions.get(0).id);
        assertEquals("Copy", loaded.savedSessions.get(0).session.name());
        assertEquals(1, loaded.savedSessions.get(0).market.size());
        assertEquals("offer-1", loaded.savedSessions.get(0).market.get(0).presentationId);
        assertEquals(1, loaded.geCustody().size());
        assertEquals("offer-1", loaded.geCustody().get(0).offerId);
        assertEquals(4L, loaded.geCustody().get(0).filledQty);
        assertEquals(1, loaded.trackedBasis().pools().size());
        assertEquals(NOW, loaded.trackedBasis().basisEpochMillis);
        assertEquals(536, loaded.trackedBasis().pools().get(0).itemId);
        assertEquals(5L, loaded.trackedBasis().pools().get(0).availableQty);
        assertEquals(1_000L, loaded.trackedBasis().pools().get(0).availableBasisGp);
        assertEquals(NOW - 1L, loaded.trackedBasis().pools().get(0).fencedAt);
        assertEquals(NOW - 2L, loaded.trackedBasis().pools().get(0).acquiredAt);
        assertEquals(Collections.singleton("review-1"),
                loaded.trackedBasis().pools().get(0).fenceOwners);
        assertEquals(1, loaded.raidHistory.runs.size());
        assertEquals("1:run", loaded.raidHistory.runs.get(0).id);
        assertEquals(1, loaded.pendingClaims().size());
        assertEquals("claim-1", loaded.pendingClaims().get(0).claimId());
        assertEquals(3L, (long) loaded.lootingBag.get(536));
    }

    @Test
    public void aDamagedPrimaryStillYieldsTheBackupRevisionAndIsPreserved() throws Exception {
        Path directory = temporary.newFolder().toPath();
        SessionRepository repository = new SessionRepository(new Gson(),
                FilepathTestSupport.root(directory), false);
        seed(repository);
        JsonObject payload = new JsonParser().parse(Files.readString(primary(directory)))
                .getAsJsonObject();
        payload.addProperty("savedSessions", "damaged optional list");
        Files.writeString(primary(directory), new Gson().toJson(payload), StandardCharsets.UTF_8);
        byte[] damaged = Files.readAllBytes(primary(directory));
        byte[] backup = Files.readAllBytes(directory.resolve("sessions.backup.json"));

        SavedState loaded = repository.load();
        assertEquals("the recoverable revision comes from the backup", 1L, loaded.revision);
        assertEquals("Older", loaded.customSession.name());
        assertEquals("sessions.backup.json", repository.recovery);
        assertEquals(1, corruptCopies(directory));
        assertArrayEquals("the backup was not rewritten", backup,
                Files.readAllBytes(directory.resolve("sessions.backup.json")));
        Path kept;
        try (var files = Files.list(directory)) {
            kept = files.filter(path -> path.getFileName().toString()
                    .startsWith("sessions.corrupt-")).findFirst().orElseThrow();
        }
        assertArrayEquals("the damaged bytes are preserved", damaged, Files.readAllBytes(kept));
    }

    @Test
    public void aTrailingDocumentIsNeverLoadedAsStateAndIsPreserved() throws Exception {
        Path directory = temporary.newFolder().toPath();
        SessionRepository repository = new SessionRepository(new Gson(),
                FilepathTestSupport.root(directory), false);
        seed(repository);
        Files.writeString(primary(directory),
                Files.readString(primary(directory)) + "\n{\"schemaVersion\":110,\"revision\":3}",
                StandardCharsets.UTF_8);
        byte[] damaged = Files.readAllBytes(primary(directory));

        SavedState loaded = repository.load();
        assertEquals("the backup revision is used", 1L, loaded.revision);
        assertEquals("Older", loaded.customSession.name());
        assertEquals("sessions.backup.json", repository.recovery);
        assertEquals(1, corruptCopies(directory));
        Path kept;
        try (var files = Files.list(directory)) {
            kept = files.filter(path -> path.getFileName().toString()
                    .startsWith("sessions.corrupt-")).findFirst().orElseThrow();
        }
        assertArrayEquals("the trailing document is preserved byte for byte",
                damaged, Files.readAllBytes(kept));

        assertTrue(repository.save(new WriteIntent(null, repository.generation,
                repository.revision, state("Recovered"), null)));
        assertEquals("Recovered", repository.load().customSession.name());
    }

    @Test
    public void aTruncatedPrimaryIsNeverLoadedAsStateAndIsPreserved() throws Exception {
        Path directory = temporary.newFolder().toPath();
        SessionRepository repository = new SessionRepository(new Gson(),
                FilepathTestSupport.root(directory), false);
        seed(repository);
        Files.write(primary(directory), "{truncated".getBytes(StandardCharsets.UTF_8));
        byte[] truncated = Files.readAllBytes(primary(directory));

        SavedState loaded = repository.load();
        assertEquals(1L, loaded.revision);
        assertEquals("sessions.backup.json", repository.recovery);
        assertEquals(1, corruptCopies(directory));
        Path kept;
        try (var files = Files.list(directory)) {
            kept = files.filter(path -> path.getFileName().toString()
                    .startsWith("sessions.corrupt-")).findFirst().orElseThrow();
        }
        assertEquals(new String(truncated, StandardCharsets.UTF_8), Files.readString(kept));
    }

    @Test
    public void aTruncatedNextIsRefusedWithoutReplacingThePrimary() throws Exception {
        Path directory = temporary.newFolder().toPath();
        TruncatingNext repository = new TruncatingNext(directory);
        seed(repository);
        byte[] primary = Files.readAllBytes(primary(directory));
        repository.truncate = true;

        var outcome = repository.commit(new WriteIntent(null, repository.generation,
                repository.revision, state("Refused"), null), false);
        assertEquals(SessionRepository.ReplaceOutcome.Kind.FAILED_UNCHANGED, outcome.kind);
        assertEquals("the good primary stays byte-identical",
                new String(primary, StandardCharsets.UTF_8),
                Files.readString(primary(directory)));
        assertEquals(0, corruptCopies(directory));
    }

    @Test
    public void aForeignSchemaIsReadOnlyAndNeverRewritten() throws Exception {
        Path directory = temporary.newFolder().toPath();
        SessionRepository repository = new SessionRepository(new Gson(),
                FilepathTestSupport.root(directory), false);
        seed(repository);
        JsonObject payload = new JsonParser().parse(Files.readString(primary(directory)))
                .getAsJsonObject();
        payload.addProperty("schemaVersion", SavedState.CURRENT_SCHEMA_VERSION + 1);
        Files.writeString(primary(directory), new Gson().toJson(payload), StandardCharsets.UTF_8);
        byte[] foreign = Files.readAllBytes(primary(directory));

        var outcome = repository.commit(new WriteIntent(null, repository.generation,
                repository.revision, state("Must not land"), null), false);
        assertEquals(SessionRepository.ReplaceOutcome.Kind.FAILED_UNCHANGED, outcome.kind);
        assertEquals(new String(foreign, StandardCharsets.UTF_8),
                Files.readString(primary(directory)));
        assertEquals(0, corruptCopies(directory));
    }

    @Test
    public void aDeniedPrimaryIsARetryableFailureNotAbsence() throws Exception {
        Path directory = temporary.newFolder().toPath();
        SessionRepository repository = new SessionRepository(new Gson(),
                FilepathTestSupport.root(directory), false);
        seed(repository);
        byte[] backup = Files.readAllBytes(directory.resolve("sessions.backup.json"));
        Files.delete(primary(directory));
        Files.createDirectory(primary(directory));

        var outcome = repository.commit(new WriteIntent(null, repository.generation,
                repository.revision, state("Must not land"), null), false);
        assertEquals("a denied read is not a competing commit",
                SessionRepository.ReplaceOutcome.Kind.FAILED_UNCHANGED, outcome.kind);
        assertTrue("the primary path was not replaced", Files.isDirectory(primary(directory)));
        assertEquals(new String(backup, StandardCharsets.UTF_8),
                Files.readString(directory.resolve("sessions.backup.json")));
        assertEquals(0, corruptCopies(directory));
    }

    @Test
    public void aCasConflictWritesNothingAndReportsConflict() throws Exception {
        Path directory = temporary.newFolder().toPath();
        SessionRepository writer = new SessionRepository(new Gson(),
                FilepathTestSupport.root(directory), false);
        seed(writer);
        byte[] primary = Files.readAllBytes(primary(directory));

        var stale = new SessionRepository(new Gson(), FilepathTestSupport.root(directory), false);
        stale.load();
        var outcome = stale.commit(new WriteIntent(null, stale.generation, 1L,
                state("Stale"), null), false);
        assertEquals(SessionRepository.ReplaceOutcome.Kind.CONFLICT, outcome.kind);
        assertEquals(new String(primary, StandardCharsets.UTF_8),
                Files.readString(primary(directory)));
        assertEquals(0, corruptCopies(directory));
    }

    @Test
    public void aFailedBackupRotationReportsPrimaryOnly() throws Exception {
        Path directory = temporary.newFolder().toPath();
        seed(new SessionRepository(new Gson(), FilepathTestSupport.root(directory), false));
        BackupFails repository = new BackupFails(directory);
        var outcome = repository.replaceStateDetailed(new WriteIntent(null,
                repository.generation, 2L, state("Reset"), null));
        assertEquals(SessionRepository.ReplaceOutcome.Kind.COMMITTED_PRIMARY_ONLY, outcome.kind);
        assertEquals("Reset", new SessionRepository(new Gson(),
                FilepathTestSupport.root(directory), false).load().customSession.name());
    }

    @Test
    public void aCorruptScalarHeaderFailsClosedWithoutThrowing() throws Exception {
        Path directory = temporary.newFolder().toPath();
        seed(new SessionRepository(new Gson(), FilepathTestSupport.root(directory), false));
        JsonObject payload = new JsonParser().parse(Files.readString(primary(directory)))
                .getAsJsonObject();
        payload.addProperty("schemaVersion", "not-a-number");
        Files.writeString(primary(directory), new Gson().toJson(payload), StandardCharsets.UTF_8);
        byte[] damaged = Files.readAllBytes(primary(directory));
        SessionRepository repository = new SessionRepository(new Gson(),
                FilepathTestSupport.root(directory), false);

        var outcome = repository.commit(new WriteIntent(null, repository.generation, 2L,
                state("Must not land"), null), false);
        assertEquals(SessionRepository.ReplaceOutcome.Kind.FAILED_UNCHANGED, outcome.kind);
        assertEquals("a corrupt scalar is preserved in place",
                new String(damaged, StandardCharsets.UTF_8),
                Files.readString(primary(directory)));
        assertEquals(0, corruptCopies(directory));
    }

    @Test
    public void coldSaveAtThirtyThousandStaysUnderFiveSeconds() throws Exception {
        Path directory = temporary.newFolder().toPath();
        Engine engine = new Engine(deltas -> Collections.emptyList(),
                new TransactionClassifier(), new GpManagerConfig() {});
        engine.startCustom("Cold", NOW);
        for (int index = 0; index < 30_000; index++)
            engine.session().addTransaction(receipt(NOW + index, index), 30_000, false);
        SessionRepository repository = new SessionRepository(new Gson(),
                FilepathTestSupport.root(directory), false);
        PersistenceWriter writer = new PersistenceWriter(repository);
        Persistence persistence = new Persistence(null, null, repository, writer, engine);
        try {
            long start = System.nanoTime();
            boolean saved = persistence.saveNow();
            long elapsed = System.nanoTime() - start;
            assertTrue("the cold save committed", saved);
            assertTrue("30k cold save took " + elapsed / 1e6 + " ms", elapsed < 5_000_000_000L);
            assertEquals(30_000, repository.load().customSession.transactions().size());
        } finally {
            writer.shutdown(Duration.ofSeconds(5));
        }
    }

    private static final class TruncatingNext extends SessionRepository {
        boolean truncate;

        TruncatingNext(Path directory) {
            super(new Gson(), FilepathTestSupport.root(directory), false);
        }

        @Override SavedState readState(Filepath path) throws IOException {
            if (truncate && path.getFileName().toString().equals("sessions.next.json"))
                Files.write(FilepathTestSupport.path(path),
                        "{truncated".getBytes(StandardCharsets.UTF_8));
            return super.readState(path);
        }
    }

    private static final class BackupFails extends SessionRepository {
        BackupFails(Path directory) {
            super(new Gson(), FilepathTestSupport.root(directory), false);
        }

        @Override void replaceBackup(ScopeFiles files, String tempName) throws IOException {
            throw new AccessDeniedException(files.backup.toString());
        }
    }

}
