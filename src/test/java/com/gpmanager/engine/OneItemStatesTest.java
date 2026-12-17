package com.gpmanager;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * Opening a bag or lighting a lantern swaps the item id; GP Manager reads both states as one item
 * (owner 1.2, after a "Light" click booked a lantern's whole price as a cost).
 */
public class OneItemStatesTest
{
    private static Map<Integer, Integer> expected()
    {
        int[][] pairs = {
            {ItemID.LIT_BLACK_CANDLE, ItemID.UNLIT_BLACK_CANDLE}, {ItemID.LIT_CANDLE, ItemID.UNLIT_CANDLE},
            {ItemID.TORCH_LIT, ItemID.TORCH_UNLIT}, {ItemID.OIL_LAMP_LIT, ItemID.OIL_LAMP_UNLIT},
            {ItemID.CANDLE_LANTERN_LIT, ItemID.CANDLE_LANTERN_UNLIT},
            {ItemID.CANDLE_LANTERN_BLACK_LIT, ItemID.CANDLE_LANTERN_BLACK_UNLIT},
            {ItemID.OIL_LANTERN_LIT, ItemID.OIL_LANTERN_UNLIT}, {ItemID.BULLSEYE_LANTERN_LIT, ItemID.BULLSEYE_LANTERN_UNLIT},
            {ItemID.TOG_SAPPHIRE_LANTERN_LIT, ItemID.TOG_SAPPHIRE_LANTERN_UNLIT},
            {ItemID.CAVE_GOBLIN_MINING_HELMET_LIT, ItemID.CAVE_GOBLIN_MINING_HELMET_UNLIT},
            {ItemID.BULLSEYE_LANTERN_LIT_LUNAR_QUEST, ItemID.BULLSEYE_LANTERN_UNLIT_LUNAR_QUEST},
            {ItemID.TRAIL_LIGHT_LIT, ItemID.TRAIL_LIGHT_UNLIT},
            {ItemID.LOOTING_BAG_OPEN, ItemID.LOOTING_BAG}, {ItemID.SLAYER_HERB_SACK_OPEN, ItemID.SLAYER_HERB_SACK},
            {ItemID.COAL_BAG_OPEN, ItemID.COAL_BAG}, {ItemID.GEM_BAG_OPEN, ItemID.GEM_BAG},
            {ItemID.SEED_BOX_OPEN, ItemID.SEED_BOX},
            {ItemID.SHADES_COFFIN_BRONZE_OPEN, ItemID.SHADES_COFFIN_BRONZE},
            {ItemID.SHADES_COFFIN_STEEL_OPEN, ItemID.SHADES_COFFIN_STEEL},
            {ItemID.SHADES_COFFIN_BLACK_OPEN, ItemID.SHADES_COFFIN_BLACK},
            {ItemID.SHADES_COFFIN_SILVER_OPEN, ItemID.SHADES_COFFIN_SILVER},
            {ItemID.SHADES_COFFIN_GOLD_OPEN, ItemID.SHADES_COFFIN_GOLD},
            {ItemID.FISH_BARREL_OPEN, ItemID.FISH_BARREL_CLOSED}, {ItemID.FISH_SACK_BARREL_OPEN, ItemID.FISH_SACK_BARREL_CLOSED},
            {ItemID.LOG_BASKET_OPEN, ItemID.LOG_BASKET_CLOSED}, {ItemID.FORESTRY_BASKET_OPEN, ItemID.FORESTRY_BASKET_CLOSED},
            {ItemID.HG_MEATPOUCH_SMALL_OPEN, ItemID.HG_MEATPOUCH_SMALL},
            {ItemID.HG_MEATPOUCH_LARGE_OPEN, ItemID.HG_MEATPOUCH_LARGE},
            {ItemID.HG_FURPOUCH_SMALL_OPEN, ItemID.HG_FURPOUCH_SMALL}, {ItemID.HG_FURPOUCH_MED_OPEN, ItemID.HG_FURPOUCH_MED},
            {ItemID.HG_FURPOUCH_LARGE_OPEN, ItemID.HG_FURPOUCH_LARGE},
            {ItemID.MM_SECONDARY_POUCH_OPEN, ItemID.MM_SECONDARY_POUCH},
            {ItemID.SLAYER_HERB_SACK_SILK_OPEN, ItemID.SLAYER_HERB_SACK_SILK},
            {ItemID.GEM_POUCH_OPEN, ItemID.GEM_POUCH}, {ItemID.GEM_SATCHEL_OPEN, ItemID.GEM_SATCHEL},
            {ItemID.GEM_TOTE_OPEN, ItemID.GEM_TOTE}, {ItemID.GEM_SACK_OPEN, ItemID.GEM_SACK},
            {ItemID.IMCANDO_HAMMER_OFFHAND, ItemID.IMCANDO_HAMMER},
            {ItemID.WEARABLE_SAW_OFFHAND, ItemID.WEARABLE_SAW},
            {ItemID.WINT_TORCH_OFFHAND, ItemID.WINT_TORCH},
            {ItemID.NZONE_HERBBOX_OPENED, ItemID.NZONE_HERBBOX},
            {ItemID.BOTTOMLESS_MILK_BUCKET_FILLED, ItemID.BOTTOMLESS_MILK_BUCKET},
            // Activating the fragment swaps it to its glowing id (Wiki "Blackstone fragment").
            {ItemID.BLACKSTONE_FRAGMENT_ACTIVE, ItemID.BLACKSTONE_FRAGMENT},
            {ItemID.DRAGONFIRE_SHIELD, ItemID.DRAGONFIRE_SHIELD_UNCHARGED},
            {ItemID.DRAGONFIRE_WARD, ItemID.DRAGONFIRE_WARD_UNCHARGED},
            {ItemID.WYVERN_SHIELD, ItemID.WYVERN_SHIELD_UNCHARGED},
            {ItemID.CAMPHOR_BLOWPIPE, ItemID.CAMPHOR_BLOWPIPE_EMPTY},
            {ItemID.IRONWOOD_BLOWPIPE, ItemID.IRONWOOD_BLOWPIPE_EMPTY},
            {ItemID.ROSEWOOD_BLOWPIPE, ItemID.ROSEWOOD_BLOWPIPE_EMPTY},
            {ItemID.POH_TROPHYDROP_BASS_STUFFED, ItemID.POH_TROPHYDROP_BASS},
            {ItemID.POH_TROPHYDROP_SWORDFISH_STUFFED, ItemID.POH_TROPHYDROP_SWORDFISH},
            {ItemID.POH_TROPHYDROP_HARPOONFISH_STUFFED, ItemID.POH_TROPHYDROP_HARPOONFISH},
            {ItemID.POH_TROPHYDROP_SHARK_STUFFED, ItemID.POH_TROPHYDROP_SHARK},
            {ItemID.POH_TROPHYDROP_GIANT_KRILL_STUFFED, ItemID.POH_TROPHYDROP_GIANT_KRILL},
            {ItemID.POH_TROPHYDROP_HADDOCK_STUFFED, ItemID.POH_TROPHYDROP_HADDOCK},
            {ItemID.POH_TROPHYDROP_YELLOWFIN_STUFFED, ItemID.POH_TROPHYDROP_YELLOWFIN},
            {ItemID.POH_TROPHYDROP_HALIBUT_STUFFED, ItemID.POH_TROPHYDROP_HALIBUT},
            {ItemID.POH_TROPHYDROP_BLUEFIN_STUFFED, ItemID.POH_TROPHYDROP_BLUEFIN},
            {ItemID.POH_TROPHYDROP_MARLIN_STUFFED, ItemID.POH_TROPHYDROP_MARLIN},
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
        // Seedling, watered seedling, then the sapling both read as (GP Per Hour 1.22 parity).
        int[][] seedlings = {
            {ItemID.PLANTPOT_ACORN, ItemID.PLANTPOT_ACORN_WATERED, ItemID.PLANTPOT_OAK_SAPLING},
            {ItemID.PLANTPOT_WILLOW_SEED, ItemID.PLANTPOT_WILLOW_SEED_WATERED, ItemID.PLANTPOT_WILLOW_SAPLING},
            {ItemID.PLANTPOT_MAPLE_SEED, ItemID.PLANTPOT_MAPLE_SEED_WATERED, ItemID.PLANTPOT_MAPLE_SAPLING},
            {ItemID.PLANTPOT_YEW_SEED, ItemID.PLANTPOT_YEW_SEED_WATERED, ItemID.PLANTPOT_YEW_SAPLING},
            {ItemID.PLANTPOT_MAGIC_TREE_SEED, ItemID.PLANTPOT_MAGIC_TREE_SEED_WATERED, ItemID.PLANTPOT_MAGIC_TREE_SAPLING},
            {ItemID.PLANTPOT_SPIRIT_TREE_SEED, ItemID.PLANTPOT_SPIRIT_TREE_SEED_WATERED, ItemID.PLANTPOT_SPIRIT_TREE_SAPLING},
            {ItemID.PLANTPOT_APPLE_SEED, ItemID.PLANTPOT_APPLE_SEED_WATERED, ItemID.PLANTPOT_APPLE_SAPLING},
            {ItemID.PLANTPOT_BANANA_SEED, ItemID.PLANTPOT_BANANA_SEED_WATERED, ItemID.PLANTPOT_BANANA_SAPLING},
            {ItemID.PLANTPOT_ORANGE_SEED, ItemID.PLANTPOT_ORANGE_SEED_WATERED, ItemID.PLANTPOT_ORANGE_SAPLING},
            {ItemID.PLANTPOT_CURRY_SEED, ItemID.PLANTPOT_CURRY_SEED_WATERED, ItemID.PLANTPOT_CURRY_SAPLING},
            {ItemID.PLANTPOT_PINEAPPLE_SEED, ItemID.PLANTPOT_PINEAPPLE_SEED_WATERED, ItemID.PLANTPOT_PINEAPPLE_SAPLING},
            {ItemID.PLANTPOT_PAPAYA_SEED, ItemID.PLANTPOT_PAPAYA_SEED_WATERED, ItemID.PLANTPOT_PAPAYA_SAPLING},
            {ItemID.PLANTPOT_PALM_SEED, ItemID.PLANTPOT_PALM_SEED_WATERED, ItemID.PLANTPOT_PALM_SAPLING},
            {ItemID.PLANTPOT_CALQUAT_SEED, ItemID.PLANTPOT_CALQUAT_SEED_WATERED, ItemID.PLANTPOT_CALQUAT_SAPLING},
            {ItemID.PLANTPOT_TEAK_SEED, ItemID.PLANTPOT_TEAK_SEED_WATERED, ItemID.PLANTPOT_TEAK_SAPLING},
            {ItemID.PLANTPOT_MAHOGANY_SEED, ItemID.PLANTPOT_MAHOGANY_SEED_WATERED, ItemID.PLANTPOT_MAHOGANY_SAPLING},
            {ItemID.PLANTPOT_CELASTRUS_TREE_SEED, ItemID.PLANTPOT_CELASTRUS_TREE_SEED_WATERED,
                ItemID.PLANTPOT_CELASTRUS_TREE_SAPLING},
            {ItemID.PLANTPOT_REDWOOD_TREE_SEED, ItemID.PLANTPOT_REDWOOD_TREE_SEED_WATERED,
                ItemID.PLANTPOT_REDWOOD_TREE_SAPLING},
            {ItemID.PLANTPOT_DRAGONFRUIT_SEED, ItemID.PLANTPOT_DRAGONFRUIT_SEED_WATERED, ItemID.PLANTPOT_DRAGONFRUIT_SAPLING},
            {ItemID.PLANTPOT_CRYSTAL_TREE_SEED, ItemID.PLANTPOT_CRYSTAL_TREE_SEED_WATERED,
                ItemID.PLANTPOT_CRYSTAL_TREE_SAPLING},
            {ItemID.PLANTPOT_CAMPHOR_SEED, ItemID.PLANTPOT_CAMPHOR_SEED_WATERED, ItemID.PLANTPOT_CAMPHOR_SAPLING},
            {ItemID.PLANTPOT_IRONWOOD_SEED, ItemID.PLANTPOT_IRONWOOD_SEED_WATERED, ItemID.PLANTPOT_IRONWOOD_SAPLING},
            {ItemID.PLANTPOT_ROSEWOOD_SEED, ItemID.PLANTPOT_ROSEWOOD_SEED_WATERED, ItemID.PLANTPOT_ROSEWOOD_SAPLING}};
        Map<Integer, Integer> map = new HashMap<>();
        for (int[] pair : pairs)
        {
            map.put(pair[0], pair[1]);
        }
        for (int[] seedling : seedlings)
        {
            map.put(seedling[0], seedling[2]);
            map.put(seedling[1], seedling[2]);
        }
        return map;
    }

    @Test
    public void theTableMatchesRuneLiteConstants()
    {
        assertEquals(expected(), Snapshots.ONE_ITEM);
    }

    @Test
    public void lightingALanternOrOpeningABagChangesNoSnapshot()
    {
        Snapshot before = snapshot(ItemID.BULLSEYE_LANTERN_UNLIT, ItemID.SLAYER_HERB_SACK, ItemID.SHARK);
        Snapshot after = snapshot(ItemID.BULLSEYE_LANTERN_LIT, ItemID.SLAYER_HERB_SACK_OPEN, ItemID.SHARK);
        assertEquals(before, after);
        assertEquals("the engine sees no change to book", Map.of(), after.diff(before));
        assertEquals("ordinary items keep their id", ItemID.SHARK,
            new Snapshots(null, null).canonical(ItemID.SHARK));
    }

    @Test
    public void swappingMainhandAndOffhandToolsChangesNoSnapshot()
    {
        int[][] tools = {
            {ItemID.IMCANDO_HAMMER_OFFHAND, ItemID.IMCANDO_HAMMER},
            {ItemID.WEARABLE_SAW_OFFHAND, ItemID.WEARABLE_SAW},
            {ItemID.WINT_TORCH_OFFHAND, ItemID.WINT_TORCH}
        };
        for (int[] tool : tools)
        {
            Snapshot main = snapshot(tool[1]);
            Snapshot offhand = snapshot(tool[0]);
            assertEquals("both forms are the same owned tool: " + tool[1], main, offhand);
            assertEquals("a switch books nothing: " + tool[1], Map.of(), offhand.diff(main));
        }
    }

    @Test
    public void dragonfireShieldChargeStateIsOneOwnedItem()
    {
        int[][] shields = {
            {ItemID.DRAGONFIRE_SHIELD_UNCHARGED, ItemID.DRAGONFIRE_SHIELD},
            {ItemID.DRAGONFIRE_WARD_UNCHARGED, ItemID.DRAGONFIRE_WARD},
            {ItemID.WYVERN_SHIELD_UNCHARGED, ItemID.WYVERN_SHIELD}
        };
        for (int[] shield : shields)
        {
            Snapshot uncharged = snapshot(shield[0]);
            Snapshot charged = snapshot(shield[1]);
            assertEquals("charging changes no owned item", uncharged, charged);
            assertEquals("no charge-state receipt", Map.of(), charged.diff(uncharged));
        }
    }

    @Test
    public void sailingBlowpipeChargeStateIsOneOwnedItem()
    {
        int[][] pipes = {
            {ItemID.CAMPHOR_BLOWPIPE_EMPTY, ItemID.CAMPHOR_BLOWPIPE},
            {ItemID.IRONWOOD_BLOWPIPE_EMPTY, ItemID.IRONWOOD_BLOWPIPE},
            {ItemID.ROSEWOOD_BLOWPIPE_EMPTY, ItemID.ROSEWOOD_BLOWPIPE}
        };
        for (int[] pipe : pipes)
        {
            Snapshot empty = snapshot(pipe[0]);
            Snapshot charged = snapshot(pipe[1]);
            assertEquals("loading darts changes no owned item", empty, charged);
            assertEquals("no blowpipe load receipt", Map.of(), charged.diff(empty));
            assertEquals("unloading darts changes no owned item", empty, charged);
            assertEquals("no blowpipe unload receipt", Map.of(), empty.diff(charged));
        }
    }

    @Test
    public void stuffedFishStateIsOneOwnedItem()
    {
        int[][] fish = {
            {ItemID.POH_TROPHYDROP_BASS, ItemID.POH_TROPHYDROP_BASS_STUFFED},
            {ItemID.POH_TROPHYDROP_SWORDFISH, ItemID.POH_TROPHYDROP_SWORDFISH_STUFFED},
            {ItemID.POH_TROPHYDROP_HARPOONFISH, ItemID.POH_TROPHYDROP_HARPOONFISH_STUFFED},
            {ItemID.POH_TROPHYDROP_SHARK, ItemID.POH_TROPHYDROP_SHARK_STUFFED},
            {ItemID.POH_TROPHYDROP_GIANT_KRILL, ItemID.POH_TROPHYDROP_GIANT_KRILL_STUFFED},
            {ItemID.POH_TROPHYDROP_HADDOCK, ItemID.POH_TROPHYDROP_HADDOCK_STUFFED},
            {ItemID.POH_TROPHYDROP_YELLOWFIN, ItemID.POH_TROPHYDROP_YELLOWFIN_STUFFED},
            {ItemID.POH_TROPHYDROP_HALIBUT, ItemID.POH_TROPHYDROP_HALIBUT_STUFFED},
            {ItemID.POH_TROPHYDROP_BLUEFIN, ItemID.POH_TROPHYDROP_BLUEFIN_STUFFED},
            {ItemID.POH_TROPHYDROP_MARLIN, ItemID.POH_TROPHYDROP_MARLIN_STUFFED}
        };
        for (int[] pair : fish)
        {
            Snapshot unstuffed = snapshot(pair[0]);
            Snapshot stuffed = snapshot(pair[1]);
            assertEquals("stuffing changes no owned fish", unstuffed, stuffed);
            assertEquals("no stuffing receipt", Map.of(), stuffed.diff(unstuffed));
            assertEquals("unstuffing changes no owned fish", unstuffed, stuffed);
            assertEquals("no unstuffing receipt", Map.of(), unstuffed.diff(stuffed));
        }
    }

    @Test
    public void stuffedCombatTrophyStateIsOneOwnedItem()
    {
        int[][] trophies = {
            {ItemID.POH_TROPHYDROP_CRAWLINGHAND, ItemID.POH_TROPHYDROP_CRAWLINGHAND_STUFFED},
            {ItemID.POH_TROPHYDROP_COCKATRICE, ItemID.POH_TROPHYDROP_COCKATRICE_STUFFED},
            {ItemID.POH_TROPHYDROP_BASILISK, ItemID.POH_TROPHYDROP_BASILISK_STUFFED},
            {ItemID.POH_TROPHYDROP_KURASK, ItemID.POH_TROPHYDROP_KURASK_STUFFED},
            {ItemID.POH_TROPHYDROP_ABYSSALDEMON, ItemID.POH_TROPHYDROP_ABYSSALDEMON_STUFFED},
            {ItemID.POH_TROPHYDROP_KBD, ItemID.POH_TROPHYDROP_KBD_STUFFED},
            {ItemID.POH_TROPHYDROP_KALPHITEQUEEN, ItemID.POH_TROPHYDROP_KALPHITEQUEEN_STUFFED},
            {ItemID.POH_PITYDROP_KALPHITEQUEEN, ItemID.POH_PITYDROP_KALPHITEQUEEN_STUFFED},
            {ItemID.VORKATH_HEAD, ItemID.VORKATH_HEAD_STUFFED},
            {ItemID.POH_ALCHEMICAL_HYDRA_HEAD, ItemID.POH_ALCHEMICAL_HYDRA_HEAD_STUFFED}
        };
        for (int[] pair : trophies)
        {
            Snapshot unstuffed = snapshot(pair[0]);
            Snapshot stuffed = snapshot(pair[1]);
            assertEquals("stuffing changes no owned trophy head", unstuffed, stuffed);
            assertEquals("no stuffing receipt", Map.of(), stuffed.diff(unstuffed));
            assertEquals("unstuffing changes no owned trophy head", unstuffed, stuffed);
            assertEquals("no unstuffing receipt", Map.of(), unstuffed.diff(stuffed));
        }
    }

    @Test
    public void blackstoneFragmentGlowStateIsOneOwnedItem()
    {
        Snapshot glowing = snapshot(ItemID.BLACKSTONE_FRAGMENT_ACTIVE);
        Snapshot normal = snapshot(ItemID.BLACKSTONE_FRAGMENT);
        assertEquals("activating the fragment changes no owned item: " + glowing.items + " vs " + normal.items,
            normal, glowing);
        assertEquals("no fragment state receipt", Map.of(), glowing.diff(normal));
    }

    private static Snapshot snapshot(int... ids)
    {
        Item[] items = new Item[ids.length];
        for (int i = 0; i < ids.length; i++)
        {
            items[i] = new Item(ids[i], 1);
        }
        ItemContainer inventory = (ItemContainer) Proxy.newProxyInstance(ItemContainer.class.getClassLoader(),
            new Class<?>[]{ItemContainer.class}, (proxy, method, args) -> "getItems".equals(method.getName()) ? items : null);
        Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
            (proxy, method, args) -> "getItemContainer".equals(method.getName()) && (int) args[0] == InventoryID.INV
                ? inventory : null);
        return new Snapshots(client, null).capture(false, false);
    }
}
