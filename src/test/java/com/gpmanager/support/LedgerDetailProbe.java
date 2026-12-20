package com.gpmanager;

import java.util.ArrayList;
import java.util.List;

/** Test-only projection of the surviving Ledger detail builders; no production state. */
public final class LedgerDetailProbe {
    private LedgerDetailProbe() {
    }

    public static final class Resource {
        public int item; public String name, uses;
        public long quantity, value, knownSubtotal;
        public boolean partial;

        Resource(int item, String name, String uses, long quantity, long value, long known, boolean partial) {
            this.item = item; this.name = name; this.uses = uses; this.quantity = quantity;
            this.value = value; knownSubtotal = known; this.partial = partial;
        }
    }

    public static final class Card {
        public String transaction; public long at, value, knownSubtotal;
        public boolean partial; public String id; public List<Resource> resources;

        Card(String transaction, long at, long value, long known, boolean partial, String id,
                List<Resource> resources) {
            this.transaction = transaction; this.at = at; this.value = value; knownSubtotal = known;
            this.partial = partial; this.id = id; this.resources = resources;
        }

        public String summaryText() {
            var text = new StringBuilder();
            for (var resource : resources) Fmt.appendItem(text, resource.name, resource.quantity);
            return text.toString();
        }
    }

    public static List<Card> cards(View.Group group) {
        var result = new ArrayList<Card>();
        for (var card : Book.receiptCards(group)) result.add(card(card));
        return result;
    }

    public static Card card(Book.ReceiptCard card) {
        var resources = new ArrayList<Resource>();
        for (var total : card.orderedResources()) resources.add(resource(total));
        return new Card(card.head.transaction, card.at, card.value(), card.known(),
                card.partial, card.representative, resources);
    }

    public static List<Resource> itemTotals(View.Group group) {
        var result = new ArrayList<Resource>();
        for (var total : Book.itemTotals(group)) result.add(resource(total));
        return result;
    }

    private static Resource resource(Book.Sum total) {
        return new Resource(total.head.item, total.head.name, total.head.uses, total.quantity,
                total.value(), total.known(), total.partial);
    }
}
