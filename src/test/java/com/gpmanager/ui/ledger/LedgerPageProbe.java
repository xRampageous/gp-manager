package com.gpmanager;

import com.gpmanager.Semantics.Receipt;
import java.awt.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.swing.*;
import javax.swing.JPopupMenu;

/** Test-side access to LedgerPage state; moved out of production to keep the plugin small. */
public final class LedgerPageProbe
{

    /** The page's current read model. */
    public static LedgerData data(LedgerPage page)
    {
        return page.data;
    }
    private LedgerPageProbe()
    {
    }

    /** OVERVIEW, RECEIPTS (a group's list) or EXACT (a receipt selected under it). */
    public static String drill(LedgerPage p)
    {
        return p.data == null || p.data.detail == null || p.detail.getComponentCount() == 0 ? "OVERVIEW"
            : p.data.detail.exact != null ? "EXACT" : "RECEIPTS";
    }

    /** The selected receipt's Correct ▾ menu labels, in order. */
    public static List<String> correctMenu(LedgerPage p)
    {
        List<String> labels = new ArrayList<>();
        if (p.data != null && p.data.detail != null && p.data.detail.exact != null)
        {
            for (Component item : p.correctMenu(p.data.detail.exact).getComponents())
            {
                labels.add(((JMenuItem) item).getText());
            }
        }
        return labels;
    }

    /** Runs one entry of the selected receipt's Correct ▾ menu. */
    public static void chooseCorrection(LedgerPage p, String label)
    {
        for (Component item : p.correctMenu(p.data.detail.exact).getComponents())
        {
            if (((JMenuItem) item).getText().equals(label))
            {
                ((JMenuItem) item).doClick();
            }
        }
    }

    /**
     * The one effective Net contribution of a booked settlement, as the old proof worded it;
     * {@code corrected} is the receipt's own correction state, as the Ledger passes it.
     */
    public static String netContributionText(MarketRows.Row market, boolean corrected)
    {
        if (!market.resultKnown)
        {
            return "0 · not counted";
        }
        if (corrected)
        {
            return Fmt.exactSigned(market.realizedResultGp) + " gp · corrected";
        }
        if (market.costOnly)
        {
            return Fmt.exactSigned(market.realizedResultGp) + " gp · GE tax";
        }
        boolean knownResult = market.coverage != MarketRows.Coverage.FULLY_UNKNOWN
            || market.manualResult;
        return knownResult && market.settledQty > 0L
            ? Fmt.exactSigned(market.realizedResultGp) + " gp · Result"
            : "0 · not counted";
    }

    /** The production row title probe, kept test-side after the one-use helper was inlined. */
    public static String receiptTitle(Receipt receipt)
    {
        var market = receipt.market;
        return MarketText.realized(receipt) && market.settledQty > 1
            ? receipt.name + "  " + Fmt.times(market.settledQty) : receipt.name;
    }

    /** The production receipt cash probe, kept test-side after the one-use helper was inlined. */
    public static long receiptPrimary(Receipt receipt)
    {
        var market = receipt.market;
        return !MarketText.realized(receipt) ? 0 : MarketText.settlementCash(market, market.side == GeOffer.Side.SELL);
    }

    /** One rendered Market receipt row as "title|sub|value". */
    public static String marketReceiptRowText(Receipt receipt, long capturedAt)
    {
        boolean realized = MarketText.realized(receipt);
        return receiptTitle(receipt) + "|" + MarketText.receiptSub(receipt, capturedAt) + "|"
            + (realized ? Fmt.exactSigned(receiptPrimary(receipt)) + " gp"
                : MarketText.stateWord(receipt.market));
    }


    public static List<String> overviewRows(LedgerPage p, LedgerPageProbe.FinancialTable table)
    {
        return p.data == null || p.data.detail != null ? Collections.emptyList() : TableRows.names(axd(p, table));
    }

    public static String overviewPageLabel(LedgerPage p, LedgerPageProbe.FinancialTable table)
    {
        return p.data == null || p.data.detail != null ? "" : TableRows.pageText(axd(p, table));
    }

    public static void toggleTable(LedgerPage p, LedgerPageProbe.FinancialTable table)
    {
        axd(p, table).setFolded(!axd(p, table).isFolded());
    }

    public static void toggleCorrected(LedgerPage p)
    {
        p.corrections = !p.corrections;
        if (p.data != null)
        {
            p.apply(p.data);
        }
    }

    public static void clickReceipt(LedgerPage p, String transactionId)
    {
        if (p.data == null || p.data.detail == null)
        {
            return;
        }
        if (p.data.detail.group.market)
        {
            for (Receipt receipt : p.data.detail.entries)
            {
                if (receipt.transaction.equals(transactionId))
                {
                    p.clickReceipt(receipt.transaction, receipt.id);
                    return;
                }
            }
            return;
        }
        for (LedgerDetailProbe.Card card : LedgerDetailProbe.cards(p.data.detail.group))
        {
            if (card.transaction.equals(transactionId))
            {
                p.clickReceipt(card.transaction, card.id);
                return;
            }
        }
    }

    public static List<String> receiptCardTransactionIds(LedgerPage p)
    {
        List<String> ids = new ArrayList<>();
        if (!"OVERVIEW".equals(drill(p)))
        {
            if (p.data.detail.group.market)
            {
                for (Receipt receipt : p.data.detail.entries)
                {
                    if (!ids.contains(receipt.transaction))
                    {
                        ids.add(receipt.transaction);
                    }
                }
            }
            else
            {
                for (LedgerDetailProbe.Card card : LedgerDetailProbe.cards(p.data.detail.group))
                {
                    ids.add(card.transaction);
                }
            }
        }
        return ids;
    }

    public static List<String> detailReceiptRowTexts(LedgerPage p)
    {
        List<String> texts = new ArrayList<>();
        if ("OVERVIEW".equals(drill(p)))
        {
            return texts;
        }
        Semantics.Group group = p.data.detail.group;
        if (group.market)
        {
            for (Receipt receipt : p.data.detail.entries)
            {
                texts.add(marketReceiptRowText(receipt, p.data.at));
            }
            return texts;
        }
        for (LedgerDetailProbe.Card card : LedgerDetailProbe.cards(group))
        {
            texts.add(group.name + "|" + card.summaryText() + "|"
                + (card.incomplete ? "—" : Fmt.exactSigned(card.value) + " gp"));
        }
        return texts;
    }

    /** The detail's one Back: straight to the Ledger overview. */
    public static void back(LedgerPage p)
    {
        p.actions.select(null, null, null);
    }

    public static void preview(LedgerPage p, LedgerData.CorrectionPreview preview, Correction correction)
    {
        p.preview = preview;
        p.pendingCorrection = correction;
        p.transaction = p.data == null || p.data.detail == null || p.data.detail.exact == null ? null
            : p.data.detail.exact.transaction;
    }

    public static void select(LedgerPage p, String transactionId)
    {
        p.actions.select(transactionId == null || transactionId.isEmpty() ? null : transactionId, null, null);
    }

    public static String marketRowSemantics(LedgerPage p, String groupId)
    {
        for (Semantics.Group group : p.data == null ? Collections.<Semantics.Group>emptyList()
            : p.data.market.groups)
        {
            if (group.id.equals(groupId))
            {
                return Fmt.signed(MarketText.marketPrimary(p.data, group)) + "|" + MarketText.marketLead(p.data, group);
            }
        }
        return "";
    }

    public static JPopupMenu reviewMenu(LedgerPage p, ReviewRow row)
    {
        JPopupMenu menu = new JPopupMenu();
        for (Decision decision : Decision.values())
        {
            if (row.decisions.contains(decision))
            {
                menu.add(Kit.item(LedgerPage.reviewLabel(decision), () -> p.actions.decide(row.transaction, decision)));
            }
        }
        return menu;
    }

    public static List<String> detailTexts(LedgerPage p)
    {
        List<String> texts = new ArrayList<>();
        walk(p.detail, texts, false);
        return texts;
    }

    public static List<String> detailTooltips(LedgerPage p)
    {
        List<String> tips = new ArrayList<>();
        walk(p.detail, tips, true);
        return tips;
    }
    public enum FinancialTable { GAINS, COSTS, MARKET }
    private static Table axd(LedgerPage p, FinancialTable table) {
        return table == FinancialTable.GAINS ? p.income : table == FinancialTable.MARKET ? p.market : p.cost;
    }

    static void walk(Component component, List<String> out, boolean tips) {
        String text = tips ? component instanceof JComponent ? ((JComponent) component).getToolTipText() : null
            : component instanceof JLabel ? ((JLabel) component).getText() : null;
        if (text != null && !text.isEmpty()) {
            out.add(text);
        }
        if (component instanceof Container) {
            for (Component child : ((Container) component).getComponents()) {
                walk(child, out, tips);
            }
        }
    }
}
