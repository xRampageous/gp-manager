package com.gpmanager;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class ReleaseContractTest
{
    /** The release uses save schema 110. Older saves are set aside; newer ones stay read-only. */
    @Test
    public void compactDataSchemaIsPinned()
    {
        assertEquals(110, Save.CURRENT_SCHEMA_VERSION);
    }

    @Test
    public void savedGrindAndRunJsonNamesAreUnchanged()
    {
        Save state = new Save();
        Save.Plan grind = new Save.Plan("grind", "Vorkath", 1L, 2L, true);
        grind.setArchived(true);
        state.setPlans(List.of(grind));
        Session run = new Session("Vorkath", 10L, Mode.AUTO);
        run.setGrindId("grind");
        run.startAt = 20L;
        run.close(30L);
        state.history = new ArrayList<>(List.of(run));

        Map<?, ?> json = new Gson().fromJson(new Gson().toJson(state), Map.class);
        Map<?, ?> saved = (Map<?, ?>) ((List<?>) json.get("savedGrinds")).get(0);
        for (String key : new String[]{"grindId", "name", "netTargetGp", "activeTimeTargetMillis", "favorite", "archived"})
            assertTrue("Plan keeps its JSON name " + key, saved.containsKey(key));
        Map<?, ?> history = (Map<?, ?>) ((List<?>) json.get("history")).get(0);
        for (String key : new String[]{"grindId", "grind", "startedAtEpochMillis", "endedAtEpochMillis", "sessionStartAt"})
            assertTrue("Session keeps its JSON name " + key, history.containsKey(key));
        assertTrue("the Activity view is read-side only",
            !json.containsKey("activity") && !json.containsKey("activities"));
    }

    /** Core serialized JSON field names are pinned; optional null fields are covered below. */
    @Test
    public void durableJsonFieldNamesAreUnchanged()
    {
        Gson codec = new Gson();
        assertKeys(codec.toJsonTree(new Save()),
            "formatVersion", "geCustody", "history", "profileTimeZoneId", "revision",
            "savedAtEpochMillis", "savedGrinds", "schemaVersion");
        assertKeys(codec.toJsonTree(new Save.Plan("a", "b", 1L, 2L, true)),
            "activeTimeTargetMillis", "archived", "favorite", "grindId", "name", "netTargetGp");
        assertKeys(codec.toJsonTree(new Session("x", 1000L, Mode.GENERAL)),
            "activityHint", "compactedTransactionCount", "correctionHistory", "endedAtEpochMillis",
            "grind", "id", "mode", "name", "pauseReason", "paused", "pausedAtEpochMillis", "pk",
            "rateSetMillis", "retainedCostSplitComplete", "retainedCosts", "retainedRevenue",
            "retainedSuppliesCosts", "sessionStartMillis", "startedAtEpochMillis",
            "totalPausedMillis", "transactions", "undoHistory");
        assertKeys(codec.toJsonTree(new Transaction(1000L, Kind.GAIN, Context.GENERIC, "n", "a",
            true, List.of(new Flow(995, "Coins", 1, 1, 1)), Confidence.CONFIRMED, "r", null)),
            "activityName", "confidence", "context", "correction", "correctionReason", "costs",
            "counted", "explanation", "flows", "handoffHeld", "id", "note", "revenue",
            "timestampEpochMillis", "type");
        assertKeys(codec.toJsonTree(new Flow(995, "Coins", 1, 1, 1)),
            "itemId", "itemName", "priceCapturedAtEpochMillis", "priceSource", "quantityDelta",
            "unitPrice", "valueDelta");
    }

    /** Core durable field names are pinned, including optional ones Gson omits when null. */
    @Test
    public void durableFieldNamesIncludingOptionalOnesAreUnchanged()
    {
        assertFieldNames(Save.class,
            "customSession", "formatVersion", "geCustody", "generalSession", "history",
            "lootingBag", "ownerKey", "pendingClaims", "pendingDeathReclaim", "profileTimeZoneId",
            "raidHistory", "revision", "savedAtEpochMillis", "savedGrinds", "savedSessions",
            "schemaVersion", "trackedBasis");
        assertFieldNames(Save.Plan.class,
            "activeTimeTargetMillis", "archived", "favorite", "grindId", "name", "netTargetGp");
        assertFieldNames(Session.class,
            "activeTimeTargetMillis", "activeTimeTargetPauseMillis", "activeTimeTargetSetMillis",
            "activityHint", "compactedItems", "compactedRaids", "compactedTransactionCount",
            "correctionHistory", "endedAtEpochMillis", "grind", "grindId", "id", "milestoneGp",
            "mode", "name", "pauseReason", "paused", "pausedAtEpochMillis", "pk", "profitTargetGp",
            "profitTargetSetActiveMillis", "profitTargetSetNet", "rateSetMillis", "rateStartAt",
            "restoredRateMillis", "retainedCostSplitComplete", "retainedCosts", "retainedRevenue",
            "retainedSuppliesCosts", "savedActiveMillis", "savedRateMillis", "sessionStartAt",
            "sessionStartMillis", "startedAtEpochMillis", "totalPausedMillis", "transactions",
            "undoHistory");
        assertFieldNames(Transaction.class,
            "actionKind", "activityName", "confidence", "context", "correction", "correctionReason",
            "costs", "counted", "encounterId", "explanation", "flows", "handoffHeld", "id", "note",
            "observedActionLabel", "observedSpellName", "onGround", "ownershipCorrection",
            "revenue", "sourceClaimId", "timestampEpochMillis", "type");
        assertFieldNames(Flow.class,
            "itemId", "itemName", "priceCapturedAtEpochMillis", "priceSource", "quantityDelta",
            "raid", "unitPrice", "valueDelta");
    }

    private static void assertFieldNames(Class<?> type, String... expected)
    {
        var names = new java.util.TreeSet<String>();
        for (java.lang.reflect.Field field : type.getDeclaredFields())
        {
            int mods = field.getModifiers();
            if (java.lang.reflect.Modifier.isStatic(mods) || java.lang.reflect.Modifier.isTransient(mods)
                || field.isSynthetic()) continue;
            com.google.gson.annotations.SerializedName name =
                field.getAnnotation(com.google.gson.annotations.SerializedName.class);
            names.add(name != null ? name.value() : field.getName());
        }
        assertEquals(type.getSimpleName(), new java.util.TreeSet<>(List.of(expected)), names);
    }

    private static void assertKeys(com.google.gson.JsonElement element, String... expected)
    {
        var keys = new java.util.TreeSet<String>();
        element.getAsJsonObject().keySet().forEach(keys::add);
        assertEquals(new java.util.TreeSet<>(List.of(expected)), keys);
    }

    @Test
    public void pluginIconResourceExists() throws IOException
    {
        try (InputStream in = ReleaseContractTest.class.getResourceAsStream("/profit_manager_icon.png"))
        {
            assertNotNull("plugin loads /profit_manager_icon.png via getResourceAsStream", in);
        }
    }
}
