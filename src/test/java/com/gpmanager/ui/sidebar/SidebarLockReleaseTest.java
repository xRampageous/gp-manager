package com.gpmanager;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;

import static com.gpmanager.SwingTestSupport.onEdt;
import static org.junit.Assert.assertTrue;

/** Heavy presentation capture runs outside the engine monitor so gameplay never stalls on the EDT. */
public class SidebarLockReleaseTest
{
    static void assertEngineMonitorIsFree(Engine engine)
    {
        CountDownLatch acquired = new CountDownLatch(1);
        Thread probe = new Thread(() ->
        {
            synchronized (engine)
            {
                acquired.countDown();
            }
        }, "engine-monitor-probe");
        probe.setDaemon(true);
        probe.start();
        try
        {
            assertTrue("the engine monitor stayed held during presentation capture",
                acquired.await(500, TimeUnit.MILLISECONDS));
            probe.join(1_000L);
        }
        catch (InterruptedException ex)
        {
            Thread.currentThread().interrupt();
            throw new AssertionError(ex);
        }
    }

    @Test
    public void liveRecentCaptureReleasesTheEngineMonitor() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Lock probe", now);
        engine.session().addTransaction(Tx.of(now + 1_000L, null, Kind.GAIN, Context.GENERIC, "",
            "Lock probe", true, Collections.singletonList(new Flow(536, "Dragon bones", 1L, 3_200, 3_200L))),
            2_000, false);
        AtomicBoolean probed = new AtomicBoolean();
        RecentFilter filter = new RecentFilter()
        {
            public boolean isFlowIncluded(Flow flow)
            {
                if (probed.compareAndSet(false, true)) assertEngineMonitorIsFree(engine);
                return true;
            }

            public String version()
            {
                return "lock-probe";
            }
        };
        Sidebar panel = onEdt(() ->
        {
            Sidebar created = new Sidebar(engine, PresentationLifecycleTest.config(), null, null, null);
            created.filter = filter;
            return created;
        });
        onEdt(() ->
        {
            SidebarPanelProbe.refresh(panel);
            return null;
        });
        assertTrue("the filter ran during Recent capture", probed.get());
    }

    static class ProbeSummary extends Money
    {
        final Runnable probe;

        ProbeSummary(Engine engine, List<Session> sessions, Runnable probe)
        {
            super(engine, sessions, List.of(engine.revision()), List.of(), null);
            this.probe = probe;
        }

        ProbeSummary(Engine engine, Session session, Runnable probe)
        {
            this(engine, List.of(session), probe);
        }

        @Override Money.SessionScope scope(List<Session> sessions)
        {
            probe.run();
            return super.scope(sessions);
        }
    }

    static class ProbeRunSummary extends ProbeSummary
    {
        ProbeRunSummary(Engine engine, List<Session> sessions, Runnable probe)
        {
            super(engine, sessions, probe);
        }

        @Override History.Run run(Engine engine, Session session, long now)
        {
            probe.run();
            return super.run(engine, session, now);
        }
    }

    static class ProbeFactSummary extends ProbeSummary
    {
        ProbeFactSummary(Engine engine, List<Session> sessions, Runnable probe)
        {
            super(engine, sessions, probe);
        }

        @Override Money.Facts fact(Session session)
        {
            probe.run();
            return super.fact(session);
        }
    }

    static class ProbeEngine extends Engine
    {
        Money probe;

        ProbeEngine()
        {
            super(deltas -> Collections.emptyList(), new TransactionClassifier(), PresentationLifecycleTest.config());
        }

        @Override synchronized Money summary()
        {
            return probe == null ? super.summary() : probe;
        }
    }

    @Test
    public void ledgerGroupingCaptureReleasesTheEngineMonitor() throws Exception
    {
        ProbeEngine engine = new ProbeEngine();
        long now = System.currentTimeMillis();
        engine.startCustom("Ledger lock probe", now);
        engine.session().addTransaction(Tx.of(now + 1_000L, null, Kind.GAIN, Context.GENERIC, "",
            "Ledger lock probe", true, Collections.singletonList(new Flow(536, "Dragon bones", 1L, 3_200, 3_200L))),
            2_000, false);
        engine.session().sessionStartAt = now;
        AtomicBoolean probed = new AtomicBoolean();
        engine.probe = new ProbeSummary(engine, engine.session(), () ->
        {
            if (probed.compareAndSet(false, true)) assertEngineMonitorIsFree(engine);
        });
        Sidebar panel = onEdt(() ->
        {
            Sidebar created = new Sidebar(engine, PresentationLifecycleTest.config(), null, null, null);
            created.shell.current = Shell.LEDGER;
            return created;
        });
        onEdt(() ->
        {
            SidebarPanelProbe.refresh(panel);
            return null;
        });
        assertTrue("grouping ran during Ledger capture", probed.get());
    }

    @Test
    public void grindsCaptureReleasesTheEngineMonitor() throws Exception
    {
        ProbeEngine engine = new ProbeEngine();
        long now = System.currentTimeMillis();
        engine.startCustom("Grinds lock probe", now);
        engine.session().addTransaction(Tx.of(now + 1_000L, null, Kind.GAIN, Context.GENERIC, "",
            "Grinds lock probe", true, Collections.singletonList(new Flow(536, "Dragon bones", 1L, 3_200, 3_200L))),
            2_000, false);
        List<Session> sessions;
        synchronized (engine)
        {
            sessions = engine.sessions();
        }
        AtomicBoolean probed = new AtomicBoolean();
        engine.probe = new ProbeRunSummary(engine, sessions, () ->
        {
            if (probed.compareAndSet(false, true)) assertEngineMonitorIsFree(engine);
        });
        onEdt(() ->
        {
            Grinds.capture(engine, now + 2_000L);
            return null;
        });
        assertTrue("the Grinds fold ran outside the engine monitor", probed.get());
    }

    @Test
    public void raidsReadReleasesTheEngineMonitor() throws Exception
    {
        ProbeEngine engine = new ProbeEngine();
        long now = System.currentTimeMillis();
        engine.startCustom("Raids lock probe", now);
        engine.session().addTransaction(Tx.of(now + 1_000L, null, Kind.LOOT, Context.LOOT, "",
            "Raids lock probe", true, Collections.singletonList(new Flow(536, "Dragon bones", 1L, 3_200, 3_200L))),
            2_000, false);
        List<Session> sessions;
        synchronized (engine)
        {
            sessions = engine.sessions();
        }
        AtomicBoolean probed = new AtomicBoolean();
        engine.probe = new ProbeFactSummary(engine, sessions, () ->
        {
            if (probed.compareAndSet(false, true)) assertEngineMonitorIsFree(engine);
        });
        onEdt(() ->
        {
            engine.raids.read("all");
            return null;
        });
        assertTrue("the Raids fold ran outside the engine monitor", probed.get());
    }
}
