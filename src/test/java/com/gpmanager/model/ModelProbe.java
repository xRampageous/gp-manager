package com.gpmanager;

import java.util.ArrayList;
import java.util.List;

/** Test-side reads of model state; moved out of production to keep the plugin small. */
public final class ModelProbe
{
    private ModelProbe()
    {
    }

    /** A valuation from a plain price per item id: NORMAL economy, no guard (moved out of the plugin). */
    public static Prices valuation(Settings config, java.util.function.IntFunction<net.runelite.api.ItemComposition> compositions,
        java.util.function.IntUnaryOperator prices)
    {
        return new Prices(config, compositions, (id, active) -> prices.applyAsInt(id), id -> false, Prices.Economy.NORMAL);
    }

    public static Prices valuation(Settings config, java.util.function.IntFunction<net.runelite.api.ItemComposition> compositions,
        Prices.MarketQuote quotes)
    {
        return new Prices(config, compositions, quotes, id -> false, Prices.Economy.NORMAL);
    }

    /** The session's corrections that have not been undone, oldest first. */
    public static List<Record> activeCorrections(Session session)
    {
        List<Record> active = new ArrayList<>();
        for (Record record : session.correctionHistory)
        {
            if (record != null && !record.undone)
            {
                active.add(record);
            }
        }
        return active;
    }

    /** Test-only timer pause: freezes the window where it stands. */
    public static boolean pauseTimeTarget(Session session, long now)
    {
        if (session.activeTimeTargetMillis == null || session.activeTimeTargetPauseMillis != null
            || session.timeWindowMillis(session.elapsed(now)) >= session.activeTimeTargetMillis) return false;
        session.activeTimeTargetPauseMillis = session.elapsed(now); return true;
    }

    /** Test-only timer resume: keeps the window it had already counted. */
    public static boolean resumeTimeTarget(Session session, long now)
    {
        if (session.activeTimeTargetMillis == null || session.activeTimeTargetPauseMillis == null) return false;
        session.activeTimeTargetSetMillis = session.timeSetMillis()
            + Math.max(0L, session.elapsed(now) - session.activeTimeTargetPauseMillis);
        session.activeTimeTargetPauseMillis = null; return true;
    }
}
