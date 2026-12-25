package com.gpmanager;

import java.lang.reflect.Method;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** The visible configuration contract after legacy HUD/drop surfaces are removed. */
public class GpManagerConfigLayoutTest
{
    @Test
    public void everyConfigMethodIsBackedByARuneLiteConfigItem()
    {
        for (Method method : Settings.class.getDeclaredMethods())
        {
            assertNotNull(method.getName() + " must have @ConfigItem", method.getAnnotation(ConfigItem.class));
        }
    }

    /** Owner 2026-09-28: Tracking, Accounting, Loot display, then HUD+ and History start collapsed. */
    @Test
    public void currentSectionsHaveStableNames() throws Exception
    {
        assertSectionName("generalSection", "Tracking");
        assertSectionName("accountingSection", "Accounting");
        assertSectionName("lootSection", "Loot display");
        assertSectionName("hudLiveSection", "HUD+");
        assertSectionName("grindsSection", "History");
        assertTrue(Settings.class.getField("hudLiveSection").getAnnotation(ConfigSection.class).closedByDefault());
        assertTrue(Settings.class.getField("grindsSection").getAnnotation(ConfigSection.class).closedByDefault());
    }

    /**
     * Owner 2026-12-19 asked for short in-game help on the four filter lists again; keep it
     * concise to preserve Hub headroom, while the two policy lines the owner relies on stay.
     */
    @Test
    public void settingsCopyKeepsThePolicyLinesAndShortFilterHelp() throws Exception
    {
        assertTrue(description("autoStartSession").contains("Free play"));
        assertFalse(description("autoStartSession").contains("Overall"));
        assertTrue(description("hudTimer").contains("tracked active time"));
        for (String name : new String[] {"alwaysShowItems", "hiddenItems", "hiddenCharges", "ignoredItems"})
        {
            String text = description(name);
            assertFalse(name + " has short help", text.isEmpty());
            assertTrue(name + " explains exact names and wildcards: " + text, text.contains("wildcard"));
            assertTrue(name + " explains exact names: " + text, text.contains("Exact"));
        }
    }

    private static String description(String method) throws Exception
    {
        return Settings.class.getMethod(method).getAnnotation(ConfigItem.class).description();
    }

    /** Every saved key is pinned: regrouping may move a key, renaming one breaks saved settings. */
    @Test
    public void everyActiveConfigKeyIsPinned()
    {
        var keys = new java.util.TreeSet<String>();
        for (Method method : Settings.class.getDeclaredMethods())
        {
            ConfigItem item = method.getAnnotation(ConfigItem.class);
            if (item != null) keys.add(item.keyName());
        }
        assertEquals(new java.util.TreeSet<>(java.util.List.of(
            "activityLabelSeconds", "afkPauseMinutes", "alwaysShowItems", "autoActivityDetection",
            "autoStartOnLogin", "autoStartSession", "countUncertainMixedChanges", "discordInviteSeen",
            "enablePkTracking", "hardcorePrices", "hiddenCharges", "hiddenItems", "hudCompactItems",
            "hudHideWhenIdle", "hudMaxWidth", "hudOpacity", "hudTargetWarningSeconds", "hudTextSize",
            "hudTimer", "hudTray", "hudTraySeconds", "ignoredItems", "keepTransferAuditRows",
            "manualPriceOverrides", "maxHistorySessions", "minimumDisplayedLootValue",
            "pvpView", "receiptRetentionDays", "recentRows", "reducedMotion", "showHud",
            "showItemIcons", "stabilizationTicks")), keys);
    }

    /** Regrouping moves items between sections but never renames a key, so saved settings carry over. */
    @Test
    public void movedItemsKeepTheirKeysInTheirNewSections() throws Exception
    {
        assertIn("hiddenItems", "hiddenItems", Settings.lootSection);
        assertIn("minimumDisplayedLootValue", "minimumDisplayedLootValue", Settings.lootSection);
        assertIn("reducedMotion", "reducedMotion", Settings.hudLiveSection);
        assertIn("manualPriceOverrides", "manualPriceOverrides", Settings.accountingSection);
    }

    private static void assertIn(String method, String key, String section) throws Exception
    {
        ConfigItem item = Settings.class.getMethod(method).getAnnotation(ConfigItem.class);
        assertEquals(key, item.keyName());
        assertEquals(method, section, item.section());
    }

    @Test
    public void hudPlusAndAccountingDefaultsRemainStable()
    {
        Settings defaults = new Settings() {};
        assertEquals(2_000, defaults.maxHistorySessions());
    }

    @Test
    public void deletedSurfacesAreNotVisibleConfigMethods()
    {
        assertMissing("trackingDisplay");
        assertMissing("infoBoxView");
        assertMissing("showLiveGpDrops");
        assertMissing("gpDropPresentationPreset");
        assertMissing("feedbackStyle");
        assertMissing("enableDebugTrace");
        // Owner 1.8.0/2026-11-24: the remaining HUD presentation settings are fixed at their
        // defaults; Hide item names is deliberately back.
        assertMissing("hudTrayRows");
        assertMissing("hudSemiCompactValues");
        assertMissing("hudTrayKeeps");
        assertMissing("streakEndSeconds");
        // Retired pre-release settings are gone from the config surface entirely. The 1.8.0
        // hidden-loot lists are gone too: the Hidden items list is the only manual hide.
        assertMissing("hiddenRecentItems");
        assertMissing("hiddenRecentCharges");
        assertMissing("ironmanAlch");
        assertMissing("accountingItemFilter");
        assertMissing("ignoreUnpricedItems");
        assertMissing("minimumTransactionValue");
        assertMissing("ignoredItemIds");
        assertMissing("geBookingObserved");
        assertMissing("geSellSpentIsNet");
        assertMissing("useCurrencyProxies");
        assertMissing("useHighAlchemyFallback");
        assertMissing("applyGeSellTax");
        // Removed by SIDEBAR_SPEC.md §6b.
        assertMissing("storeOpponentNames");
        assertMissing("characterIdleDelayMillis");
        assertMissing("rowsPerPage");
        // Timing and limit knobs are fixed at their defaults (owner, 2026-09-26).
        assertMissing("correlationTicks");
        assertMissing("lootCorrelationSeconds");
        assertMissing("chargeLoadReviewMinutes");
        assertMissing("pkSupplyWindowSeconds");
        assertMissing("activityResetSeconds");
    }

    /**
     * Owner 1.8.0: the ignored-items list is a normal editable setting, so un-ignoring is done
     * there. Hiding ordinary rows belongs to the Hidden items list; Hidden charges is the charge-row
     * exception.
     */
    @Test
    public void ignoredListHasItsEditableSurface() throws Exception
    {
        assertFalse(hidden("ignoredItems"));
        assertIn("ignoredItems", "ignoredItems", Settings.accountingSection);
    }

    /** Owner 2026-11-21: Hidden charges is a normal visible Loot display setting. */
    @Test
    public void hiddenChargesIsAVisibleLootSetting() throws Exception
    {
        assertFalse(hidden("hiddenCharges"));
        assertIn("hiddenCharges", "hiddenCharges", Settings.lootSection);
    }

    private static boolean hidden(String method) throws Exception
    {
        return Settings.class.getMethod(method).getAnnotation(ConfigItem.class).hidden();
    }

    @Test
    public void theRemainingTuningKnobsAreHiddenFromTheSettingsPanel() throws Exception
    {
        for (String name : new String[] {"stabilizationTicks", "keepTransferAuditRows", "maxHistorySessions"})
        {
            assertTrue(name, Settings.class.getMethod(name).getAnnotation(ConfigItem.class).hidden());
        }
    }

    private static void assertSectionName(String fieldName, String expectedName) throws Exception
    {
        ConfigSection section = Settings.class.getField(fieldName).getAnnotation(ConfigSection.class);
        assertNotNull(fieldName, section);
        assertEquals(expectedName, section.name());
    }

    private static void assertMissing(String methodName)
    {
        try
        {
            Settings.class.getMethod(methodName);
            throw new AssertionError(methodName + " should be removed from visible configuration");
        }
        catch (NoSuchMethodException expected)
        {
            // Expected after Checkpoint 1.3 deletion.
        }
    }

}
