package com.gpmanager;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class OrnamentKitFilterTest
{
    @Test
    public void bothDirectionsArePresent()
    {
        assertEquals(344, FlowFilters.ORNAMENT_KITS.size());
        for (String key : new String[] {"33441:33447", "33447:33441", "33443:33449", "33449:33443"})
        {
            assertTrue(key, FlowFilters.ORNAMENT_KITS.containsKey(key));
            assertEquals(key, "30793", FlowFilters.ORNAMENT_KITS.get(key));
        }
    }

    @Test
    public void oathplateSlayerPurifyingPairsNeutral()
    {
        for (int[] p : new int[][]{{33441, 33447}, {33447, 33441}, {33443, 33449}, {33449, 33443}})
        {
            List<Flow> flows = Arrays.asList(
                new Flow(p[0], "base", -1, 0, 0),
                new Flow(p[1], "purified", 1, 0, 0),
                new Flow(30793, "kit", -1, 0, 0));
            assertTrue(FlowFilters.withoutSwaps(flows).isEmpty());
        }
    }

    @Test
    public void pairTableCoversEveryExcludedFamily()
    {
        assertEquals(496, FlowFilters.ORNAMENT_PAIRS.size());
        for (String key : FlowFilters.ORNAMENT_PAIRS.keySet())
            assertFalse("pair already handled as an included kit: " + key,
                    FlowFilters.ORNAMENT_KITS.containsKey(key));
    }

    @Test
    public void echoAhrimApplyDetachesAllFlows()
    {
        List<Flow> flows = Arrays.asList(
            new Flow(4712, "base", -1, 0, 0),
            new Flow(30447, "orn", 1, 0, 0),
            new Flow(30451, "kit", -1, 0, 0));
        assertTrue(FlowFilters.withoutSwaps(flows).isEmpty());
    }

    @Test
    public void echoAhrimReverseAlsoNeutral()
    {
        List<Flow> flows = Arrays.asList(
            new Flow(30447, "orn", -1, 0, 0),
            new Flow(4712, "base", 1, 0, 0),
            new Flow(30451, "kit", 1, 0, 0));
        assertTrue(FlowFilters.withoutSwaps(flows).isEmpty());
    }

    @Test
    public void trailblazerGracefulNeutral()
    {
        List<Flow> flows = Arrays.asList(
            new Flow(11850, "hood", -1, 0, 0),
            new Flow(25069, "hood tb", 1, 0, 0),
            new Flow(25099, "kit", -1, 0, 0));
        assertTrue(FlowFilters.withoutSwaps(flows).isEmpty());
    }

    @Test
    public void fremennikGracefulAllPiecesKeepKit()
    {
        int[][] pieces = {
            {11850, 35039}, {11852, 35045}, {11854, 35048},
            {11856, 35051}, {11858, 35054}, {11860, 35042}
        };
        for (int[] p : pieces)
        {
            List<Flow> flows = Arrays.asList(
                new Flow(p[0], "base", -1, 0, 0),
                new Flow(p[1], "fremennik", 1, 0, 0),
                new Flow(35027, "kit", -1, 0, 0));
            List<Flow> out = FlowFilters.withoutSwaps(flows);
            assertEquals(1, out.size());
            assertEquals(35027, out.get(0).item);
        }
        assertNull(FlowFilters.ORNAMENT_PAIRS.get("35039:11850"));
    }

    @Test
    public void crystalCrownKeepsKit()
    {
        List<Flow> flows = Arrays.asList(
            new Flow(23913, "crystal", -1, 0, 0),
            new Flow(23911, "crystal2", 1, 0, 0),
            new Flow(23927, "kit", -1, 0, 0));
        List<Flow> out = FlowFilters.withoutSwaps(flows);
        assertEquals(1, out.size());
        assertEquals(23927, out.get(0).item);
    }

    @Test
    public void crystalRowsCarryTheDestinationKit()
    {
        // Iorwerth crown -> Ithell crown carries the Ithell kit, and the reverse carries Iorwerth's.
        List<Flow> toIthell = Arrays.asList(
            new Flow(23913, "iorwerth", -1, 0, 0),
            new Flow(23911, "ithell", 1, 0, 0),
            new Flow(23927, "kit", -1, 0, 0));
        List<Flow> ithell = FlowFilters.withoutSwaps(toIthell);
        assertEquals(1, ithell.size());
        assertEquals(23927, ithell.get(0).item);

        List<Flow> toIorwerth = Arrays.asList(
            new Flow(23911, "ithell", -1, 0, 0),
            new Flow(23913, "iorwerth", 1, 0, 0),
            new Flow(23929, "kit", -1, 0, 0));
        List<Flow> iorwerth = FlowFilters.withoutSwaps(toIorwerth);
        assertEquals(1, iorwerth.size());
        assertEquals(23929, iorwerth.get(0).item);
    }

    @Test
    public void crystalArmourInactiveStatesKeepKit()
    {
        for (int[] p : new int[][]{{27731, 27719}, {27719, 27731}, {23973, 27719}, {27719, 23973}})
        {
            List<Flow> flows = Arrays.asList(
                new Flow(p[0], "crystal", -1, 0, 0),
                new Flow(p[1], "crystal2", 1, 0, 0),
                new Flow(23927, "kit", -1, 0, 0));
            List<Flow> out = FlowFilters.withoutSwaps(flows);
            assertEquals(1, out.size());
            assertEquals(23927, out.get(0).item);
        }
    }

    @Test
    public void blowpipeChargedNeutral()
    {
        List<Flow> flows = Arrays.asList(
            new Flow(12924, "bp", -1, 0, 0),
            new Flow(28687, "bp orn", 1, 0, 0),
            new Flow(28690, "kit", -1, 0, 0));
        assertTrue(FlowFilters.withoutSwaps(flows).isEmpty());
    }

    @Test
    public void dragonPickaxeUpgradeKeepsKitCost()
    {
        List<Flow> flows = Arrays.asList(
            new Flow(11920, "dragon pickaxe", -1, 0, 0),
            new Flow(12797, "dragon pickaxe (upgraded)", 1, 0, 0),
            new Flow(12800, "kit", -1, 0, 0));
        List<Flow> out = FlowFilters.withoutSwaps(flows);
        assertEquals(1, out.size());
        assertEquals(12800, out.get(0).item);
        // The game reverts the pickaxe without returning the kit.
        assertTrue(FlowFilters.withoutSwaps(Arrays.asList(
            new Flow(12797, "upgraded", -1, 0, 0),
            new Flow(11920, "dragon pickaxe", 1, 0, 0))).isEmpty());
    }

    @Test
    public void lmsReversesAreNeutralAndKeepNoKit()
    {
        for (int[] p : new int[][]{{12766, 11235}, {12773, 4151}, {12806, 11924},
                {21198, 3053}, {24227, 24225}})
            assertTrue(FlowFilters.withoutSwaps(Arrays.asList(
                new Flow(p[0], "ornamented", -1, 0, 0),
                new Flow(p[1], "base", 1, 0, 0))).isEmpty());
    }

    @Test
    public void graniteClampKeepsClampCostOnBothMauls()
    {
        for (int[] p : new int[][]{{4153, 12848}, {24225, 24227}})
        {
            List<Flow> out = FlowFilters.withoutSwaps(Arrays.asList(
                new Flow(p[0], "maul", -1, 0, 0),
                new Flow(p[1], "clamped", 1, 0, 0),
                new Flow(12849, "clamp", -1, 0, 0)));
            assertEquals(1, out.size());
            assertEquals(12849, out.get(0).item);
        }
    }

    @Test
    public void abyssalDyeKeepsDyeCostAndFreeRevertIsNeutral()
    {
        List<Flow> applied = FlowFilters.withoutSwaps(Arrays.asList(
            new Flow(26850, "hat", -1, 0, 0),
            new Flow(26864, "hat green", 1, 0, 0),
            new Flow(26807, "green dye", -1, 0, 0)));
        assertEquals(1, applied.size());
        assertEquals(26807, applied.get(0).item);

        assertTrue(FlowFilters.withoutSwaps(Arrays.asList(
            new Flow(26864, "hat green", -1, 0, 0),
            new Flow(26850, "hat", 1, 0, 0))).isEmpty());
    }

    @Test
    public void darkDyeGracefulKeepsDyeCost()
    {
        List<Flow> out = FlowFilters.withoutSwaps(Arrays.asList(
            new Flow(11852, "top", -1, 0, 0),
            new Flow(24749, "hallowed top", 1, 0, 0),
            new Flow(24729, "dark dye", -1, 0, 0)));
        assertEquals(1, out.size());
        assertEquals(24729, out.get(0).item);
        assertNull(FlowFilters.ORNAMENT_PAIRS.get("24749:11852"));
    }

    @Test
    public void deadmanTogglesAreFreeNeutral()
    {
        int[][] pairs = {
            {11802, 29605}, {11235, 29611}, {27690, 29607}, {24424, 29609},
            {21791, 29617}, {21793, 29615}, {21795, 29613},
            {12904, 33036}, {12902, 33035}, {25867, 33021},
            {23971, 33031}, {23973, 33033}, {23975, 33023}, {23977, 33025},
            {23979, 33027}, {23981, 33029}
        };
        for (int[] p : pairs)
        {
            assertTrue(FlowFilters.withoutSwaps(Arrays.asList(
                new Flow(p[0], "normal", -1, 0, 0),
                new Flow(p[1], "deadman", 1, 0, 0))).isEmpty());
            assertTrue(FlowFilters.withoutSwaps(Arrays.asList(
                new Flow(p[1], "deadman", -1, 0, 0),
                new Flow(p[0], "normal", 1, 0, 0))).isEmpty());
        }
    }

    @Test
    public void deadmanNonDefaultSourcesAreFreeOnApply()
    {
        int[][] pairs = {
            {27777, 33031}, {27779, 33033}, {27769, 33023}, {27771, 33025},
            {27773, 33027}, {27775, 33029}, {12765, 29611}, {20368, 29605},
            {24236, 29617}, {24248, 29617}, {25896, 33021}
        };
        for (int[] p : pairs)
            assertTrue(FlowFilters.withoutSwaps(Arrays.asList(
                new Flow(p[0], "normal", -1, 0, 0),
                new Flow(p[1], "deadman", 1, 0, 0))).isEmpty());
    }

    @Test
    public void pairQuantityGuardStaysIntact()
    {
        List<Flow> flows = Arrays.asList(
            new Flow(11850, "hood", -2, 0, 0),
            new Flow(35039, "fremennik hood", 1, 0, 0),
            new Flow(35027, "kit", -1, 0, 0));
        assertEquals(3, FlowFilters.withoutSwaps(flows).size());
    }

    @Test
    public void excludedKitsAreNotOnAZeroValueList()
    {
        // Alch-blocked is not zero: RuneLite still reports 60% of the item value as getHaPrice(),
        // and the plugin zeroes an untradeable only when it is on these explicit lists.
        int[] kits = {
            23927, 23929, 23931, 23933, 23935, 23937, 23939, 23941,
            26807, 26809, 26811, 24729, 35027,
            12759, 12757, 12761, 12763, 12769, 12771, 12800, 21202, 12798, 12802, 12849
        };
        for (int kit : kits)
        {
            assertFalse("zero-valued kit " + kit, Valuation.WORTHLESS.contains(kit));
            assertFalse("non-GP kit " + kit, Valuation.NON_GP.contains(kit));
        }
    }

    @Test
    public void kitAloneBooks()
    {
        List<Flow> flows = Arrays.asList(
            new Flow(30451, "kit", -1, 0, 0));
        assertEquals(1, FlowFilters.withoutSwaps(flows).size());
    }

    @Test
    public void mixedBatchKeepsUnrelated()
    {
        List<Flow> flows = Arrays.asList(
            new Flow(4712, "base", -1, 0, 0),
            new Flow(30447, "orn", 1, 0, 0),
            new Flow(30451, "kit", -1, 0, 0),
            new Flow(9999, "unrelated", -5, 0, 0));
        List<Flow> out = FlowFilters.withoutSwaps(flows);
        assertEquals(1, out.size());
        assertEquals(9999, out.get(0).item);
    }

    @Test
    public void masoriOnlyTwoStates()
    {
        // Ava's assembler broken and normal
        for (int[] p : new int[][]{{22109,27374},{21914,27359}})
        {
            List<Flow> flows = Arrays.asList(
                new Flow(p[0], "base", -1, 0, 0),
                new Flow(p[1], "orn", 1, 0, 0),
                new Flow(27372, "kit", -1, 0, 0));
            assertTrue(FlowFilters.withoutSwaps(flows).isEmpty());
        }
    }

    @Test
    public void ancientBloodRestoredTorvaNeutral()
    {
        for (int[] p : new int[][]{{26382,28254},{26384,28256},{26386,28258}})
        {
            List<Flow> flows = Arrays.asList(
                new Flow(p[0], "torva", -1, 0, 0),
                new Flow(p[1], "sanguine", 1, 0, 0),
                new Flow(28336, "kit", -1, 0, 0));
            assertTrue(FlowFilters.withoutSwaps(flows).isEmpty());
        }
    }

    @Test
    public void ancientBloodDoesNotUseDamagedTorva()
    {
        assertNull(FlowFilters.ORNAMENT_KITS.get("26376:28254"));
        assertNull(FlowFilters.ORNAMENT_KITS.get("26378:28256"));
        assertNull(FlowFilters.ORNAMENT_KITS.get("26380:28258"));
    }

    @Test
    public void bountyHunterLockedTorsoNeutral()
    {
        List<Flow> flows = Arrays.asList(
            new Flow(24175, "fighter torso (l)", -1, 0, 0),
            new Flow(28069, "fighter torso (l)(or)", 1, 0, 0),
            new Flow(28017, "kit", -1, 0, 0));
        assertTrue(FlowFilters.withoutSwaps(flows).isEmpty());
    }
}
