package com.gpmanager;

import com.google.gson.Gson;
import java.util.Collections;
import javax.swing.JMenuItem;
import org.junit.Test;

import static com.gpmanager.MilestoneTest.edt;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** C3: a newer-format profile is display-only in the sidebar as well as on disk. */
public class ReadOnlyProfileC3Test
{
    static
    {
        Json.bind(new Gson());
    }

    @Test
    public void aNewerSchemaRestoreLocksTheEngineWithoutACoordinator()
    {
        Model engine = new Model(changes -> Collections.emptyList(), new TransactionClassifier(),
            new Settings() {});
        Save newer = new Save(null, new Session("Newer", 1_700_000_000_000L,
            Mode.GENERAL), Collections.emptyList());
        newer.setSchemaVersion(Save.CURRENT_SCHEMA_VERSION + 1);
        engine.restore(newer, 1_700_000_000_000L);
        assertTrue("restore itself locks on a newer schema", engine.readOnly());
    }

    @Test
    public void anOlderSchemaRestoreStaysWritable()
    {
        Model engine = new Model(changes -> Collections.emptyList(), new TransactionClassifier(),
            new Settings() {});
        Save older = new Save(null, new Session("Older", 1_700_000_000_000L,
            Mode.GENERAL), Collections.emptyList());
        older.setSchemaVersion(Save.CURRENT_SCHEMA_VERSION - 1);
        engine.restore(older, 1_700_000_000_000L);
        assertFalse("an older schema is upgraded in memory, not locked", engine.readOnly());
    }

    @Test
    public void aLockedProfileDisablesBackupAndSidebarMutations() throws Exception
    {
        Model engine = new Model(changes -> Collections.emptyList(), new TransactionClassifier(),
            new Settings() {});
        Save newer = new Save(null, new Session("Newer", 1_700_000_000_000L,
            Mode.GENERAL), Collections.emptyList());
        newer.setFormatVersion(Save.FORMAT + 1);
        engine.restore(newer, 1_700_000_000_000L);
        Persistence storage = new Persistence(null, null, null, null, engine)
        {
            @Override boolean readOnly()
            {
                return true;
            }

            @Override boolean scheduleSave()
            {
                return false;
            }
        };
        Sidebar panel = edt(() -> new Sidebar(engine, new Settings() {}, null, null, storage));

        boolean[] ran = {false};
        edt(() ->
        {
            panel.edit(() -> ran[0] = true);
            return null;
        });
        assertFalse("a locked profile refuses every sidebar mutation", ran[0]);

        JMenuItem backup = edt(() ->
        {
            for (java.awt.Component component : SidebarPanelProbe.dataMenu(panel).getComponents())
                if (component instanceof JMenuItem && "Back up profile".equals(((JMenuItem) component).getText()))
                    return (JMenuItem) component;
            return null;
        });
        assertNotNull("the gear menu is still present", backup);
        assertFalse("Back up cannot write a lossy copy of a newer save", backup.isEnabled());
    }
}
