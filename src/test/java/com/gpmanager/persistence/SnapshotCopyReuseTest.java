package com.gpmanager;

import java.nio.file.Files;
import java.util.Collections;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/** Save snapshots reuse unchanged detached history sessions while open state stays fresh. */
public class SnapshotCopyReuseTest
{
    @Test
    public void saveSnapshotsReuseClosedHistoryAndRefreshMetadataAndCorrections() throws Exception
    {
        long now = 1_700_000_000_000L;
        Session open = new Session("Probe", now, Mode.GENERAL);
        Transaction first = Tx.of(now + 1_000L, null, Kind.GAIN, Context.GENERIC, "", "Probe", true,
            Collections.singletonList(new Flow(536, "Dragon bones", 1L, 3_200, 3_200L)));
        open.addTransaction(first, 2_000, false);
        Session done = new Session("Finished", now - 10_000L, Mode.GENERAL);
        Transaction old = Tx.of(now - 9_000L, null, Kind.LOOT, Context.LOOT, "", "Finished", true,
            Collections.singletonList(new Flow(385, "Shark", 1L, 950, 950L)));
        done.addTransaction(old, 2_000, false);
        done.close(now - 5_000L);
        Save state = new Save(open, null, new java.util.ArrayList<>(Collections.singletonList(done)));
        Engine engine = new Engine(deltas -> Collections.emptyList(), new TransactionClassifier(),
            PresentationLifecycleTest.config())
        {
            @Override synchronized Save savedState()
            {
                assertTrue("capture under lock", Thread.holdsLock(this));
                return state;
            }
        };
        var repository = new Repository(new com.google.gson.Gson(),
            FilepathTestSupport.root(Files.createTempDirectory("gp-snapshot-reuse")), false);
        Persistence disk = new Persistence(null, null, repository,
            new PersistenceWriter(repository, null), engine);

        WriteIntent one = disk.currentIntent();
        Transaction firstCopy = one.state.generalSession.transactions.get(0);
        Session finishedCopy = one.state.history.get(0);
        assertNull("capture leaves encoding to the writer", one.json);
        assertNotSame("source remains detached", open.transactions().get(0), firstCopy);
        assertNotSame("history source remains detached", done.transactions().get(0),
            finishedCopy.transactions.get(0));

        WriteIntent two = disk.currentIntent();
        assertSame("unchanged closed history copy is reused across snapshots", finishedCopy,
            two.state.history.get(0));
        assertEquals("the earlier intent is immutable", 1, one.state.generalSession.transactions.size());

        Transaction second = Tx.of(now + 2_000L, null, Kind.GAIN, Context.GENERIC, "", "Probe", true,
            Collections.singletonList(new Flow(995, "Coins", 100L, 1, 100L)));
        open.addTransaction(second, 2_000, false);
        WriteIntent three = disk.currentIntent();
        assertEquals(2, three.state.generalSession.transactions.size());
        assertEquals("the earlier open intent is immutable", 1, two.state.generalSession.transactions.size());

        open.rename("Renamed");
        WriteIntent four = disk.currentIntent();
        assertEquals("metadata changes are still captured", "Renamed", four.state.generalSession.name());
        assertEquals("the earlier intent keeps its old name", "Probe", three.state.generalSession.name());

        assertTrue(FixtureReads.correct(open, first.id(), Correction.IGNORE, "probe"));
        WriteIntent five = disk.currentIntent();
        assertNotSame("a correction rebuilds the open session copy", firstCopy,
            five.state.generalSession.transactions.get(0));
        assertEquals(Correction.IGNORE, five.state.generalSession.transactions.get(0).correction());
        assertEquals(Correction.AUTO, three.state.generalSession.transactions.get(0).correction());

        assertTrue(FixtureReads.correct(done, old.id(), Correction.IGNORE, "probe"));
        WriteIntent six = disk.currentIntent();
        assertNotSame("a history correction invalidates its cached copy", finishedCopy,
            six.state.history.get(0));
        assertEquals(Correction.IGNORE, six.state.history.get(0).transactions.get(0).correction());
        assertEquals(Correction.AUTO, finishedCopy.transactions.get(0).correction());

        done.rename("Renamed history");
        WriteIntent seven = disk.currentIntent();
        assertEquals("closed history metadata changes are not hidden by copy reuse", "Renamed history",
            seven.state.history.get(0).name());
        assertEquals("the earlier intent keeps its old history name", "Finished",
            six.state.history.get(0).name());
    }
}
