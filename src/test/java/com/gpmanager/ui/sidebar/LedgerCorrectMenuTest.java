package com.gpmanager;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nullable;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** The selected receipt's one Correct ▾ menu: its preview stays on that receipt, then applies. */
public class LedgerCorrectMenuTest
{
    private static final long T0 = 1_700_000_000_000L;

    @Test
    public void aCorrectionPreviewsOnItsReceiptThenApplies() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction bones = loot(T0 + 1_000L, 536, "Dragon bones", 2L, 3_000);
        engine.session().addTransaction(bones, 2_000, false);
        Harness harness = new Harness(engine, bones.id());
        LedgerPage page = harness.page;

        List<String> opened = onEdt(() -> LedgerPageProbe.detailTexts(page));
        // Owner 1.5.2: a one-entry group shows no list of one; only its title names it.
        assertEquals("the group title names it; nothing repeats it: " + opened, 1L,
            opened.stream().filter("Dragon bones"::equals).count());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(page));
        assertEquals("a gain can be split; Undo is always the latest correction", Arrays.asList("Gain",
            "Loss", "Neutral", "Remove entry", "Split…", "Undo latest correction"), menu);

        onEdt(() ->
        {
            LedgerPageProbe.chooseCorrection(page, "Remove entry");
            return null;
        });
        List<String> preview = onEdt(() -> LedgerPageProbe.detailTexts(page));
        assertTrue("the preview opens on the chosen receipt: " + preview, preview.contains("PREVIEW")
            && preview.contains(Fmt.exactSigned(-6_000L) + " gp"));
        assertEquals("nothing changes before Confirm", 6_000L, engine.metrics(T0 + 5_000L).net);

        assertTrue(onEdt(() -> click(page.body(), "Confirm")));
        assertEquals(0L, engine.metrics(T0 + 5_000L).net);
        assertEquals(Correction.IGNORE, engine.session().lookup(bones.id())
            .correction());
    }

    /** An ambiguous supply loss can be named Ate without changing its cost accounting. */
    @Test
    public void aSupplyLossOffersAteBesideLoss() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(24592, "Blighted anglerfish", -1L, 55, -55L)));
        food.setAction(ActionKind.SUPPLIES);
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertEquals(Arrays.asList("Gain", "Loss", "Neutral", "Remove entry", "Ate",
            "Undo latest correction"), menu);

        onEdt(() -> { LedgerPageProbe.chooseCorrection(harness.page, "Ate"); return null; });
        assertTrue("the Ate choice renames the supply row",
            onEdt(() -> harness.page.data.cost.groups).stream()
                .anyMatch(group -> "Blighted anglerfish".equals(group.name) && group.context.contains("Ate")));
    }

    /** Owner 1.1: Split shows the same preview card, with Keep and Others, before it applies. */
    @Test
    public void aSplitPreviewsOnItsReceiptThenApplies() throws Exception
    {
        JsonCodec.bind(new com.google.gson.Gson());
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction bones = loot(T0 + 1_000L, 536, "Dragon bones", 2L, 3_000);
        engine.session().addTransaction(bones, 2_000, false);
        Harness harness = new Harness(engine, bones.id());
        LedgerPage page = harness.page;

        onEdt(() ->
        {
            LedgerPageProbe.chooseCorrection(page, "Split…");
            return null;
        });
        List<String> preview = onEdt(() -> LedgerPageProbe.detailTexts(page));
        assertTrue("the split preview: " + preview, preview.contains("PREVIEW") && preview.contains("Keep")
            && preview.contains("Others") && preview.contains("After split")
            && preview.contains(Fmt.exactSigned(-3_000L) + " gp"));
        assertEquals("nothing changes before Confirm", 2L, bones.quantity(536, true));

        assertTrue(onEdt(() -> click(page.body(), "Confirm")));
        assertEquals(1L, bones.quantity(536, true));
        assertEquals(3_000L, engine.metrics(T0 + 5_000L).net);
    }

    @Test
    public void aCanonicalFinishedRunIsCorrectableWhileASavedCopyStaysReadOnly() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction bones = loot(T0 + 1_000L, 536, "Dragon bones", 2L, 3_000);
        engine.session().addTransaction(bones, 2_000, false);
        String id = engine.session().id();
        engine.finishCustom(T0 + 2_000L);
        Harness harness = new Harness(engine, bones.id());
        harness.entry = new LedgerData.Entry(LedgerData.Scope.HISTORY, id, "Vorkath",
            LedgerData.CostView.ALL, "", bones.id(), null, null, null);
        onEdt(() ->
        {
            harness.refresh();
            return null;
        });
        List<String> texts = onEdt(() -> LedgerPageProbe.detailTexts(harness.page));
        assertFalse("a canonical finished run opens its correction menu: " + texts,
            onEdt(() -> LedgerPageProbe.correctMenu(harness.page)).isEmpty());

        onEdt(() -> { LedgerPageProbe.chooseCorrection(harness.page, "Remove entry"); return null; });
        assertTrue(onEdt(() -> click(harness.page.body(), "Confirm")));
        assertEquals(Correction.IGNORE, engine.saved(id).lookup(bones.id()).correction());
        assertEquals(0L, engine.historyMetrics(id, T0 + 5_000L).net);

        Session copy = SaveCopies.copy(engine.saved(id));
        engine.saved.add(new SavedState.SavedSession("saved:" + id, copy, Collections.emptyList()));
        harness.entry = new LedgerData.Entry(LedgerData.Scope.HISTORY, "saved:" + id, "Saved copy",
            LedgerData.CostView.ALL, "", bones.id(), null, null, null);
        onEdt(() ->
        {
            harness.refresh();
            return null;
        });
        List<String> frozen = onEdt(() -> LedgerPageProbe.detailTexts(harness.page));
        assertTrue("a saved copy is frozen: " + frozen,
            onEdt(() -> LedgerPageProbe.correctMenu(harness.page)).isEmpty());
        assertFalse(frozen.stream().anyMatch(text -> text.contains("Read-only")));
    }

    @Test
    public void aLedgerCompositeOrCoinRowOffersRemoveButNoIgnore() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction cast = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(562, "Chaos rune", -4L, 100, -400L),
                new Flow(560, "Death rune", -2L, 100, -200L),
                new Flow(555, "Water rune", -4L, 4, -16L)));
        cast.setAction(ActionKind.CAST);
        engine.session().addTransaction(cast, 2_000, false);
        Transaction fee = Tx.of(T0 + 2_000L, TransactionType.CONSUMPTION, Context.GENERIC,
            "Instance fee (bank)", true, List.of(new Flow(995, "Coins", -12_500L, 1, -12_500L)));
        engine.session().addTransaction(fee, 2_000, false);
        Harness harness = new Harness(engine, cast.id());
        onEdt(() ->
        {
            harness.refresh();
            return null;
        });

        assertEquals(2, harness.page.data.cost.groups.size());
        for (Semantics.Group group : harness.page.data.cost.groups)
        {
            Table.Row row = onEdt(() -> harness.page.groupRow(group, Kit.Tone.SUPPLY));
            List<String> labels = row.menu.stream().map(menu -> menu.label)
                .collect(java.util.stream.Collectors.toList());
            assertTrue(group.name + " keeps Remove: " + labels,
                labels.stream().anyMatch(label -> label.startsWith("Remove")));
            assertFalse(group.name + " offers no Ignore: " + labels,
                labels.stream().anyMatch(label -> label.startsWith("Ignore this")));
        }
    }

    /** Owner correction: only food offers Ate; a reviewed food loss reads Ate on its receipt. */
    @Test
    public void aReviewedFoodOffersAteAndRenamesTheReceipt() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(24592, "Blighted anglerfish", -1L, 55, -55L, PriceSource.GRAND_EXCHANGE)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed food offers Ate: " + menu, menu.contains("Ate"));

        onEdt(() -> { LedgerPageProbe.chooseCorrection(harness.page, "Ate"); return null; });

        List<String> texts = onEdt(() -> LedgerPageProbe.detailTexts(harness.page));
        assertTrue("the opened receipt reads Ate: " + texts,
            texts.stream().anyMatch(text -> text.contains("Ate · ")));
        assertFalse("a decided receipt no longer offers Ate",
            onEdt(() -> LedgerPageProbe.correctMenu(harness.page)).contains("Ate"));
    }

    /** Owner correction: a reviewed rune must not offer Ate; only food does. */
    @Test
    public void aReviewedRuneOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction rune = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(557, "Earth rune", -1L, 4, -4L, PriceSource.GRAND_EXCHANGE)));
        rune.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(rune, 2_000, false);
        Harness harness = new Harness(engine, rune.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a reviewed rune offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Cavefish is an inedible fish; the name rule must not offer Ate for it. */
    @Test
    public void aReviewedCavefishOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction fish = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(25660, "Cavefish", -1L, 0, 0L, PriceSource.UNPRICED)));
        fish.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(fish, 2_000, false);
        Harness harness = new Harness(engine, fish.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("an inedible cavefish offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Guthixian root is a new edible item (Eat, Destroy) and must offer Ate. */
    @Test
    public void aReviewedGuthixianRootOffersAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(35026, "Guthixian root", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed Guthixian root offers Ate: " + menu, menu.contains("Ate"));
    }

    /** Perfect cabbage stew is a quest item (Destroy), not food. */
    @Test
    public void aReviewedPerfectCabbageStewOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction stew = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(34831, "Perfect cabbage stew", -1L, 0, 0L, PriceSource.UNPRICED)));
        stew.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(stew, 2_000, false);
        Harness harness = new Harness(engine, stew.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a quest stew offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Chicken wing is a quest bone (Drop), not food. */
    @Test
    public void aReviewedChickenWingOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction bone = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(34982, "Chicken wing", -1L, 0, 0L, PriceSource.UNPRICED)));
        bone.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(bone, 2_000, false);
        Harness harness = new Harness(engine, bone.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a quest bone offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** The live Eat action wins over an unrecognised name. */
    @Test
    public void anExactEatActionOffersAteEvenWhenTheNameIsUnknown() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction snack = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(999, "Mystery snack", -1L, 0, 0L, PriceSource.UNPRICED)));
        snack.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(snack, 2_000, false);
        Harness harness = new Harness(engine, snack.id());
        harness.page.eatsItem = id -> id == 999;

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("an exact Eat action offers Ate: " + menu, menu.contains("Ate"));
    }

    /** A non-food name that looks edible must follow the live action, not the whitelist. */
    @Test
    public void anExactNonEatActionOverridesTheFoodName() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(24592, "Blighted anglerfish", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());
        harness.page.eatsItem = id -> false;

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("an exact non-Eat action suppresses Ate: " + menu, menu.contains("Ate"));
    }

    /** Dark crab is edible and must offer Ate. */
    @Test
    public void aReviewedDarkCrabOffersAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(11936, "Dark crab", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed dark crab offers Ate: " + menu, menu.contains("Ate"));
    }

    /** Sacred eel advertises Eat, but the game refuses to eat it. */
    @Test
    public void theLiveEatGateRejectsAnInedibleEatOption()
    {
        assertTrue(LedgerPage.eats(composition("Rainbow fish", "Eat", "Drop")));
        assertFalse("the sacred eel's Eat option is refused by the game",
            LedgerPage.eats(composition("Sacred eel", "Eat", "Drop")));
        assertFalse(LedgerPage.eats(composition("Cavefish", "Drop")));
    }

    private static net.runelite.api.ItemComposition composition(String name, String... actions)
    {
        return (net.runelite.api.ItemComposition) java.lang.reflect.Proxy.newProxyInstance(
            net.runelite.api.ItemComposition.class.getClassLoader(),
            new Class<?>[] {net.runelite.api.ItemComposition.class}, (proxy, method, args) ->
            {
                if ("getName".equals(method.getName())) return name;
                if ("getInventoryActions".equals(method.getName())) return actions;
                return null;
            });
    }

    /** Rainbow fish is a cooked fish (Eat, Drop) and must offer Ate. */
    @Test
    public void aReviewedRainbowFishOffersAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(10136, "Rainbow fish", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed rainbow fish offers Ate: " + menu, menu.contains("Ate"));
    }

    /** Lobster pot is a cooking tool, not food. */
    @Test
    public void aReviewedLobsterPotOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction pot = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(301, "Lobster pot", -1L, 0, 0L, PriceSource.UNPRICED)));
        pot.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(pot, 2_000, false);
        Harness harness = new Harness(engine, pot.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a lobster pot offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Pie shell is an ingredient, not food. */
    @Test
    public void aReviewedPieShellOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction shell = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(2315, "Pie shell", -1L, 0, 0L, PriceSource.UNPRICED)));
        shell.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(shell, 2_000, false);
        Harness harness = new Harness(engine, shell.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a pie shell offers no Ate: " + menu, menu.contains("Ate"));
    }

    private static Transaction loot(long at, int itemId, String name, long quantity, int price)
    {
        return Tx.of(at, TransactionType.LOOT, Context.LOOT, "Vorkath", true,
            Collections.singletonList(new Flow(itemId, name, quantity, price, quantity * price)));
    }

    private static boolean click(java.awt.Component root, String text)
    {
        if (root instanceof javax.swing.AbstractButton && text.equals(((javax.swing.AbstractButton) root).getText()))
        {
            ((javax.swing.AbstractButton) root).doClick();
            return true;
        }
        if (root instanceof java.awt.Container)
        {
            for (java.awt.Component child : ((java.awt.Container) root).getComponents())
            {
                if (click(child, text))
                {
                    return true;
                }
            }
        }
        return false;
    }

    private static <T> T onEdt(java.util.concurrent.Callable<T> callable) throws Exception
    {
        Object[] out = new Object[1];
        Exception[] failure = new Exception[1];
        SwingUtilities.invokeAndWait(() ->
        {
            try
            {
                out[0] = callable.call();
            }
            catch (Exception ex)
            {
                failure[0] = ex;
            }
        });
        if (failure[0] != null)
        {
            throw failure[0];
        }
        @SuppressWarnings("unchecked")
        T value = (T) out[0];
        return value;
    }

    /** Recaptures on every selection, as the sidebar does, and books through the engine. */
    private static final class Harness implements LedgerPage.Actions
    {
        final Engine engine;
        final LedgerPage page;
        LedgerData.Entry entry;

        Harness(Engine engine, String transactionId) throws Exception
        {
            this.engine = engine;
            this.entry = new LedgerData.Entry(LedgerData.Scope.CURRENT_GRIND, null, null,
                LedgerData.CostView.ALL, "", transactionId, null, null, null);
            this.page = onEdt(() -> new LedgerPage(this, id -> null));
            onEdt(() ->
            {
                refresh();
                return null;
            });
        }

        @Override public void openScopeMenu(javax.swing.JComponent anchor) { }
        @Override public void costViewChanged(LedgerData.CostView view) { }
        @Override public void searchChanged(String text) { }
        /** The canonical run the open entry may correct: its finished Session or the live one. */
        String targetId()
        {
            return entry.scope == LedgerData.Scope.HISTORY ? entry.session
                : engine.session() == null ? null : engine.session().id();
        }

        /** Keeps one: the sidebar's prompt is the controller's; this answers it. */
        @Override
        public void split(String id, java.util.function.BiConsumer<long[], LedgerData.CorrectionPreview> previewed)
        {
            previewed.accept(new long[] {536, 1, 2},
                LedgerData.splitPreview(engine, targetId(), id, 536, 1L, T0 + 5_000L));
        }

        @Override
        public void applySplit(String id, long[] split, long revision)
        {
            engine.splitItem(targetId(), id, (int) split[0], split[1], "test");
        }

        @Override public void undoEdit() { }

        @Override
        public void select(@Nullable String transactionId, @Nullable String contribId,
            @Nullable String groupId)
        {
            entry = entry.withSelection(transactionId, contribId, groupId);
            refresh();
        }

        @Override
        public LedgerData.CorrectionPreview preview(String id, Correction correction)
        {
            return LedgerData.preview(engine, targetId(), id, correction, T0 + 5_000L);
        }

        @Override
        public LedgerPage.CorrectionOutcome correct(String id, Correction correction, long revision)
        {
            return engine.revision() != revision ? LedgerPage.CorrectionOutcome.STALE
                : engine.correctEntries(targetId(), java.util.List.of(id), correction, "test")
                    ? LedgerPage.CorrectionOutcome.APPLIED : LedgerPage.CorrectionOutcome.REFUSED;
        }

        @Override
        public void ate(String id)
        {
            engine.correctEntries(targetId(), java.util.List.of(id), Correction.COST, "Review decision: ATE");
            refresh();
        }


        @Override
        public void refresh()
        {
            page.apply(LedgerData.capture(engine, T0 + 5_000L, entry));
        }
    }
}
