package com.gpmanager;

import com.gpmanager.Settings.Keep;

import net.runelite.client.config.ConfigManager;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** Settings must work through RuneLite's real proxy, including enum-valued settings. */
public class ConfigProxyCompatibilityTest
{
    @Test
    public void enumDefaultsRemainReadableThroughTheRuneLiteProxy()
    {
        Settings defaults = new Settings() {};
        Settings config = IsolatedConfigManager.create(null).getConfig(Settings.class);
        assertEquals(defaults.receiptRetentionDays(), config.receiptRetentionDays());
        assertEquals(defaults.hudTray(), config.hudTray());
        assertEquals(defaults.receiptRetentionDays(), config.receiptRetentionDays());
        assertEquals("", config.alwaysShowItems());
        assertEquals("", config.hiddenItems());
        assertEquals("", config.ignoredItems());
    }

    @Test
    public void savedEnumChoicesRemainReadableThroughTheRuneLiteProxy()
    {
        ConfigManager manager = IsolatedConfigManager.create(null);
        manager.setConfiguration(Settings.GROUP, "receiptRetentionDays", "DAYS_365");
        manager.setConfiguration(Settings.GROUP, "alwaysShowItems", "Shark, Prayer potion");
        manager.setConfiguration(Settings.GROUP, "hiddenItems", "Bones");
        manager.setConfiguration(Settings.GROUP, "ignoredItems", "Dragon bones");
        Settings config = manager.getConfig(Settings.class);
        assertEquals(Keep.DAYS_365, config.receiptRetentionDays());
        assertEquals("Shark, Prayer potion", config.alwaysShowItems());
        assertEquals("Bones", config.hiddenItems());
        assertEquals("Dragon bones", config.ignoredItems());
    }
}
