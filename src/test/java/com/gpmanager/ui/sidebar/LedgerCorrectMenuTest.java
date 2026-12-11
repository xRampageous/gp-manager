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

        Session copy = Copy.copy(engine.saved(id));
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

    /** Mushroom potato is a cooked potato (Eat, Drop) and must offer Ate. */
    @Test
    public void aReviewedMushroomPotatoOffersAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(7058, "Mushroom potato", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed mushroom potato offers Ate: " + menu, menu.contains("Ate"));
    }

    /** Potato (1942) is edible (Eat, Drop) and must offer Ate via the fallback name rule. */
    @Test
    public void aReviewedPlainPotatoOffersAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(1942, "Potato", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed plain potato offers Ate: " + menu, menu.contains("Ate"));
    }

    /** Potato with butter (6703) is edible (Eat, Drop) and must offer Ate. */
    @Test
    public void aReviewedPotatoWithButterOffersAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(6703, "Potato with butter", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed potato with butter offers Ate: " + menu, menu.contains("Ate"));
    }

    /** Potato with cheese (6705) is edible (Eat, Drop) and must offer Ate. */
    @Test
    public void aReviewedPotatoWithCheeseOffersAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(6705, "Potato with cheese", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed potato with cheese offers Ate: " + menu, menu.contains("Ate"));
    }

    /** Chilli potato (7054) is edible (Eat, Drop) and must offer Ate. */
    @Test
    public void aReviewedChilliPotatoOffersAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(7054, "Chilli potato", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed chilli potato offers Ate: " + menu, menu.contains("Ate"));
    }

    /** Egg potato (7056) is edible (Eat, Drop) and must offer Ate. */
    @Test
    public void aReviewedEggPotatoOffersAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(7056, "Egg potato", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed egg potato offers Ate: " + menu, menu.contains("Ate"));
    }

    /** Curry is a cooked bowl (Eat, Drop) and must offer Ate. */
    @Test
    public void aReviewedCurryOffersAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(2011, "Curry", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed curry offers Ate: " + menu, menu.contains("Ate"));
    }

    /** Cooked sunlight antelope is Varlamore food (Eat, Drop) and must offer Ate. */
    @Test
    public void aReviewedCookedSunlightAntelopeOffersAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(29140, "Cooked sunlight antelope", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed cooked sunlight antelope offers Ate: " + menu, menu.contains("Ate"));
    }

    /** Cooked moonlight antelope is Varlamore food (Eat, Drop) and must offer Ate. */
    @Test
    public void aReviewedCookedMoonlightAntelopeOffersAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(29143, "Cooked moonlight antelope", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed cooked moonlight antelope offers Ate: " + menu, menu.contains("Ate"));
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

    /** Pie dish is a cooking vessel (Drop), not food; the name rule must not offer Ate. */
    @Test
    public void aReviewedPieDishOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction dish = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(2313, "Pie dish", -1L, 0, 0L, PriceSource.UNPRICED)));
        dish.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(dish, 2_000, false);
        Harness harness = new Harness(engine, dish.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a pie dish offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Cake tin is a cooking vessel (Drop), not food; the name rule must not offer Ate. */
    @Test
    public void aReviewedCakeTinOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction tin = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(1887, "Cake tin", -1L, 0, 0L, PriceSource.UNPRICED)));
        tin.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(tin, 2_000, false);
        Harness harness = new Harness(engine, tin.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a cake tin offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Curry leaf is a herb (Drop), not food; the curry token must not offer Ate. */
    @Test
    public void aReviewedCurryLeafOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction leaf = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(5970, "Curry leaf", -1L, 0, 0L, PriceSource.UNPRICED)));
        leaf.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(leaf, 2_000, false);
        Harness harness = new Harness(engine, leaf.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a curry leaf offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Curry tree seed is a farming seed (Drop), not food; the curry token must not offer Ate. */
    @Test
    public void aReviewedCurryTreeSeedOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction seed = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(5286, "Curry tree seed", -1L, 0, 0L, PriceSource.UNPRICED)));
        seed.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(seed, 2_000, false);
        Harness harness = new Harness(engine, seed.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a curry tree seed offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** The hunted sunlight antelope (Tease) is not food; only the cooked dish offers Ate. */
    @Test
    public void aReviewedSunlightAntelopeOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction antelope = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(13133, "Sunlight antelope", -1L, 0, 0L, PriceSource.UNPRICED)));
        antelope.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(antelope, 2_000, false);
        Harness harness = new Harness(engine, antelope.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a sunlight antelope offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Crate of antelope meat (32632) is cargo (Drop only) and must NOT offer Ate. */
    @Test
    public void aReviewedCrateOfAntelopeMeatOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction crate = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(32632, "Crate of antelope meat", -1L, 0, 0L, PriceSource.UNPRICED)));
        crate.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(crate, 2_000, false);
        Harness harness = new Harness(engine, crate.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a crate of antelope meat offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Potato cactus (3138) is a plant (Drop) and must NOT offer Ate despite the potato token. */
    @Test
    public void aReviewedPotatoCactusOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction cactus = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(3138, "Potato cactus", -1L, 0, 0L, PriceSource.UNPRICED)));
        cactus.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(cactus, 2_000, false);
        Harness harness = new Harness(engine, cactus.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a potato cactus offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Potato seed (5318) is a seed (Drop) and must NOT offer Ate despite the potato token. */
    @Test
    public void aReviewedPotatoSeedOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction seed = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(5318, "Potato seed", -1L, 0, 0L, PriceSource.UNPRICED)));
        seed.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(seed, 2_000, false);
        Harness harness = new Harness(engine, seed.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a potato seed offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Potato sack (30947) is cosmetic headwear (Wear, Destroy) and must NOT offer Ate. */
    @Test
    public void aReviewedPotatoSackOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction sack = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(30947, "Potato sack", -1L, 0, 0L, PriceSource.UNPRICED)));
        sack.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(sack, 2_000, false);
        Harness harness = new Harness(engine, sack.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a potato sack offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Perfect potato (34827) is a quest ingredient (Destroy) and must NOT offer Ate. */
    @Test
    public void aReviewedPerfectPotatoOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction potato = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(34827, "Perfect potato", -1L, 0, 0L, PriceSource.UNPRICED)));
        potato.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(potato, 2_000, false);
        Harness harness = new Harness(engine, potato.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a perfect potato offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Cod (339) is a cooked fish (Eat, Drop) and must offer Ate via the fallback name rule. */
    @Test
    public void aReviewedCodOffersAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(339, "Cod", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed cod offers Ate: " + menu, menu.contains("Ate"));
    }

    /** Mackerel (355) is a cooked fish (Eat, Drop) and must offer Ate. */
    @Test
    public void aReviewedMackerelOffersAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(355, "Mackerel", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed mackerel offers Ate: " + menu, menu.contains("Ate"));
    }

    /** Pike (351) is a cooked fish (Eat, Drop) and must offer Ate. */
    @Test
    public void aReviewedPikeOffersAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(351, "Pike", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed pike offers Ate: " + menu, menu.contains("Ate"));
    }

    /** Haddock (32320) is a cooked fish (Eat, Drop) and must offer Ate. */
    @Test
    public void aReviewedHaddockOffersAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(32320, "Haddock", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed haddock offers Ate: " + menu, menu.contains("Ate"));
    }

    /** Halibut (32336) is a cooked fish (Eat, Drop) and must offer Ate. */
    @Test
    public void aReviewedHalibutOffersAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(32336, "Halibut", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed halibut offers Ate: " + menu, menu.contains("Ate"));
    }

    /** Paddlefish (23874) is a cooked fish (Eat, Drop) and must offer Ate. */
    @Test
    public void aReviewedPaddlefishOffersAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(23874, "Paddlefish", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed paddlefish offers Ate: " + menu, menu.contains("Ate"));
    }

    /** Crystal paddlefish (25960) is edible (Eat, Drop) and must offer Ate via the paddlefish token. */
    @Test
    public void aReviewedCrystalPaddlefishOffersAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction food = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(25960, "Crystal paddlefish", -1L, 0, 0L, PriceSource.UNPRICED)));
        food.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(food, 2_000, false);
        Harness harness = new Harness(engine, food.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertTrue("a reviewed crystal paddlefish offers Ate: " + menu, menu.contains("Ate"));
    }

    /** Raw cod (341) is uncooked (Drop) and must NOT offer Ate despite the cod token. */
    @Test
    public void aReviewedRawCodOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction fish = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(341, "Raw cod", -1L, 0, 0L, PriceSource.UNPRICED)));
        fish.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(fish, 2_000, false);
        Harness harness = new Harness(engine, fish.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a raw cod offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Raw mackerel (353) is uncooked (Drop) and must NOT offer Ate despite the mackerel token. */
    @Test
    public void aReviewedRawMackerelOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction fish = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(353, "Raw mackerel", -1L, 0, 0L, PriceSource.UNPRICED)));
        fish.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(fish, 2_000, false);
        Harness harness = new Harness(engine, fish.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a raw mackerel offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Raw pike (349) is uncooked (Drop) and must NOT offer Ate despite the pike token. */
    @Test
    public void aReviewedRawPikeOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction fish = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(349, "Raw pike", -1L, 0, 0L, PriceSource.UNPRICED)));
        fish.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(fish, 2_000, false);
        Harness harness = new Harness(engine, fish.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a raw pike offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Raw haddock (32317) is uncooked (Drop) and must NOT offer Ate despite the haddock token. */
    @Test
    public void aReviewedRawHaddockOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction fish = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(32317, "Raw haddock", -1L, 0, 0L, PriceSource.UNPRICED)));
        fish.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(fish, 2_000, false);
        Harness harness = new Harness(engine, fish.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a raw haddock offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Raw halibut (32333) is uncooked (Drop) and must NOT offer Ate despite the halibut token. */
    @Test
    public void aReviewedRawHalibutOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction fish = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(32333, "Raw halibut", -1L, 0, 0L, PriceSource.UNPRICED)));
        fish.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(fish, 2_000, false);
        Harness harness = new Harness(engine, fish.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a raw halibut offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Raw paddlefish (23872) is uncooked (Drop) and must NOT offer Ate despite the paddlefish token. */
    @Test
    public void aReviewedRawPaddlefishOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction fish = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(23872, "Raw paddlefish", -1L, 0, 0L, PriceSource.UNPRICED)));
        fish.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(fish, 2_000, false);
        Harness harness = new Harness(engine, fish.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a raw paddlefish offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Karambwanji (21394) is inedible (Drop) since 2017 and must NOT offer Ate via the karambwan token. */
    @Test
    public void aReviewedKarambwanjiOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction fish = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(21394, "Karambwanji", -1L, 0, 0L, PriceSource.UNPRICED)));
        fish.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(fish, 2_000, false);
        Harness harness = new Harness(engine, fish.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a karambwanji offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Raw karambwanji (3150) is bait (Drop) and must NOT offer Ate. */
    @Test
    public void aReviewedRawKarambwanjiOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction fish = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(3150, "Raw karambwanji", -1L, 0, 0L, PriceSource.UNPRICED)));
        fish.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(fish, 2_000, false);
        Harness harness = new Harness(engine, fish.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a raw karambwanji offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Ground cod (7528) is a quest ingredient (Drop) and must NOT offer Ate despite the cod token. */
    @Test
    public void aReviewedGroundCodOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction paste = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(7528, "Ground cod", -1L, 0, 0L, PriceSource.UNPRICED)));
        paste.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(paste, 2_000, false);
        Harness harness = new Harness(engine, paste.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("ground cod offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Part fish pie (7184) is an unfinished pie (Drop) and must NOT offer Ate despite the pie/cod tokens. */
    @Test
    public void aReviewedPartFishPieOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction pie = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(7184, "Part fish pie", -1L, 0, 0L, PriceSource.UNPRICED)));
        pie.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(pie, 2_000, false);
        Harness harness = new Harness(engine, pie.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a part fish pie offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Golden haddock (31412) is a trophy fish (Drop) and must NOT offer Ate despite the haddock token. */
    @Test
    public void aReviewedGoldenHaddockOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction trophy = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(31412, "Golden haddock", -1L, 0, 0L, PriceSource.UNPRICED)));
        trophy.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(trophy, 2_000, false);
        Harness harness = new Harness(engine, trophy.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a golden haddock offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Stuffed golden haddock (31414) is a trophy (Unstuff, Drop) and must NOT offer Ate. */
    @Test
    public void aReviewedStuffedGoldenHaddockOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction trophy = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(31414, "Stuffed golden haddock", -1L, 0, 0L, PriceSource.UNPRICED)));
        trophy.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(trophy, 2_000, false);
        Harness harness = new Harness(engine, trophy.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a stuffed golden haddock offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Haddock eye (32357) is a sailing drop (Drop) and must NOT offer Ate despite the haddock token. */
    @Test
    public void aReviewedHaddockEyeOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction eye = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(32357, "Haddock eye", -1L, 0, 0L, PriceSource.UNPRICED)));
        eye.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(eye, 2_000, false);
        Harness harness = new Harness(engine, eye.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a haddock eye offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Huge halibut (31420) is a trophy fish (Drop) and must NOT offer Ate despite the halibut token. */
    @Test
    public void aReviewedHugeHalibutOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction trophy = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(31420, "Huge halibut", -1L, 0, 0L, PriceSource.UNPRICED)));
        trophy.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(trophy, 2_000, false);
        Harness harness = new Harness(engine, trophy.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a huge halibut offers no Ate: " + menu, menu.contains("Ate"));
    }

    /** Stuffed huge halibut (31422) is a trophy (Unstuff, Drop) and must NOT offer Ate. */
    @Test
    public void aReviewedStuffedHugeHalibutOffersNoAte() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        Transaction trophy = Tx.of(T0 + 1_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(31422, "Stuffed huge halibut", -1L, 0, 0L, PriceSource.UNPRICED)));
        trophy.confidence = Confidence.UNCERTAIN;
        engine.session().addTransaction(trophy, 2_000, false);
        Harness harness = new Harness(engine, trophy.id());

        List<String> menu = onEdt(() -> LedgerPageProbe.correctMenu(harness.page));
        assertFalse("a stuffed huge halibut offers no Ate: " + menu, menu.contains("Ate"));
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
