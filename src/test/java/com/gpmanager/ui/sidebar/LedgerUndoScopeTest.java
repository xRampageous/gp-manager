package com.gpmanager;

import com.google.gson.Gson;
import java.awt.Component;
import java.util.Collections;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Owner 2026-10-01 (F01): undo mutates the live run only. Historical and Today scopes
 * disable it, and a menu opened while Current cannot mutate after a scope or owner switch.
 */
public class LedgerUndoScopeTest
{
    static
    {
        JsonCodec.bind(new Gson());
    }

    private static final long NOW = 1_700_000_000_000L;

    @Test
    public void aCanonicalFinishedRunsCorrectionUndoIsEnabledButRawUndoStaysLiveOnly()
    {
        Fixture fixture = new Fixture();
        fixture.engine.startCustom("Past", NOW);
        fixture.engine.session().addTransaction(Tx.of(NOW + 1_000L, TransactionType.LOOT, Context.LOOT,
            "Past", true, java.util.Collections.singletonList(new Flow(536, "Dragon bones", 2L, 1_000, 2_000L))),
            2_000, false);
        String id = fixture.engine.session().id();
        fixture.engine.finishCustom(NOW + 2_000L);
        fixture.apply(LedgerData.Entry.current().withScope(LedgerData.Scope.HISTORY, id, "Past"));

        JPopupMenu menu = fixture.page().moreMenu();
        assertTrue(undo(menu, "Undo latest correction").isEnabled());
        assertFalse("a finished Ledger has no raw last-change undo", undo(menu, "Undo last change").isEnabled());
        assertFalse(undo(menu, "Restore last undo").isEnabled());
        undo(menu, "Undo latest correction").doClick();
        assertEquals(1, fixture.engine.corrections);
    }

    @Test
    public void historicalAndTodayDisableUndoWhileCurrentEnablesIt()
    {
        Fixture fixture = new Fixture();
        fixture.apply(LedgerData.Entry.current());
        JPopupMenu current = fixture.page().moreMenu();
        assertTrue(undo(current, "Undo latest correction").isEnabled());
        assertTrue(undo(current, "Undo last change").isEnabled());
        assertTrue(undo(current, "Restore last undo").isEnabled());

        fixture.apply(LedgerData.Entry.current().withScope(LedgerData.Scope.HISTORY, "past-run", "Past run"));
        JPopupMenu historical = fixture.page().moreMenu();
        assertFalse(undo(historical, "Undo latest correction").isEnabled());
        assertFalse(undo(historical, "Undo last change").isEnabled());
        assertFalse(undo(historical, "Restore last undo").isEnabled());

        fixture.apply(LedgerData.Entry.current().withScope(LedgerData.Scope.TODAY, null, null));
        assertFalse(undo(fixture.page().moreMenu(), "Undo last change").isEnabled());
    }

    @Test
    public void aStaleMenuCannotMutateAfterAScopeSwitch()
    {
        Fixture fixture = new Fixture();
        fixture.apply(LedgerData.Entry.current());
        JMenuItem undoLast = undo(fixture.page().moreMenu(), "Undo last change");
        assertTrue(undoLast.isEnabled());

        fixture.apply(LedgerData.Entry.current().withScope(LedgerData.Scope.HISTORY, "past-run", "Past run"));
        undoLast.doClick();

        assertEquals("an open menu must not undo across a scope switch", 0, fixture.engine.lastChanges);
    }

    @Test
    public void currentScopeStillUndoesAllThreeOperations()
    {
        Fixture fixture = new Fixture();
        fixture.apply(LedgerData.Entry.current());
        undo(fixture.page().moreMenu(), "Undo latest correction").doClick();
        undo(fixture.page().moreMenu(), "Undo last change").doClick();
        undo(fixture.page().moreMenu(), "Restore last undo").doClick();

        assertEquals(1, fixture.engine.corrections);
        assertEquals(1, fixture.engine.lastChanges);
        assertEquals(1, fixture.engine.restores);
    }

    @Test
    public void anOwnerSwitchLeavesAnOpenMenuInert()
    {
        Fixture fixture = new Fixture();
        fixture.apply(LedgerData.Entry.current());
        JMenuItem undoLast = undo(fixture.page().moreMenu(), "Undo last change");

        fixture.engine.restoreProfile("profile-b", new SavedState(), NOW + 1_000L);
        undoLast.doClick();

        assertEquals("an open menu must not undo another owner's run", 0, fixture.engine.lastChanges);
    }

    private static JMenuItem undo(JPopupMenu menu, String text)
    {
        for (Component component : menu.getComponents())
        {
            if (component instanceof JMenuItem && text.equals(((JMenuItem) component).getText()))
            {
                return (JMenuItem) component;
            }
        }
        throw new AssertionError("missing menu item: " + text);
    }

    private static final class Fixture
    {
        final UndoSpy engine = new UndoSpy();
        final SidebarPanel panel;

        Fixture()
        {
            try
            {
                SidebarPanel[] holder = new SidebarPanel[1];
                SwingUtilities.invokeAndWait(() -> holder[0] = new SidebarPanel(engine, new GpManagerConfig() {}, null, null, null));
                panel = holder[0];
            }
            catch (Exception ex)
            {
                throw new AssertionError(ex);
            }
            engine.ensureSession(NOW);
        }

        LedgerPage page()
        {
            return panel.ledger;
        }

        void apply(LedgerData.Entry entry)
        {
            panel.scope = entry;
            panel.ledger.apply(LedgerData.capture(engine, NOW + 10L, entry));
        }
    }

    /** Counts the engine mutations the controller would perform. */
    private static final class UndoSpy extends Engine
    {
        int corrections;
        int lastChanges;
        int restores;

        UndoSpy()
        {
            super(deltas -> Collections.emptyList(), new TransactionClassifier(), new GpManagerConfig() {});
        }

        @Override
        synchronized boolean undoEdit()
        {
            corrections++;
            return true;
        }

        @Override
        synchronized boolean undoEdit(String sessionId)
        {
            return undoEdit();
        }

        @Override
        synchronized Transaction undoTransaction()
        {
            lastChanges++;
            return null;
        }

        @Override
        synchronized Transaction restoreUndo()
        {
            restores++;
            return null;
        }
    }
}
