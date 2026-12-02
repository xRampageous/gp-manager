package com.gpmanager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.runelite.api.ChatMessageType;
import net.runelite.api.events.ChatMessage;
import org.junit.Test;

import static com.gpmanager.GpManagerPluginProbe.set;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Death on the Isle: the Head Butler holds every item on entry and returns it on exit. Both
 * dialogue lines are custody evidence, not a loss and a fresh gain.
 */
public class DeathOnTheIsleCustodyTest
{
    private static final long T0 = 1_000_000L;
    private static final int SCALES = 12934;

    private static final GpManagerConfig CONFIG = new GpManagerConfig()
    {
        @Override public int stabilizationTicks() { return 0; }
    };

    private static Engine engine()
    {
        Engine engine = new Engine(deltas ->
        {
            List<Flow> flows = new ArrayList<>();
            deltas.forEach((id, quantity) ->
                flows.add(new Flow(id, "Item " + id, quantity, 100, quantity * 100)));
            return flows;
        }, new TransactionClassifier(), CONFIG);
        engine.ensureSession(T0);
        return engine;
    }

    private static void dialogue(Engine engine, String line) throws Exception
    {
        GpManagerPlugin plugin = new GpManagerPluginProbe();
        set(plugin, "config", CONFIG);
        set(plugin, "engine", engine);
        ChatMessage message = new ChatMessage();
        message.setType(ChatMessageType.DIALOG);
        message.setMessage(line);
        plugin.onChatMessage(message);
    }

    private static void move(Engine engine, Map<Integer, Long> baseline, Map<Integer, Long> contents, long at)
    {
        engine.setBaseline(new Snapshot(baseline));
        engine.markDirty();
        for (long tick = 1; tick <= 5; tick++)
            engine.processIfDirty(new Snapshot(contents), at + tick * 600L, null);
    }

    @Test
    public void headButlerHoldsAndReturnsItemsNeutrally() throws Exception
    {
        Engine engine = engine();
        dialogue(engine, "We'll hold on to any items you have on you whilst you're in there.");
        move(engine, Map.of(SCALES, 1L), Map.of(), T0 + 1_000L);

        assertTrue("the held items are not a loss row", engine.session().transactions().isEmpty());
        assertEquals(0L, engine.metrics(T0 + 10_000L).net);

        dialogue(engine, "Did you want to leave?");
        move(engine, Map.of(), Map.of(SCALES, 1L), T0 + 20_000L);

        assertTrue("the returned items are not a fresh gain row", engine.session().transactions().isEmpty());
        assertEquals(0L, engine.metrics(T0 + 30_000L).net);
    }
}
