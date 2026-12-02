package com.gpmanager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** 1.8.0: GP-owned presentation hiding; the Ledger still books every hidden row. */
public class HiddenItemsFilterTest
{
    private static final long T0 = 1_700_000_000_000L;

    static RecentFilter filter(String hidden, String always)
    {
        return new RecentFilter()
        {
            public boolean isFlowIncluded(Flow flow)
            {
                return flow == null || !ItemFilter.matches(hidden, flow.name);
            }

            public boolean alwaysShows(Flow flow)
            {
                return flow != null && ItemFilter.matches(always, flow.name);
            }
        };
    }

    @Test
    public void hiddenItemsLeaveRecentAndHudButStayInTheLedger()
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Guard", T0);
        book(engine, T0 + 1_000L, new Flow(1420, "Iron mace", 1L, 52, 52L));
        book(engine, T0 + 2_000L, new Flow(526, "Bones", 4L, 90, 360L));
        book(engine, T0 + 3_000L, new Flow(5319, "Onion seed", 4L, 3, 12L));
        LiveContext context = context("Bones", "", 0L);

        LiveSnapshot snapshot = LiveSnapshot.capture(engine, T0 + 4_000L, context);

        assertEquals(List.of("Onion seed", "Iron mace"), names(snapshot.recent));
        assertEquals("hidden rows still count in Net", 424L, engine.metrics(T0 + 4_000L).net);
        var ledger = LedgerData.capture(engine, T0 + 4_000L, LedgerData.Entry.current());
        assertTrue("the Ledger keeps the booking",
            ledger.income.groups.stream().anyMatch(group -> "Bones".equals(group.name)));
        assertTrue("a wildcard hides a family", ItemFilter.matches("Bone*", "Bones"));
        assertFalse(ItemFilter.matches("Bone*", "Dragon bones"));
    }

    @Test
    public void alwaysShowBeatsTheHiddenListAndTheMinimum()
    {
        Flow bones = new Flow(526, "Bones", 1L, 90, 90L);
        assertFalse("the hidden list drops it", context("Bones", "", 0L).flowVisible(bones));
        assertTrue("Always show brings it back", context("Bones", "Bones", 0L).flowVisible(bones));
        Flow logs = new Flow(1513, "Magic logs", 1L, 700, 700L);
        assertFalse("under the minimum value", context("", "", 1_000L).flowVisible(logs));
        assertTrue("a wildcard always-show beats the minimum",
            context("", "Magic*", 1_000L).flowVisible(logs));
        assertEquals("", new GpManagerConfig() {}.alwaysShowItems());
    }

    private static LiveContext context(String hidden, String always, long minimum)
    {
        return new LiveContext(false, filter(hidden, always), minimum, PvpState.NONE, "", false, "", false);
    }

    private static List<String> names(List<LiveSnapshot.Recent> rows)
    {
        var out = new ArrayList<String>();
        for (var row : rows) out.add(row.name);
        return out;
    }

    private static void book(Engine engine, long at, Flow flow)
    {
        engine.session().addTransaction(Tx.of(at, TransactionType.LOOT, Context.LOOT,
            "Loot from Guard", true, Collections.singletonList(flow)), 2_000, false);
    }
}
