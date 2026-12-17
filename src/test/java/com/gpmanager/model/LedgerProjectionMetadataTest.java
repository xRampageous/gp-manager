package com.gpmanager;

import com.google.gson.Gson;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

/** The retained-detail hint depends on metadata, not the amount of money in a group. */
public class LedgerProjectionMetadataTest {
    private static boolean detailed(Collection<Meaning.Group> groups) {
        return groups != null && FlowFilters.any(groups, Ledger::hasFinancialDetail);
    }

    @Test public void everyTableFlagAndCoverageKeepsItsExistingEligibility() {
        var tables = new java.util.ArrayList<Meaning.Table>(Arrays.asList(Meaning.Table.values()));
        tables.add(null);
        var coverage = Arrays.asList(Meaning.Coverage.COMPLETE, Meaning.Coverage.INCOMPLETE, null);
        for (var table : tables) for (var known : coverage) for (int flags = 0; flags < 8; flags++) {
            boolean review = (flags & 1) != 0, neutral = (flags & 2) != 0, corrected = (flags & 4) != 0;
            var group = group(table, known, review, neutral, corrected);
            boolean expected = !review && !neutral && !corrected
                    && (table == Meaning.Table.GAINS || table == Meaning.Table.COSTS_SUPPLIES
                        || table == Meaning.Table.COSTS_LOSS
                        || table == Meaning.Table.MARKET && known == Meaning.Coverage.COMPLETE);
            assertEquals(table + "/" + known + "/" + flags, expected, detailed(List.of(group)));
        }
    }

    @Test public void mixedGroupsEmptyInputsAndExtremeAmountsRemainReadOnly() {
        assertFalse(detailed(null));
        assertFalse(detailed(List.of()));
        var pending = group(Meaning.Table.MARKET, Meaning.Coverage.INCOMPLETE, false, false, false);
        var counted = group(Meaning.Table.COSTS_LOSS, Meaning.Coverage.INCOMPLETE, false, false, false);
        counted.positive = Long.MAX_VALUE; counted.negative = Long.MAX_VALUE;
        var groups = List.of(pending, counted);
        var gson = new Gson(); String before = gson.toJson(groups);
        assertTrue(detailed(groups));
        assertTrue(detailed(List.of(counted, pending)));
        assertEquals(before, gson.toJson(groups));
    }

    private static Meaning.Group group(Meaning.Table table, Meaning.Coverage coverage,
            boolean review, boolean neutral, boolean corrected) {
        return new Meaning.Group("metadata-contract", 1, table, "Item", "", "", "", false,
                1, 1, coverage, 1, false, false, neutral, table == Meaning.Table.MARKET,
                review, corrected, "", "receipt", "flow", 0);
    }
}
