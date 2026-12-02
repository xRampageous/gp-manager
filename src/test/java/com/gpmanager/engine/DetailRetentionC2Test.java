package com.gpmanager;

import com.gpmanager.GpManagerConfig.Retention;
import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import net.runelite.client.config.ConfigManager;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * C2: the year is the hard detail-retention cap, the four shipping windows stay, an older build's
 * Forever choice falls back to 365 days, and no archive file or archive/size action remains.
 */
public class DetailRetentionC2Test
{
    private static final long DAY = 86_400_000L;
    private static final long NOW = 1_700_000_000_000L;
    private static final int BONES = 536;
    private static final int SHARK = 385;

    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    static
    {
        JsonCodec.bind(new Gson());
    }

    private static Engine engine(Retention retention)
    {
        return new Engine(changes ->
        {
            var flows = new java.util.ArrayList<Flow>();
            changes.forEach((id, quantity) -> flows.add(new Flow(id, "Item " + id, quantity, 100, quantity * 100)));
            return flows;
        }, new TransactionClassifier(), new GpManagerConfig()
        {
            @Override public Retention receiptRetentionDays()
            {
                return retention;
            }
        });
    }

    private static Session history()
    {
        Session session = new Session("Old run", NOW - 500L * DAY, SessionMode.GENERAL);
        session.addTransaction(Tx.of(NOW - 400L * DAY, TransactionType.LOOT, Context.LOOT, "Old run", true,
            Collections.singletonList(new Flow(BONES, "Dragon bones", 3L, 1_000, 3_000L))), 2_000, false);
        session.addTransaction(Tx.of(NOW - 400L * DAY, TransactionType.CONSUMPTION, Context.GENERIC, "Old run", true,
            Collections.singletonList(new Flow(SHARK, "Shark", -2L, 385, -770L))), 2_000, false);
        session.close(NOW - 399L * DAY);
        return session;
    }

    @Test
    public void theYearIsTheHardCapAndOnlyTheFourShippingWindowsRemain()
    {
        assertEquals(4, Retention.values().length);
        assertTrue("no Forever option exists", Arrays.stream(Retention.values())
            .noneMatch(period -> period.name().contains("FOREVER") || period.getDays() <= 0));
        assertEquals(Retention.DAYS_365, new GpManagerConfig() { }.receiptRetentionDays());
    }

    @Test
    public void aStaleForeverChoiceFromAnOlderBuildFallsBackTo365Days()
    {
        ConfigManager manager = IsolatedConfigManager.create(null);
        manager.setConfiguration(GpManagerConfig.GROUP, "receiptRetentionDays", "FOREVER");
        Retention choice = manager.getConfig(GpManagerConfig.class).receiptRetentionDays();
        assertTrue("an unknown saved enum loads the 365-day default, never forever",
            choice == null || choice == Retention.DAYS_365);
    }

    @Test
    public void anOlderDetailSummaryStillShowsEveryItemForTheWholeRetainedYear() throws Exception
    {
        Engine engine = engine(Retention.DAYS_365);
        engine.restore(new SavedState(null, null, Collections.singletonList(history())), NOW);

        String id = engine.history().get(0).id();
        FixtureReads.LedgerView data = FixtureReads.ledger(engine, NOW,
            new LedgerData.Entry(LedgerData.Scope.HISTORY, id, "Old run"));
        assertTrue("every retained receipt is summarized", data.compacted && !data.detailed);
        Semantics.Group bones = null;
        for (Semantics.Group group : data.income.groups)
        {
            if (group.name.equals("Dragon bones"))
            {
                bones = group;
            }
        }
        assertNotNull("the item row outlives its individual receipts", bones);
        assertEquals(3L, bones.quantity);
        assertEquals(3_000L, bones.value);
        assertTrue("the cost item row survives too", data.cost.groups.stream()
            .anyMatch(group -> group.name.equals("Shark") && group.value == -770L));
        assertEquals("the summary reconciles to the retained income", 3_000L, data.income.total);
        assertEquals(-770L, data.cost.total);
        assertEquals(2_230L, data.net);
    }

    @Test
    public void retentionWritesNoArchiveFile() throws Exception
    {
        Engine engine = engine(Retention.DAYS_365);
        engine.restore(new SavedState(null, null, Collections.singletonList(history())), NOW);
        Path directory = temporary.newFolder().toPath();
        SessionRepository repository = new SessionRepository(new Gson(), FilepathTestSupport.root(directory),
            false);
        assertTrue(repository.save(new WriteIntent(null, repository.generation, repository.revision,
            engine.savedState(), null)));

        try (var files = Files.walk(directory))
        {
            assertFalse("no receipts.jsonl archive is written",
                files.anyMatch(path -> path.getFileName().toString().equals("receipts.jsonl")));
        }
    }
}
