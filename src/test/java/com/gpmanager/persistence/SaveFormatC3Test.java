package com.gpmanager;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * C3: the save format guard. Absent and equal formats load and save; a newer format is displayed
 * read-only and never rewritten, including when it is the backup. Unknown additive fields are
 * ignored rather than fatal, and the next save stamps the current format.
 */
public class SaveFormatC3Test
{
    private static final long NOW = System.currentTimeMillis();
    private static final TrackingIdentity ALICE = new TrackingIdentity("rsprofile.c3-a", 33);
    private static final TrackingIdentity BOB = new TrackingIdentity("rsprofile.c3-b", 66);

    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    static
    {
        JsonCodec.bind(new Gson());
    }

    private static Engine engine()
    {
        return new Engine(changes ->
        {
            List<Flow> flows = new ArrayList<>();
            changes.forEach((id, quantity) -> flows.add(new Flow(id, "Item " + id, quantity, 100, quantity * 100)));
            return flows;
        }, new TransactionClassifier(), new GpManagerConfig() {});
    }

    private static SavedState state(String name)
    {
        Session session = new Session(name, NOW, SessionMode.GENERAL);
        session.addTransaction(Tx.of(NOW + 1_000L, TransactionType.LOOT, Context.LOOT, "Save format", true,
            Collections.singletonList(new Flow(536, "Dragon bones", 2L, 1_000, 2_000L))), 2_000, false);
        return new SavedState(null, session, Collections.emptyList());
    }

    private static SessionRepository repository(Path directory)
    {
        return new SessionRepository(new Gson(), FilepathTestSupport.root(directory), true);
    }

    private static void seed(Path directory) throws IOException
    {
        SessionRepository repository = repository(directory);
        repository.bindIdentity(ALICE);
        assertTrue(repository.save(new WriteIntent(ALICE, repository.generation, repository.revision,
            state("Older"), null)));
        assertTrue(repository.save(new WriteIntent(ALICE, repository.generation, repository.revision,
            state("Alice"), null)));
    }

    private static SavedState boundLoad(Path directory)
    {
        SessionRepository repository = repository(directory);
        repository.bindIdentity(ALICE);
        return repository.load();
    }

    private static Path file(Path directory, String name) throws IOException
    {
        try (var files = Files.walk(directory))
        {
            return files.filter(path -> path.getFileName().toString().equals(name)).findFirst().orElseThrow();
        }
    }

    private static Path primary(Path directory, TrackingIdentity identity)
    {
        return FilepathTestSupport.path(repository(directory).scopeDir(identity)).resolve("sessions.json");
    }

    private static JsonObject json(Path path) throws IOException
    {
        return new JsonParser().parse(Files.readString(path)).getAsJsonObject();
    }

    private static void patch(Path path, String field, com.google.gson.JsonElement value) throws IOException
    {
        JsonObject payload = json(path);
        payload.add(field, value);
        Files.writeString(path, new Gson().toJson(payload), StandardCharsets.UTF_8);
    }

    private static void remove(Path path, String field) throws IOException
    {
        JsonObject payload = json(path);
        payload.remove(field);
        Files.writeString(path, new Gson().toJson(payload), StandardCharsets.UTF_8);
    }

    @Test
    public void anAbsentFormatLoadsAndTheNextSaveStampsTheCurrentFormat() throws Exception
    {
        Path directory = temporary.newFolder().toPath();
        seed(directory);
        Path primary = file(directory, "sessions.json");
        remove(primary, "formatVersion");
        assertFalse("the fixture really is an older-style file", json(primary).has("formatVersion"));

        try (Loaded loaded = new Loaded(directory))
        {
            assertEquals("Alice", loaded.engine.session().name());
            assertFalse(loaded.engine.readOnly());
            assertTrue(loaded.disk.saveNow());
        }
        assertEquals(SavedState.CURRENT_FORMAT_VERSION, json(primary).get("formatVersion").getAsInt());
        SessionRepository reload = repository(directory);
        reload.bindIdentity(ALICE);
        assertEquals("Alice", reload.load().customSession.name());
    }

    @Test
    public void anEqualFormatLoadsEditsAndSaves() throws Exception
    {
        Path directory = temporary.newFolder().toPath();
        seed(directory);
        Path primary = file(directory, "sessions.json");
        assertEquals(SavedState.CURRENT_FORMAT_VERSION, json(primary).get("formatVersion").getAsInt());

        try (Loaded loaded = new Loaded(directory))
        {
            assertFalse(loaded.engine.readOnly());
            Transaction row = loaded.engine.session().transactions().get(0);
            assertTrue(loaded.engine.correctEntries(Collections.singletonList(row.id()), Correction.IGNORE));
            assertTrue(loaded.disk.saveNow());
        }
        SavedState saved = boundLoad(directory);
        assertEquals(Correction.IGNORE, saved.customSession.transactions().get(0).correction());
    }

    @Test
    public void aNewerFormatLoadsReadOnlyAndIsNeverRewritten() throws Exception
    {
        Path directory = temporary.newFolder().toPath();
        seed(directory);
        Path primary = file(directory, "sessions.json");
        patch(primary, "formatVersion", new com.google.gson.JsonPrimitive(SavedState.CURRENT_FORMAT_VERSION + 1));
        byte[] primaryBytes = Files.readAllBytes(primary);
        Path backup = file(directory, "sessions.backup.json");
        byte[] backupBytes = Files.readAllBytes(backup);

        try (Loaded loaded = new Loaded(directory))
        {
            assertEquals("the newer save is displayed", "Alice", loaded.engine.session().name());
            assertEquals(1, loaded.engine.session().transactions().size());
            assertTrue("a newer format is display-only", loaded.engine.readOnly());
            SaveStatus status = loaded.disk.saveStatus();
            assertTrue(status.isFailure());
            assertTrue(status.detail, status.detail.contains("newer"));
            assertFalse("no write may be attempted", loaded.disk.saveNow());
            Transaction row = loaded.engine.session().transactions().get(0);
            assertFalse(loaded.engine.correctEntries(Collections.singletonList(row.id()), Correction.IGNORE));
            assertEquals(Correction.AUTO, row.correction());
        }
        assertArrayEquals("the newer primary is untouched", primaryBytes, Files.readAllBytes(primary));
        assertArrayEquals("its backup is untouched", backupBytes, Files.readAllBytes(backup));

        SessionRepository writer = repository(directory);
        writer.bindIdentity(ALICE);
        assertEquals(SessionRepository.ReplaceOutcome.Kind.FAILED_UNCHANGED,
            writer.commit(new WriteIntent(ALICE, writer.generation, writer.revision, state("Must not land"),
                null), false).kind);
    }

    @Test
    public void aNewerBackupLoadsReadOnlyWhenThePrimaryIsMissing() throws Exception
    {
        Path directory = temporary.newFolder().toPath();
        seed(directory);
        Path backup = file(directory, "sessions.backup.json");
        JsonObject payload = json(backup);
        payload.addProperty("formatVersion", SavedState.CURRENT_FORMAT_VERSION + 1);
        payload.getAsJsonObject("customSession").addProperty("name", "From backup");
        Files.writeString(backup, new Gson().toJson(payload), StandardCharsets.UTF_8);
        byte[] backupBytes = Files.readAllBytes(backup);
        Path primary = file(directory, "sessions.json");
        Files.delete(primary);

        try (Loaded loaded = new Loaded(directory))
        {
            assertEquals("From backup", loaded.engine.session().name());
            assertTrue(loaded.engine.readOnly());
            assertFalse(loaded.disk.saveNow());
        }
        assertArrayEquals("the newer backup is untouched", backupBytes, Files.readAllBytes(backup));
        assertFalse("no primary was created over the newer backup", Files.exists(primary));

        SessionRepository writer = repository(directory);
        writer.bindIdentity(ALICE);
        assertEquals(SessionRepository.ReplaceOutcome.Kind.FAILED_UNCHANGED,
            writer.commit(new WriteIntent(ALICE, writer.generation, writer.revision, state("Must not land"),
                null), false).kind);
    }

    @Test
    public void anUnparseableNewerPrimaryIsPreservedInPlace() throws Exception
    {
        Path directory = temporary.newFolder().toPath();
        seed(directory);
        Path primary = file(directory, "sessions.json");
        JsonObject payload = json(primary);
        payload.addProperty("formatVersion", SavedState.CURRENT_FORMAT_VERSION + 1);
        payload.addProperty("savedSessions", "damaged optional list");
        Files.writeString(primary, new Gson().toJson(payload), StandardCharsets.UTF_8);
        byte[] primaryBytes = Files.readAllBytes(primary);
        Path backup = file(directory, "sessions.backup.json");
        byte[] backupBytes = Files.readAllBytes(backup);

        try (Loaded loaded = new Loaded(directory))
        {
            assertEquals("the older backup is shown", "Older", loaded.engine.session().name());
            assertTrue("its readable newer header still locks the profile", loaded.engine.readOnly());
            assertFalse(loaded.disk.saveNow());
        }
        assertTrue("the newer primary is kept at its path", Files.exists(primary));
        assertArrayEquals("its bytes are untouched", primaryBytes, Files.readAllBytes(primary));
        assertArrayEquals("the backup is untouched", backupBytes, Files.readAllBytes(backup));
        try (var files = Files.list(directory))
        {
            assertFalse("a newer-format primary is never renamed as corruption",
                files.anyMatch(path -> path.getFileName().toString().startsWith("sessions.corrupt-")));
        }
    }

    @Test
    public void aNewerSchemaLoadsReadOnlyAndRefusesMutations() throws Exception
    {
        Path directory = temporary.newFolder().toPath();
        seed(directory);
        Path primary = file(directory, "sessions.json");
        patch(primary, "schemaVersion", new com.google.gson.JsonPrimitive(SavedState.CURRENT_SCHEMA_VERSION + 1));
        byte[] primaryBytes = Files.readAllBytes(primary);

        try (Loaded loaded = new Loaded(directory))
        {
            assertNull("a newer schema is not read into a writable profile", loaded.engine.session());
            assertTrue("a newer schema locks the profile", loaded.engine.readOnly());
            assertFalse("a correction is refused", loaded.engine.correctEntries(
                Collections.singletonList("row"), Correction.IGNORE));
            assertFalse("the profile cannot be reset", loaded.disk.factoryReset(NOW, false).isApplied());
            assertFalse("no write may be attempted", loaded.disk.saveNow());
        }
        assertArrayEquals("the newer-schema primary is untouched", primaryBytes, Files.readAllBytes(primary));
    }

    /**
     * A newer-schema scope stays read-only each time it is loaded: visiting a writable profile in
     * between must not unlock the newer file.
     */
    @Test
    public void aNewerSchemaScopeStaysReadOnlyAcrossAWritableScope() throws Exception
    {
        Path directory = temporary.newFolder().toPath();
        seed(directory);
        SessionRepository bob = repository(directory);
        bob.bindIdentity(BOB);
        assertTrue(bob.save(new WriteIntent(BOB, bob.generation, bob.revision, state("Bob"), null)));

        Path primary = primary(directory, ALICE);
        patch(primary, "schemaVersion", new com.google.gson.JsonPrimitive(SavedState.CURRENT_SCHEMA_VERSION + 1));
        byte[] primaryBytes = Files.readAllBytes(primary);

        try (Loaded loaded = new Loaded(directory))
        {
            assertTrue("the newer schema opens read-only", loaded.engine.readOnly());
            assertNull("and is never read into a writable profile", loaded.engine.session());

            assertTrue("the writable profile loads between visits", loaded.disk.switchIdentity(BOB, true));
            assertEquals("Bob", loaded.engine.session().name());
            assertFalse("the writable profile is editable", loaded.engine.readOnly());

            assertTrue("the newer-schema profile loads again", loaded.disk.switchIdentity(ALICE, true));
            assertTrue("the newer schema is still read-only", loaded.engine.readOnly());
            assertNull("and is still not read", loaded.engine.session());
            assertFalse("no write may be attempted", loaded.disk.saveNow());
        }
        assertArrayEquals("the newer-schema primary is untouched", primaryBytes, Files.readAllBytes(primary));
    }

    @Test
    public void unknownAdditiveFieldsAreIgnoredRatherThanFatal() throws Exception
    {
        Path directory = temporary.newFolder().toPath();
        seed(directory);
        Path primary = file(directory, "sessions.json");
        JsonObject payload = json(primary);
        payload.add("futureField", new JsonParser().parse("{\"a\":[1,2,3],\"b\":\"new\"}"));
        Files.writeString(primary, new Gson().toJson(payload), StandardCharsets.UTF_8);

        try (Loaded loaded = new Loaded(directory))
        {
            assertEquals("Alice", loaded.engine.session().name());
            assertFalse("an equal format stays writable around an unknown field", loaded.engine.readOnly());
            assertTrue(loaded.disk.saveNow());
        }
        SavedState saved = boundLoad(directory);
        assertNotNull(saved.customSession);
        assertEquals("Alice", saved.customSession.name());
        assertEquals(1, saved.customSession.transactions().size());
    }

    @Test
    public void theFormatScaleIsAdditiveAndOnlyANewerValueLocks()
    {
        SavedState state = new SavedState();
        state.setFormatVersion(0);
        assertTrue("absent is the older additive form", state.isSupportedFormat());
        state.setFormatVersion(SavedState.CURRENT_FORMAT_VERSION);
        assertTrue(state.isSupportedFormat());
        state.setFormatVersion(SavedState.CURRENT_FORMAT_VERSION + 1);
        assertFalse(state.isSupportedFormat());
    }

    /** A profile load through the production coordinator, with its writer shut down. */
    private static final class Loaded implements AutoCloseable
    {
        final Engine engine = engine();
        final SessionRepository repository;
        final PersistenceWriter writer;
        final Persistence disk;

        Loaded(Path directory)
        {
            repository = repository(directory);
            writer = new PersistenceWriter(repository);
            disk = new Persistence(null, null, repository, writer, engine);
            assertTrue(disk.switchIdentity(ALICE, true));
        }

        @Override
        public void close()
        {
            writer.shutdown(Duration.ofSeconds(5));
        }
    }
}
