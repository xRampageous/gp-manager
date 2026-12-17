package com.gpmanager;

import java.util.Collections;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/** Owner 2026-10-01 (F13): the empty Live card names what starts tracking, per mode. */
public class FirstUseCopyTest
{
    @Test
    public void theEmptyCardNamesWhatStartsTracking() throws Exception
    {
        Sidebar automatic = panel(new GpManagerConfig() {});
        onEdt(() -> { automatic.shell.show(Shell.GRINDS); return null; });
        refresh(automatic);
        assertEquals("Tracking starts with your first gameplay", automatic.live.recent.emptyText);
        assertNotNull("starting remains available on Grinds", DirectHeaderControlsTest.find(automatic.plans.runLists, "Start"));

        Sidebar manual = panel(new GpManagerConfig()
        {
            @Override public boolean autoStartSession() { return false; }
        });
        refresh(manual);
        assertEquals("Open Grinds to start tracking", manual.live.recent.emptyText);

        GpManagerConfig namedConfig = new GpManagerConfig() {};
        Engine namedEngine = new Engine(deltas -> Collections.emptyList(), new TransactionClassifier(),
            namedConfig);
        namedEngine.startCustom("Vorkath", 1_700_000_000_000L);
        Sidebar named = onEdt(() -> new Sidebar(namedEngine, namedConfig, null, null, null));
        refresh(named);
        assertEquals("Nothing booked yet", named.live.recent.emptyText);

        Sidebar out = panel(new GpManagerConfig() {});
        out.bindLoggedIn(() -> false);
        refresh(out);
        assertEquals("Tracking waits until you log back in", out.live.recent.emptyText);
    }

    private static Sidebar panel(GpManagerConfig config) throws Exception
    {
        Engine engine = new Engine(deltas -> Collections.emptyList(), new TransactionClassifier(), config);
        return onEdt(() -> new Sidebar(engine, config, null, null, null));
    }

    private static void refresh(Sidebar panel) throws Exception
    {
        onEdt(() ->
        {
            SidebarPanelProbe.refresh(panel);
            return null;
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> T onEdt(java.util.concurrent.Callable<T> callable) throws Exception
    {
        Object[] result = new Object[1];
        SwingUtilities.invokeAndWait(() ->
        {
            try
            {
                result[0] = callable.call();
            }
            catch (Exception ex)
            {
                throw new RuntimeException(ex);
            }
        });
        return (T) result[0];
    }
}
