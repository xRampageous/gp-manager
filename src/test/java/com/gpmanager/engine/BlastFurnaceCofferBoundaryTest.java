package com.gpmanager;

import com.google.gson.Gson;
import java.util.Collections;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * Checkpoint 2026-12-04, follow-up B: a pending Blast Furnace coffer drain is session-scoped
 * transient evidence. A profile boundary or a Data reset must drop the whole boundary state
 * (balance, tick, drain, time and owner), so no old balance or old unbooked drain can be
 * attributed to the new profile/run.
 */
public class BlastFurnaceCofferBoundaryTest
{
    private static final class Rig
    {
        final Engine engine = new Engine(deltas -> Collections.emptyList(),
            new TransactionClassifier(), new GpManagerConfig() {});
        int tick = 100;
        int balance = 100_000;
        Session session;

        Rig(long at)
        {
            engine.ensureSession(at);
            session = engine.session();
            read(at);
        }

        void read(long at)
        {
            engine.coffer(balance, tick, true, at);
        }

        void work(int ticks, long at, long step)
        {
            for (int index = 0; index < ticks; index++)
            {
                tick++;
                balance -= 12;
                read(at + index * step);
            }
        }
    }

    @Test
    public void aProfileSwitchDropsTheOldSessionsPendingDrain()
    {
        Rig rig = new Rig(1_000L);
        Session old = rig.session;
        rig.work(50, 2_000L, 600L);
        assertEquals("the old session has 600 gp waiting for its batch", 0L, drained(old));
        // A boundary that skipped the engine hook leaves the batch unbookable for its owner.
        old.pause(40_000L, PauseReason.MANUAL);

        JsonCodec.bind(new Gson());
        rig.engine.restoreProfile("rsprofile.bob", new SavedState(), 41_000L);
        rig.engine.ensureSession(41_000L);
        Session next = rig.engine.session();

        rig.work(100, 42_000L, 600L);
        assertEquals("the old session never books its dropped batch late", 0L, drained(old));
        assertEquals("the new profile's first batch is still below 1,200 gp", 0L,
            drained(next));

        rig.work(1, 100_000L, 600L);
        assertEquals("the new profile books only its own 1,200 gp", 1_200L, drained(next));
        assertEquals(0L, drained(old));
    }

    @Test
    public void aDataResetForgetsTheOldBalanceSoItsNextReadingIsABaseline()
    {
        Rig rig = new Rig(1_000L);
        rig.work(50, 2_000L, 600L);
        rig.engine.resetData(40_000L);
        rig.engine.ensureSession(41_000L);
        Session next = rig.engine.session();

        // A pre-reset balance must not turn this 100 gp drop into post-reset drain.
        rig.tick += 10;
        rig.balance -= 100;
        rig.read(42_000L);

        rig.work(99, 43_000L, 600L);
        assertEquals("the first post-reset reading only sets a baseline", 0L, drained(next));

        rig.work(1, 100_000L, 600L);
        assertEquals("only the run's own drain books", 1_200L, drained(next));
    }

    private static long drained(Session session)
    {
        long total = 0;
        if (session != null)
        {
            for (Transaction row : session.transactions())
            {
                if ("Blast Furnace coffer".equals(row.note())) total -= row.autoNet();
            }
        }
        return total;
    }
}
