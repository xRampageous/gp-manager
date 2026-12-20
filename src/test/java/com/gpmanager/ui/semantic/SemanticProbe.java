package com.gpmanager;

import java.util.*;
import java.util.function.Predicate;

/** Test convenience: production captures now pass their session-id set explicitly. */
final class SemanticProbe {
    static View.Result capture(List<Transaction> transactions,List<Quotes.Line> rows,String id,Predicate<Flow> visible) {
        return View.capture(transactions,rows,Phrases.empty(id)?Set.of():Set.of(id),visible);
    }
    static View.Result capture(List<Transaction> transactions,List<Quotes.Line> rows,Set<String> ids,Predicate<Flow> visible) {
        return View.capture(transactions,rows,ids,visible);
    }
}
