package com.gpmanager;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Menu/chat vocabulary that becomes an accounting intent; anything else stays ambiguous. */
public class InventoryConsumptionOptionTest
{
    @Test
    public void recognisesSupportedInventoryConsumeOptions()
    {
        for (String option : new String[] {"bury", "scatter", "eat", "drink", "empty", "break", "cast", "release", "teleport", "eat 1", "drink 1", "light", "offer", "tend-to"})
        {
            assertTrue(option, Signals.isSpend(option));
        }
        assertFalse(Signals.isSpend("cook"));
        assertTrue(Signals.isSpendName("light"));
        assertFalse(Signals.isSpendName("cook"));
    }

    @Test
    public void ignoresDropUseAndBankishOptions()
    {
        for (String option : new String[] {"drop", "use", "wear", "wield", "deposit", ""})
        {
            assertFalse(option, Signals.isSpend(option));
        }
        assertFalse(Signals.isSpend(null));
    }

    @Test
    public void transformOptionsArmProductionBySkill()
    {
        assertEquals("Cooking", Signals.transformSkill("cook"));
        assertEquals("Smelting", Signals.transformSkill("smelt"));
        assertEquals("Herblore", Signals.transformSkill("clean"));
        assertEquals("Fletching", Signals.transformSkill("fletch"));
        assertEquals("", Signals.transformSkill("eat"));
        assertTrue(FixtureReads.lightsFire("use", "Tinderbox -> Willow logs"));
        assertFalse(FixtureReads.lightsFire("use", "Willow logs"));
        assertTrue(FixtureReads.offersBones("use", "Dragon bones -> Altar"));
        assertTrue(Signals.isOffering("cast", "Sinister Offering"));
    }

    @Test
    public void recognisesHarvestGatherOptionsForActivityHints()
    {
        assertTrue(Signals.namesActivityOnly("pick"));
        assertTrue(Signals.namesActivityOnly("harvest"));
        assertTrue(Signals.namesActivityOnly("chop down"));
        assertTrue(Signals.namesActivityOnly("mine"));
        assertFalse(Signals.namesActivityOnly("rake"));
        assertEquals("Farming", Signals.gatherActivity("pick"));
        assertEquals("Woodcutting", Signals.gatherActivity("chop"));
        assertEquals("Mining", Signals.gatherActivity("mine"));
        assertEquals("Fishing", Signals.gatherActivity("fish"));
        assertEquals("General", Signals.gatherActivity("open"));
    }

    @Test
    public void recognisesLiveConsumptionChatMessages()
    {
        assertTrue(Signals.isChatSpend("you drink some of your prayer potion."));
        assertTrue(Signals.isChatSpend("you dig a hole and bury the bones."));
        assertTrue(Signals.isChatSpend("you eat the lobster."));
        assertTrue(Signals.isChatSpend("you scatter the ashes."));
        assertTrue(Signals.isChatSpend("the gods are very pleased with your offering."));
        assertFalse("bone-save keeps the bone: never a spend", Signals.isChatSpend("the dark lord spares your sacrifice but still rewards you."));
        assertTrue(Signals.isSpared("The Dark Lord spares your sacrifice."));
        assertFalse(Signals.isChatSpend("you pick a potato."));
        assertFalse(Signals.isChatSpend(""));
        assertFalse(Signals.isChatSpend(null));
    }
}
