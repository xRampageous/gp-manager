package com.gpmanager;

import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.widgets.Widget;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** A packed armour set is a neutral conversion, never Review. */
public class ItemSetExchangeTest
{
    private static final int ITEM_SETS_FRAME = 29556737;
    private static final int SET_LEGS = ItemID.SET_RUNE_LEGS;
    private static final int SET_SKIRT = ItemID.SET_RUNE_SKIRT;
    private static final int HELM = ItemID.RUNE_FULL_HELM;
    private static final int BODY = ItemID.RUNE_PLATEBODY;
    private static final int LEGS = ItemID.RUNE_PLATELEGS;
    private static final int SKIRT = ItemID.RUNE_PLATESKIRT;
    private static final int KITE = ItemID.RUNE_KITESHIELD;

    @Test
    public void unpackingRuneLegsIsOneProductionRow()
    {
        ProductionRecentTest.Fixture fixture = new ProductionRecentTest.Fixture(Map.of(SET_LEGS, 1L));
        fixture.engine.markContext(Context.PRODUCTION, 6, "Production");

        Transaction made = fixture.become(Map.of(HELM, 1L, BODY, 1L, LEGS, 1L, KITE, 1L));

        assertNotNull(made);
        assertEquals(TransactionType.PROCESSING, made.type());
        assertFalse(ReviewRules.needsReview(made));
        assertNotNull(ProductionRecipes.match(made.flows()));
    }

    @Test
    public void unpackingRuneSkirtIsOneProductionRow()
    {
        ProductionRecentTest.Fixture fixture = new ProductionRecentTest.Fixture(Map.of(SET_SKIRT, 1L));
        fixture.engine.markContext(Context.PRODUCTION, 6, "Production");

        Transaction made = fixture.become(Map.of(HELM, 1L, BODY, 1L, SKIRT, 1L, KITE, 1L));

        assertNotNull(made);
        assertEquals(TransactionType.PROCESSING, made.type());
        assertFalse(ReviewRules.needsReview(made));
        assertNotNull(ProductionRecipes.match(made.flows()));
    }

    @Test
    public void packingRuneComponentsIsOneProductionRow()
    {
        ProductionRecentTest.Fixture fixture = new ProductionRecentTest.Fixture(
            Map.of(HELM, 1L, BODY, 1L, LEGS, 1L, KITE, 1L));
        fixture.engine.markContext(Context.PRODUCTION, 6, "Production");

        Transaction made = fixture.become(Map.of(SET_LEGS, 1L));

        assertNotNull(made);
        assertEquals(TransactionType.PROCESSING, made.type());
        assertFalse(ReviewRules.needsReview(made));
        assertNotNull(ProductionRecipes.match(made.flows()));
    }

    @Test
    public void theUnpackMenuArmsProductionWithoutAnXpEvent()
    {
        assertEquals("Production", ActionSignals.transformSkill("Unpack"));
        assertTrue(ActionSignals.TRANSFORM.containsKey("unpack"));
    }

    @Test
    public void theRealItemSetsWindowExchangeUsesTheRecipe()
    {
        ProductionRecentTest.Fixture fixture = new ProductionRecentTest.Fixture(Map.of(SET_LEGS, 1L));
        Widget frame = LootingBagMovementTest.proxy(Widget.class, (method, args) ->
        {
            if (method.equals("isHidden")) return false;
            if (method.equals("getItemId")) return SET_LEGS;
            return null;
        });
        fixture.plugin.client = LootingBagMovementTest.proxy(Client.class, (method, args) ->
        {
            if (method.equals("getGameState")) return GameState.LOGGED_IN;
            if (method.equals("getTickCount")) return 100;
            if (method.equals("getWidget") && (int) args[0] == ITEM_SETS_FRAME) return frame;
            return null;
        });
        MenuOptionClicked event = LootingBagMovementTest.menu("Exchange", MenuAction.CC_OP,
            LootingBagMovementTest.widget(SET_LEGS, 149 << 16), "Rune armour set (lg)");
        fixture.plugin.onMenuOptionClicked(event);

        Transaction made = fixture.become(Map.of(HELM, 1L, BODY, 1L, LEGS, 1L, KITE, 1L));

        assertNotNull(made);
        assertEquals(TransactionType.PROCESSING, made.type());
        assertFalse(ReviewRules.needsReview(made));
        assertNotNull(ProductionRecipes.match(made.flows()));
        assertTrue(GpManagerPlugin.SET_IDS.contains(SET_LEGS));
        for (int id : GpManagerPlugin.SET_IDS)
            assertTrue("set " + id + " has a production recipe",
                ProductionRecipes.BY_OUTPUT.containsKey(id));
    }

    @Test
    public void representativeFamiliesSettleWithoutReview()
    {
        int[][] families = {
            {SET_LEGS, HELM, BODY, LEGS, KITE},
            {ItemID.SET_BRONZE_LEGS, ItemID.BRONZE_FULL_HELM, ItemID.BRONZE_PLATEBODY,
                ItemID.BRONZE_PLATELEGS, ItemID.BRONZE_KITESHIELD},
            {ItemID.SET_DRAGON_LEGS, ItemID.BRUT_DRAGON_FULL_HELM, ItemID.DRAGON_PLATEBODY,
                ItemID.DRAGON_PLATELEGS, ItemID.DRAGON_KITESHIELD},
            {ItemID.SET_DHIDE_GREEN, ItemID.DRAGONHIDE_BODY, ItemID.DRAGONHIDE_CHAPS,
                ItemID.DRAGON_VAMBRACES},
            {ItemID.SET_BARROWS_AHRIM, ItemID.BARROWS_AHRIM_HEAD, ItemID.BARROWS_AHRIM_BODY,
                ItemID.BARROWS_AHRIM_LEGS, ItemID.BARROWS_AHRIM_WEAPON},
            {ItemID.SET_MYSTIC_BLUE, ItemID.MYSTIC_HAT, ItemID.MYSTIC_ROBE_TOP,
                ItemID.MYSTIC_ROBE_BOTTOM, ItemID.MYSTIC_GLOVES, ItemID.MYSTIC_BOOTS}
        };
        for (int[] family : families)
        {
            Map<Integer, Long> components = new java.util.HashMap<>();
            for (int index = 1; index < family.length; index++) components.put(family[index], 1L);
            ProductionRecentTest.Fixture fixture = new ProductionRecentTest.Fixture(Map.of(family[0], 1L));
            fixture.engine.markContext(Context.PRODUCTION, 6, "Production");

            Transaction made = fixture.become(components);

            assertNotNull(made);
            assertEquals(TransactionType.PROCESSING, made.type());
            assertFalse(ReviewRules.needsReview(made));
            assertNotNull(ProductionRecipes.match(made.flows()));
        }
    }
}
