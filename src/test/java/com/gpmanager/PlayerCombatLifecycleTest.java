package com.gpmanager;

import java.util.Collections;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Hitsplat;
import net.runelite.api.Player;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.HitsplatApplied;
import org.junit.Test;
import static org.junit.Assert.*;

/** Short-lived PvP evidence belongs to the current login and account. */
public class PlayerCombatLifecycleTest
{
    private GpManagerPlugin plugin()
    {
        GpManagerPlugin plugin = new GpManagerPlugin();
        plugin.config = new GpManagerConfig() {};
        plugin.engine = new Engine(d -> Collections.emptyList(), new TransactionClassifier(), plugin.config);
        plugin.charges = new ChargeIntake(null, null, plugin.config, plugin.engine, null);
        plugin.offers = new OfferSlots();
        plugin.idle = new CharacterIdleTracker(null, new CharacterIdleModel());
        plugin.targets = new InteractionContextTracker(null, plugin.engine, plugin.config);
        // Injected in production; an owner switch also releases the frozen weapon it holds.
        plugin.containers = new SnapshotFactory(null, null);
        plugin.storage = new Persistence(null, null, null, null, plugin.engine)
        {
            @Override boolean isTrackingReady() { return false; }
            @Override void onLogout() { }
        };
        plugin.combat = 20;
        return plugin;
    }

    private void assertPvmReclaimAllowed(GpManagerPlugin plugin)
    {
        assertEquals(GpManagerPlugin.DeathOutcome.TRACK_PVM_RECLAIM,
            GpManagerPlugin.deathOutcome(true, plugin.combat, false, true, PvpContext.DANGEROUS_PVP));
    }

    private GameStateChanged event(GameState state)
    {
        GameStateChanged event = new GameStateChanged();
        event.setGameState(state);
        return event;
    }

    @Test
    public void logoutAndHopDropPlayerCombatEvidence()
    {
        for (GameState state : new GameState[] {GameState.LOGIN_SCREEN, GameState.HOPPING})
        {
            GpManagerPlugin plugin = plugin();
            plugin.onGameStateChanged(event(state));
            assertPvmReclaimAllowed(plugin);
        }
    }

    @Test
    public void anOwnerSwitchDropsPlayerCombatEvidence()
    {
        GpManagerPlugin plugin = plugin();
        plugin.beginOwnerSwitch();
        assertPvmReclaimAllowed(plugin);
    }

    @Test
    public void freshIncomingPlayerDamageIsDeathEvidenceAfterCombatDecayed()
    {
        // A PKer's last interaction lapsed (combat == 0) but their hits keep landing.
        assertEquals(GpManagerPlugin.DeathOutcome.TRACK_PK,
            GpManagerPlugin.deathOutcome(true, 0, true, false, PvpContext.DANGEROUS_PVP));
        assertEquals("PK accounting off still blocks a PvM reclaim", GpManagerPlugin.DeathOutcome.UNCLASSIFIED,
            GpManagerPlugin.deathOutcome(false, 0, true, false, PvpContext.DANGEROUS_PVP));
        assertEquals("no PvM context and no player evidence stays unclassified",
            GpManagerPlugin.DeathOutcome.UNCLASSIFIED,
            GpManagerPlugin.deathOutcome(true, 0, false, false, PvpContext.DANGEROUS_PVP));
        assertEquals("without damage or interaction a dangerous NPC death keeps its reclaim",
            GpManagerPlugin.DeathOutcome.TRACK_PVM_RECLAIM,
            GpManagerPlugin.deathOutcome(true, 0, false, true, PvpContext.DANGEROUS_PVP));
        assertEquals("never a PK death in a safe arena", GpManagerPlugin.DeathOutcome.UNCLASSIFIED,
            GpManagerPlugin.deathOutcome(true, 0, true, true, PvpContext.SAFE_PVP_OR_MINIGAME));
    }

    @Test
    public void anIncomingHitWhileAPlayerIsEngagedStampsDamageEvidence()
    {
        final int[] tick = {40};
        GpManagerPlugin plugin = new GpManagerPlugin()
        {
            @Override boolean canIngest() { return true; }
        };
        plugin.config = new GpManagerConfig() {};
        Player local = LootingBagMovementTest.proxy(Player.class, (method, args) -> null);
        Player other = LootingBagMovementTest.proxy(Player.class,
            (method, args) -> "getInteracting".equals(method) ? local : null);
        plugin.client = LootingBagMovementTest.proxy(Client.class, (method, args) ->
        {
            switch (method)
            {
                case "getLocalPlayer": return local;
                case "getPlayers": return List.of(local, other);
                case "getTickCount": return tick[0];
                default: return null;
            }
        });
        HitsplatApplied event = new HitsplatApplied();
        event.setActor(local);
        event.setHitsplat(LootingBagMovementTest.proxy(Hitsplat.class,
            (method, args) -> "isMine".equals(method) ? false : null));

        plugin.onHitsplatApplied(event);

        assertEquals("the victim's incoming hit is player-damage evidence", tick[0],
            plugin.hurtTick);
        assertEquals(GpManagerPlugin.DeathOutcome.TRACK_PK,
            GpManagerPlugin.deathOutcome(true, 0,
                plugin.hurtTick >= 0 && tick[0] - plugin.hurtTick < GpManagerPlugin.PLAYER_DAMAGE_TICKS,
                false, PvpContext.DANGEROUS_PVP));
    }

    @Test
    public void ownerSwitchPreservesHeldCashBeforeThePreviousProfileIsSaved()
    {
        GpManagerPlugin plugin = plugin();
        plugin.engine.ensureSession(1_000L);
        plugin.engine.noteGeCollect(1_100L);
        plugin.engine.exchange.now = 1_200L;
        plugin.engine.exchange.holdCash(100L);
        Session previous = plugin.engine.session();
        plugin.beginOwnerSwitch();
        assertNull(plugin.engine.events.peek(Inbox.GE_COLLECT));
        assertEquals(0L, plugin.engine.exchange.cash);
        assertEquals(1, previous.transactions().size());
        Transaction held = previous.transactions().get(0);
        assertEquals(TransactionType.UNCERTAIN, held.type());
        assertFalse(held.counts());
        assertEquals(100L, held.flows().get(0).value);
        assertEquals(1_200L, held.timestamp);
        assertEquals(1, FixtureReads.currentSession(plugin.engine.savedState()).transactions().size());
    }

    @Test
    public void aRegionLoadKeepsCurrentLoginCombatEvidence()
    {
        GpManagerPlugin plugin = plugin();
        plugin.onGameStateChanged(event(GameState.LOADING));
        assertEquals(20, plugin.combat);
    }
}
