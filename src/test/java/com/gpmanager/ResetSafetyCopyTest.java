package com.gpmanager;

import com.google.gson.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.Collections;
import net.runelite.client.util.Filepath;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

/** Real coordinator reset safety: copies precede destruction, and stale exports cannot qualify. */
public class ResetSafetyCopyTest
{
    @Rule
    public TemporaryFolder temporary = new TemporaryFolder();

    static final long NOW = 1_700_000_000_000L;
    static final TrackingIdentity PROFILE = new TrackingIdentity("rsprofile.safety", -1L);

    /** A saved profile with one open and one closed session, on a real repository and writer. */
    static class Fixture implements AutoCloseable
    {
        SessionRepository repository;
        PersistenceWriter writer;
        Persistence persistence;

        Fixture(Path directory)
        {
            this(directory, false);
        }

        /** @param editDuringCopy rename the open session while each backup copy is written */
        Fixture(Path directory, boolean editDuringCopy)
        {
            JsonCodec.bind(new Gson());
            repository = new SessionRepository(new Gson(), FilepathTestSupport.root(directory), true);
            writer = new PersistenceWriter(repository);
            Engine engine = new Engine(deltas -> Collections.emptyList(), new TransactionClassifier(),
                new GpManagerConfig() {});
            persistence = new Persistence(null, null, repository, writer, engine)
            {
                @Override
                TrackingIdentity currentIdentity()
                {
                    return PROFILE;
                }

                @Override
                Filepath writeBackup(long now) throws java.io.IOException
                {
                    Filepath backup = super.writeBackup(now);
                    if (editDuringCopy) engine.session().rename("Edited during copy");
                    return backup;
                }
            };
            assertTrue(persistence.switchIdentity(PROFILE, true));
            engine.ensureSession(NOW);
            engine.session().rename("Before reset");
            engine.session().addTransaction(receipt(NOW), 2_000, false);
            Session closed = new Session("Closed history", NOW - 60_000L, SessionMode.GENERAL);
            closed.addTransaction(receipt(NOW - 30_000L), 2_000, false);
            closed.close(NOW - 1_000L);
            engine.history.add(closed);
            assertTrue(persistence.saveNow());
        }

        @Override
        public void close()
        {
            writer.shutdown(Duration.ofSeconds(5));
        }
    }

    static Transaction receipt(long at)
    {
        return new Transaction(at, TransactionType.LOOT, Context.LOOT, "", "Guard", true,
            Collections.singletonList(new Flow(560, "Death rune", 46L, 187, 8_602L)),
            Confidence.CONFIRMED, "test", null);
    }

    static SavedState read(Filepath backup) throws Exception
    {
        return SessionRepository.parseBackup(JsonCodec.gson(), backup);
    }

    @Test
    public void directResetKeepsTheCompletePriorStateAndExistingSuccessNotice() throws Exception
    {
        try (Fixture fixture = new Fixture(temporary.newFolder().toPath()))
        {
            Persistence persistence = fixture.persistence;
            JsonObject before = Persistence.backupContent(persistence.engine.exportState());
            Persistence.ResetOutcome reset = persistence.factoryReset(NOW + 1_000L, true);
            assertTrue(reset.getDetail(), reset.isApplied());
            assertEquals(1, persistence.backups().size());
            SavedState copy = read(persistence.backups().get(0));
            assertTrue(copy.isSupportedSchema());
            assertEquals(before, Persistence.backupContent(copy));
            assertEquals(1, copy.generalSession.transactions().size());
            assertEquals(1, copy.history.size());
            assertNull(persistence.engine.session());
        }
    }

    /** Owner 1.5.2: Delete Profile without a backup deletes and writes no safety copy. */
    @Test
    public void deleteWithoutBackupWritesNoCopy() throws Exception
    {
        try (Fixture fixture = new Fixture(temporary.newFolder().toPath()))
        {
            Persistence persistence = fixture.persistence;
            Persistence.ResetOutcome reset = persistence.factoryReset(NOW + 1_000L, false);
            assertTrue(reset.getDetail(), reset.isApplied());
            assertEquals(0, persistence.backups().size());
            assertNull(persistence.engine.session());
        }
    }

    /** Delete Profile keeps My Grinds; only the financial history is destroyed. */
    @Test
    public void deleteProfileKeepsSavedGrinds() throws Exception
    {
        Path directory = temporary.newFolder().toPath();
        try (Fixture fixture = new Fixture(directory))
        {
            Persistence persistence = fixture.persistence;
            SavedState.SavedGrind grind = persistence.engine.saveGrind("Zulrah", 1_000_000L, null, true);
            assertNotNull(grind);
            assertFalse(grind.id().isEmpty());

            Persistence.ResetOutcome reset = persistence.factoryReset(NOW + 1_000L, false);
            assertTrue(reset.getDetail(), reset.isApplied());
            assertNull("the financial history still clears", persistence.engine.session());

            SavedState.SavedGrind kept = persistence.engine.plan(grind.id());
            assertNotNull("the saved Grind survives Delete Profile", kept);
            assertEquals("Zulrah", kept.name());
            assertTrue("its favourite flag survives", kept.favorite);

            assertEquals(1, persistence.engine.savedState().savedGrinds().size());
            SavedState.SavedGrind saved = persistence.engine.savedState().savedGrinds().get(0);
            assertEquals("the saved payload keeps the same id", grind.id(), saved.id());
            assertEquals("Zulrah", saved.name());

            // A fresh repository reads the committed profile: the Grind is durable, not just in memory.
            assertTrue("the fresh profile saves after the reset", persistence.saveNow());
            SessionRepository reopened = new SessionRepository(new Gson(),
                FilepathTestSupport.root(directory), true);
            reopened.bindIdentity(PROFILE);
            SavedState reloaded = reopened.load();
            assertNull("the reset clears the financial history on disk", reloaded.generalSession);
            assertEquals(1, reloaded.savedGrinds().size());
            SavedState.SavedGrind reloadedGrind = reloaded.savedGrinds().get(0);
            assertEquals("the saved Grind survives a reload", grind.id(), reloadedGrind.id());
            assertEquals("Zulrah", reloadedGrind.name());
            assertTrue("its favourite flag survives a reload", reloadedGrind.favorite);
        }
    }

    @Test
    public void anEarlierBackupIsKeptAndResetWritesItsOwnCopy() throws Exception
    {
        try (Fixture fixture = new Fixture(temporary.newFolder().toPath()))
        {
            Persistence persistence = fixture.persistence;
            Filepath backup = persistence.writeBackup(NOW);
            assertTrue(persistence.saveNow());
            assertTrue(persistence.factoryReset(NOW + 1_000L, true).isApplied());
            assertEquals(2, persistence.backups().size());
            assertTrue(persistence.backups().contains(backup));
            assertEquals("Before reset", read(persistence.backups().get(0)).generalSession.name());
        }
    }

    @Test
    public void changedFactsRequireANewCopy() throws Exception
    {
        try (Fixture fixture = new Fixture(temporary.newFolder().toPath()))
        {
            Persistence persistence = fixture.persistence;
            Filepath backup = persistence.writeBackup(NOW);
            persistence.engine.session().rename("Changed before reset");
            persistence.engine.session().addTransaction(receipt(NOW + 500L), 2_000, false);
            assertTrue(persistence.factoryReset(NOW + 1_000L, true).isApplied());
            assertEquals(2, persistence.backups().size());
            assertEquals("Before reset", read(backup).generalSession.name());
            SavedState newest = read(persistence.backups().get(0));
            assertEquals("Changed before reset", newest.generalSession.name());
            assertEquals(2, newest.generalSession.transactions().size());
        }
    }

    @Test
    public void backupFailureRefusesResetBeforeMutatingTheOwner() throws Exception
    {
        Path directory = temporary.newFolder().toPath();
        try (Fixture fixture = new Fixture(directory))
        {
            Persistence persistence = fixture.persistence;
            Files.writeString(directory.resolve("backups"), "blocked directory");
            JsonObject before = Persistence.backupContent(persistence.engine.exportState());
            Persistence.ResetOutcome reset = persistence.factoryReset(NOW, true);
            assertFalse(reset.isApplied());
            assertTrue(reset.getDetail(), reset.getDetail().startsWith(GameData.msg("preRestore")));
            assertEquals(before, Persistence.backupContent(persistence.engine.exportState()));
            assertEquals("Before reset", fixture.repository.load().generalSession.name());
            assertFalse(persistence.maintenance);
        }
    }

    @Test
    public void corruptIncompatibleAndWrongOwnerExportsArePreservedButNotReused() throws Exception
    {
        for (int damage = 0; damage < 3; damage++)
        {
            try (Fixture fixture = new Fixture(temporary.newFolder().toPath()))
            {
                Persistence persistence = fixture.persistence;
                Filepath backup = persistence.writeBackup(NOW);
                JsonObject json = new JsonParser().parse(
                        Files.readString(FilepathTestSupport.path(backup))).getAsJsonObject();
                if (damage == 1) json.addProperty("schemaVersion", 999);
                if (damage == 2) json.addProperty("ownerKey", "another.owner");
                String damaged = damage == 0 ? "{broken" : json.toString();
                backup.write(damaged, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
                assertTrue(persistence.factoryReset(NOW + 1_000L, true).isApplied());
                assertEquals(2, persistence.backups().size());
                assertEquals("existing evidence is preserved", damaged,
                        Files.readString(FilepathTestSupport.path(backup)));
                SavedState fresh = read(persistence.backups().get(0));
                assertTrue(fresh.isSupportedSchema());
                assertEquals(PROFILE.rsProfileKey, fresh.ownerKey);
                assertEquals("Before reset", fresh.generalSession.name());
            }
        }
    }

    @Test
    public void aSidebarEditDuringCopyRefusesResetAndKeepsTheNewerData() throws Exception
    {
        try (Fixture fixture = new Fixture(temporary.newFolder().toPath(), true))
        {
            Persistence persistence = fixture.persistence;
            Persistence.ResetOutcome reset = persistence.factoryReset(NOW, true);
            assertFalse(reset.isApplied());
            assertTrue(reset.getDetail(), reset.getDetail().contains("data changed"));
            assertEquals("Edited during copy", persistence.engine.session().name());
            assertEquals("Before reset", read(persistence.backups().get(0)).generalSession.name());
            assertEquals(1, persistence.engine.session().transactions().size());
            assertFalse(persistence.maintenance);
        }
    }

    /** Owner 2026-11-21: an unusual profile key cannot make a backup filename throw. */
    @Test public void anUnusualProfileKeyStillWritesABackupUnderTheSanitizedFolder() throws Exception
    {
        JsonCodec.bind(new Gson());
        SessionRepository repository = new SessionRepository(new Gson(),
            FilepathTestSupport.root(temporary.newFolder().toPath()), true);
        PersistenceWriter writer = new PersistenceWriter(repository);
        Engine engine = new Engine(deltas -> Collections.emptyList(), new TransactionClassifier(),
            new GpManagerConfig() {});
        Persistence persistence = new Persistence(null, null, repository, writer, engine);
        TrackingIdentity identity = new TrackingIdentity("Bad/Key:Name*?", -1L);
        assertTrue(persistence.switchIdentity(identity, true));
        engine.ensureSession(NOW);
        Filepath backup = persistence.writeBackup(NOW);
        assertTrue(backup.getFileName(), backup.getFileName().startsWith(identity.folderName() + "-"));
        writer.shutdown(Duration.ofSeconds(5));
    }
}
