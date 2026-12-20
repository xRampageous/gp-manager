package com.gpmanager;

import com.google.gson.Gson;
import java.util.Collections;
import javax.swing.JMenuItem;
import org.junit.Test;

import static com.gpmanager.MilestoneTest.edt;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

/** C3: a newer-format profile is display-only in the sidebar as well as on disk. */
public class ReadOnlyProfileC3Test
{
    static
    {
        Json.bind(new Gson());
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
