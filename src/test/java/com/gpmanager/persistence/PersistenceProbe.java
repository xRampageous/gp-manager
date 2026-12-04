package com.gpmanager;

import javax.annotation.Nullable;
import net.runelite.client.util.Filepath;

/** Test-side reads of persistence state; moved out of production to keep the plugin small. */
public final class PersistenceProbe
{
    /** Test-only serializer; both writer routes use the canonical snapshot builder. */
    public static String snapshotJson(Persistence persistence, SavedState header, boolean quick) {
        return persistence.repository.gson.toJson(persistence.snapshotState(header));
    }

    private PersistenceProbe()
    {
    }

    /**
     * An account clear that skips its save, as the retired history-off mode did: lets a test unbind
     * while an earlier write is still in flight and check how that stale write completes.
     */
    public static void unbindWithoutSave(Persistence persistence)
    {
        synchronized (persistence)
        {
            persistence.engine.clearIdentity();
            persistence.owner = null;
            persistence.repository.unbind();
            persistence.writer.resetRevision(0);
            persistence.next = 1;
            persistence.engine.restoreProfile(null, new SavedState(), SafeMath.now());
            persistence.switchBlocked = false;
        }
    }

    /** Saves {@code state} on the disk revision observed now, healing an unreadable primary first. */
    public static boolean save(SessionRepository repository, SavedState state)
    {
        synchronized (repository)
        {
            return repository.save(intentFromDisk(repository, state));
        }
    }

    /** Use production's bounded scheduled retries; a raw repository commit may refuse a busy file. */
    public static boolean saveThroughWriter(SessionRepository repository, SavedState state) throws InterruptedException
    {
        var writer = new PersistenceWriter(repository);
        var timeout = java.time.Duration.ofSeconds(5);
        try
        {
            WriteIntent intent;
            synchronized (repository)
            {
                intent = intentFromDisk(repository, state);
                writer.resetRevision(repository.revision);
            }
            return writer.submit(intent) && writer.flush(timeout);
        }
        finally
        {
            writer.shutdown(timeout);
            if (writer.executor != null && !writer.executor.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS))
                throw new AssertionError("The production save writer did not terminate");
        }
    }

    /**
     * Test-only bounded retry for a single-writer soak loop: a Windows scanner can briefly refuse
     * the atomic replace, and the raw save helper has no production retry. Every refusal is logged
     * so a retry leaves evidence in the test XML; a real data loss still fails the caller's own
     * reload assertions.
     */
    public static boolean saveWithRetry(SessionRepository repository, SavedState state, String label)
        throws InterruptedException
    {
        return retry(label, () -> save(repository, state));
    }

    /** The same bounded retry around production's scheduled writer, for its own transient refusals. */
    public static boolean saveThroughWriterWithRetry(SessionRepository repository, SavedState state, String label)
        throws InterruptedException
    {
        return retry(label, () -> saveThroughWriter(repository, state));
    }

    private interface Attempt
    {
        boolean run() throws InterruptedException;
    }

    private static boolean retry(String label, Attempt attempt) throws InterruptedException
    {
        for (int tries = 1; ; tries++)
        {
            if (attempt.run())
            {
                return true;
            }
            System.err.println("PersistenceProbe: transient save refusal (" + label + ") attempt " + tries + "/3");
            if (tries >= 3)
            {
                return false;
            }
            Thread.sleep(50L * tries * tries);
        }
    }

    /** A destructive replacement based on the disk revision observed now. */
    public static SessionRepository.ReplaceOutcome replaceStateDetailed(SessionRepository repository, SavedState state)
    {
        if (state == null)
        {
            return SessionRepository.ReplaceOutcome.unchanged("state was null");
        }
        synchronized (repository)
        {
            return repository.replaceStateDetailed(intentFromDisk(repository, state));
        }
    }

    /**
     * Expected base from the authoritative save header. Read I/O is a refusal that preserves the
     * good file; only a payload the header rejects as invalid data is healed like production.
     */
    private static WriteIntent intentFromDisk(SessionRepository repository, SavedState state)
    {
        SessionRepository.ScopeFiles files = repository.bound;
        long base;
        try
        {
            if (files.state.exists())
            {
                try
                {
                    base = repository.readState(files.state).revision;
                }
                catch (SessionRepository.SaveException ex)
                {
                    repository.setAside(files);
                    base = headerRevision(repository, files.backup);
                }
            }
            else
            {
                base = headerRevision(repository, files.backup);
            }
        }
        catch (java.io.IOException ex)
        {
            throw new java.io.UncheckedIOException(ex);
        }
        repository.revision = SafeMath.positive(base);
        return repository.owner == null
            ? new WriteIntent(null, repository.generation, base, state, null)
            : new WriteIntent(repository.owner, repository.generation, base, state, null);
    }

    private static long headerRevision(SessionRepository repository, net.runelite.client.util.Filepath file)
        throws java.io.IOException
    {
        SessionRepository.Header header = repository.readHeader(file);
        return header == null ? 0L : header.revision;
    }

    /**
     * Waits for maintenance the Grinds controller ran off Swing's thread (Codex review 1.2), then for
     * its result back on Swing's thread; {@code steps} covers a chain such as backup-then-reset.
     */
    public static void drain(Persistence persistence, int steps) throws Exception
    {
        for (int step = 0; step < steps; step++)
        {
            persistence.executor().submit(() -> { }).get(5, java.util.concurrent.TimeUnit.SECONDS);
            javax.swing.SwingUtilities.invokeAndWait(() -> { });
        }
    }

    /** Number of existing rotated good-save copies (.1 through .3) in this scope. */
    public static int rotatedBackupCount(SessionRepository repository)
    {
        synchronized (repository)
        {
            repository.requireInit();
            int count = 0;
            for (int index = 1; index <= 3; index++)
            {
                Filepath candidate = repository.bound.dir.joinSegment(
                    repository.bound.backup.getFileName() + "." + index);
                if (candidate.exists())
                {
                    count++;
                }
            }
            return count;
        }
    }

    /** Why writes are held for the current identity, or null when the bound account may write. */
    @Nullable
    public static String identityBlockReason(Persistence coordinator)
    {
        synchronized (coordinator)
        {
            TrackingIdentity current = coordinator.currentIdentity();
            if (current == null)
            {
                return coordinator.owner == null
                    ? "Waiting for RuneScape profile identity"
                    : "Client profile unavailable; previous account state held";
            }
            if (coordinator.owner == null)
            {
                return "Tracking identity not bound yet";
            }
            if (coordinator.reason != null)
            {
                return coordinator.reason;
            }
            if (!current.equals(coordinator.owner))
            {
                SaveStatus status = coordinator.writer.status();
                String detail = status == null || status.detail == null || status.detail.isEmpty()
                    ? "previous account save did not finish"
                    : status.detail;
                return "Account switch held — " + detail + ". Retry after save succeeds.";
            }
            return null;
        }
    }
}
