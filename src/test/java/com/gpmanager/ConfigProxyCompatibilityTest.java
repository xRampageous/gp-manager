package com.gpmanager;

import com.gpmanager.GpManagerConfig.Retention;

import net.runelite.client.config.ConfigManager;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** Settings must work through RuneLite's real proxy, including enum-valued settings. */
public class ConfigProxyCompatibilityTest
{
    @Test
    public void enumDefaultsRemainReadableThroughTheRuneLiteProxy()
    {
        GpManagerConfig defaults = new GpManagerConfig() {};
        GpManagerConfig config = IsolatedConfigManager.create(null).getConfig(GpManagerConfig.class);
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
        manager.setConfiguration(GpManagerConfig.GROUP, "receiptRetentionDays", "DAYS_365");
        manager.setConfiguration(GpManagerConfig.GROUP, "alwaysShowItems", "Shark, Prayer potion");
        manager.setConfiguration(GpManagerConfig.GROUP, "hiddenItems", "Bones");
        manager.setConfiguration(GpManagerConfig.GROUP, "ignoredItems", "Dragon bones");
        GpManagerConfig config = manager.getConfig(GpManagerConfig.class);
        assertEquals(Retention.DAYS_365, config.receiptRetentionDays());
        assertEquals("Shark, Prayer potion", config.alwaysShowItems());
        assertEquals("Bones", config.hiddenItems());
        assertEquals("Dragon bones", config.ignoredItems());
    }
}
