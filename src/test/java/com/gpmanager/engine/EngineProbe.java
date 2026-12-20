package com.gpmanager;

import java.util.ArrayList;
import java.util.List;

/** Test-side reads of engine state; moved out of production to keep the plugin small. */
public final class EngineProbe
{
    /** Rate and displayed clock only: retain all accounting, targets and pending action evidence. */
    public static void restartRate(Model engine, long now, boolean savePrevious) {
        synchronized (engine) {
            if (engine.current == null) return; if (savePrevious) engine.current.savedRateMillis = engine.current.live(now);
            engine.current.restoredRateMillis = null; engine.current.rateStartAt = now;
            engine.current.rateSetMillis = engine.current.elapsed(now); engine.warmUntil = now + 2500L; engine.changed();
        }
    }

    /** Resume a frozen clock, falling back to the original run; bookings stay unchanged. */
    public static void restoreRate(Model engine, long now) {
        synchronized (engine) {
            if (engine.current == null) return; var saved = engine.current.savedRateMillis;
            long elapsed = engine.current.elapsed(now); if (saved != null && (saved < 0 || saved > elapsed)) return;
            engine.current.rateStartAt = saved == null ? engine.current.startedAt : now;
            engine.current.rateSetMillis = saved == null ? 0 : elapsed; engine.current.restoredRateMillis = saved; engine.changed();
        }
    }

    public static String saveLiveSession(Model engine, Session expected, Long start, long now) {
        synchronized (engine) {
            return engine.saveLiveSession(start, engine.captureLiveSession(expected, start, now));
        }
    }

    public static String saveLiveSession(Model engine, Session expected, Long start, Save.Saved copy) {
        return engine.saveLiveSession(start, copy);
    }

    private EngineProbe()
    {
    }

    private static Pool pool(Model engine, int itemId) {
        synchronized (engine.basis) {
            return engine.basis.stock.get(itemId);
        }
    }

    public static long availableQty(Model engine, int itemId) {
        Pool pool = pool(engine, itemId);
        return pool == null ? 0L : pool.availableQty;
    }

    public static long basis(Model engine, int itemId) {
        Pool pool = pool(engine, itemId);
        return pool == null ? 0L : pool.basis;
    }

    /** Known coverage held out by the item's open SELL custody records. */
    public static long reservedQty(Model engine, int itemId) {
        long total = 0L;
        for (Order record : engine.exchange.records()) {
            if (record.itemId == itemId && record.getSide() == Order.Side.SELL) total += record.reservedQty();
        }
        return total;
    }

    public static long reservedBasisGp(Model engine, int itemId) {
        long total = 0L;
        for (Order record : engine.exchange.records()) {
            if (record.itemId == itemId && record.getSide() == Order.Side.SELL) total += record.reservedBasis();
        }
        return total;
    }

    /** Exact known coverage for one canonical item. */
    public static long knownCoverageQty(Model engine, int itemId) {
        return availableQty(engine, itemId) + reservedQty(engine, itemId);
    }

    /** Exact known coverage basis for one canonical item. */
    public static long knownCoverageBasisGp(Model engine, int itemId) {
        return basis(engine, itemId) + reservedBasisGp(engine, itemId);
    }

    public static boolean isBaselinePriming(Model engine) {
        synchronized (engine) {
            return engine.warming;
        }
    }

    public static boolean isAwaitingDeathReclaim(Model engine)
    {
        synchronized (engine)
        {
            return engine.death.isAwaiting();
        }
    }

    /** Stable-id lineage members, newest first. Never display-name matching. */
    public static List<Session> linkedSessions(Model engine, String id)
    {
        List<Session> result = new ArrayList<>(); if (id == null || id.isEmpty()) return result;
        Session active = engine.session();
        if (active != null && id.equals(active.grind())) result.add(active);
        for (Session session : engine.history())
            if (session != null && id.equals(session.grind())) result.add(session);
        return result;
    }

    /** The cash retained internally pending exact attribution. */
    public static long pendingSettlementCash(Custody ledger)
    {
        synchronized (ledger)
        {
            return ledger.cash;
        }
    }
}
