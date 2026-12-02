package com.gpmanager;

import java.util.Collections;
import org.junit.Test;

import static com.gpmanager.HudBuilderTest.grind;
import static com.gpmanager.HudTrayTest.flow;
import static com.gpmanager.HudTrayTest.receipt;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** A login, hop or profile rebind of the same engine session keeps the per-run tray intact. */
public class HudTrayOwnerBoundaryTest
{
    private static final long NOW = 1_700_000_000_000L;

    private static GpManagerPlugin plugin()
    {
        GpManagerPlugin plugin = new GpManagerPlugin();
        plugin.config = new GpManagerConfig() {};
        plugin.engine = new Engine(d -> Collections.emptyList(), new TransactionClassifier(), plugin.config);
        plugin.hud = new HudBuilder(plugin.config, null);
        return plugin;
    }

    private static String scope(GpManagerPlugin plugin)
    {
        return String.valueOf(System.identityHashCode(plugin.engine.session()));
    }

    @Test
    public void aHopWithTheSameSessionKeepsTheRunsTrayAndKills()
    {
        GpManagerPlugin plugin = plugin();
        plugin.engine.ensureSession(NOW);
        plugin.ownerScopeChanged(scope(plugin));

        plugin.hud.tray.kill("Vorkath");
        plugin.hud.tray.kill("Vorkath");
        plugin.hud.tray.booked(receipt(NOW, TransactionType.LOOT,
            flow(536, "Dragon bones", 1L, 100_000)), NOW, NOW);
        assertEquals(2, plugin.hud.tray.kills());
        assertEquals(1, plugin.hud.tray.entries().size());

        // Logout -> hop -> login rebinds the same engine session.
        plugin.ownerScopeChanged("held");
        plugin.ownerScopeChanged(scope(plugin));

        assertEquals("a hop never resets the run's kills", 2, plugin.hud.tray.kills());
        assertEquals("a hop never drops the run's loot rows", 1, plugin.hud.tray.entries().size());

        HudFrame frame = plugin.hud.update(grind(100_000L, null), f -> true, NOW);
        assertEquals("the whole-run Net per kill stays coherent", "Looted · +50.0k/kill", frame.trayLabel);
    }

    @Test
    public void aRealSessionChangeStillClearsTheTray()
    {
        GpManagerPlugin plugin = plugin();
        plugin.engine.ensureSession(NOW);
        plugin.ownerScopeChanged(scope(plugin));
        plugin.hud.tray.kill("Vorkath");
        plugin.hud.tray.booked(receipt(NOW, TransactionType.LOOT,
            flow(536, "Dragon bones", 1L, 100_000)), NOW, NOW);
        assertEquals(1, plugin.hud.tray.kills());

        plugin.engine.startCustom("Next run", NOW + 1_000L);
        plugin.ownerScopeChanged(scope(plugin));

        assertEquals("a new run starts clean", 0, plugin.hud.tray.kills());
        assertTrue(plugin.hud.tray.entries().isEmpty());
    }
}
