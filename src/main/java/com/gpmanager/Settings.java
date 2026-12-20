package com.gpmanager;

import lombok.AllArgsConstructor;

import net.runelite.client.config.*;

@ConfigGroup(Settings.GROUP)
public interface Settings extends Config {
    String GROUP = "gpmanager";

    // Sections in SIDEBAR_SPEC.md §6b order; defaults are the product. Internal timing/limit knobs
    // stay hidden test seams; visible row counts are display preferences (owner, 2026-10-19).
    // Owner 2026-09-28: Tracking, Accounting, Loot display, then HUD+ and History collapsed. Key
    // names never change, so saved settings carry over whatever section shows them.
    @ConfigSection(name = "Tracking", position = 0, description = "")
    String generalSection = "generalSection";

    @ConfigSection(name = "Accounting", position = 10, description = "")
    String accountingSection = "accountingSection";

    @ConfigSection(name = "Loot display", position = 20, description = "")
    String lootSection = "lootSection";

    @ConfigSection(name = "HUD+", position = 30,
            closedByDefault = true, description = "")
    String hudLiveSection = "hudLiveSection";

    @ConfigSection(name = "History", position = 40, closedByDefault = true, description = "")
    String grindsSection = "grindsSection";

    @ConfigItem(keyName = "minimumDisplayedLootValue", name = "Minimum loot",
            position = 1,
            section = lootSection, description = "")
    default String minimumDisplayedLootValue() {
        return "0";
    }

    @ConfigItem(keyName = "showItemIcons", name = "Icons",
            position = 2, section = lootSection, description = "")
    default boolean showItemIcons() {
        return true;
    }

    @ConfigItem(keyName = "alwaysShowItems", name = "Always show items", position = 3, section = lootSection,
            description = "Exact names or * wildcards; stays visible below Minimum loot/Hidden items.")
    default String alwaysShowItems() {
        return "";
    }

    @ConfigItem(keyName = "hiddenCharges", name = "Hidden charges", position = 4, section = lootSection,
            description = "Exact weapon names or * wildcards; hides their Recent charge rows.")
    default String hiddenCharges() {
        return "";
    }

    /** Item names hidden from Recent and HUD+ only; the Ledger still books every row. */
    @ConfigItem(keyName = "hiddenItems", name = "Hidden items", position = 5, section = lootSection,
            description = "Exact names or * wildcards; Recent/HUD+ only; totals unchanged.")
    default String hiddenItems() {
        return "";
    }

    /** Items whose future bookings are ignored; remove one here to book it again. */
    @ConfigItem(keyName = "ignoredItems", name = "Ignored items",
            position = 6, section = accountingSection,
            description = "Exact names, * wildcards or weapons ignored in future bookings; remove to restore.")
    default String ignoredItems() {
        return "";
    }

    @Range(min = 1, max = 30)
    @ConfigItem(keyName = "recentRows", name = "Recent rows",
            position = 6, section = lootSection, description = "")
    default int recentRows() {
        return 15;
    }

    enum PvpView { Auto, Always }

    @ConfigItem(keyName = "pvpView", name = "PvP view",
            position = 7, section = lootSection, description = "")
    default PvpView pvpView() {
        return PvpView.Auto;
    }

    enum Size {
        Small, Normal, Large
    }

    enum Style {
        Compact, Full
    }

    @AllArgsConstructor
    enum Panel {
        AUTO_FOLD("Auto-fold"), ALWAYS_OPEN("Always open");
        final String label;

        public String toString() {
            return label;
        }
    }

    /** Bounded inspectable-detail windows (section L). */
    @AllArgsConstructor
    enum Keep {
        DAYS_30(30), DAYS_90(90), DAYS_180(180), DAYS_365(365);
        @lombok.Getter final int days;

        public String toString() {
            return days + " days";
        }
    }

    @ConfigItem(keyName = "showHud", name = "Show HUD+", position = 0,
            section = hudLiveSection, description = "")
    default boolean showHud() {
        return true;
    }

    @ConfigItem(keyName = "hudHideWhenIdle", name = "Hide when idle", position = 1,
            section = hudLiveSection, description = "")
    default boolean hudHideWhenIdle() {
        return true;
    }

    @ConfigItem(keyName = "hudTextSize", name = "Text size", position = 9,
            section = hudLiveSection, description = "")
    default Size hudTextSize() {
        return Size.Small;
    }

    @Range(min = 120, max = 320)
    @ConfigItem(keyName = "hudMaxWidth", name = "Max width",
            position = 10,
            section = hudLiveSection, description = "")
    default int hudMaxWidth() {
        return 260;
    }

    @Range(max = 100)
    @ConfigItem(keyName = "hudOpacity", name = "Background opacity", position = 11, section = hudLiveSection, description = "")
    default int hudOpacity() {
        return 75;
    }

    @ConfigItem(
            keyName = "hudTimer", name = "Timer",
            description = "tracked active time", position = 2,
            section = hudLiveSection)
    default Style hudTimer() {
        return Style.Compact;
    }

    @ConfigItem(keyName = "hudTray", name = "Item tray", position = 3, section = hudLiveSection, description = "")
    default Panel hudTray() {
        return Panel.AUTO_FOLD;
    }

    @ConfigItem(keyName = "hudCompactItems", name = "Hide item names", position = 5, section = hudLiveSection,
            description = "")
    default boolean hudCompactItems() {
        return true;
    }

    @Range(min = 1, max = 60)
    @ConfigItem(keyName = "hudTraySeconds", name = "Tray seconds",
            position = 4, section = hudLiveSection, description = "")
    default int hudTraySeconds() {
        return 5;
    }

    @ConfigItem(keyName = "reducedMotion", name = "Reduced motion",
            position = 8, section = hudLiveSection, description = "")
    default boolean reducedMotion() {
        return false;
    }

    @Range(min = 0, max = 300)
    @ConfigItem(keyName = "hudTargetWarningSeconds", name = "Countdown warning",
            position = 12, section = hudLiveSection, description = "")
    default int hudTargetWarningSeconds() {
        return 10;
    }

    @ConfigItem(
            keyName = "autoStartSession", name = "Auto tracking",
            description = "Free play",
            position = 0, section = generalSection)
    default boolean autoStartSession() {
        return true;
    }

    @ConfigItem(keyName = "autoStartOnLogin", name = "Start on login",
            position = 1, section = generalSection, description = "")
    default boolean autoStartOnLogin() {
        return true;
    }

    @ConfigItem(name = "", keyName = "stabilizationTicks", hidden = true, description = "")
    default int stabilizationTicks() {
        return 2;
    }

    /** Hardcore World GE prices learned from your own fills there, as item=price pairs. */
    @ConfigItem(name = "", keyName = "hardcorePrices", hidden = true, description = "")
    default String hardcorePrices() {
        return "";
    }

    @ConfigItem(name = "", keyName = "keepTransferAuditRows", hidden = true, description = "")
    default boolean keepTransferAuditRows() {
        return false;
    }

    /** One-time in-panel Discord invite; written on close, never on show. */
    @ConfigItem(name = "", keyName = "discordInviteSeen", hidden = true, description = "")
    default boolean discordInviteSeen() {
        return false;
    }

    @ConfigItem(name = "", keyName = "maxHistorySessions", hidden = true, description = "")
    default int maxHistorySessions() {
        return 2000;
    }

    @ConfigItem(keyName = "receiptRetentionDays", name = "Detail retention",
            position = 1, section = grindsSection, description = "")
    default Keep receiptRetentionDays() {
        return Keep.DAYS_365;
    }

    @ConfigItem(keyName = "enablePkTracking", name = "PK accounting",
            position = 2,
            section = accountingSection, description = "")
    default boolean enablePkTracking() {
        return true;
    }

    @ConfigItem(keyName = "countUncertainMixedChanges", name = "Mixed changes",
            position = 3,
            section = accountingSection, description = "")
    default boolean countUncertainMixedChanges() {
        return false;
    }

    @ConfigItem(keyName = "manualPriceOverrides", name = "Price overrides",
            position = 5,
            section = accountingSection, description = "")
    default String manualPriceOverrides() {
        return "";
    }

    @ConfigItem(keyName = "autoActivityDetection", name = "Detect activity",
            position = 2, section = generalSection, description = "")
    default boolean autoActivityDetection() {
        return true;
    }

    @Range(min = 5, max = 300)
    @ConfigItem(keyName = "activityLabelSeconds", name = "Label timeout",
            position = 3,
            section = generalSection, description = "")
    default int activityLabelSeconds() {
        return 15;
    }

    @Units(Units.MINUTES)
    @Range(max = 60)
    @ConfigItem(keyName = "afkPauseMinutes", name = "AFK pause",
            position = 4, section = generalSection, description = "")
    default int afkPauseMinutes() {
        // On by default (owner 1.5.1): only standing still pauses; skilling animates.
        return 3;
    }
}
