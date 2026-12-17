package com.gpmanager;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class TransactionClassifierTest
{
    private static final int COINS = 995;
    private static final int SCALES = 12934;
    private final TransactionClassifier classifier = new TransactionClassifier();

    @Test
    public void transferContextAlwaysWins()
    {
        assertEquals(
            Kind.TRANSFER,
            classifier.classify(
                Context.TRANSFER,
                Collections.singletonList(new Flow(1, "Item", 1, 100, 100))));
    }

    @Test
    public void genericMixedFlowsBecomeUncertain()
    {
        assertEquals(
            Kind.UNCERTAIN,
            classifier.classify(
                Context.GENERIC,
                Arrays.asList(
                    new Flow(COINS, "Input", -1, 100, -100),
                    new Flow(SCALES, "Output", 1, 150, 150))));
    }

    @Test
    public void lootContextLabelsPositiveFlowAsLoot()
    {
        assertEquals(
            Kind.LOOT,
            classifier.classify(
                Context.LOOT,
                Collections.singletonList(new Flow(1, "Drop", 1, 100, 100))));
    }

    @Test
    public void productionContextLabelsMixedFlowsAsProcessing()
    {
        assertEquals(
            Kind.PROCESSING,
            classifier.classify(
                Context.PRODUCTION,
                Arrays.asList(
                    new Flow(1, "Input", -1, 100, -100),
                    new Flow(2, "Output", 1, 150, 150))));
    }

    @Test
    public void playerLootContextLabelsPositiveFlowAsPkLoot()
    {
        assertEquals(
            Kind.PK_LOOT,
            classifier.classify(
                Context.PK_LOOT,
                Collections.singletonList(new Flow(1, "Drop", 1, 100, 100))));
    }

    @Test
    public void unpricedQuantityStillHasItsRealDirection()
    {
        Flow gain = new Flow(SCALES, "Unknown gain", 2, 0, 0, Quote.UNPRICED);
        Flow cost = new Flow(COINS, "Unknown cost", -1, 0, 0, Quote.UNPRICED);

        assertEquals(Kind.GAIN,
            classifier.classify(Context.GENERIC, Collections.singletonList(gain)));
        assertEquals(Kind.CONSUMPTION,
            classifier.classify(Context.GENERIC, Collections.singletonList(cost)));
        assertEquals(Kind.UNCERTAIN,
            classifier.classify(Context.GENERIC, Arrays.asList(gain, cost)));
    }

}
