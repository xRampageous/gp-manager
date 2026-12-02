package com.gpmanager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.runelite.api.ItemComposition;
import org.junit.Test;

import static org.junit.Assert.*;

/** Unsupported high-alch pairs stay Review; there is no separate alch valuation policy. */
public class HighAlchSipReviewTest {
    static final Map<Integer, String> NAMES = Map.of(2434, "Prayer potion(4)", 139,
            "Prayer potion(3)", 141, "Prayer potion(2)", 143, "Prayer potion(1)");

    static Valuation service(Map<Integer, Integer> values) {
        return ModelProbe.valuation(new GpManagerConfig() {}, id -> ReviewFixesTest.proxy(
                ItemComposition.class, Map.of("getName", NAMES.getOrDefault(id, "Item " + id),
                        "getHaPrice", values.getOrDefault(id, 0), "isTradeable", true)), id -> 1000);
    }

    static List<Flow> pair(long quantity, int loss, int rest, PriceSource source) {
        return List.of(new Flow(2434, "Prayer potion(4)", -quantity, loss,
                        SafeMath.multiply(-quantity, loss), source),
                new Flow(139, "Prayer potion(3)", quantity, rest,
                        SafeMath.multiply(quantity, rest), source));
    }

    @Test public void unsupportedAlchPairsStayReview() {
        assertNull(service(Map.of()).normalizeConsumedFlows(
                pair(1, 400, 300, PriceSource.HIGH_ALCHEMY), ActionKind.DRINK, 1000));
    }

    @Test public void reversedAlchPairStaysReview() {
        assertNull(service(Map.of()).normalizeConsumedFlows(
                pair(1, 300, 400, PriceSource.HIGH_ALCHEMY), ActionKind.DRINK, 1000));
    }

    @Test public void overflowingQuantitiesStayReview() {
        assertNull(service(Map.of()).normalizeConsumedFlows(
                pair(Long.MAX_VALUE, 400, 300, PriceSource.HIGH_ALCHEMY), ActionKind.DRINK, 1000));
    }

    @Test public void mixedSourcesStayReview() {
        var raw = new ArrayList<>(pair(1, 400, 300, PriceSource.HIGH_ALCHEMY));
        raw.set(1, new Flow(139, "Prayer potion(3)", 1, 300, 300, PriceSource.GRAND_EXCHANGE));
        assertNull(service(Map.of()).normalizeConsumedFlows(raw, ActionKind.DRINK, 1000));
    }
}
