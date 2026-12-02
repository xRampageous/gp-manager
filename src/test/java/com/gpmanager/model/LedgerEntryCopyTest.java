package com.gpmanager;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

/** The with-* copiers keep their documented field matrix and .live(table) asymmetry. */
public class LedgerEntryCopyTest
{
    private static LedgerData.Entry base(Semantics.Table table)
    {
        return new LedgerData.Entry(LedgerData.Scope.HISTORY, "session", "history",
            LedgerData.CostView.CHARGES, "query", "receipt", "contribution", "group",
            LedgerData.Audit.REVIEW).live(table);
    }

    @Test
    public void costViewAndScopeKeepTheirOwnShapesWithoutLiveTable()
    {
        Semantics.Table table = Semantics.Table.GAINS;
        LedgerData.Entry base = base(table);

        LedgerData.Entry view = base.withCostView(LedgerData.CostView.SUPPLIES);
        assertSame(LedgerData.Scope.HISTORY, view.scope);
        assertEquals("session", view.session);
        assertEquals("history", view.historyName);
        assertEquals(LedgerData.CostView.SUPPLIES, view.view);
        assertEquals("query", view.search);
        assertNull(view.transaction);
        assertNull(view.highlightId);
        assertNull(view.group);
        assertNull(view.focusAudit);
        assertNull(view.table);

        LedgerData.Entry scope = base.withScope(LedgerData.Scope.CURRENT_GRIND, "next", "next name");
        assertSame(LedgerData.Scope.CURRENT_GRIND, scope.scope);
        assertEquals("next", scope.session);
        assertEquals("next name", scope.historyName);
        assertEquals(LedgerData.CostView.CHARGES, scope.view);
        assertEquals("query", scope.search);
        assertNull(scope.transaction);
        assertNull(scope.focusAudit);
        assertNull(scope.table);
    }

    @Test
    public void searchSelectionAndAuditKeepLiveTableAndTheirOwnResetRules()
    {
        Semantics.Table table = Semantics.Table.GAINS;
        LedgerData.Entry base = base(table);

        LedgerData.Entry search = base.withSearch("next");
        assertEquals("next", search.search);
        assertEquals(LedgerData.CostView.CHARGES, search.view);
        assertNull(search.transaction);
        assertNull(search.focusAudit);
        assertSame(table, search.table);

        LedgerData.Entry selection = base.withSelection("next receipt", "next contribution", "next group");
        assertEquals("next receipt", selection.transaction);
        assertEquals("next contribution", selection.highlightId);
        assertEquals("next group", selection.group);
        assertNull("an audit focus is never inherited", selection.focusAudit);
        assertSame(table, selection.table);

        LedgerData.Entry audit = base.withAudit(LedgerData.Audit.CORRECTED);
        assertEquals("receipt", audit.transaction);
        assertEquals("contribution", audit.highlightId);
        assertEquals("group", audit.group);
        assertEquals(LedgerData.Audit.CORRECTED, audit.focusAudit);
        assertSame(table, audit.table);
    }
}
