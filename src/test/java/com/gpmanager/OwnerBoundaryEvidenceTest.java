package com.gpmanager;

import java.util.Collections;
import java.util.Map;
import net.runelite.api.GameState;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Short-lived key/chest evidence is the owner's: an owner switch, logout or hop must drop it before
 * the next account's first settled ticks can read it.
 */
public class OwnerBoundaryEvidenceTest
{
    private static final int KEY = ItemID.WILDY_LOOT_KEY0;
    private static final int FANG = 26219;

    private GpManagerPlugin plugin()
    {
        GpManagerPlugin plugin = new GpManagerPlugin();
        plugin.config = new GpManagerConfig() {};
        plugin.engine = new Engine(d -> Collections.emptyList(), new TransactionClassifier(), plugin.config);
        plugin.charges = new ChargeIntake(null, null, plugin.config, plugin.engine, null);
        plugin.offers = new OfferSlots();
        plugin.idle = new CharacterIdleTracker(null, new CharacterIdleModel());
        plugin.targets = new InteractionContextTracker(null, plugin.engine, plugin.config);
        plugin.containers = new SnapshotFactory(null, null);
        plugin.storage = new Persistence(null, null, null, null, plugin.engine)
        {
            @Override boolean isTrackingReady() { return false; }
            @Override void onLogout() { }
        };
        return plugin;
    }

    private static GameStateChanged state(GameState state)
    {
        GameStateChanged event = new GameStateChanged();
        event.setGameState(state);
        return event;
    }

    @Test public void connectionLossClearsTheLoggedInBinding()
    {
        GpManagerPlugin plugin = plugin();
        plugin.loggedIn = true;

        plugin.onGameStateChanged(state(GameState.CONNECTION_LOST));

        assertFalse("a lost connection is not a logged-in client", plugin.loggedIn);
    }

    private static void arm(GpManagerPlugin plugin)
    {
        plugin.engine.claims.chestClick("Open", "Brimstone chest");
        plugin.engine.claims.beginLocalDeath(Map.of(KEY, 1L));
        plugin.engine.claims.setLootChestVisible(true);
        plugin.engine.claims.observeKeyContents(KEY, Map.of(FANG, 1L));
        assertNotNull(plugin.engine.claims.open);
        assertNotNull(plugin.engine.claims.keysAtDeath);
        assertTrue(plugin.engine.claims.visible);
    }

    @Test
    public void anOwnerSwitchDropsArmedChestAndDeathKeyEvidence()
    {
        GpManagerPlugin plugin = plugin();
        arm(plugin);

        plugin.beginOwnerSwitch();

        assertNull("a chest click never crosses owners", plugin.engine.claims.open);
        assertNull("a death-key snapshot never crosses owners", plugin.engine.claims.keysAtDeath);
        assertFalse("a visible loot chest never crosses owners", plugin.engine.claims.visible);
        assertTrue(plugin.engine.claims.contents.isEmpty());
    }

    @Test
    public void aHopDropsArmedChestAndDeathKeyEvidence()
    {
        GpManagerPlugin plugin = plugin();
        arm(plugin);

        plugin.onGameStateChanged(state(GameState.HOPPING));

        assertNull("a chest click never crosses a hop", plugin.engine.claims.open);
        assertNull("a death-key snapshot never crosses a hop", plugin.engine.claims.keysAtDeath);
        assertFalse(plugin.engine.claims.visible);
        assertTrue(plugin.engine.claims.contents.isEmpty());
    }
}
