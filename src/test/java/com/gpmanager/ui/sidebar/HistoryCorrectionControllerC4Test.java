package com.gpmanager;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** C4: the real LedgerController passes a finished run's own Session to the engine. */
public class HistoryCorrectionControllerC4Test
{
    private static final long NOW = 1_700_000_000_000L;

    static
    {
        JsonCodec.bind(new Gson());
    }

    @Test
    public void theControllerCorrectsTheFinishedRunsSession() throws Exception
    {
        Fixture fixture = new Fixture();
        LedgerData.CorrectionPreview preview = onEdt(() -> fixture.controller.preview(fixture.bones.id(),
            Correction.IGNORE));
        assertNotNull(preview);
        assertTrue(preview.revision == fixture.engine.revision());

        onEdt(() ->
        {
            fixture.controller.correct(fixture.bones.id(), Correction.IGNORE, preview.revision);
            return null;
        });
        assertEquals("the real controller targets the finished run", fixture.id, fixture.engine.corrected);
        assertEquals(Correction.IGNORE, fixture.engine.saved(fixture.id).lookup(fixture.bones.id()).correction());
    }

    @Test
    public void theControllerSplitsInsideTheFinishedRunsSession() throws Exception
    {
        Fixture fixture = new Fixture();
        long[] pending = new long[3];
        LedgerData.CorrectionPreview[] previewed = new LedgerData.CorrectionPreview[1];
        onEdt(() ->
        {
            fixture.controller.split(fixture.bones.id(), (split, preview) ->
            {
                System.arraycopy(split, 0, pending, 0, split.length);
                previewed[0] = preview;
            });
            return null;
        });
        onEdt(() ->
        {
            ShellProbe.typeSheet(fixture.panel.shell, "1");
            ShellProbe.pressSheet(fixture.panel.shell, "OK");
            return null;
        });
        assertNotNull(previewed[0]);
        onEdt(() ->
        {
            fixture.controller.applySplit(fixture.bones.id(), pending, previewed[0].revision);
            return null;
        });
        assertEquals("the real controller targets the finished run", fixture.id, fixture.engine.split);
        assertEquals(1L, fixture.engine.saved(fixture.id).lookup(fixture.bones.id()).quantity(536, true));
    }

    private static final class Fixture
    {
        final Spy engine = new Spy();
        final SidebarPanel panel;
        final LedgerController controller;
        final Transaction bones;
        final String id;

        Fixture() throws Exception
        {
            engine.startCustom("Vorkath", NOW);
            bones = new Transaction(NOW + 1_000L, TransactionType.LOOT, Context.LOOT, "", "Vorkath", true,
                Collections.singletonList(new Flow(536, "Dragon bones", 2L, 1_000, 2_000L,
                    PriceSource.GRAND_EXCHANGE)), Confidence.CONFIRMED, "fixture", null);
            engine.session().addTransaction(bones, 2_000, false);
            id = engine.session().id();
            engine.finishCustom(NOW + 2_000L);
            panel = onEdt(() -> new SidebarPanel(engine, new GpManagerConfig() {}, null, null, null));
            panel.scope = new LedgerData.Entry(LedgerData.Scope.HISTORY, id, "Vorkath");
            controller = new LedgerController(panel);
        }
    }

    /** Records the session id the production controller reaches, then performs the real change. */
    private static final class Spy extends Engine
    {
        String corrected, split;

        Spy()
        {
            super(changes ->
            {
                List<Flow> flows = new ArrayList<>();
                changes.forEach((id, quantity) -> flows.add(new Flow(id, "Item " + id, quantity, 100,
                    quantity * 100)));
                return flows;
            }, new TransactionClassifier(), new GpManagerConfig() {});
        }

        @Override
        synchronized boolean correctEntries(String sessionId, Collection<String> ids, Correction decision,
            String reason)
        {
            corrected = sessionId;
            return super.correctEntries(sessionId, ids, decision, reason);
        }

        @Override
        synchronized boolean splitItem(String sessionId, String id, int identifier, long keep, String note)
        {
            split = sessionId;
            return super.splitItem(sessionId, id, identifier, keep, note);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T onEdt(java.util.concurrent.Callable<T> callable) throws Exception
    {
        Object[] result = new Object[1];
        Exception[] failure = new Exception[1];
        SwingUtilities.invokeAndWait(() ->
        {
            try
            {
                result[0] = callable.call();
            }
            catch (Exception ex)
            {
                failure[0] = ex;
            }
        });
        if (failure[0] != null) throw failure[0];
        return (T) result[0];
    }
}
