package com.gpmanager;

import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import javax.swing.*;
import org.junit.Before;
import org.junit.Test;

import static com.gpmanager.MilestoneTest.edt;
import static org.junit.Assert.*;

/** Interaction regressions: retain target drafts and refresh commands whose labels change. */
public class PolishInteractionTest {
    private static final long NOW = 10_000L;

    @Before public void setUp() { Json.bind(new Gson()); }

    @Test public void invalidStartTargetsKeepTheNameFieldsAndSavedPickerPage() throws Exception {
        edt(() -> {
            Sidebar panel = DirectHeaderControlsTest.panel();
            for (int i = 0; i < 8; i++) panel.engine.saveGrind("Saved route " + i, null, null, false);
            new Plans(panel).newGrind();
            Shell shell = panel.shell;
            ShellProbe.pressSheet(shell, "›");
            field(shell, "nameField").setText("Wilderness route");
            field(shell, "netField").setText("lots");
            field(shell, "timeField").setText("1h 30m");
            ShellProbe.pressSheet(shell, "Start");
            assertEquals("Start Grind", ShellProbe.sheetTitle(shell));
            assertEquals("Wilderness route", field(shell, "nameField").getText());
            assertEquals("lots", field(shell, "netField").getText());
            assertEquals("1h 30m", field(shell, "timeField").getText());
            assertTrue("saved picker stays on its page", ShellProbe.sheetButtonTexts(shell).contains("Saved route 7"));
            assertFalse(panel.engine.customActive());
            assertEquals(8, panel.engine.plans(true).size());
            field(shell, "netField").setText("5m");
            ShellProbe.pressSheet(shell, "Start");
            assertEquals("", ShellProbe.sheetTitle(shell));
            assertEquals("Wilderness route", panel.engine.session().name());
            assertEquals(Long.valueOf(5_000_000L), panel.engine.session().goal());
            assertEquals(Long.valueOf(5_400_000L), panel.engine.session().timeGoal());
            return null;
        });
    }

    @Test public void invalidMilestoneKeepsEveryTargetDraftUntilCorrectedOrCancelled() throws Exception {
        edt(() -> {
            Sidebar panel = DirectHeaderControlsTest.panel();
            panel.engine.saveTargets(1_000L, 60_000L, NOW);
            panel.engine.setMilestone(400_000L);
            TargetFreshStartTest.coins(panel.engine, NOW + 1L, 500L);
            new Plans(panel).openTargets();
            Shell shell = panel.shell;
            field(shell, "netField").setText("2m");
            field(shell, "timeField").setText("3h");
            field(shell, "milestoneField").setText("many");
            ShellProbe.pressSheet(shell, "Save");
            assertEquals("Set a Target", ShellProbe.sheetTitle(shell));
            assertEquals("2m", field(shell, "netField").getText());
            assertEquals("3h", field(shell, "timeField").getText());
            assertEquals("many", field(shell, "milestoneField").getText());
            assertEquals(Long.valueOf(1_000L), panel.engine.session().goal());
            assertEquals(Long.valueOf(60_000L), panel.engine.session().timeGoal());
            assertEquals(Long.valueOf(400_000L), panel.engine.session().milestone);
            assertEquals(500L, panel.engine.metrics(NOW + 2L).net);
            field(shell, "milestoneField").setText("500k");
            ShellProbe.pressSheet(shell, "Save");
            assertEquals("", ShellProbe.sheetTitle(shell));
            assertEquals(Long.valueOf(2_000_000L), panel.engine.session().goal());
            assertEquals(Long.valueOf(10_800_000L), panel.engine.session().timeGoal());
            assertEquals(Long.valueOf(500_000L), panel.engine.session().milestone);
            assertEquals("setting targets preserves the whole run", 500L, panel.engine.metrics(NOW + 2L).net);
            new Plans(panel).openTargets();
            field(shell, "netField").setText("bad");
            ShellProbe.pressSheet(shell, "Save");
            ShellProbe.pressSheet(shell, "Cancel");
            assertEquals("", ShellProbe.sheetTitle(shell));
            assertEquals(Long.valueOf(2_000_000L), panel.engine.session().goal());
            return null;
        });
    }

    @Test public void changingOwnerClosesAnInvalidDraftAndNewFormsUseTheNewOwner() throws Exception {
        edt(() -> {
            Sidebar panel = DirectHeaderControlsTest.panel();
            new Plans(panel).newGrind();
            field(panel.shell, "nameField").setText("Previous owner route");
            field(panel.shell, "netField").setText("invalid");
            ShellProbe.pressSheet(panel.shell, "Start");
            assertEquals("Start Grind", ShellProbe.sheetTitle(panel.shell));
            panel.suspend();
            panel.engine.restoreProfile("next-owner", new Save(), NOW);
            panel.resume();
            assertEquals("", ShellProbe.sheetTitle(panel.shell));
            new Plans(panel).newGrind();
            assertFalse(field(panel.shell, "nameField").getText().contains("Previous owner"));
            assertEquals("", field(panel.shell, "netField").getText());
            assertFalse(panel.engine.customActive());
            return null;
        });
    }

    @Test public void invalidEditTimeKeepsTheTypedNameAndExistingSavedSetup() throws Exception {
        edt(() -> {
            Sidebar panel = DirectHeaderControlsTest.panel();
            Save.Plan saved = panel.engine.saveGrind("Zulrah", 1_000L, 60_000L, true);
            new Plans(panel).editSavedGrind(saved.id());
            Shell shell = panel.shell;
            field(shell, "nameField").setText("Zulrah bowfa");
            field(shell, "netField").setText("5m");
            field(shell, "timeField").setText("forever");
            ShellProbe.pressSheet(shell, "Save");
            assertEquals("Edit Zulrah", ShellProbe.sheetTitle(shell));
            assertEquals("Zulrah bowfa", field(shell, "nameField").getText());
            assertEquals("5m", field(shell, "netField").getText());
            assertEquals("forever", field(shell, "timeField").getText());
            assertEquals("Zulrah", saved.name());
            assertEquals(Long.valueOf(1_000L), saved.goal());
            field(shell, "timeField").setText("2h");
            ShellProbe.pressSheet(shell, "Save");
            assertEquals("", ShellProbe.sheetTitle(shell));
            assertEquals("Zulrah bowfa", saved.name());
            assertEquals(Long.valueOf(5_000_000L), saved.goal());
            assertEquals(Long.valueOf(7_200_000L), saved.timeGoal());
            assertTrue(saved.favorite);
            return null;
        });
    }

    static JTextField field(Shell shell, String key) {
        JTextField found = field(shell.sheet, key);
        assertNotNull("missing field " + key, found);
        return found;
    }

    static JTextField field(Component root, String key) {
        if (root instanceof JComponent) {
            Object value = ((JComponent) root).getClientProperty(key);
            if (value instanceof JTextField) return (JTextField) value;
        }
        if (root instanceof Container) for (Component child : ((Container) root).getComponents()) {
            JTextField found = field(child, key);
            if (found != null) return found;
        }
        return null;
    }
}
