package com.gpmanager;

import com.google.gson.Gson;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

/** The retained-detail hint depends on metadata, not the amount of money in a group. */
public class LedgerProjectionMetadataTest {
    private static boolean detailed(Collection<Semantics.Group> groups) {
        return groups != null && FlowFilters.any(groups, LedgerData::hasFinancialDetail);
    }

    @Test public void everyTableFlagAndCoverageKeepsItsExistingEligibility() {
        var tables = new java.util.ArrayList<Semantics.Table>(Arrays.asList(Semantics.Table.values()));
        tables.add(null);
        var coverage = Arrays.asList(Semantics.Coverage.COMPLETE, Semantics.Coverage.INCOMPLETE, null);
        for (var table : tables) for (var known : coverage) for (int flags = 0; flags < 8; flags++) {
            boolean review = (flags & 1) != 0, neutral = (flags & 2) != 0, corrected = (flags & 4) != 0;
            var group = group(table, known, review, neutral, corrected);
            boolean expected = !review && !neutral && !corrected
                    && (table == Semantics.Table.GAINS || table == Semantics.Table.COSTS_SUPPLIES
                        || table == Semantics.Table.COSTS_LOSS
                        || table == Semantics.Table.MARKET && known == Semantics.Coverage.COMPLETE);
            assertEquals(table + "/" + known + "/" + flags, expected, detailed(List.of(group)));
        }
    }

    @Test public void mixedGroupsEmptyInputsAndExtremeAmountsRemainReadOnly() {
        assertFalse(detailed(null));
        assertFalse(detailed(List.of()));
        var pending = group(Semantics.Table.MARKET, Semantics.Coverage.INCOMPLETE, false, false, false);
        var counted = group(Semantics.Table.COSTS_LOSS, Semantics.Coverage.INCOMPLETE, false, false, false);
        counted.positive = Long.MAX_VALUE; counted.negative = Long.MAX_VALUE;
        var groups = List.of(pending, counted);
        var gson = new Gson(); String before = gson.toJson(groups);
        assertTrue(detailed(groups));
        assertTrue(detailed(List.of(counted, pending)));
        assertEquals(before, gson.toJson(groups));
    }

    private static Semantics.Group group(Semantics.Table table, Semantics.Coverage coverage,
            boolean review, boolean neutral, boolean corrected) {
        return new Semantics.Group("metadata-contract", 1, table, "Item", "", "", "", false,
                1, 1, coverage, 1, false, false, neutral, table == Semantics.Table.MARKET,
                review, corrected, "", "receipt", "flow", 0);
    }
}
