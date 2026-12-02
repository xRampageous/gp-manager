package com.gpmanager;

import java.util.ArrayList;
import java.util.List;

/** Test-side reads of engine state; moved out of production to keep the plugin small. */
public final class EngineProbe
{
    /** Rate and displayed clock only: retain all accounting, targets and pending action evidence. */
    public static void restartRate(Engine engine, long now, boolean savePrevious) {
        synchronized (engine) {
            if (engine.current == null) return; if (savePrevious) engine.current.savedRateMillis = engine.current.live(now);
            engine.current.restoredRateMillis = null; engine.current.rateStartAt = now;
            engine.current.rateSetMillis = engine.current.elapsed(now); engine.warmUntil = now + Engine.CALIBRATING_MILLIS; engine.changed();
        }
    }

    /** Resume a frozen clock, falling back to the original run; bookings stay unchanged. */
    public static void restoreRate(Engine engine, long now) {
        synchronized (engine) {
            if (engine.current == null) return; var saved = engine.current.savedRateMillis;
            long elapsed = engine.current.elapsed(now); if (saved != null && (saved < 0 || saved > elapsed)) return;
            engine.current.rateStartAt = saved == null ? engine.current.startedAt : now;
            engine.current.rateSetMillis = saved == null ? 0 : elapsed; engine.current.restoredRateMillis = saved; engine.changed();
        }
    }

    public static String saveLiveSession(Engine engine, Session expected, Long start, long now) {
        synchronized (engine) {
            return engine.saveLiveSession(start, engine.captureLiveSession(expected, start, now));
        }
    }

    public static String saveLiveSession(Engine engine, Session expected, Long start, SavedState.SavedSession copy) {
        return engine.saveLiveSession(start, copy);
    }

    private EngineProbe()
    {
    }

    private static BasisPool pool(Engine engine, int itemId) {
        synchronized (engine.basis) {
            return engine.basis.stock.get(itemId);
        }
    }

    public static long availableQty(Engine engine, int itemId) {
        BasisPool pool = pool(engine, itemId);
        return pool == null ? 0L : pool.availableQty;
    }

    public static long availableBasisGp(Engine engine, int itemId) {
        BasisPool pool = pool(engine, itemId);
        return pool == null ? 0L : pool.availableBasisGp;
    }

    /** Known coverage held out by the item's open SELL custody records. */
    public static long reservedQty(Engine engine, int itemId) {
        long total = 0L;
        for (GeOffer record : engine.exchange.records()) {
            if (record.itemId == itemId && record.getSide() == GeOffer.Side.SELL) total += record.reservedQty();
        }
        return total;
    }

    public static long reservedBasisGp(Engine engine, int itemId) {
        long total = 0L;
        for (GeOffer record : engine.exchange.records()) {
            if (record.itemId == itemId && record.getSide() == GeOffer.Side.SELL) total += record.reservedBasis();
        }
        return total;
    }

    /** Exact known coverage for one canonical item. */
    public static long knownCoverageQty(Engine engine, int itemId) {
        return availableQty(engine, itemId) + reservedQty(engine, itemId);
    }

    /** Exact known coverage basis for one canonical item. */
    public static long knownCoverageBasisGp(Engine engine, int itemId) {
        return availableBasisGp(engine, itemId) + reservedBasisGp(engine, itemId);
    }

    public static boolean isBaselinePriming(Engine engine) {
        synchronized (engine) {
            return engine.warming;
        }
    }

    public static boolean isAwaitingDeathReclaim(Engine engine)
    {
        synchronized (engine)
        {
            return engine.death.isAwaiting();
        }
    }

    /** Stable-id lineage members, newest first. Never display-name matching. */
    public static List<Session> linkedSessions(Engine engine, String id)
    {
        List<Session> result = new ArrayList<>(); if (id == null || id.isEmpty()) return result;
        Session active = engine.session();
        if (active != null && id.equals(active.grindId())) result.add(active);
        for (Session session : engine.history())
            if (session != null && id.equals(session.grindId())) result.add(session);
        return result;
    }

    /** The cash retained internally pending exact attribution. */
    public static long pendingSettlementCash(GeCustodyLedger ledger)
    {
        synchronized (ledger)
        {
            return ledger.cash;
        }
    }
}
