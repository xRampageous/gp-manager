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
        assertEquals(110, SavedState.CURRENT_SCHEMA_VERSION);
    }

    @Test
    public void savedGrindAndRunJsonNamesAreUnchanged()
    {
        SavedState state = new SavedState();
        SavedState.SavedGrind grind = new SavedState.SavedGrind("grind", "Vorkath", 1L, 2L, true);
        grind.setArchived(true);
        state.setSavedGrinds(List.of(grind));
        Session run = new Session("Vorkath", 10L, SessionMode.AUTO);
        run.setGrindId("grind");
        run.sessionStartAt = 20L;
        run.close(30L);
        state.history = new ArrayList<>(List.of(run));

        Map<?, ?> json = new Gson().fromJson(new Gson().toJson(state), Map.class);
        Map<?, ?> saved = (Map<?, ?>) ((List<?>) json.get("savedGrinds")).get(0);
        for (String key : new String[]{"grindId", "name", "netTargetGp", "activeTimeTargetMillis", "favorite", "archived"})
            assertTrue("SavedGrind keeps its JSON name " + key, saved.containsKey(key));
        Map<?, ?> history = (Map<?, ?>) ((List<?>) json.get("history")).get(0);
        for (String key : new String[]{"grindId", "grind", "startedAtEpochMillis", "endedAtEpochMillis", "sessionStartAt"})
            assertTrue("Session keeps its JSON name " + key, history.containsKey(key));
        assertTrue("the Activity view is read-side only",
            !json.containsKey("activity") && !json.containsKey("activities"));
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
