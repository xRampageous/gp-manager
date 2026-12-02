package com.gpmanager;

import java.awt.Font;
import java.util.Collections;
import java.util.List;
import java.util.Collection;
import java.util.LinkedHashSet;
import lombok.AllArgsConstructor;
import static com.gpmanager.Semantics.*;
import static com.gpmanager.Semantics.Table.*;
import static com.gpmanager.Semantics.Coverage.*;
import static com.gpmanager.FlowFilters.*;
import net.runelite.client.ui.NavigationButton;

/** Test-only conveniences; production reads the same underlying objects directly. */
public final class FixtureReads {
    private FixtureReads() {}

    /** The retired Session.correctTransaction seam, for tests only. */
    public static boolean correct(Session session, String id, Correction decision, String reason) {
        if (session == null || id == null || id.isEmpty()) return false;
        var transaction = session.lookup(id);
        return transaction != null && session.correct(Collections.singletonList(transaction),
                decision == null ? Correction.AUTO : decision, reason);
    }

    /** Engine convenience for the same test seam. */
    public static boolean correct(Engine engine, String id, Correction decision, String reason) {
        return engine != null && correct(engine.session(), id, decision, reason);
    }

    public static Snapshot empty() {
        return new Snapshot(Collections.emptyMap());
    }

    /** Legacy per-receipt scalar for tax fixtures; production uses Session.netAfter. */
    public static long netUnder(Transaction transaction, Correction hypothetical) {
        switch (hypothetical == null ? Correction.AUTO : hypothetical) {
            case REVENUE:
                return transaction.gross();
            case COST:
                return SafeMath.subtract(0, transaction.gross());
            case TRANSFER:
            case IGNORE:
                return 0;
            default:
                return transaction.counted ? SafeMath.subtract(transaction.revenue, transaction.costs) : 0;
        }
    }

    public static boolean lightsFire(String option, String target) {
        return ActionSignals.usesOn(option, target, "fuel", "fire");
    }

    public static boolean offersBones(String option, String target) {
        return ActionSignals.usesOn(option, target, "altar", "bones");
    }

    public static Session currentSession(SavedState state) {
        return state.customSession != null ? state.customSession : state.generalSession;
    }

    public static DeathReclaimStatus deathStatus(Engine engine) {
        synchronized (engine) {
            return new DeathReclaimStatus(engine.death.isAwaiting(), engine.death.armed(),
                    engine.death.outstanding(), engine.death.age);
        }
    }

    public static int compactOlderThan(Engine engine, int days, long now) {
        synchronized (engine) { return engine.archive.compactOlderThan(days, now); }
    }

    public static boolean automaticMarketQuotesAvailable(Engine engine) {
        if (!(engine.valuation instanceof Valuation)) return true;
        var valuation = (Valuation) engine.valuation;
        return valuation.getEconomyState() == Valuation.Economy.NORMAL || valuation.hardcore();
    }

    public static boolean has(Inbox inbox, int kind, int item) {
        return inbox.peek(kind, entry -> entry.item == item) != null;
    }

    public static boolean isBound() { return JsonCodec.gson != null; }

    public static List<KeyChestCatalogue.Entry> entries() {
        return Collections.unmodifiableList(KeyChestCatalogue.ENTRIES);
    }

    public static KeyValue clear(KeyValue table) {
        table.body.removeAll();
        table.revalidate();
        table.repaint();
        return table;
    }

    public static NavigationButton button(NavButton navigation) {
        synchronized (navigation) { return navigation.button; }
    }

    public static Font body(HudOverlay overlay) { overlay.fonts(); return overlay.body; }
    public static Font bold(HudOverlay overlay) { overlay.fonts(); return overlay.bold; }

    public static long[] money(RaidHistory history, String id) {
        return history.totals.getOrDefault(id, new long[2]);
    }
    /**
     * Reconciled financial counts over one group set. `entries` counts financial groups across
     * Gains + Costs + Market (review-required and Audit rows excluded); `receipts` counts the
     * unique counted canonical receipt identities those entries represent (neutral transfers,
     * pending/unrealised Market and Review-only receipts are excluded).
     */
    @AllArgsConstructor
    public static class Summary extends ValueTotal {
        /** Sum of financial Gain groups (review-required rows excluded). */
        long income;

        /** Sum of financial cost groups, negative (review-required rows excluded). */
        long cost;

        /** Sum of realised Market results (review-required and unrealised rows excluded). */
        long market;

        int entries, receipts;

        /** True when every counted financial group had complete value coverage. */
        boolean coverageComplete;

        /** Canonical Net this summary accounts for when coverage is complete. */
        long net() {
            return value();
        }
    }

    /** Verification-only reconciled counts over the real captured groups. */
    public static Summary summarize(Collection<Group> groups) {
        var income = new ValueTotal(); var cost = new ValueTotal();
        var marketTotal = new ValueTotal(); int entries = 0;
        boolean complete = true; var records = new LinkedHashSet<String>();
        if (groups == null) return new Summary(0, 0, 0, 0, 0, true);
        for (Group group : groups) {
            if (group.review || group.neutral || group.table == AUDIT) continue;
            if (group.table == Semantics.Table.MARKET) {
                if (group.coverage != COMPLETE) {
                    // Pending/unrealised Market is context, not a counted financial entry.
                    complete = false; continue;
                }
                marketTotal.add(group);
            } else if (group.table == GAINS)
                income.add(group);
            else if (group.table == COSTS_SUPPLIES || group.table == COSTS_LOSS)
                cost.add(group);
            else
                continue;
            if (group.coverage == INCOMPLETE) complete = false;
            if (!group.corrected) {
                entries++; records.addAll(group.ids);
            }
        }
        var summary = new Summary(income.value(), cost.value(), marketTotal.value(), entries, records.size(), complete);
        summary.add(income); summary.add(cost); summary.add(marketTotal);
        return summary;
    }

    /** Verification-only reconciliation over the real captured production groups. */
    public static class LedgerView extends LedgerData {
        Summary total;
        boolean balanced;

        LedgerView(LedgerData data, Summary total) {
            super(data.entry, data.scopeName, data.readonly, data.compacted, data.detailed,
                    data.net, data.at, data.income, data.cost, data.market, data.review,
                    data.corrected, data.detail, data.marketRows, data.costCounts, data.pendingItems);
            this.total = total; balanced = total.coverageComplete && total.net() == data.net;
        }
    }

    /** Keep historical reconciliation assertions without calculating unused totals in the plugin. */
    public static LedgerView ledger(Engine engine, long now, LedgerData.Entry entry) {
        synchronized (engine) {
            var data = LedgerData.capture(engine, now, entry); var query = data.entry;
            var sessions = LedgerData.sessionsFor(engine, query, now);
            var saved = query.scope == LedgerData.Scope.HISTORY ? engine.savedSession(query.session) : null;
            var summary = saved == null ? engine.summary() : saved.view(); var scope = summary.scope(sessions);
            var transactions = scope.transactions; var result = scope.groups;
            if (query.scope == LedgerData.Scope.CURRENT_GRIND && query.table != null
                    && query.table != KILL && query.table != DEATH && engine.session() != null) {
                var active = engine.session();
                if (active.sessionStartAt != null) {
                    transactions = active.since(active.sessionStartAt);
                    var markets = MarketRows.window(active, summary.market, transactions);
                    result = Semantics.capture(transactions, markets, scope.ids, null);
                }
            }
            if (query.table == KILL) result = LedgerData.kills(transactions);
            return new LedgerView(data, summarize(matching(result.groups, group -> group.matchesText(query.search))));
        }
    }

    /** Unique retained receipt identities behind the actual table rows. */
    public static int receiptCount(Collection<Semantics.Group> groups) {
        var ids = new LinkedHashSet<String>();
        for (var group : groups) ids.addAll(group.ids);
        return ids.size();
    }
}
