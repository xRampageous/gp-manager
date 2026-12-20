package com.gpmanager;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

/** The with-* copiers keep their documented field matrix and .live(table) asymmetry. */
public class LedgerEntryCopyTest
{
    private static Book.Entry base(View.Table table)
    {
        return new Book.Entry(Book.Scope.HISTORY, "session", "history",
            Book.Cost.CHARGES, "query", "receipt", "contribution", "group",
            Book.Audit.REVIEW).live(table);
    }

    @Test
    public void costViewAndScopeKeepTheirOwnShapesWithoutLiveTable()
    {
        View.Table table = View.Table.GAINS;
        Book.Entry base = base(table);

        Book.Entry view = base.withCostView(Book.Cost.SUPPLIES);
        assertSame(Book.Scope.HISTORY, view.scope);
        assertEquals("session", view.session);
        assertEquals("history", view.historyName);
        assertEquals(Book.Cost.SUPPLIES, view.view);
        assertEquals("query", view.search);
        assertNull(view.transaction);
        assertNull(view.highlightId);
        assertNull(view.group);
        assertNull(view.focusAudit);
        assertNull(view.table);

        Book.Entry scope = base.withScope(Book.Scope.CURRENT_GRIND, "next", "next name");
        assertSame(Book.Scope.CURRENT_GRIND, scope.scope);
        assertEquals("next", scope.session);
        assertEquals("next name", scope.historyName);
        assertEquals(Book.Cost.CHARGES, scope.view);
        assertEquals("query", scope.search);
        assertNull(scope.transaction);
        assertNull(scope.focusAudit);
        assertNull(scope.table);
    }

    @Test
    public void searchSelectionAndAuditKeepLiveTableAndTheirOwnResetRules()
    {
        View.Table table = View.Table.GAINS;
        Book.Entry base = base(table);

        Book.Entry search = base.withSearch("next");
        assertEquals("next", search.search);
        assertEquals(Book.Cost.CHARGES, search.view);
        assertNull(search.transaction);
        assertNull(search.focusAudit);
        assertSame(table, search.table);

        Book.Entry selection = base.withSelection("next receipt", "next contribution", "next group");
        assertEquals("next receipt", selection.transaction);
        assertEquals("next contribution", selection.highlightId);
        assertEquals("next group", selection.group);
        assertNull("an audit focus is never inherited", selection.focusAudit);
        assertSame(table, selection.table);

        Book.Entry audit = base.withAudit(Book.Audit.CORRECTED);
        assertEquals("receipt", audit.transaction);
        assertEquals("contribution", audit.highlightId);
        assertEquals("group", audit.group);
        assertEquals(Book.Audit.CORRECTED, audit.focusAudit);
        assertSame(table, audit.table);
    }
}
