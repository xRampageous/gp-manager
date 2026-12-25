package com.gpmanager;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Review 2026-10-09: "Back up profile" holds the persistence lock while it writes; the game thread's
 * readiness check must answer at once from its last result instead of waiting behind the disk.
 */
public class BackupNoStallTest
{
    @Test
    public void aBackupHoldingTheLockNeverStallsTheGameThread() throws Exception
    {
        Repository repository = new Repository(new com.google.gson.Gson(),
            FilepathTestSupport.root(Files.createTempDirectory("gp-busy")), false);
        Persistence persistence = new Persistence(null, null, repository, new PersistenceWriter(repository, null), null);
        persistence.okay = true;
        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread backup = new Thread(() ->
        {
            persistence.busy = true;
            synchronized (persistence)
            {
                held.countDown();
                try
                {
                    release.await(5, TimeUnit.SECONDS);
                }
                catch (InterruptedException ignored)
                {
                    Thread.currentThread().interrupt();
                }
            }
            persistence.busy = false;
        });
        backup.start();
        assertTrue(held.await(5, TimeUnit.SECONDS));
        long started = System.nanoTime();
        assertEquals("the last answer, not a wait", true, persistence.isTrackingReady());
        assertTrue("answered at once", System.nanoTime() - started < TimeUnit.MILLISECONDS.toNanos(500));
        release.countDown();
        backup.join(5_000);
    }

    @Test
    public void aBackupHoldingTheLockNeverStallsScheduleSave() throws Exception
    {
        Repository repository = new Repository(new com.google.gson.Gson(),
            FilepathTestSupport.root(Files.createTempDirectory("gp-save-busy")), false);
        var writer = new PersistenceWriter(repository);
        Persistence persistence = new Persistence(null, null, repository, writer, ReviewFixesTest.engine());
        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread backup = new Thread(() ->
        {
            persistence.busy = true;
            synchronized (persistence)
            {
                held.countDown();
                try
                {
                    release.await(5, TimeUnit.SECONDS);
                }
                catch (InterruptedException ignored)
                {
                    Thread.currentThread().interrupt();
                }
            }
            persistence.busy = false;
        });
        backup.start();
        try
        {
            assertTrue(held.await(5, TimeUnit.SECONDS));
            long started = System.nanoTime();
            assertEquals("a busy backup declines the client-thread save", false, persistence.scheduleSave());
            assertTrue("answered at once", System.nanoTime() - started < TimeUnit.MILLISECONDS.toNanos(500));
        }
        finally
        {
            release.countDown();
            backup.join(5_000);
        }
        assertEquals("the next due save is accepted after the backup", true, persistence.scheduleSave());
        writer.shutdown(Duration.ofSeconds(5));
    }

    @Test
    public void aShutdownDuringABusyBackupReturnsAtOnceAndStillCapturesTheFinalSnapshot() throws Exception
    {
        Path directory = Files.createTempDirectory("gp-shutdown-busy");
        Repository repository = new Repository(new com.google.gson.Gson(),
            FilepathTestSupport.root(directory), false);
        var writer = new PersistenceWriter(repository);
        var engine = ReviewFixesTest.engine();
        engine.ensureSession(1_000L);
        Persistence persistence = new Persistence(null, null, repository, writer, engine);
        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread backup = new Thread(() ->
        {
            persistence.busy = true;
            synchronized (persistence)
            {
                held.countDown();
                try
                {
                    release.await(5, TimeUnit.SECONDS);
                }
                catch (InterruptedException ignored)
                {
                    Thread.currentThread().interrupt();
                }
            }
            persistence.busy = false;
        });
        backup.start();
        assertTrue(held.await(5, TimeUnit.SECONDS));
        long started = System.nanoTime();
        persistence.shutdown();
        assertTrue("shutdown must never wait for backup disk work",
            System.nanoTime() - started < TimeUnit.MILLISECONDS.toNanos(500));
        release.countDown();
        backup.join(5_000);
        for (int attempt = 0; attempt < 250 && !Files.exists(directory.resolve("sessions.json")); attempt++)
            Thread.sleep(20);
        assertTrue("the final snapshot was committed despite the busy backup",
            Files.exists(directory.resolve("sessions.json")));
        assertEquals("the final snapshot advanced the revision", 1L,
            new Repository(new com.google.gson.Gson(),
                FilepathTestSupport.root(directory), false).load().revision);
    }
}
