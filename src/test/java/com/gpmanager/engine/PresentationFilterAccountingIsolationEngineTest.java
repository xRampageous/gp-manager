package com.gpmanager;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Presentation filtering is presentation only. A live presentation filter can never change
 * canonical money, rollups or corrections. Bank-close burial remains an observed supply cost.
 */
public class PresentationFilterAccountingIsolationEngineTest
{
    private Engine engine()
    {
        GpManagerConfig config = new GpManagerConfig() {
            public int stabilizationTicks() { return 2; }
            public boolean keepTransferAuditRows() { return true; }
        };
        Engine engine = new Engine(deltas -> {
            List<Flow> flows = new ArrayList<>();
            deltas.forEach((id, quantity) -> flows.add(new Flow(id, "Bones", quantity, 35, quantity * 35L)));
            return flows;
        }, new TransactionClassifier(), config);
        engine.ensureSession(1000L);
        return engine;
    }

    private Transaction gain(Flow... flows)
    {
        return Tx.of(1600L, TransactionType.GAIN, Context.GENERIC,
            "Pickup", true, Arrays.asList(flows));
    }

    @Test public void burialCallbackBeforeGameTickBankCloseMustNotLatchOldTransfer()
    {
        Engine engine = engine();
        Snapshot bones = new Snapshot(Collections.singletonMap(526, 1L));
        engine.setBaseline(bones);
        engine.bankOpened(6);
        engine.processIfDirty(bones, 1000L, null);
        engine.markDirty();
        engine.bankClosed();
        engine.processIfDirty(FixtureReads.empty(), 1600L, null);
        engine.processIfDirty(FixtureReads.empty(), 2200L, null);
        Transaction tx = engine.processIfDirty(FixtureReads.empty(), 2800L, null);
        assertEquals(TransactionType.CONSUMPTION, tx.type());
    }

    @Test public void hiddenItemsStillCountInNetAndInsights()
    {
        Engine engine = engine();
        engine.session().addTransaction(gain(new Flow(526, "Bones", 1L, 35, 35L)), 100, false);
        assertEquals(35L, engine.metrics(2800L).net);
    }

    @Test public void correctionsOperateOnTheWholeCanonicalRow()
    {
        Engine engine = engine();
        Transaction tx = gain(new Flow(526, "Bones", 1L, 35, 35L),
            new Flow(314, "Feather", 1L, 10, 10L));
        engine.session().addTransaction(tx, 100, false);
        assertEquals(45L, engine.metrics(2800L).income);
        FixtureReads.correct(engine.session(), tx.id(), Correction.REVENUE, "Manual correction");
        assertEquals(45L, engine.metrics(3100L).income);
    }

    @Test public void compactionFoldsExactRawValues()
    {
        Engine engine = engine();
        Session session = engine.session();
        session.addTransaction(gain(new Flow(526, "Bones", 1L, 35, 35L)), 1, false);
        session.addTransaction(gain(new Flow(526, "Bones", 1L, 35, 35L)), 1, false);
        session.compactBefore(1601L, null);
        assertTrue(session.compactedTransactionCount > 0L);
        assertEquals(70L, engine.metrics(2800L).net);
    }
}
