package com.gpmanager;

import java.io.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class OrnamentKitTsvTest
{
    @Test
    public void uniqueBothDirections() throws Exception
    {
        InputStream in = getClass().getResourceAsStream("/com/gpmanager/model/ornament_kits.tsv");
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        Set<String> keys = new HashSet<>();
        List<String[]> rows = new ArrayList<>();
        String line;
        while ((line = r.readLine()) != null)
        {
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] p = line.split("\t", -1);
            assertEquals(2, p.length);
            rows.add(p);
            assertTrue("duplicate key " + p[0], keys.add(p[0]));
        }
        assertEquals(344, rows.size());
        // both directions: for every key a:b there is b:a
        Set<String> keyset = new HashSet<>(keys);
        for (String k : keys)
        {
            String[] parts = k.split(":");
            assertEquals(2, parts.length);
            String rev = parts[1] + ":" + parts[0];
            assertTrue("missing reverse " + rev, keyset.contains(rev));
        }
    }

    @Test
    public void kitIdsStayOnTheVerifiedAllowlist() throws Exception
    {
        InputStream in = getClass().getResourceAsStream("/com/gpmanager/model/ornament_kits.tsv");
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        Set<Integer> kits = new HashSet<>();
        String line;
        while ((line = r.readLine()) != null)
        {
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] p = line.split("\t", -1);
            kits.add(Integer.parseInt(p[1]));
        }
        assertEquals(55, kits.size());
        int[] excluded = {
            23927, 23929, 23931, 23933, 23935, 23937, 23939, 23941,
            26807, 26809, 26811, 24729, 35027,
            12759, 12757, 12761, 12763, 12769, 12771, 12800, 21202, 12798, 12802, 12849,
            29625, 29628, 33012
        };
        for (int kit : excluded)
            assertFalse("excluded kit " + kit, kits.contains(kit));
    }

    @Test
    public void pairTableIsUniqueAndCoversEveryExcludedFamily() throws Exception
    {
        InputStream in = getClass().getResourceAsStream("/com/gpmanager/model/ornament_pairs.tsv");
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        Set<String> keys = new HashSet<>();
        Map<String, Integer> kits = new LinkedHashMap<>();
        int rows = 0;
        String line;
        while ((line = r.readLine()) != null)
        {
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] p = line.split("\t", -1);
            assertEquals(2, p.length);
            String[] parts = p[0].split(":");
            assertEquals(2, parts.length);
            assertNotEquals("self pair " + p[0], parts[0], parts[1]);
            assertTrue("duplicate pair " + p[0], keys.add(p[0]));
            assertTrue("negative id " + p[0], Integer.parseInt(parts[0]) > 0 && Integer.parseInt(parts[1]) > 0);
            kits.merge(p[1], 1, Integer::sum);
            rows++;
        }
        assertEquals(496, rows);
        assertEquals(496, FlowFilters.ORNAMENT_PAIRS.size());

        int crystal = 0, deadman = 0, eye = 0;
        for (var e : kits.entrySet())
        {
            int id = Integer.parseInt(e.getKey());
            if (id >= 23927 && id <= 23941 && (id & 1) == 1) crystal += e.getValue();
            if (id == 0) deadman += e.getValue();
            if (id == 26807 || id == 26809 || id == 26811) eye += e.getValue();
        }
        assertEquals(336, crystal);
        assertEquals(92, deadman);
        assertEquals(30, eye);
        assertEquals(Integer.valueOf(6), kits.get("24729"));
        assertEquals(Integer.valueOf(6), kits.get("35027"));
        assertEquals(26, rows - crystal - deadman - eye - 6 - 6);
    }

    @Test
    public void pairReversesMatchTheGamesRevertFlows() throws Exception
    {
        Set<Integer> crystals = new HashSet<>(Arrays.asList(23927, 23929, 23931, 23933, 23935, 23937, 23939, 23941));
        Set<Integer> dyes = new HashSet<>(Arrays.asList(26807, 26809, 26811));
        Set<Integer> deadmanDefaults = new HashSet<>(Arrays.asList(11802, 11235, 27690, 24424, 21791, 21793, 21795,
                12904, 12902, 25867, 23971, 23973, 23975, 23977, 23979, 23981));
        Set<Integer> deadmanTargets = new HashSet<>(Arrays.asList(29605, 29607, 29609, 29611, 29613, 29615, 29617,
                33021, 33023, 33025, 33027, 33029, 33031, 33033, 33035, 33036));
        for (var e : FlowFilters.ORNAMENT_PAIRS.entrySet())
        {
            String[] parts = e.getKey().split(":");
            String reverse = parts[1] + ":" + parts[0];
            int kit = Integer.parseInt(e.getValue());
            if (kit == 24729 || kit == 35027)
            {
                // Dark dye and the Fremennik kit are consumed and have no Revert option.
                assertNull("unverified reverse " + reverse, FlowFilters.ORNAMENT_PAIRS.get(reverse));
            }
            else if (crystals.contains(kit))
            {
                // Any other clan colour is a real source; its own kit is the reverse destination.
                String back = FlowFilters.ORNAMENT_PAIRS.get(reverse);
                assertNotNull("missing crystal reverse " + reverse, back);
                assertNotEquals("self kit reverse " + reverse, e.getValue(), back);
            }
            else if (kit == 0)
            {
                int source = Integer.parseInt(parts[0]);
                if (deadmanDefaults.contains(source) || deadmanTargets.contains(source))
                {
                    // Default Deadman sources have a real revert to themselves.
                    assertEquals("deadman reverse " + reverse, e.getValue(), FlowFilters.ORNAMENT_PAIRS.get(reverse));
                }
                else
                {
                    // Non-default Deadman sources revert to the Meilyr/default base, not back to the source.
                    assertNull("unverified deadman reverse " + reverse, FlowFilters.ORNAMENT_PAIRS.get(reverse));
                }
            }
            else
            {
                // LMS paints/mixes/upgrades and eye dyes all have a real revert.
                assertEquals("mixed reverse " + reverse, e.getValue(), FlowFilters.ORNAMENT_PAIRS.get(reverse));
            }
        }
    }

    @Test
    public void pairKitsAreNeverIncludedKits()
    {
        Set<String> included = new HashSet<>(FlowFilters.ORNAMENT_KITS.values());
        for (String kit : FlowFilters.ORNAMENT_PAIRS.values())
            assertFalse("pair kit also included: " + kit, included.contains(kit));
    }
}
