package com.gpmanager;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

/** The with-* copiers keep their documented field matrix and .live(table) asymmetry. */
public class LedgerEntryCopyTest
{
    private static Ledger.Entry base(Semantics.Table table)
    {
        return new Ledger.Entry(Ledger.Scope.HISTORY, "session", "history",
            Ledger.CostView.CHARGES, "query", "receipt", "contribution", "group",
            Ledger.Audit.REVIEW).live(table);
    }

    @Test
    public void costViewAndScopeKeepTheirOwnShapesWithoutLiveTable()
    {
        Semantics.Table table = Semantics.Table.GAINS;
        Ledger.Entry base = base(table);

        Ledger.Entry view = base.withCostView(Ledger.CostView.SUPPLIES);
        assertSame(Ledger.Scope.HISTORY, view.scope);
        assertEquals("session", view.session);
        assertEquals("history", view.historyName);
        assertEquals(Ledger.CostView.SUPPLIES, view.view);
        assertEquals("query", view.search);
        assertNull(view.transaction);
        assertNull(view.highlightId);
        assertNull(view.group);
        assertNull(view.focusAudit);
        assertNull(view.table);

        Ledger.Entry scope = base.withScope(Ledger.Scope.CURRENT_GRIND, "next", "next name");
        assertSame(Ledger.Scope.CURRENT_GRIND, scope.scope);
        assertEquals("next", scope.session);
        assertEquals("next name", scope.historyName);
        assertEquals(Ledger.CostView.CHARGES, scope.view);
        assertEquals("query", scope.search);
        assertNull(scope.transaction);
        assertNull(scope.focusAudit);
        assertNull(scope.table);
    }

    @Test
    public void searchSelectionAndAuditKeepLiveTableAndTheirOwnResetRules()
    {
        Semantics.Table table = Semantics.Table.GAINS;
        Ledger.Entry base = base(table);

        Ledger.Entry search = base.withSearch("next");
        assertEquals("next", search.search);
        assertEquals(Ledger.CostView.CHARGES, search.view);
        assertNull(search.transaction);
        assertNull(search.focusAudit);
        assertSame(table, search.table);

        Ledger.Entry selection = base.withSelection("next receipt", "next contribution", "next group");
        assertEquals("next receipt", selection.transaction);
        assertEquals("next contribution", selection.highlightId);
        assertEquals("next group", selection.group);
        assertNull("an audit focus is never inherited", selection.focusAudit);
        assertSame(table, selection.table);

        Ledger.Entry audit = base.withAudit(Ledger.Audit.CORRECTED);
        assertEquals("receipt", audit.transaction);
        assertEquals("contribution", audit.highlightId);
        assertEquals("group", audit.group);
        assertEquals(Ledger.Audit.CORRECTED, audit.focusAudit);
        assertSame(table, audit.table);
    }
}
