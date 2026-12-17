package com.gpmanager;

import java.util.*;
import java.util.function.Predicate;

/** Test convenience: production captures now pass their session-id set explicitly. */
final class SemanticProbe {
    static Meaning.Result capture(List<Transaction> transactions,List<MarketRows.Row> rows,String id,Predicate<Flow> visible) {
        return Meaning.capture(transactions,rows,Phrases.empty(id)?Set.of():Set.of(id),visible);
    }
    static Meaning.Result capture(List<Transaction> transactions,List<MarketRows.Row> rows,Set<String> ids,Predicate<Flow> visible) {
        return Meaning.capture(transactions,rows,ids,visible);
    }
}
