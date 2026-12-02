package com.gpmanager;

import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class CollectedLootVisibilityTest
{
    @Test public void hiddenLootCountsOnlyWhenCollectedAndBankingDoesNotCountAgain()
    {
        GpManagerConfig config = new GpManagerConfig() {
            public int stabilizationTicks() { return 0; }
        };
        Engine engine = new Engine(deltas -> {
            java.util.List<Flow> flows = new java.util.ArrayList<>();
            deltas.forEach((id, qty) -> flows.add(new Flow(id, "Bones", qty, 500, qty * 500)));
            return flows;
        }, new TransactionClassifier(), config);
        engine.ensureSession(1000);
        engine.setBaseline(FixtureReads.empty());
        engine.markLoot(Collections.singletonMap(526, 2L), 20, "Loot from Chicken", "Chicken");
        assertEquals(0, engine.metrics(1600).net);
        Snapshot picked = new Snapshot(Collections.singletonMap(526, 1L));
        engine.markDirty();
        engine.processIfDirty(picked, 2200, null);
        engine.processIfDirty(picked, 2800, null);
        assertEquals(500, engine.metrics(2800).net);
        engine.bankOpened(6);
        engine.markDirty();
        engine.processIfDirty(FixtureReads.empty(), 3400, null);
        engine.processIfDirty(FixtureReads.empty(), 4000, null);
        assertEquals(500, engine.metrics(4000).net);
    }
}
