package com.gpmanager;

import java.util.List;
import java.util.Map;
import org.junit.Test;

import static org.junit.Assert.*;

public class CofferSacrificeBasisTest
{
    private static final int ITEM = 4321;
    private static final long T0 = 1_700_000_000_000L;

    private Engine engine() { return ReviewFixesTest.engine(); }

    private void gain(Engine engine, long at, long value) {
        var row = Tx.of(at, TransactionType.GAIN, Context.GENERIC, "Bought", true,
            List.of(new Flow(ITEM, "Item", 1, value, value, PriceSource.GRAND_EXCHANGE)));
        engine.session().addTransaction(row, 0, false);
    }

    private void sacrifice(Engine engine, long at, String note) {
        var row = Tx.of(at, TransactionType.TRANSFER, Context.GENERIC, note, false,
            List.of(new Flow(ITEM, "Item", -1, 0, 0, PriceSource.GRAND_EXCHANGE)));
        engine.session().addTransaction(row, 0, false);
    }

    @Test public void cofferSacrificeReleasesBasisSoRebuyUsesOnlyNewBasis()
    {
        Engine engine = engine();
        gain(engine, T0 + 1, 100);
        assertEquals(1, EngineProbe.knownCoverageQty(engine, ITEM));
        assertEquals(100, EngineProbe.knownCoverageBasisGp(engine, ITEM));

        sacrifice(engine, T0 + 2, "Death's coffer");
        assertEquals("stale basis released", 0, EngineProbe.knownCoverageQty(engine, ITEM));
        assertEquals(0, EngineProbe.knownCoverageBasisGp(engine, ITEM));

        gain(engine, T0 + 3, 200);
        assertEquals(1, EngineProbe.knownCoverageQty(engine, ITEM));
        assertEquals(200, EngineProbe.knownCoverageBasisGp(engine, ITEM));
    }

    @Test public void cofferSacrificeBooksNoMoneyRow()
    {
        Engine engine = engine();
        gain(engine, T0 + 1, 100);
        sacrifice(engine, T0 + 2, "Death's coffer");
        Transaction row = engine.session().transactions().get(engine.session().transactions().size() - 1);
        assertFalse(row.counts());
        assertEquals(0L, row.revenue());
        assertEquals(0L, row.costs());
    }

    @Test public void ordinaryTransferDoesNotDepleteBasis()
    {
        Engine engine = engine();
        gain(engine, T0 + 1, 100);
        sacrifice(engine, T0 + 2, "Bank transfer");
        assertEquals(1, EngineProbe.knownCoverageQty(engine, ITEM));
        assertEquals(100, EngineProbe.knownCoverageBasisGp(engine, ITEM));
    }

    @Test public void cofferSacrificeWithNoBasisIsHarmless()
    {
        Engine engine = engine();
        sacrifice(engine, T0 + 1, "Death's coffer");
        assertEquals(0, EngineProbe.knownCoverageQty(engine, ITEM));
        assertEquals(0, EngineProbe.knownCoverageBasisGp(engine, ITEM));
    }

    @Test public void partialStackSacrificeReleasesOnlyItsShare()
    {
        Engine engine = engine();
        var row = Tx.of(T0 + 1, TransactionType.GAIN, Context.GENERIC, "Bought", true,
            List.of(new Flow(ITEM, "Item", 2, 100, 200, PriceSource.GRAND_EXCHANGE)));
        engine.session().addTransaction(row, 0, false);
        assertEquals(2, EngineProbe.knownCoverageQty(engine, ITEM));

        sacrifice(engine, T0 + 2, "Death's coffer");
        assertEquals(1, EngineProbe.knownCoverageQty(engine, ITEM));
        assertEquals(100, EngineProbe.knownCoverageBasisGp(engine, ITEM));

        sacrifice(engine, T0 + 3, "Death's coffer");
        sacrifice(engine, T0 + 4, "Death's coffer");
        assertEquals("the sink is fenced at the empty pool", 0, EngineProbe.knownCoverageQty(engine, ITEM));
        assertEquals(0, EngineProbe.knownCoverageBasisGp(engine, ITEM));
    }

    @Test public void productionSettleKeepsTheSinkRowWithoutTheAuditSetting()
    {
        Engine engine = engine();
        gain(engine, T0 + 1, 100);
        engine.setBaseline(new Snapshot(Map.of(ITEM, 1L)));
        engine.markTransfer("Death's coffer", 6);
        engine.markDirty();
        engine.processIfDirty(FixtureReads.empty(), T0 + 2, null);
        engine.processIfDirty(FixtureReads.empty(), T0 + 800, null);

        assertEquals(0, EngineProbe.knownCoverageQty(engine, ITEM));
        assertEquals(0, EngineProbe.knownCoverageBasisGp(engine, ITEM));
        // The sacrifice's uncounted row never reaches Net: the counted metrics keep the purchase only.
        assertEquals(100, engine.metrics(T0 + 900).net);
        assertEquals(100, engine.metrics(T0 + 900).income);
        assertEquals(0, engine.metrics(T0 + 900).cost);
        Transaction sink = null;
        for (Transaction candidate : engine.session().transactions())
            if ("Death's coffer".equals(candidate.note())) sink = candidate;
        assertNotNull(sink);
        assertFalse(sink.counts());
    }
}
