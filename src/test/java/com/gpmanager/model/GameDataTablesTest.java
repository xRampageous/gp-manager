package com.gpmanager;

import static org.junit.Assert.assertArrayEquals;

import net.runelite.api.Skill;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * The game-knowledge tables, written out here with RuneLite's named constants, must match what
 * the plugin loads. Every id and region is swept, so a dropped, added or mistyped row fails.
 */
public class GameDataTablesTest
{
    private static final int MAX_ID = 65_536;

    @Test
    public void sailingCannonballsKeepEveryOriginalGamevalId()
    {
        Set<Integer> expected = Set.of(ItemID.BRONZE_CANNONBALL, ItemID.IRON_CANNONBALL,
            ItemID.MITHRIL_CANNONBALL, ItemID.ADAMANT_CANNONBALL, ItemID.RUNE_CANNONBALL,
            ItemID.DRAGON_CANNONBALL, ItemID.BRONZE_CHAINSHOT_CANNONBALL, ItemID.IRON_CHAINSHOT_CANNONBALL,
            ItemID.STEEL_CHAINSHOT_CANNONBALL, ItemID.MITHRIL_CHAINSHOT_CANNONBALL,
            ItemID.ADAMANT_CHAINSHOT_CANNONBALL, ItemID.RUNE_CHAINSHOT_CANNONBALL,
            ItemID.DRAGON_CHAINSHOT_CANNONBALL, ItemID.BRONZE_INCENDIARY_CANNONBALL,
            ItemID.IRON_INCENDIARY_CANNONBALL, ItemID.STEEL_INCENDIARY_CANNONBALL,
            ItemID.MITHRIL_INCENDIARY_CANNONBALL, ItemID.ADAMANT_INCENDIARY_CANNONBALL,
            ItemID.RUNE_INCENDIARY_CANNONBALL, ItemID.DRAGON_INCENDIARY_CANNONBALL);
        assertEquals(expected, GameData.byId("sail_cannonballs").keySet());
        for (int id : expected) assertTrue(Engine.cannonball(id));
        assertTrue(Engine.cannonball(ItemID.MCANNONBALL));
        assertTrue(Engine.cannonball(ItemID.GRANITE_CANNONBALL));
        assertFalse(Engine.cannonball(ItemID.ASCENSION_BOLTS));
    }

    @Test
    public void sailingBlowpipeStatesPairChargedToEmptyInOrder() throws ReflectiveOperationException
    {
        int[][] expected = {
            {ItemID.CAMPHOR_BLOWPIPE, ItemID.CAMPHOR_BLOWPIPE_EMPTY},
            {ItemID.IRONWOOD_BLOWPIPE, ItemID.IRONWOOD_BLOWPIPE_EMPTY},
            {ItemID.ROSEWOOD_BLOWPIPE, ItemID.ROSEWOOD_BLOWPIPE_EMPTY}};
        List<String[]> rows = GameData.rows("item_states");
        int previous = -1;
        for (int[] pair : expected)
        {
            int found = -1;
            for (int i = 0; i < rows.size(); i++)
            {
                String[] row = rows.get(i);
                if (row.length == 3 && Integer.parseInt(row[0]) == pair[0])
                {
                    found = i;
                    assertEquals(pair[0] + " -> " + pair[1], pair[1], Integer.parseInt(row[1]));
                    String[] names = row[2].split("=");
                    assertEquals(2, names.length);
                    assertEquals(pair[0], ItemID.class.getField(names[0]).getInt(null));
                    assertEquals(pair[1], ItemID.class.getField(names[1]).getInt(null));
                }
            }
            assertTrue("sailing blowpipe row for " + pair[0], found > previous);
            previous = found;
        }
    }

    @Test
    public void stuffedFishStatesPairStuffedToUnstuffedInOrder() throws ReflectiveOperationException
    {
        int[][] expected = {
            {ItemID.POH_TROPHYDROP_BASS_STUFFED, ItemID.POH_TROPHYDROP_BASS},
            {ItemID.POH_TROPHYDROP_SWORDFISH_STUFFED, ItemID.POH_TROPHYDROP_SWORDFISH},
            {ItemID.POH_TROPHYDROP_HARPOONFISH_STUFFED, ItemID.POH_TROPHYDROP_HARPOONFISH},
            {ItemID.POH_TROPHYDROP_SHARK_STUFFED, ItemID.POH_TROPHYDROP_SHARK},
            {ItemID.POH_TROPHYDROP_GIANT_KRILL_STUFFED, ItemID.POH_TROPHYDROP_GIANT_KRILL},
            {ItemID.POH_TROPHYDROP_HADDOCK_STUFFED, ItemID.POH_TROPHYDROP_HADDOCK},
            {ItemID.POH_TROPHYDROP_YELLOWFIN_STUFFED, ItemID.POH_TROPHYDROP_YELLOWFIN},
            {ItemID.POH_TROPHYDROP_HALIBUT_STUFFED, ItemID.POH_TROPHYDROP_HALIBUT},
            {ItemID.POH_TROPHYDROP_BLUEFIN_STUFFED, ItemID.POH_TROPHYDROP_BLUEFIN},
            {ItemID.POH_TROPHYDROP_MARLIN_STUFFED, ItemID.POH_TROPHYDROP_MARLIN}};
        List<String[]> rows = GameData.rows("item_states");
        int previous = -1;
        for (int[] pair : expected)
        {
            int found = -1;
            for (int i = 0; i < rows.size(); i++)
            {
                String[] row = rows.get(i);
                if (row.length == 3 && Integer.parseInt(row[0]) == pair[0])
                {
                    found = i;
                    assertEquals(pair[0] + " -> " + pair[1], pair[1], Integer.parseInt(row[1]));
                    String[] names = row[2].split("=");
                    assertEquals(2, names.length);
                    assertEquals(pair[0], ItemID.class.getField(names[0]).getInt(null));
                    assertEquals(pair[1], ItemID.class.getField(names[1]).getInt(null));
                }
            }
            assertTrue("stuffed fish row for " + pair[0], found > previous);
            previous = found;
        }
    }

    @Test
    public void stuffedCombatTrophyStatesPairStuffedToUnstuffedInOrder() throws ReflectiveOperationException
    {
        int[][] expected = {
            {ItemID.POH_TROPHYDROP_CRAWLINGHAND_STUFFED, ItemID.POH_TROPHYDROP_CRAWLINGHAND},
            {ItemID.POH_TROPHYDROP_COCKATRICE_STUFFED, ItemID.POH_TROPHYDROP_COCKATRICE},
            {ItemID.POH_TROPHYDROP_BASILISK_STUFFED, ItemID.POH_TROPHYDROP_BASILISK},
            {ItemID.POH_TROPHYDROP_KURASK_STUFFED, ItemID.POH_TROPHYDROP_KURASK},
            {ItemID.POH_TROPHYDROP_ABYSSALDEMON_STUFFED, ItemID.POH_TROPHYDROP_ABYSSALDEMON},
            {ItemID.POH_TROPHYDROP_KBD_STUFFED, ItemID.POH_TROPHYDROP_KBD},
            {ItemID.POH_TROPHYDROP_KALPHITEQUEEN_STUFFED, ItemID.POH_TROPHYDROP_KALPHITEQUEEN},
            {ItemID.POH_PITYDROP_KALPHITEQUEEN_STUFFED, ItemID.POH_PITYDROP_KALPHITEQUEEN},
            {ItemID.VORKATH_HEAD_STUFFED, ItemID.VORKATH_HEAD},
            {ItemID.POH_ALCHEMICAL_HYDRA_HEAD_STUFFED, ItemID.POH_ALCHEMICAL_HYDRA_HEAD}};
        List<String[]> rows = GameData.rows("item_states");
        int previous = -1;
        for (int[] pair : expected)
        {
            int found = -1;
            for (int i = 0; i < rows.size(); i++)
            {
                String[] row = rows.get(i);
                if (row.length == 3 && Integer.parseInt(row[0]) == pair[0])
                {
                    found = i;
                    assertEquals(pair[0] + " -> " + pair[1], pair[1], Integer.parseInt(row[1]));
                    String[] names = row[2].split("=");
                    assertEquals(2, names.length);
                    assertEquals(pair[0], ItemID.class.getField(names[0]).getInt(null));
                    assertEquals(pair[1], ItemID.class.getField(names[1]).getInt(null));
                }
            }
            assertTrue("stuffed combat trophy row for " + pair[0], found > previous);
            previous = found;
        }
    }

    static final Set<Integer> GE_TAX_EXEMPT = new HashSet<>(Arrays.asList(
        ItemID.OSRS_BOND, ItemID.BOUGHT_OSRS_BOND, ItemID.OSRS_BOND_UNTRADEABLE,
        ItemID.BRONZE_ARROW, ItemID.IRON_ARROW, ItemID.STEEL_ARROW, ItemID.BRONZE_DART, ItemID.IRON_DART,
        ItemID.STEEL_DART, ItemID.MINDRUNE,
        ItemID.BASS, ItemID.BREAD, ItemID.CAKE, ItemID.COOKED_CHICKEN, ItemID.COOKED_MEAT, ItemID.HERRING,
        ItemID.LOBSTER, ItemID.MACKEREL, ItemID.MEAT_PIE, ItemID.PIKE, ItemID.SALMON, ItemID.SHRIMP, ItemID.TUNA,
        ItemID._4DOSE1ENERGY, ItemID._3DOSE1ENERGY, ItemID._2DOSE1ENERGY, ItemID._1DOSE1ENERGY,
        ItemID.POH_TABLET_ARDOUGNETELEPORT, ItemID.POH_TABLET_CAMELOTTELEPORT, ItemID.POH_TABLET_FORTISTELEPORT,
        ItemID.POH_TABLET_FALADORTELEPORT, ItemID.POH_TABLET_KOURENDTELEPORT, ItemID.POH_TABLET_LUMBRIDGETELEPORT,
        ItemID.POH_TABLET_TELEPORTTOHOUSE, ItemID.POH_TABLET_VARROCKTELEPORT, ItemID.NECKLACE_OF_MINIGAMES_8,
        ItemID.RING_OF_DUELING_8,
        ItemID.CHISEL, ItemID.GARDENING_TROWEL, ItemID.GLASSBLOWINGPIPE, ItemID.HAMMER, ItemID.NEEDLE,
        ItemID.PESTLE_AND_MORTAR, ItemID.RAKE, ItemID.POH_SAW, ItemID.SECATEURS, ItemID.DIBBER, ItemID.SHEARS,
        ItemID.SPADE, ItemID.WATERING_CAN_0));

    static final Set<Integer> CURRENCY_PROXIES = new HashSet<>(Arrays.asList(
        ItemID.TZHAAR_TOKEN, ItemID.GAUNTLET_CRYSTAL_SHARD, ItemID.PRIF_CRYSTAL_SHARD_CRUSHED,
        ItemID.FOSSIL_MERMAID_TEAR, ItemID.STAR_DUST, ItemID.MGUILD_MINERALS, ItemID.MOTHERLODE_NUGGET,
        ItemID.ABYSSAL_PEARL, ItemID.HALLOWED_MARK_3, ItemID.BH_EMBLEM, ItemID.PRIF_CRYSTAL_SHARD,
        ItemID.MINNOW,
        // 2026-10-13 currency pass: spirit flakes read at the soaked-page exchange, Molch pearls
        // at the golden-tench one; Castle Wars tickets are guards. 2026-11-19: the five activity
        // currencies stayed guarded (currencies.tsv) but became stripped and unpriced.
        ItemID.SPIRIT_FLAKES, ItemID.AERIAL_FISHING_PEARL, ItemID.MOLCH_PEARL_2,
        ItemID.MOLCH_PEARL_3, ItemID.MOLCH_PEARL_4, ItemID.MOLCH_PEARL_5,
        ItemID.HALLOWED_MARK, ItemID.HALLOWED_MARK_2, ItemID.HALLOWED_MARK_4,
        ItemID.HALLOWED_MARK_5, ItemID.HALLOWED_MARK_25, ItemID.CASTLEWARS_TICKET,
        // 1.3.0: the degrading Amulet of the damned, imbued black masks and slayer helmets.
        ItemID.DAMNED_AMULET_DEGRADED, ItemID.SLAYER_HELM_I, ItemID.SW_SLAYER_HELM_I, ItemID.PVPA_SLAYER_HELM_I,
        // 1.3.4 review: the sailors' amulet's inert and charged states are the same worth, and the
        // 1:1 row pairs the inert-to-charged swap so only the charging runes book.
        ItemID.SAILORS_AMULET_EMPTY, ItemID.RING_OF_ENDURANCE,
        // 2026-10-14: the tool and staff upgrades pair their swaps (the infernal tools, echo boots
        // and slayer's staff (e)); a crystal tool's revert is the dismantle rule instead.
        ItemID.INFERNAL_AXE, ItemID.INFERNAL_PICKAXE, ItemID.INFERNAL_HARPOON,
        ItemID.ECHO_BOOTS, ItemID.SLAYER_STAFF_ENCHANTED,
        ItemID.OBLIGATOR, ItemID.ZORYAS_TOME));
    static {
        for (int id = 11774; id <= 11784; id++) CURRENCY_PROXIES.add(id);
        for (int id = 25266; id <= 25276; id++) CURRENCY_PROXIES.add(id);
        for (int id = 26771; id <= 26781; id++) CURRENCY_PROXIES.add(id);
        // 2026-10-12: imbued variants worth their plain item; their 1:1 rows also pair the swaps.
        for (int id : new int[] {12017, 12018, 25250, 25278, 26763, 26782,
            11770, 11771, 11772, 11773, 25258, 25260, 25262, 25264, 26767, 26768, 26769, 26770,
            13202, 12691, 12692, 25252, 25254, 25256, 26764, 26765, 26766,
            21752, 25193, 26685, 12785, 20786, 20787, 20788, 20789, 20790, 12788})
        {
            CURRENCY_PROXIES.add(id);
        }
    }

    static List<String> keyChests()
    {
        List<String> rows = new ArrayList<>(Arrays.asList(
            ItemID.CRYSTAL_KEY + "|Crystal chest|true",
            ItemID.PRIF_CRYSTAL_KEY + "|Elven Crystal Chest|false",
            ItemID.SLAYER_WILDERNESS_KEY + "|Larran's small chest|true",
            ItemID.SLAYER_WILDERNESS_KEY + "|Larran's big chest|true",
            ItemID.ZOGRE_COFFINKEY + "|Ogre coffin|true",
            ItemID.MUDDY_KEY + "|Muddy chest|true",
            ItemID.SINISTER_KEY + "|Sinister chest|true",
            ItemID.HOSDUN_GRUBBY_KEY + "|Grubby chest|true",
            ItemID.KONAR_KEY + "|Brimstone chest|false",
            ItemID.VARLAMORE_NICE_KEY + "|Moon chest|false"));
        String[] metals = {"Bronze", "Steel", "Black", "Silver", "Gold"};
        String[] colours = {"red", "brown", "crimson", "black", "purple"};
        int[][] keys = {
            {ItemID.SHADEKEY_BRONZE_BLOODRED, ItemID.SHADEKEY_BRONZE_BROWN, ItemID.SHADEKEY_BRONZE_CRIMSON,
                ItemID.SHADEKEY_BRONZE_BLACK, ItemID.SHADEKEY_BRONZE_PURPLE},
            {ItemID.SHADEKEY_STEEL_BLOODRED, ItemID.SHADEKEY_STEEL_BROWN, ItemID.SHADEKEY_STEEL_CRIMSON,
                ItemID.SHADEKEY_STEEL_BLACK, ItemID.SHADEKEY_STEEL_PURPLE},
            {ItemID.SHADEKEY_BLACK_BLOODRED, ItemID.SHADEKEY_BLACK_BROWN, ItemID.SHADEKEY_BLACK_CRIMSON,
                ItemID.SHADEKEY_BLACK_BLACK, ItemID.SHADEKEY_BLACK_PURPLE},
            {ItemID.SHADEKEY_SILVER_BLOODRED, ItemID.SHADEKEY_SILVER_BROWN, ItemID.SHADEKEY_SILVER_CRIMSON,
                ItemID.SHADEKEY_SILVER_BLACK, ItemID.SHADEKEY_SILVER_PURPLE},
            {ItemID.SHADEKEY_GOLD_BLOODRED, ItemID.SHADEKEY_GOLD_BROWN, ItemID.SHADEKEY_GOLD_CRIMSON,
                ItemID.SHADEKEY_GOLD_BLACK, ItemID.SHADEKEY_GOLD_PURPLE}};
        for (int metal = 0; metal < metals.length; metal++)
        {
            for (int colour = 0; colour < colours.length; colour++)
            {
                rows.add(keys[metal][colour] + "|" + metals[metal] + " Chest (" + colours[colour] + ")|false");
            }
        }
        return rows;
    }

    static Map<Integer, String> agilityCourses()
    {
        Map<Integer, String> map = new HashMap<>();
        map.put(9781, "Gnome Stronghold Course");
        map.put(6200, "Shayzien Basic Course");
        map.put(5944, "Shayzien Advanced Course");
        map.put(12338, "Draynor Rooftop");
        map.put(13105, "Al Kharid Rooftop");
        map.put(13356, "Agility Pyramid");
        map.put(12853, "Varrock Rooftop");
        map.put(10559, "Penguin Agility Course");
        map.put(10039, "Barbarian Outpost Course");
        map.put(13878, "Canifis Rooftop");
        map.put(11050, "Ape Atoll Course");
        map.put(12084, "Falador Rooftop");
        map.put(11837, "Wilderness Agility Course");
        map.put(14234, "Werewolf Agility Course");
        map.put(10806, "Seers' Village Rooftop");
        map.put(13358, "Pollnivneach Rooftop");
        map.put(10553, "Rellekka Rooftop");
        map.put(12895, "Prifddinas Course");
        map.put(10547, "Ardougne Rooftop");
        map.put(11157, "Brimhaven Agility Arena");
        return map;
    }

    static final Set<Integer> LMS_REGIONS = new HashSet<>(Arrays.asList(
        13658, 13659, 13660, 13661, 13662, 13663, 13664, 13665));
    static final Set<Integer> NEUTRAL_ZONE_REGIONS = new HashSet<>(Arrays.asList(7512, 7768));

    /** key|activity|interactable|expectedFee|note|ambiguousTarget, in lookup order. */
    static final List<String> RETRIEVAL_SERVICES = Arrays.asList(
        "zulrah|Zulrah|Priestess Zul-Gwenwynig|100000|Free below 50 kills and for Ultimate Ironmen|false",
        "vorkath|Vorkath|Torfinn|100000||false",
        "hydra|Alchemical Hydra|Orrvor quo Maten|100000||false",
        "grotesque_guardians|Grotesque Guardians|Magical chest|50000||false",
        "sepulchre|Hallowed Sepulchre|Mysterious Stranger|25000||false",
        "hespori|Hespori|Arno|25000||false",
        "nightmare|The Nightmare|Shura|60000||false",
        "phosani|Phosani's Nightmare|Sister Senga|60000||false",
        "mimic|The Mimic|Strange casket|90000||false",
        "robert_the_strong|Dragon Slayer II (Robert the Strong)|Item chest|100000||false",
        "vanstrom_klause|Sins of the Father (Vanstrom Klause)|Veliaf Hurtz|50000||false",
        "song_of_the_elves|Song of the Elves|Rebel Scout|80000||false",
        "jormungand|The Fremennik Exiles (The Jormungand)|Brundt the Chieftain|50000||false",
        "retrieval_chest|Raid / boss retrieval chest|Chest|" + BossRetrievalCatalogue.VARIABLE_FEE
            + "|Nex and Theatre of Blood 100,000; Tombs of Amascut up to 500,000 by raid level|true",
        "gravestone|Gravestone|Gravestone|-2"
            + "|Tiered per item, 500,000 cap; paid from Death's Coffer or bank when carried coins are absent|true",
        "deaths_office|Death's Office|Death|-2"
            + "|5% of items worth 100,000 or more (2.5% ironman)|true");

    static final List<String> REWARD_SOURCES = Arrays.asList(
        "chambers of xeric", "theatre of blood", "tombs of amascut", "fractured archive", "barrows", "gauntlet", "tempoross",
        "wintertodt", "fishing trawler", "drift net", "colosseum", "doom of mokhaiotl", "lunar chest",
        "loot chest", "wilderness loot", "clue", "casket", "reward", "bounty hunter", "crates", "bird house",
        "birdhouse", "herbiboar", "giants' foundry", "giants foundry");

    @Test
    public void chargeDartNamesKeepTheCanonicalItemIds()
    {
        assertEquals(Map.of("bronze dart", ItemID.BRONZE_DART, "iron dart", ItemID.IRON_DART,
            "steel dart", ItemID.STEEL_DART, "mithril dart", ItemID.MITHRIL_DART,
            "adamant dart", ItemID.ADAMANT_DART, "rune dart", ItemID.RUNE_DART,
            "amethyst dart", ItemID.AMETHYST_DART, "dragon dart", ItemID.DRAGON_DART), Charges.DARTS);
    }

    @Test
    public void geTaxExemptionsAreExactlyTheWikiList()
    {
        for (int id = -1; id < MAX_ID; id++)
        {
            assertEquals("item " + id, GE_TAX_EXEMPT.contains(id), GeTaxRule.EXEMPT_IDS.contains(id));
        }
    }

    @Test
    public void currencyProxiesAreExactlyTheCatalogue()
    {
        for (int id = -1; id < MAX_ID; id++)
        {
            assertEquals("item " + id, CURRENCY_PROXIES.contains(id), CurrencyProxyCatalogue.CURRENCIES.contains(id));
        }
    }

    @Test
    public void keyChestEntriesKeepTheirOrder()
    {
        List<String> loaded = new ArrayList<>();
        for (Chests.Entry entry : FixtureReads.entries())
        {
            loaded.add(entry.getKeyItemId() + "|" + entry.getChestName() + "|" + entry.isTradeable());
        }
        assertEquals(keyChests(), loaded);
    }

    @Test
    public void agilityCoursesCoverExactlyTheirRegions()
    {
        Map<Integer, String> expected = agilityCourses();
        for (int region = -1; region < MAX_ID; region++)
        {
            assertEquals("region " + region, expected.get(region), Courses.courseName(region));
        }
    }

    @Test
    public void minigameRegionsAreExactlyTheHints()
    {
        for (int region = -1; region < MAX_ID; region++)
        {
            assertEquals("lms " + region, LMS_REGIONS.contains(region), Minigames.lmsRegion(region));
            assertEquals("neutral " + region, NEUTRAL_ZONE_REGIONS.contains(region),
                Minigames.isNeutralZoneRegion(region));
        }
    }

    @Test
    public void retrievalServicesKeepEveryField()
    {
        for (String row : RETRIEVAL_SERVICES)
        {
            String[] f = row.split("\\|", -1);
            BossRetrievalCatalogue.Service service = BossRetrievalCatalogue.serviceFor("Claim", f[2]);
            assertNotNull(f[2], service);
            assertEquals(row, service.key + "|" + service.activity + "|" + service.interactable + "|"
                + service.fee + "|" + service.note + "|" + service.ambiguous);
        }
        assertTrue(BossRetrievalCatalogue.serviceFor("Claim", "Gravestone of Zezima") != null);
        assertEquals(null, BossRetrievalCatalogue.serviceFor("Claim", "Banker"));
    }

    @Test
    public void rewardSourcesMatchByName()
    {
        for (String name : REWARD_SOURCES)
        {
            assertTrue(name, RewardChestCatalogue.isRewardChest("The " + name.toUpperCase() + " pool"));
        }
        assertFalse(RewardChestCatalogue.isRewardChest("Goblin"));
        assertFalse(RewardChestCatalogue.isRewardChest("Abyssal demon"));
    }

    @Test
    public void orderedTablesKeepTheirOrder()
    {
        List<String> services = new ArrayList<>();
        for (String[] row : GameData.rows("retrieval_services"))
        {
            services.add(String.join("|", row));
        }
        assertEquals(RETRIEVAL_SERVICES, services);
        List<String> sources = new ArrayList<>();
        for (String[] row : GameData.rows("reward_chests"))
        {
            sources.add(row[0]);
        }
        assertEquals(REWARD_SOURCES, sources);
    }

    /** A named row must carry the id RuneLite gives that name, so a renumbered item is caught. */
    @Test
    public void itemNamesInTheTablesMatchRuneLiteIds() throws ReflectiveOperationException
    {
        int named = 0;
        for (String table : new String[]{"tax_exempt", "currencies", "alch_currencies", "key_chests",
            "dismantle", "minigame_items", "no_gp_items"})
        {
            for (String[] row : GameData.rows(table))
            {
                String constant = row[row.length - 1];
                if (constant.matches("[A-Z0-9_]+"))
                {
                    assertEquals(table + " " + constant, ItemID.class.getField(constant).getInt(null),
                        Integer.parseInt(row[0]));
                    named++;
                }
            }
        }
        // minigame_items 2026-11-07: Wintertodt 8, Zalcano 3, Mage Training Arena 16; pay-dirt
        // added. 2026-11-19: five activity currencies (10 rows) and the Camdozaal/daeyalt
        // intermediates (4 rows) added; alch_currencies lost the same ten currency rows and
        // currencies.tsv gained them back as unpriced guards.
        // 2026-12-10: Fremennik/Ghostly sail fabrics (35029/35031, +2) added to no_gp_items.
        assertEquals(50 + 23 + 9 + 35 + 8 + 1031 + 171 + 8 + 3 + 16 + 74 + 1 + 1 + 14 + 2, named);
    }

    /** Every msg key the plugin uses has its text, and text.tsv holds nothing the code no longer uses. */
    @Test
    public void everyTextKeyIsUsedAndPresent() throws java.io.IOException
    {
        Set<String> used = new java.util.TreeSet<>();
        Set<String> prefixes = new java.util.TreeSet<>();
        java.util.regex.Pattern literal = java.util.regex.Pattern.compile("\\b(?:msg|transfer)\\(\\s*\"([^\"]+)\"\\s*[,)]");
        java.util.regex.Pattern prefix = java.util.regex.Pattern.compile("\\bmsg\\(\\s*\"([\\w-]+\\.)\"\\s*\\+");
        try (java.util.stream.Stream<java.nio.file.Path> files = java.nio.file.Files.walk(
            java.nio.file.Paths.get("src/main/java")))
        {
            for (java.nio.file.Path file : (Iterable<java.nio.file.Path>) files.filter(
                path -> path.toString().endsWith(".java"))::iterator)
            {
                String code = new String(java.nio.file.Files.readAllBytes(file), java.nio.charset.StandardCharsets.UTF_8);
                for (java.util.regex.Matcher m = literal.matcher(code); m.find(); )
                {
                    used.add(m.group(1));
                }
                for (java.util.regex.Matcher m = prefix.matcher(code); m.find(); )
                {
                    prefixes.add(m.group(1));
                }
            }
        }
        // Rules and pattern aliases now read text keys from TSV as well as Java.
        java.util.regex.Pattern reference = java.util.regex.Pattern.compile("(?<=[\\t|+])@([\\w.-]+)");
        try (java.util.stream.Stream<java.nio.file.Path> tables = java.nio.file.Files.walk(
            java.nio.file.Paths.get("src/main/resources")))
        {
            for (java.nio.file.Path file : (Iterable<java.nio.file.Path>) tables.filter(
                p -> p.toString().endsWith(".tsv"))::iterator)
            {
                String data = java.nio.file.Files.readString(file);
                for (java.util.regex.Matcher m = reference.matcher(data); m.find(); ) used.add(m.group(1));
            }
        }
        // The Changelog gear item became Discord on 2026-12-02; its URL row stays so older
        // links and consumers still resolve, and it is the one intentionally unused text key.
        Set<String> retained = Set.of("changelog");
        assertTrue(used.size() > 50);
        assertTrue(GameData.TEXT.keySet().containsAll(used));
        for (String key : GameData.TEXT.keySet())
        {
            assertTrue("unused text row " + key, used.contains(key) || retained.contains(key)
                || prefixes.stream().anyMatch(key::startsWith));
            assertFalse(key, GameData.msg(key).trim().isEmpty());
        }
        for (String p : prefixes)
        {
            assertTrue("no rows for " + p, GameData.TEXT.keySet().stream().anyMatch(k -> k.startsWith(p)));
        }
    }

    /** The gear menu links: Discord is current, and the retired Changelog URL still resolves. */
    @Test
    public void dataMenuLinksStayPinned()
    {
        assertEquals("https://discord.gg/sRV2AdBD9U", GameData.msg("discord"));
        assertEquals("https://github.com/xRampageous/gp-manager/blob/main/CHANGELOG.md",
            GameData.msg("changelog"));
    }

    /** d24 has no item ids; every action is a public RuneLite menu constant, and every key is used. */
    @Test
    public void menuAndChatTableHasOnlyUsedKeysAndSupportedActions()
    {
        assertEquals(Set.of("widget", "spend.raw", "spend.norm", "use", "fuel", "fire", "altar",
            "bones", "cast", "offering", "spared", "spend.chat", "gather.exclude",
            "chest-disposition", "chest-action", "clue-cost", "custody", "world-click", "chest-open", "market-click",
            "player-trade", "review-note", "raid-name", "gp-suffix", "cannon", "sawmill", "object-option", "take-out",
            "ava-cape", "blowpipe-check", "sailors-check", "pickaxe-store", "take-or-buy", "clue-activity",
            "net-to-hold", "net-take-all", "coffer-sacrifice", "special-world", "spell-reserved"),
            ActionSignals.RULES.keySet());
        Set<net.runelite.api.MenuAction> expected = Set.of(net.runelite.api.MenuAction.WIDGET_TARGET,
            net.runelite.api.MenuAction.WIDGET_TARGET_ON_NPC, net.runelite.api.MenuAction.WIDGET_TARGET_ON_PLAYER,
            net.runelite.api.MenuAction.WIDGET_TARGET_ON_WIDGET, net.runelite.api.MenuAction.WIDGET_TARGET_ON_GROUND_ITEM,
            net.runelite.api.MenuAction.WIDGET_TARGET_ON_GAME_OBJECT);
        assertEquals(expected.size(), ActionSignals.RULES.get("widget").length);
        for (net.runelite.api.MenuAction action : net.runelite.api.MenuAction.values())
            assertEquals(action.name(), expected.contains(action), ActionSignals.isWidgetAction(action));
        assertFalse(ActionSignals.isWidgetAction(null));
    }

    @Test public void movedWorldFlagsKeepTheirExactClassificationAndNullOrdering() {
        // Owner 2026-11-07: Hardcore Worlds left the list; they track with their own prices.
        var special = Set.of(net.runelite.api.WorldType.DEADMAN, net.runelite.api.WorldType.SEASONAL,
            net.runelite.api.WorldType.QUEST_SPEEDRUNNING,
            net.runelite.api.WorldType.BETA_WORLD, net.runelite.api.WorldType.TOURNAMENT_WORLD,
            net.runelite.api.WorldType.NOSAVE_MODE);
        for(var type:net.runelite.api.WorldType.values())
            assertEquals(type.name(),special.contains(type),ActionSignals.rule("special-world",type.name()));
        assertEquals(Prices.Economy.UNKNOWN,Prices.economyFor(null));
        assertEquals(Prices.Economy.UNKNOWN,Prices.economyFor(java.util.Arrays.asList(null,net.runelite.api.WorldType.DEADMAN)));
        assertEquals(Prices.Economy.UNSUPPORTED_SPECIAL,Prices.economyFor(java.util.Arrays.asList(net.runelite.api.WorldType.DEADMAN,null)));
        assertEquals(Prices.Economy.UNKNOWN,Prices.economyFor(java.util.Arrays.asList(net.runelite.api.WorldType.HARDCORE_MAIN,null)));
    }

    @Test public void bondQuoteUsesTheNativeAcceptAndRightHandChildIds() {
        assertArrayEquals(new int[]{net.runelite.api.gameval.InterfaceID.BondConvert.ACCEPT,
            net.runelite.api.gameval.InterfaceID.BondConvert.RIGHT,7,12,
            net.runelite.api.gameval.InterfaceID.BondConvert.CANCEL},GpManagerPlugin.BOND_WIDGETS);
    }

    /** Literal chains moved from code to menu_rules.tsv (2026-11-02) keep their exact matches. */
    @Test
    public void movedLiteralChainsMatchWhatTheCodeMatched()
    {
        String[][] cases = {
            {"clue-cost", "dig", "tele ", "a key from a chest", "spade"}, {"clue-cost!", "key", "telegrab", ""},
            {"custody", "fill", "check", "use", "store", "empty-bank", "withdraw-1", "remove"},
            {"custody!", "fill-up", "used", "deposit"},
            {"world-click", "NPC_FIRST_OPTION", "GAME_OBJECT_SECOND_OPTION", "GROUND_ITEM_THIRD_OPTION", "PLAYER_FIRST_OPTION",
                "WIDGET_TARGET_ON_NPC"}, {"world-click!", "CC_OP", "WIDGET_TARGET", "WALK"},
            {"chest-open", "open", "open chest", "unlock", "search", "search crate"}, {"chest-open!", "opened", "take", "reopen"},
            {"market-click", "buy-1", "sell-10", "collect", "collect-to-bank"}, {"market-click!", "collect-from", "trade"},
            {"player-trade", "accept trade", "trade with bob"}, {"player-trade!", "trade"},
            {"review-note", "calibrating", "uncertain bag delta", "charge warning"}, {"review-note!", "uncertain", "plank sack"},
            {"raid-name", "ToB", "CoX normal", "ToA expert"}, {"raid-name!", "tob", "Tomb"},
            {"gp-suffix", "5k", "1.2m", "3b"}, {"gp-suffix!", "500", "k5"},
            {"cannon", "dwarf multicannon", "cannon base"}, {"cannon!", "cannonball", "a cannon"},
            {"sawmill", "the sawmill operator"}, {"sawmill!", "sawmill bank", "mill"},
            {"object-option", "GAME_OBJECT_FIRST_OPTION"}, {"object-option!", "GAME_OBJECT_", "NPC_FIRST_OPTION"},
            {"take-out", "withdraw-all", "remove"}, {"take-out!", "empty", "store"},
            {"ava-cape", "ava's assembler", "dizana's quiver"}, {"ava-cape!", "ava's accumulator"},
            {"blowpipe-check", "darts: 100 scales: 50"}, {"blowpipe-check!", "scales: 50", "no darts: scales"},
            {"sailors-check", "the amulet has 5 charges.", "your amulet has 1 charge."}, {"sailors-check!", "amulet has"},
            {"pickaxe-store", "take-pickaxe", "deposit-pickaxe"}, {"pickaxe-store!", "take", "take-pickaxes"},
            {"take-or-buy", "take", "take-5", "buy-1"}, {"take-or-buy!", "sell", "bank-all"},
            {"clue-activity", "clue scroll (hard)", "reward casket", "treasure trail"}, {"clue-activity!", "key"},
            {"net-to-hold", "you empty the net into the cargo hold."},
            {"net-take-all", "you take all of the fish from the net."},
            {"net-take-all!", "you take some of the fish from the net."},
            {"net-to-hold!", "you empty the net into the cargo hold, but there was not enough space in there to do so entirely."},
        };
        for (String[] row : cases)
        {
            boolean match = !row[0].endsWith("!");
            String key = row[0].replace("!", "");
            for (int i = 1; i < row.length; i++)
            {
                assertEquals(key + " " + row[i], match, ActionSignals.rule(key, row[i]));
            }
        }
        assertFalse(ActionSignals.rule("custody", null));
    }

    /** d25 uses names, not item ids; each row is a consumed verb or item predicate. */
    @Test
    public void actionAndItemRulesKeepEveryUsedKeyAndOrderedOutcome()
    {
        assertEquals(Set.of("drink", "eat", "~bury", "~scatter", "offer", "cast", "break", "chat eat", "chat drink",
            "chat offer", "supplies", "vessel", "rune", "claim", "mlm-loot", "ingredient", "food", "ate-food",
            "inedible", "partial"), Verbs.RULES.keySet());
        List<String> loaded = new ArrayList<>();
        for (String[] row : GameData.rows("action_rules"))
        {
            assertEquals(3, row.length);
            if (!row[2].isEmpty()) loaded.add(row[0] + "|" + Verb.valueOf(row[2]).name());
        }
        assertEquals(Arrays.asList("drink|DRINK", "eat|EAT", "~bury|BURY", "~scatter|SCATTER", "offer|OFFER",
            "cast|CAST", "break|CAST", "chat eat|EAT", "chat drink|DRINK", "chat offer|OFFER"), loaded);
        // A chat confirmation names its own verb ("You eat the chicken."), so a bite that lands
        // after the menu clicks lapse still books Ate, not a bare Used (owner 2026-10-12).
        assertEquals(Verb.EAT, Verbs.verbOf("You eat the chicken."));
        assertEquals(Verb.DRINK, Verbs.verbOf("You drink the prayer potion."));
        assertEquals(Verb.BURY, Verbs.verbOf("You bury the bones."));
        assertEquals(Verb.OFFER, Verbs.verbOf("You offer the bones."));
        assertTrue(Verbs.isClaim("Soft clay pack"));
        assertTrue(Verbs.isClaim("Bag full of gems"));
        assertFalse(Verbs.isClaim("Soft clay"));
        assertFalse(Verbs.isClaim("Gem bag"));
        assertFalse(Verbs.isClaim("Soft clay backpack"));
        assertEquals(GameData.msg("light-tend"), GameData.pattern("light-tend").pattern());
        assertEquals(GameData.msg("pizza-pie"), GameData.pattern("pizza-pie").pattern());
        assertEquals(".*(pizza|cake|pie).*", GameData.pattern("pizza-cake-pie").pattern());
    }

    /** d26 contains phrases rather than gameval ids; d13 continues to validate region ids. */
    @Test public void neutralTransferTableRowsAllCompileWithPhrasesAndNotes() {
        List<String[]> rows = GameData.cached("neutral_transfers");
        assertEquals("25 rows plus the cargo hold (2026-11-02)", 26, rows.size());
        assertEquals(rows.stream().map(row -> row[0]).collect(java.util.stream.Collectors.toList()),
            new ArrayList<>(Neutral.RULES.keySet()));
        for (String[] row : rows) {
            assertEquals(4, row.length);
            assertFalse(row[0], row[1].isEmpty());
            assertFalse(row[0], GameData.text(row[3]).isEmpty());
        }
    }

    @Test public void cataloguePatternsUseExistingVerbKeyAndNamedDispenserFragments() {
        assertEquals(GameData.msg("claim-reclaim"), GameData.pattern("reclaim").pattern());
        assertEquals("grave.*", GameData.pattern("grave").pattern());
        assertEquals(".*(agility dispenser|ticket dispenser).*", GameData.pattern("dispenser").pattern());
        assertEquals(java.util.regex.Pattern.DOTALL, GameData.pattern("grave").flags());
        assertEquals(java.util.regex.Pattern.DOTALL, GameData.pattern("dispenser").flags());
    }

    @Test public void rewardFragmentsKeepEveryUsedKeyAndCompiledWitness() {
        assertEquals(new java.util.LinkedHashSet<>(REWARD_SOURCES), RewardChestCatalogue.RULES.keySet());
        for (String[] row : GameData.rows("reward_chests")) {
            assertEquals(2, row.length); assertEquals(row[0], row[1]);
            assertTrue(Phrases.has(row[0], RewardChestCatalogue.RULES.get(row[0])));
        }
    }

    @Test public void spellRecipesKeepAllNamesCountsAndSupportedRuneNames() {
        Map<String, Integer> ids = Map.of("air", ItemID.AIRRUNE, "water", ItemID.WATERRUNE,
            "earth", ItemID.EARTHRUNE, "fire", ItemID.FIRERUNE, "mind", ItemID.MINDRUNE,
            "chaos", ItemID.CHAOSRUNE, "death", ItemID.DEATHRUNE, "blood", ItemID.BLOODRUNE,
            "soul", ItemID.SOULRUNE, "wrath", ItemID.WRATHRUNE);
        List<String> names = new ArrayList<>(); Set<String> used = new HashSet<>();
        for (String[] row : GameData.rows("spell_recipes")) {
            assertEquals(2, row.length); names.add(row[0]);
            for (String part : row[1].split(" ")) {
                String[] split = part.split(":"); used.add(split[1]);
                assertTrue(ids.get(split[1]) > 0);
                assertEquals(Long.valueOf(split[0]), Spells.RECIPES.get(row[0]).get(split[1]));
            }
        }
        assertEquals(ids.keySet(), used);
        assertEquals(names, new ArrayList<>(Spells.RECIPES.keySet()));
    }

    @Test public void activityTableKeepsEveryUsedListAndPredicate() {
        Map<String, Phrases.Clause[][]> rules = GameData.rules("activity_rules");
        assertEquals(Set.of("curated", "short", "combat", "pursuit", "generic"), rules.keySet());
        Map<String,List<String>> values = new HashMap<>();
        for (String[] row : GameData.rows("activity_rules")) {
            assertEquals(3,row.length);
            values.put(row[0], Arrays.stream(row[2].split("\\|"))
                .map(GameData::text).collect(java.util.stream.Collectors.toList()));
        }
        assertEquals(Arrays.asList("PKing","Trading","Death reclaim"),values.get("pursuit"));
        assertEquals(Arrays.asList("General","NPC loot"),values.get("generic"));
        for (net.runelite.api.Skill skill : net.runelite.api.Skill.values())
            assertEquals(Set.of(Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE, Skill.RANGED, Skill.HITPOINTS).contains(skill),
                Phrases.has(skill.getName(), rules.get("combat")));
    }

    @Test public void castAnimationsMatchRuneLiteGamevalConstants() throws Exception {
        List<String[]> rows = GameData.rows("cast_animations");
        assertEquals(23, rows.size());
        assertEquals(rows.size(), Spells.CAST_ANIMATIONS.size());
        for (String[] row : rows) {
            assertEquals(2, row.length);
            assertEquals(Integer.parseInt(row[0]),
                net.runelite.api.gameval.AnimationID.class.getField(row[1]).getInt(null));
        }
    }

    @Test public void pouchAndKeySlotTablesKeepTheirNamedIdsAndOrder() throws Exception {
        List<String[]> pouch=GameData.rows("rune_pouch_slots");
        assertEquals(6,pouch.size());
        for (int i=0;i<pouch.size();i++) {
            String[] row=pouch.get(i);
            for (int column=0;column<2;column++) {
                int value=net.runelite.api.gameval.VarbitID.class.getField(row[column+2]).getInt(null);
                assertEquals(value,Snapshots.RUNE_POUCH_SLOTS[i][column]);
                assertEquals(value,Integer.parseInt(row[column]));
            }
        }
        List<String[]> keys=GameData.rows("loot_key_slots"); assertEquals(5,keys.size());
        for (int i=0;i<keys.size();i++) {
            String[] row=keys.get(i);
            assertEquals(ItemID.class.getField(row[2]).getInt(null),KeyClaims.KEY_ITEM_IDS[i]);
            assertEquals(net.runelite.api.gameval.InventoryID.class.getField(row[3]).getInt(null),KeyClaims.KEY_CONTAINER_IDS[i]);
        }
    }

    @Test public void gemContainersAcceptOnlyThePinnedGemFamilies() throws Exception {
        java.util.Set<Integer> uncut=java.util.Set.of(ItemID.UNCUT_OPAL,ItemID.UNCUT_JADE,ItemID.UNCUT_RED_TOPAZ,
            ItemID.UNCUT_SAPPHIRE,ItemID.UNCUT_EMERALD,ItemID.UNCUT_RUBY,ItemID.UNCUT_DIAMOND,ItemID.UNCUT_DRAGONSTONE);
        List<String[]> rows=GameData.rows("gem_containers"); assertEquals(13,rows.size());
        for (String[] row:rows) {
            assertEquals(ItemID.class.getField(row[2]).getInt(null),Integer.parseInt(row[0]));
            // The herb sacks take exactly the 15 grimy herbs (OSRS Wiki: Herb sack).
            java.util.Set<Integer> accepted=row[2].startsWith("SLAYER_HERB_SACK")?java.util.Set.of(ItemID.UNIDENTIFIED_GUAM,
                ItemID.UNIDENTIFIED_MARENTILL,ItemID.UNIDENTIFIED_TARROMIN,ItemID.UNIDENTIFIED_HARRALANDER,ItemID.UNIDENTIFIED_RANARR,
                ItemID.UNIDENTIFIED_TOADFLAX,ItemID.UNIDENTIFIED_IRIT,ItemID.UNIDENTIFIED_AVANTOE,ItemID.UNIDENTIFIED_KWUARM,
                ItemID.UNIDENTIFIED_HUASCA,ItemID.UNIDENTIFIED_SNAPDRAGON,ItemID.UNIDENTIFIED_CADANTINE,ItemID.UNIDENTIFIED_LANTADYME,
                ItemID.UNIDENTIFIED_DWARF_WEED,ItemID.UNIDENTIFIED_TORSTOL):uncut;
            if (row[2].equals("SEED_BOX")) { assertEquals(82,row[1].split(",").length); continue; }
            if (row[2].startsWith("HG_")) { assertEquals(row[2].contains("MEAT")?10:14,row[1].split(",").length); continue; }
            if (accepted!=uncut) assertEquals(15,row[1].split(",").length);
            for (String gem:row[1].split(",")) assertTrue(accepted.contains(Integer.parseInt(gem)));
        }
        assertEquals(28,GameData.rows("gem_messages").size());
        for (String[] row:GameData.rows("gem_messages")) assertNotNull(GameData.pattern(row[0]));
        String gift = "As you complete the golem it leaves a gift ";
        assertTrue(GameData.matches("gem-golem", gift + "in your gem bag for you: 1 x Uncut diamond."));
        assertTrue(GameData.matches("gem-golem", gift + "in your gem sack for you: 1 x Uncut sapphire"));
        assertFalse(GameData.matches("gem-golem", gift + "on the ground for you: 1 x Uncut ruby."));
        assertFalse(GameData.matches("gem-golem", gift + "in your gem bag for you: 2 x Uncut ruby."));
        assertFalse(GameData.matches("gem-golem", gift + "in your gem bag for you: 1 x Jeweller's chisel."));

    }

    /** Saved rows name Verb by wire name; a rename would silently drop their action. */
    @Test public void shippedActionKindWireVocabularyStillParses() {
        for (Verb kind : Verb.values())
            assertEquals(kind.name(), kind, Verb.BY_WIRE.get(kind.wireName));
        for (String wire : List.of("drink", "eat", "mix", "decant", "bury", "offer", "scatter",
            "cast", "fire", "deferred-claim", "charge-load-ambiguous", "cook", "burn", "supplies", "fee"))
            assertNotNull(wire, Verb.BY_WIRE.get(wire));
        Transaction row = Tx.of(1L, Kind.GAIN, Context.GENERIC, "", true,
            List.of(new Flow(526, "Bones", 1L, 90, 90L)));
        row.actionKind = Verb.CHARGE_LOAD_AMBIGUOUS.wireName;
        assertEquals(Verb.CHARGE_LOAD_AMBIGUOUS, row.action());
    }

    /** Cached table rows must never leak mutable lookup collections to callers. */
    @Test public void lookupHelpersReturnIndependentCollections() {
        var first = GameData.byId("set_items");
        assertFalse(first.isEmpty());
        int key = first.keySet().iterator().next();
        first.remove(key);
        assertTrue(GameData.byId("set_items").containsKey(key));
        var names = GameData.names("set_items");
        names.clear();
        assertFalse(GameData.names("set_items").isEmpty());
        var byName = GameData.byName("set_items");
        byName.clear();
        assertFalse(GameData.byName("set_items").isEmpty());
    }

}
