package com.gpmanager;

import com.google.gson.Gson;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

/** Review names, search and age remain detached from the original priced inventory flows. */
public class ReviewProjectionNamesTest {
    @Test public void namesStayOrderedNullSafeImmutableAndSearchable() {
        var flows = List.of(new Flow(1, null, -2, 5, -10, PriceSource.UNKNOWN),
                new Flow(2, "Needle", 1, 7, 7, PriceSource.GRAND_EXCHANGE));
        var transaction = transaction(flows); var gson = new Gson();
        String before = gson.toJson(transaction);
        var row = Engine.reviewRow(new Session(), transaction);
        assertEquals(List.of("", "Needle"), row.items);
        assertTrue(LedgerData.matchesSearch(row, "nEeDlE"));
        assertFalse(LedgerData.matchesSearch(row, "Absent item"));
        assertEquals(1_000, row.at);
        assertEquals(transaction.autoNet(), row.value);
        try {
            row.items.add("Another item"); fail("Review names must remain immutable");
        } catch (UnsupportedOperationException expected) {
            // The visible list remains a detached snapshot.
        }
        assertEquals(before, gson.toJson(transaction));
    }

    @Test public void aReceiptWithoutFlowsKeepsItsNoteAndAgeFallback() {
        var transaction = transaction(List.of());
        transaction.note = "Unpriced receipt";
        var row = Engine.reviewRow(new Session(), transaction);
        assertEquals(List.of("Unpriced receipt"), row.items);
        assertEquals(1_000, row.at);
        assertTrue(LedgerData.matchesSearch(row, "unpriced receipt"));
        assertEquals(transaction.autoNet(), row.value);
    }

    private static Transaction transaction(List<Flow> flows) {
        return new Transaction(1_000, TransactionType.UNCERTAIN, Context.GENERIC,
                "Review", "", false, flows, Confidence.UNCERTAIN, "Needs a decision", null);
    }
}
