package com.gpmanager;

import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** The complete Wiki quest-item catalogue loads and is not a hand-picked example. */
public class QuestItemsTest
{
    private static final int STUFFED_DOG = 34602;
    private static final int DRAMEN_STAFF = 772;
    private static final int CURRENT_DUCK = 31805;
    private static final int COINS = 995;
    private static final int ZULRAHS_SCALES = 12934;

    @Test
    public void catalogueCoversTheWholeWikiCategory()
    {
        var ids = GameData.byId("quest_items").keySet();
        assertFalse(ids.isEmpty());
        assertTrue("the generated table is not truncated", ids.size() > 2_000);
        assertTrue("A Ruff Situation", ids.contains(STUFFED_DOG));
        assertTrue("Current duck", ids.contains(CURRENT_DUCK));
        assertTrue("a persistent quest reward is still recognised", ids.contains(DRAMEN_STAFF));
        assertFalse("ordinary currency is not a quest item", ids.contains(COINS));
        assertFalse("a normal skilling supply is not a quest item", ids.contains(ZULRAHS_SCALES));
        assertTrue(Catalogue.isQuestItem(STUFFED_DOG));
        assertTrue(Catalogue.isQuestItem(DRAMEN_STAFF));
        assertFalse(Catalogue.isQuestItem(COINS));

        var junk = GameData.byId("quest_junk").keySet();
        assertTrue("Current duck is non-economic junk", junk.contains(CURRENT_DUCK));
        assertTrue("Shell collection is non-economic junk", junk.contains(34589));
        assertTrue("Death on the Isle prop sword is event junk", junk.contains(29911));
        assertTrue("both Butler uniform slots are event junk", junk.contains(29914) && junk.contains(29915));
        assertTrue("Butler's tray is event junk", junk.contains(29912));
        assertTrue("The Ides of Milk book is quest junk", junk.contains(33126));
        assertTrue("Meat and Greet test kebabs are quest junk",
                junk.contains(29898) && junk.contains(29899));
        assertTrue("Heart of Darkness emissary set", junk.contains(29868));
        assertTrue("Red Reef diving gear", junk.contains(31401));
        assertTrue("Pandemonium ship parts", junk.contains(32807));
        assertTrue("Mudfoot lamp", junk.contains(34751));
        assertTrue("The Birds and the Wasps activity items are recognised",
                ids.contains(34779) && ids.contains(34781) && ids.contains(34787) && ids.contains(34789));
        assertTrue("The Birds and the Wasps activity items are non-economic junk",
                junk.contains(34779) && junk.contains(34781) && junk.contains(34787) && junk.contains(34789));
        assertTrue("The Graveyard quest items are recognised",
                ids.contains(35060) && ids.contains(35061) && ids.contains(35062)
                        && ids.contains(35063) && ids.contains(35065) && ids.contains(35067)
                        && ids.contains(35069) && ids.contains(35072) && ids.contains(35073)
                        && ids.contains(35074) && ids.contains(35075) && ids.contains(35076));
        assertTrue("The Graveyard junk ids are non-economic junk",
                junk.contains(35060) && junk.contains(35061) && junk.contains(35062)
                        && junk.contains(35069) && junk.contains(35072) && junk.contains(35073)
                        && junk.contains(35076));
        assertTrue("Salt-crusted lamp is recognised", ids.contains(35071));
        assertTrue("Salt-crusted lamp is non-economic junk", junk.contains(35071));
        assertTrue("A New Leaf and Rag and Bone Man III quest items are recognised",
                ids.contains(34808) && ids.contains(34810) && ids.contains(34812)
                        && ids.contains(34813) && ids.contains(34815) && ids.contains(34817)
                        && ids.contains(34819) && ids.contains(34821) && ids.contains(34823)
                        && ids.contains(34825) && ids.contains(34827) && ids.contains(34829)
                        && ids.contains(34831) && ids.contains(34833) && ids.contains(34835)
                        && ids.contains(34836) && ids.contains(34837) && ids.contains(34838)
                        && ids.contains(34839) && ids.contains(34840) && ids.contains(34842));
        assertTrue("A New Leaf and Rag and Bone Man III junk ids are non-economic junk",
                junk.contains(34808) && junk.contains(34812) && junk.contains(34815)
                        && junk.contains(34817) && junk.contains(34819) && junk.contains(34821)
                        && junk.contains(34823) && junk.contains(34825) && junk.contains(34827)
                        && junk.contains(34829) && junk.contains(34831) && junk.contains(34833)
                        && junk.contains(34836) && junk.contains(34837) && junk.contains(34838));
        assertFalse("The Bib is items-only (value 200, alchable blank)", junk.contains(34810));
        assertFalse("Seed of growth is items-only (tradeable)", junk.contains(34813));
        assertFalse("Sedridor's staff is items-only (equipable)", junk.contains(34835));
        assertFalse("Condition notes are items-only (value 30, alchable blank)", junk.contains(34839));
        assertTrue("2026 Christmas event helper items are recognised",
                ids.contains(35077) && ids.contains(35078) && ids.contains(35079)
                        && ids.contains(35080) && ids.contains(35081) && ids.contains(35082)
                        && ids.contains(35092) && ids.contains(35094));
        assertTrue("2026 Christmas event helper items are non-economic junk",
                junk.contains(35077) && junk.contains(35078) && junk.contains(35079)
                        && junk.contains(35080) && junk.contains(35081) && junk.contains(35082));
        assertTrue("2026 Christmas event reward cosmetics are non-economic junk",
                junk.contains(35084) && junk.contains(35086) && junk.contains(35088) && junk.contains(35090)
                        && junk.contains(35092) && junk.contains(35094));
        assertFalse("Heavy bonesacks are items-only (equipable)",
                junk.contains(34840) || junk.contains(34842));
        assertFalse("arctic pine stakes are items-only (HA 60, alchable)", junk.contains(35063));
        assertFalse("infused arctic pine stakes are items-only (HA 60, alchable)", junk.contains(35065));
        assertFalse("binding stakes are items-only (HA 60, alchable)", junk.contains(35067));
        assertFalse("soggy ownership notes are items-only (co-loot)", junk.contains(35074));
        assertFalse("dusty ownership notes are items-only (co-loot)", junk.contains(35075));
        assertFalse("Bea's supplies is an openable claim, not quest junk", junk.contains(34791));
        assertTrue("Bea's supplies is a deferred claim", DeferredClaims.of(34791));
        assertTrue("Fallen From Grace quest pages are recognised",
                ids.contains(34020) && ids.contains(34022) && ids.contains(34032)
                        && ids.contains(34044) && ids.contains(34045) && ids.contains(34051)
                        && ids.contains(34053) && ids.contains(34055) && ids.contains(34056));
        assertTrue("Fallen From Grace non-economic pages are junk",
                junk.contains(34020) && junk.contains(34022) && junk.contains(34032)
                        && junk.contains(34044) && junk.contains(34045) && junk.contains(34051)
                        && junk.contains(34053) && junk.contains(34055) && junk.contains(34056));
        assertTrue("explicit event props", junk.contains(25822) && junk.contains(30947)
                && junk.contains(4284) && junk.contains(24942));
        assertFalse("real equipment stays tracked", junk.contains(10499)); // Ava's assembler
        assertFalse("Blood Moon weapon stays tracked", junk.contains(33713)); // Blisterwood sickle (e)
        assertFalse("Final Dawn weapon stays tracked", junk.contains(30955)); // Arkan blade
        assertFalse("tradeable cannon parts stay tracked", junk.contains(6)); // Cannon base
    }

    @Test
    public void everyTableRowHasOnePositiveId()
    {
        Set<Integer> seen = new HashSet<>();
        for (String[] row : GameData.rows("quest_items"))
        {
            int id = Integer.parseInt(row[0]);
            assertTrue("positive id " + id, id > 0);
            assertTrue("duplicate id " + id, seen.add(id));
        }
        assertEquals(seen, GameData.byId("quest_items").keySet());
    }
}
