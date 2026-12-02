package com.gpmanager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;
import com.google.gson.Gson;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuAction;
import net.runelite.api.Player;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.AnimationChanged;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.SpotanimID;
import net.runelite.api.gameval.VarbitID;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Zorya's tome charge accounting (owner 2026-12-01; recordings 20261201-174536 and 20261201-220544).
 *
 * <p>A charge only moves runes into the tome (3 astral + 2 nature per charge, OSRS Wiki revision
 * 15405627), so it books nothing. Each local attack animation - 15139 for a male body, 15146 for a
 * female one - spends one charge and books its own 3/2 CAST row; the defend pose (15141) is not a
 * cast. The special attack (15140 male, 15147 female) is not counted: no recording shows it spending
 * a charge. If it does, the next Check books the difference once, but logging out first makes that
 * charge permanent (the transient count resets and the next login's first Check only seeds the
 * remaining runes). A Check only reconciles:
 * a matching count books nothing, a count that fell further than the observed attacks books the
 * difference once, and a first Check with no known count only seeds. The charge count varbit
 * ({@code CHARGES_ZORYAS_TOME_QUANTITY}, 16324) stays 0 in the owner's recording, so the game's own
 * charge and Check lines carry the count. Every item is priced explicitly (astral 146, nature 163,
 * the live golden row's prices); ticks and timestamps are fixed.
 */
public class ZoryaChargeTest
{
    private static final long T0 = ReviewFixesTest.T0;
    private static final int ASTRAL = ItemID.ASTRALRUNE, NATURE = ItemID.NATURERUNE,
        JUNK = ItemID.COAL,
        UNIT_ASTRAL = 146, UNIT_NATURE = 163;

    /** The recorded MESBOX charge line (OSRS Wiki transcript revision 15395053, 2026-12-01). */
    private static final String CHARGE_20 =
        "You charge your Zorya's tome with 60x Astral rune, 40x Nature rune. It now has 20 charges.";
    /** The Wiki transcript's singular charge line (one charge in reach). */
    private static final String CHARGE_1 =
        "You charge your Zorya's tome with 3x Astral rune, 2x Nature rune. It now has 1 charge.";
    /** The recorded GAMEMESSAGE Check line. */
    private static final String CHECK_17 = "Zorya's tome has 17 charges remaining.";
    /** A Check matching the count just learned from the charge line. */
    private static final String CHECK_20 = "Zorya's tome has 20 charges remaining.";
    /** The same Check after a pure charge: the count matches, so nothing books. */
    private static final String CHECK_21 = "Zorya's tome has 21 charges remaining.";
    /** One charge added on top of the known 20. */
    private static final String CHARGE_21 =
        "You charge your Zorya's tome with 3x Astral rune, 2x Nature rune. It now has 21 charges.";
    /** One charge refilled after it was spent: 3/2 runes and the count returns to 20. */
    private static final String RECHARGE_20 =
        "You charge your Zorya's tome with 3x Astral rune, 2x Nature rune. It now has 20 charges.";
    /** RuneLite gameval: standard, special and defend animations; standard and special spot anims. */
    private static final int ATTACK_ANIMATION = AnimationID.TFA_HUMAN_ZORYA_TOME_ATTACK,
        FEMALE_ATTACK_ANIMATION = AnimationID.TFA_HUMAN_ZORYA_TOME_ATTACK_FEMALE,
        SPECIAL_ANIMATION = AnimationID.TFA_HUMAN_ZORYA_TOME_SPECIAL_ATTACK,
        FEMALE_SPECIAL_ANIMATION = AnimationID.TFA_HUMAN_ZORYA_TOME_SPECIAL_ATTACK_FEMALE,
        DEFEND_ANIMATION = AnimationID.TFA_HUMAN_ZORYA_TOME_DEFEND,
        STANDARD_SPOT = SpotanimID.VFX_ZORYA_TOME_STANDARD_SPOTANIM,
        FEMALE_STANDARD_SPOT = SpotanimID.VFX_ZORYA_TOME_STANDARD_SPOTANIM_FEMALE,
        SPECIAL_SPOT = SpotanimID.VFX_ZORYA_TOME_SPEC_SPOTANIM,
        FEMALE_SPECIAL_SPOT = SpotanimID.VFX_ZORYA_TOME_SPEC_SPOTANIM_FEMALE;
    /** The recorded MESBOX uncharge line; the returned runes arrive in the inventory. */
    private static final String UNCHARGE = "You uncharge Zorya's tome.";
    /** A zero count is not a measurement: it must never seed or clear the known count. */
    private static final String ZERO_CHARGE =
        "You charge your Zorya's tome with 0x Astral rune, 0x Nature rune. It now has 0 charges.";
    /** A count outside the supported range is malformed chat, never a spend. */
    private static final String OVERFLOW_CHECK =
        "Zorya's tome has 999,999,999,999,999,999,999 charges remaining.";

    private LongSupplier previousClock;

    @Before public void fixedClock()
    {
        previousClock = SafeMath.clock;
        SafeMath.clock = () -> T0 + 1_000L;
    }

    @After public void restoreClock()
    {
        SafeMath.clock = previousClock;
    }

    @Test public void chargingIsNeutralBecauseTheRunesBecomeStoredCharges()
    {
        Fixture f = new Fixture();
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME_UNCHARGED));
        f.carry(InventoryID.INV, items(ASTRAL, 60, NATURE, 40));
        f.baseline();

        // The same tick: the charge message and 34727 -> 34725 with the runes gone.
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME));
        f.carry(InventoryID.INV);
        f.chat(ChatMessageType.MESBOX, CHARGE_20);
        f.settle();

        assertEquals("the runes only moved into the tome", 0L, f.net());
        assertTrue("charging must not book a CAST or any counted cost", f.counted().isEmpty());
        assertEquals(1L, f.capture().quantity(ItemID.ZORYAS_TOME));
        assertEquals("the uncharged tome is gone", 0L,
            f.capture().quantity(ItemID.ZORYAS_TOME_UNCHARGED));
    }

    @Test public void chargingOneChargeIsNeutral()
    {
        Fixture f = new Fixture();
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME_UNCHARGED));
        f.carry(InventoryID.INV, items(ASTRAL, 3, NATURE, 2));
        f.baseline();

        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME));
        f.carry(InventoryID.INV);
        f.chat(ChatMessageType.MESBOX, CHARGE_1);
        f.settle();

        assertEquals("one charge moves the runes into the tome", 0L, f.net());
        assertTrue("the singular line must not book a CAST", f.counted().isEmpty());
    }

    @Test public void aChargeLineBeforeTheContainerChangeStaysNeutral()
    {
        Fixture f = new Fixture();
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME_UNCHARGED));
        f.carry(InventoryID.INV, items(ASTRAL, 60, NATURE, 40));
        f.baseline();

        // The message box can arrive before the client applies the same action's item change.
        f.chat(ChatMessageType.MESBOX, CHARGE_20);
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME));
        f.carry(InventoryID.INV);
        f.settle();

        assertEquals("a charge is neutral whichever callback lands first", 0L, f.net());
        assertTrue("charging must not book a CAST or any counted cost", f.counted().isEmpty());
    }

    /**
     * Owner live 2026-12-02: loading a charge after the rune loss had settled booked a phantom
     * CAST, then the stored runes as an equal gain. The Charge click is the pre-settle custody
     * evidence; the late line must stay neutral and leave the twenty charges the tome now holds.
     */
    @Test public void aChargeLineAfterTheRuneLossSettlesIsNeutral()
    {
        Fixture f = new Fixture();
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME_UNCHARGED));
        f.carry(InventoryID.INV, items(ASTRAL, 60, NATURE, 40));
        f.baseline();

        f.chargeClick();
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME));
        f.carry(InventoryID.INV);
        f.settle();
        assertTrue("the Charge click makes the rune loss custody, not a cast",
            f.counted().isEmpty());
        assertEquals("the rune loss is neutral before the late line", 0L, f.net());

        f.ticks(2);
        f.chat(ChatMessageType.MESBOX, CHARGE_20);
        f.ticks(2);

        assertTrue("the late charge line leaves no counted row", f.counted().isEmpty());
        assertEquals("the late charge line is neutral", 0L, f.net());
        assertEquals("death ownership still captures the twenty charges", 60L,
            f.deathCapture().quantity(ASTRAL));
        assertEquals(40L, f.deathCapture().quantity(NATURE));
    }

    /** The same late order when a known 20 is topped up to 21: the 3/2 loss is custody too. */
    @Test public void aLateRechargeAfterAKnownCountIsNeutral()
    {
        Fixture f = charged();
        f.carry(InventoryID.INV, items(ASTRAL, 3, NATURE, 2));
        f.baseline();

        f.chargeClick();
        f.carry(InventoryID.INV);
        f.settle();
        assertTrue("the Charge click makes the recharge rune loss custody",
            f.counted().isEmpty());
        assertEquals(0L, f.net());

        f.ticks(2);
        f.chat(ChatMessageType.MESBOX, CHARGE_21);
        f.ticks(2);

        assertTrue("the late recharge leaves no counted row", f.counted().isEmpty());
        assertEquals("the late recharge is neutral", 0L, f.net());
        assertEquals("death ownership now captures twenty-one charges", 63L,
            f.deathCapture().quantity(ASTRAL));
        assertEquals(42L, f.deathCapture().quantity(NATURE));
    }

    @Test public void aFirstCheckKeepsAnUnsettledPickup()
    {
        Fixture f = new Fixture();
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME));
        f.carry(InventoryID.INV);
        f.baseline();

        // A pickup is still inside the stabilization window when the first Check arrives.
        f.carry(InventoryID.INV, items(JUNK, 1));
        f.engine.markDirty(); f.engine.processIfDirty(f.capture(), f.at, null);

        f.chat(ChatMessageType.GAMEMESSAGE, CHECK_17);
        f.ticks(3);

        List<Transaction> rows = f.counted();
        assertEquals("the pending pickup still books after the Check seed", 1, rows.size());
        assertEquals("the pickup keeps its own value", 100L, f.net());
    }

    @Test public void aFirstCheckWithALiveVarbitDoesNotDoubleSeedTheBaseline()
    {
        Fixture f = new Fixture();
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME));
        f.carry(InventoryID.INV);
        f.varbits.put(VarbitID.CHARGES_ZORYAS_TOME_QUANTITY, 20);
        f.baseline();

        f.chat(ChatMessageType.GAMEMESSAGE, CHECK_17);
        f.settle();

        assertEquals("a live varbit must not be seeded twice", 0L, f.net());
        assertTrue("the live varbit already put its runes in the baseline; seeding again would double them",
            f.counted().isEmpty());
        assertEquals("the live varbit stock is untouched", 60L, f.capture().quantity(ASTRAL));
        assertEquals(40L, f.capture().quantity(NATURE));
    }

    @Test public void aFirstCheckWithALiveVarbitStillBooksTheCastsWhenTheVarbitFalls()
    {
        Fixture f = new Fixture();
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME));
        f.carry(InventoryID.INV);
        f.varbits.put(VarbitID.CHARGES_ZORYAS_TOME_QUANTITY, 20);
        f.baseline();

        f.chat(ChatMessageType.GAMEMESSAGE, CHECK_17);
        f.settle();
        f.varbits.put(VarbitID.CHARGES_ZORYAS_TOME_QUANTITY, 17);
        f.settle();

        List<Transaction> rows = f.counted();
        assertEquals("the live varbit's fall still books the casts", 1, rows.size());
        assertEquals(9L, rows.get(0).quantity(ASTRAL, false));
        assertEquals(6L, rows.get(0).quantity(NATURE, false));
        assertEquals(-2_292L, f.net());
    }

    /** The gameval pins: 15139 is the attack, 15141 the defend pose (never a charge). */
    @Test public void theAttackAndDefendAnimationsAreTheGamevalsOnes()
    {
        assertEquals(15_139, AnimationID.TFA_HUMAN_ZORYA_TOME_ATTACK);
        assertEquals(15_140, AnimationID.TFA_HUMAN_ZORYA_TOME_SPECIAL_ATTACK);
        assertEquals(15_141, AnimationID.TFA_HUMAN_ZORYA_TOME_DEFEND);
        assertEquals(15_146, AnimationID.TFA_HUMAN_ZORYA_TOME_ATTACK_FEMALE);
        assertEquals(15_147, AnimationID.TFA_HUMAN_ZORYA_TOME_SPECIAL_ATTACK_FEMALE);
        assertEquals(ATTACK_ANIMATION, AnimationID.TFA_HUMAN_ZORYA_TOME_ATTACK);
        assertEquals(FEMALE_ATTACK_ANIMATION, AnimationID.TFA_HUMAN_ZORYA_TOME_ATTACK_FEMALE);
        assertEquals(SPECIAL_ANIMATION, AnimationID.TFA_HUMAN_ZORYA_TOME_SPECIAL_ATTACK);
        assertEquals(FEMALE_SPECIAL_ANIMATION, AnimationID.TFA_HUMAN_ZORYA_TOME_SPECIAL_ATTACK_FEMALE);
        assertEquals(DEFEND_ANIMATION, AnimationID.TFA_HUMAN_ZORYA_TOME_DEFEND);
        assertEquals(4_433, SpotanimID.VFX_ZORYA_TOME_STANDARD_SPOTANIM);
        assertEquals(4_435, SpotanimID.VFX_ZORYA_TOME_STANDARD_SPOTANIM_FEMALE);
        assertEquals(4_432, SpotanimID.VFX_ZORYA_TOME_SPEC_SPOTANIM);
        assertEquals(4_434, SpotanimID.VFX_ZORYA_TOME_SPEC_SPOTANIM_FEMALE);
    }

    @Test public void aPureChargeAfterAKnownCountBooksNothing()
    {
        for (boolean chatFirst : new boolean[] {true, false})
        {
            Fixture f = charged();
            f.carry(InventoryID.INV, items(ASTRAL, 3, NATURE, 2));
            f.baseline();
            if (chatFirst)
            {
                f.chat(ChatMessageType.MESBOX, CHARGE_21);
                f.carry(InventoryID.INV);
            }
            else
            {
                f.carry(InventoryID.INV);
                f.chat(ChatMessageType.MESBOX, CHARGE_21);
            }
            f.settle();

            assertTrue("a pure charge books no row in either callback order",
                f.counted().isEmpty());
            assertEquals("the charge only moves the runes into the tome", 0L, f.net());

            f.chat(ChatMessageType.GAMEMESSAGE, CHECK_21);
            f.settle();
            assertTrue("a Check matching the count still books nothing", f.counted().isEmpty());
            assertEquals(0L, f.net());
        }
    }

    @Test public void eachAttackBooksOneThreeAndTwoCastRow()
    {
        Fixture f = charged();
        f.attack();

        List<Transaction> rows = f.counted();
        assertEquals("one attack books exactly one receipt", 1, rows.size());
        Transaction cast = rows.get(0);
        assertEquals(TransactionType.CONSUMPTION, cast.type());
        assertEquals(ActionKind.CAST, cast.action());
        assertEquals("the cast spends the tome's three astral runes", 3L,
            cast.quantity(ASTRAL, false));
        assertEquals("the cast spends the tome's two nature runes", 2L,
            cast.quantity(NATURE, false));
        assertEquals(-(3L * UNIT_ASTRAL + 2L * UNIT_NATURE), cast.net());
        assertEquals(-764L, f.net());
    }

    @Test public void aFemaleAttackBooksOneThreeAndTwoCastRow()
    {
        Fixture f = charged();
        f.animate(FEMALE_ATTACK_ANIMATION); f.settle();

        List<Transaction> rows = f.counted();
        assertEquals("a female-body attack books exactly one receipt", 1, rows.size());
        Transaction cast = rows.get(0);
        assertEquals(TransactionType.CONSUMPTION, cast.type());
        assertEquals(ActionKind.CAST, cast.action());
        assertEquals("the cast spends the tome's three astral runes", 3L,
            cast.quantity(ASTRAL, false));
        assertEquals("the cast spends the tome's two nature runes", 2L,
            cast.quantity(NATURE, false));
        assertEquals(-764L, f.net());
    }

    /**
     * Owner 2026-12-02: the attack row names the consumed tome charges ("Zorya's tome ×2"), not a
     * bare "Cast", and its opened detail names the runes ("Runes") instead of repeating the action.
     * The booked amounts and entries stay exactly as before.
     */
    @Test public void anAttackRowNamesTheTomeAndItsDetailTheRunes() throws Exception
    {
        Fixture f = charged();
        f.attack(); f.attack();

        List<Transaction> rows = f.counted();
        assertEquals("each attack still books its own receipt", 2, rows.size());
        long value = 2L * (3L * UNIT_ASTRAL + 2L * UNIT_NATURE);
        assertEquals("the booked amount is unchanged",
            -value, rows.stream().mapToLong(Transaction::net).sum());

        Semantics.Result result = SemanticProbe.capture(rows, List.of(), "", null);
        assertEquals(1, result.groups.size());
        Semantics.Group group = result.groups.get(0);
        assertEquals("the row names the consumed tome, not a bare Cast",
            "Zorya's tome", group.name);
        assertEquals("its second line keeps the composition", "2 rune types", group.context);
        assertEquals(2, group.count);
        assertEquals("the group total is unchanged", -value, group.value);

        LiveSnapshot live = LiveSnapshot.capture(f.engine, f.at + 600L, null);
        LiveSnapshot.Recent row = live.recent.stream()
            .filter(candidate -> "Zorya's tome".equals(candidate.name))
            .findFirst().orElseThrow(AssertionError::new);
        assertEquals("Recent shows the charges it spent", Fmt.times(2), row.qty);
    }

    @Test public void maleAndFemaleAttackAnimationsInOneTickBookOneRow()
    {
        Fixture f = charged();
        f.animate(ATTACK_ANIMATION); f.animate(FEMALE_ATTACK_ANIMATION); f.settle();

        List<Transaction> rows = f.counted();
        assertEquals("one tick is one attack whichever body animation lands", 1, rows.size());
        assertEquals(3L, rows.get(0).quantity(ASTRAL, false));
        assertEquals(2L, rows.get(0).quantity(NATURE, false));
        assertEquals("the second body animation must not spend another charge", -764L, f.net());
    }

    @Test public void anotherPlayersAttackAnimationBooksNothing()
    {
        Fixture f = charged();
        Player other = LootingBagMovementTest.proxy(Player.class, (method, args) ->
            "getAnimation".equals(method) ? ATTACK_ANIMATION : null);
        AnimationChanged event = new AnimationChanged();
        event.setActor(other);
        f.plugin.onAnimationChanged(event);
        f.settle();

        assertTrue("another player's cast never spends our charges", f.counted().isEmpty());
        assertEquals(0L, f.net());
    }

    @Test public void threeAttacksBookThreeRowsWhileTheDefendAnimationBooksNothing()
    {
        Fixture f = charged();
        f.attack(); f.attack(); f.attack();

        List<Transaction> rows = f.counted();
        assertEquals("each attack books its own cast", 3, rows.size());
        for (Transaction row : rows)
        {
            assertEquals(TransactionType.CONSUMPTION, row.type());
            assertEquals(ActionKind.CAST, row.action());
            assertEquals(3L, row.quantity(ASTRAL, false));
            assertEquals(2L, row.quantity(NATURE, false));
        }
        assertEquals("three casts spend nine astral runes", 9L, castQuantity(rows, ASTRAL));
        assertEquals("three casts spend six nature runes", 6L, castQuantity(rows, NATURE));
        assertEquals(-2_292L, f.net());

        int before = f.counted().size(); long net = f.net();
        f.animate(DEFEND_ANIMATION); f.settle();
        assertEquals("the defend pose is not a cast", before, f.counted().size());
        assertEquals(net, f.net());
    }

    /**
     * Owner live 2026-12-02: the tome works like the Eye of Ayak. A bare attack books its charge
     * with no Check, no Charge click and no MESBOX count, whether or not the item is charged.
     */
    @Test public void aBareChargedTomeAttackBooksOneChargeWithoutAnyCount()
    {
        Fixture f = bare(ItemID.ZORYAS_TOME);
        f.attack();
        assertBareCharge(f, 1);
    }

    @Test public void aBareUnchargedTomeAttackBooksOneChargeWithoutChargingIt()
    {
        Fixture f = bare(ItemID.ZORYAS_TOME_UNCHARGED);
        f.attack();
        assertBareCharge(f, 1);
    }

    @Test public void twoBareAttacksBookTwoChargeRows()
    {
        Fixture f = bare(ItemID.ZORYAS_TOME);
        f.attack(); f.attack();

        List<Transaction> rows = f.counted();
        assertEquals("each bare attack books its own charge", 2, rows.size());
        for (Transaction row : rows)
        {
            assertEquals(TransactionType.CONSUMPTION, row.type());
            assertEquals(ActionKind.CAST, row.action());
            assertEquals(3L, row.quantity(ASTRAL, false));
            assertEquals(2L, row.quantity(NATURE, false));
        }
        assertEquals(-1_528L, f.net());
    }

    @Test public void maleAndFemaleBareAttackAnimationsInOneTickBookOneRow()
    {
        Fixture f = bare(ItemID.ZORYAS_TOME);
        f.animate(ATTACK_ANIMATION); f.animate(FEMALE_ATTACK_ANIMATION); f.settle();
        assertBareCharge(f, 1);
    }

    @Test public void theSpecialAttackAnimationBooksOneRow()
    {
        Fixture f = bare(ItemID.ZORYAS_TOME);
        f.animate(SPECIAL_ANIMATION); f.settle();
        assertBareCharge(f, 1);
    }

    @Test public void theFemaleSpecialAttackAnimationBooksOneRow()
    {
        Fixture f = bare(ItemID.ZORYAS_TOME);
        f.animate(FEMALE_SPECIAL_ANIMATION); f.settle();
        assertBareCharge(f, 1);
    }

    @Test public void aStandardSpotAnimAloneBooksOneRow()
    {
        Fixture f = bare(ItemID.ZORYAS_TOME);
        f.graphic(STANDARD_SPOT); f.settle();
        assertBareCharge(f, 1);
    }

    @Test public void theFemaleStandardSpotAnimAloneBooksOneRow()
    {
        Fixture f = bare(ItemID.ZORYAS_TOME);
        f.graphic(FEMALE_STANDARD_SPOT); f.settle();
        assertBareCharge(f, 1);
    }

    @Test public void standardAnimationAndStandardSpotAnimInOneTickBookOneRow()
    {
        Fixture f = bare(ItemID.ZORYAS_TOME);
        f.animate(ATTACK_ANIMATION); f.graphic(STANDARD_SPOT); f.settle();
        assertBareCharge(f, 1);
    }

    @Test public void specialAnimationAndSpecialSpotAnimInOneTickBookOneRow()
    {
        Fixture f = bare(ItemID.ZORYAS_TOME);
        f.animate(SPECIAL_ANIMATION); f.graphic(SPECIAL_SPOT); f.settle();
        assertBareCharge(f, 1);
    }

    @Test public void threeBuffedSpotAnimsOnSuccessiveTwoTickCastsBookThreeRows()
    {
        Fixture f = bare(ItemID.ZORYAS_TOME);
        f.graphic(STANDARD_SPOT); f.tick += 2;
        f.graphic(STANDARD_SPOT); f.tick += 2;
        f.graphic(STANDARD_SPOT); f.settle();
        assertBareCharge(f, 3);
    }

    @Test public void aSpecialFollowedByFiveBuffedCastsBooksSixRows()
    {
        Fixture f = bare(ItemID.ZORYAS_TOME);
        f.animate(SPECIAL_ANIMATION); f.graphic(SPECIAL_SPOT);
        for (int cast = 0; cast < 5; cast++) { f.tick += 2; f.graphic(STANDARD_SPOT); }
        f.settle();
        assertBareCharge(f, 6);
    }

    @Test public void theBareDefendPoseBooksNothing()
    {
        Fixture f = bare(ItemID.ZORYAS_TOME);
        f.animate(DEFEND_ANIMATION); f.settle();
        assertTrue(f.counted().isEmpty());
        assertEquals(0L, f.net());
    }

    /** A later count line must not book the already-estimated charges again or add a gain. */
    @Test public void aLateCountLineAfterBareAttacksAddsNoPhantomOrDoubleBooking()
    {
        Fixture f = bare(ItemID.ZORYAS_TOME);
        f.attack(); f.attack();
        long net = f.net();

        f.ticks(2);
        f.chat(ChatMessageType.MESBOX, CHARGE_20);
        f.ticks(2);
        assertEquals("the late charge line adds no counted row", 2, f.counted().size());
        assertEquals("the late charge line adds no gain", net, f.net());

        f.chat(ChatMessageType.GAMEMESSAGE, CHECK_20);
        f.ticks(2);
        assertEquals("the matching Check adds no row", 2, f.counted().size());
        assertEquals("the matching Check adds no gain or loss", net, f.net());
    }

    /** The bare estimated row keeps the owner-approved 2c09b04e display. */
    @Test public void aBareAttackRowNamesTheTomeAndItsDetailTheRunes() throws Exception
    {
        Fixture f = bare(ItemID.ZORYAS_TOME);
        f.attack(); f.attack();

        List<Transaction> rows = f.counted();
        assertEquals(2, rows.size());
        Semantics.Result result = SemanticProbe.capture(rows, List.of(), "", null);
        assertEquals(1, result.groups.size());
        Semantics.Group group = result.groups.get(0);
        assertEquals("the row names the tome", "Zorya's tome", group.name);
        assertEquals("its second line keeps the composition", "2 rune types", group.context);
        assertEquals("its detail names the runes", "Runes", group.detail);
        assertEquals("the group total is the two charges", -1_528L, group.value);

        LiveSnapshot live = LiveSnapshot.capture(f.engine, f.at + 600L, null);
        LiveSnapshot.Recent row = live.recent.stream()
            .filter(candidate -> "Zorya's tome".equals(candidate.name))
            .findFirst().orElseThrow(AssertionError::new);
        assertEquals("Recent shows the charges it spent", Fmt.times(2), row.qty);
    }

    @Test public void twoAttackAnimationsInOneTickBookOneRow()
    {
        Fixture f = charged();
        f.animate(ATTACK_ANIMATION); f.animate(ATTACK_ANIMATION); f.settle();

        List<Transaction> rows = f.counted();
        assertEquals("a duplicate animation in one tick is the same attack", 1, rows.size());
        assertEquals(3L, rows.get(0).quantity(ASTRAL, false));
        assertEquals(2L, rows.get(0).quantity(NATURE, false));
        assertEquals("the duplicate must not spend a second charge", -764L, f.net());
    }

    @Test public void aCheckAfterTrackedAttacksAddsNoExtraRow()
    {
        Fixture f = charged();
        f.attack(); f.attack(); f.attack();
        int before = f.counted().size(); long net = f.net();
        f.chat(ChatMessageType.GAMEMESSAGE, CHECK_17);
        f.settle();

        assertEquals("a Check that matches the tracked casts books nothing", before,
            f.counted().size());
        assertEquals(net, f.net());
    }

    /** A Check click and its line only read the stored count; they never clear the estimates. */
    @Test public void aCheckClickAfterBareAttacksKeepsTheEstimates()
    {
        Fixture f = bare(ItemID.ZORYAS_TOME);
        f.attack(); f.attack();
        f.checkClick();
        f.chat(ChatMessageType.GAMEMESSAGE, CHECK_17);
        f.settle();

        assertEquals("the Check read leaves both attack estimates", 2, f.counted().size());
        assertEquals(-1_528L, f.net());
    }

    /** A late Check is a stored-count reading, not a second charge booking. */
    @Test public void aCheckAfterAttacksAddsNoPhantomOrDoubleBook()
    {
        Fixture f = charged();
        f.attack(); f.attack();
        f.chat(ChatMessageType.GAMEMESSAGE, CHECK_17);
        f.settle();

        List<Transaction> rows = f.counted();
        assertEquals("the two attack estimates stay the only counted rows", 2, rows.size());
        for (Transaction row : rows)
        {
            assertEquals(3L, row.quantity(ASTRAL, false));
            assertEquals(2L, row.quantity(NATURE, false));
        }
        assertEquals(6L, castQuantity(rows, ASTRAL));
        assertEquals(4L, castQuantity(rows, NATURE));
        assertEquals(-1_528L, f.net());
    }

    @Test public void aChargeAfterTrackedAttacksAddsNoChargeRow()
    {
        Fixture f = charged();
        f.attack();
        int before = f.counted().size(); long net = f.net();

        // The next charge's runes go back in: the count returns to 20, so it is conservation.
        f.carry(InventoryID.INV, items(ASTRAL, 3, NATURE, 2));
        f.baseline();
        f.chat(ChatMessageType.MESBOX, RECHARGE_20);
        f.carry(InventoryID.INV);
        f.settle();

        assertEquals("a charge after a tracked cast books no extra cost", before,
            f.counted().size());
        assertEquals(net, f.net());
    }

    @Test public void unchargingReturnsTheRunesWithoutIncome()
    {
        Fixture f = charged();
        int rows = f.counted().size();
        long net = f.net(), income = f.income();

        // The runes come back exactly as they went in; the tome becomes uncharged again.
        f.unchargeClick();
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME_UNCHARGED));
        f.carry(InventoryID.INV, items(ASTRAL, 60, NATURE, 40));
        f.chat(ChatMessageType.MESBOX, UNCHARGE);
        f.settle();

        assertEquals("an uncharge books no income or cost row", rows, f.counted().size());
        assertEquals("an uncharge is never income", income, f.income());
        assertEquals("the returned runes replace the stored charges", net, f.net());
    }

    @Test public void aFirstCheckWithoutAKnownCountOnlySeeds()
    {
        Fixture f = new Fixture();
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME));
        f.carry(InventoryID.INV);
        f.baseline();

        f.chat(ChatMessageType.GAMEMESSAGE, CHECK_17);
        f.settle();

        assertTrue("a first Check seeds the count; it never books a phantom spend or gain",
            f.engine.session().transactions().isEmpty());
        assertEquals(0L, f.net());
    }

    @Test public void malformedAndZeroCountsChangeNothing()
    {
        Fixture f = charged();
        int rows = f.engine.session().transactions().size();
        long net = f.net(), astral = f.capture().quantity(ASTRAL),
            nature = f.capture().quantity(NATURE);

        f.chat(ChatMessageType.MESBOX, ZERO_CHARGE);
        f.settle();
        f.chat(ChatMessageType.GAMEMESSAGE, OVERFLOW_CHECK);
        f.settle();

        assertEquals("a malformed or zero count books nothing", rows,
            f.engine.session().transactions().size());
        assertEquals(net, f.net());
        assertEquals("the known count is unchanged", astral, f.capture().quantity(ASTRAL));
        assertEquals(nature, f.capture().quantity(NATURE));
    }

    @Test public void theVarbitFallbackStillCountsStoredCharges()
    {
        Fixture f = new Fixture();
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME));
        f.varbits.put(VarbitID.CHARGES_ZORYAS_TOME_QUANTITY, 100);

        Snapshot capture = f.capture();
        assertEquals("100 charges hold 300 astral runes", 300L, capture.quantity(ASTRAL));
        assertEquals("100 charges hold 200 nature runes", 200L, capture.quantity(NATURE));
    }

    @Test public void theZoryaChargesPatternMatchesTheRecordedLines()
    {
        String regex = null;
        int flags = 0;
        for (String[] row : GameData.rows("patterns"))
        {
            if ("zorya-charges".equals(row[0]))
            {
                regex = row[1];
                flags = Integer.parseInt(row[2]);
                break;
            }
        }
        assertNotNull("patterns.tsv needs a zorya-charges row for the charge and Check lines", regex);
        String source = regex.startsWith("@") ? GameData.msg(regex.substring(1)) : regex;
        Pattern pattern = Pattern.compile(source, flags);

        assertTrue("the recorded charge line", pattern.matcher(CHARGE_20).matches());
        assertTrue("the recorded Check line", pattern.matcher(CHECK_17).matches());
        assertTrue("a one-charge refill", pattern.matcher(RECHARGE_20).matches());
        assertTrue("a one-charge addition", pattern.matcher(CHARGE_21).matches());
        assertTrue("a matching Check", pattern.matcher(CHECK_21).matches());
        assertTrue("the singular charge line", pattern.matcher(CHARGE_1).matches());
        assertTrue("the singular charge line as onChatMessage normalizes it",
            pattern.matcher(CHARGE_1.toLowerCase(java.util.Locale.ROOT)).matches());
        // The seed is gated on a Check ("remaining"); a bare "has N charges" must not match.
        assertFalse("a Check without remaining is not a measurement",
            pattern.matcher("Zorya's tome has 17 charges.").matches());
        // onChatMessage lowercases every line before any handler sees it.
        assertTrue("the charge line as onChatMessage normalizes it",
            pattern.matcher(CHARGE_20.toLowerCase(java.util.Locale.ROOT)).matches());
        assertTrue("the Check line as onChatMessage normalizes it",
            pattern.matcher(CHECK_17.toLowerCase(java.util.Locale.ROOT)).matches());
        for (String unrelated : new String[] {
            "Your tome has been charged with Burnt Pages. It currently holds 1,000 charges.",
            "The banker charges your Trident of the swamp using 100x Zulrah's scales, 100x Death rune and 100x Chaos rune.",
            "You do not have enough charges.",
            "Zorya's tome has 17 charges remaining in the bank."
        })
        {
            assertFalse(unrelated, pattern.matcher(unrelated).matches());
        }
    }

    /** The owner's bare tome: no runes carried, no Check and no Charge line. */
    private static Fixture bare(int tomeId)
    {
        Fixture f = new Fixture();
        f.carry(InventoryID.WORN, wornTome(tomeId));
        f.carry(InventoryID.INV);
        f.baseline();
        return f;
    }

    private static void assertBareCharge(Fixture f, int count)
    {
        List<Transaction> rows = f.counted();
        assertEquals(count, rows.size());
        for (Transaction row : rows)
        {
            assertEquals(TransactionType.CONSUMPTION, row.type());
            assertEquals(ActionKind.CAST, row.action());
            assertEquals(3L, row.quantity(ASTRAL, false));
            assertEquals(2L, row.quantity(NATURE, false));
        }
        assertEquals(-764L * count, f.net());
    }

    /** A charged tome with a known count of 20, ready for the Check or Uncharge state. */
    private static Fixture charged()
    {
        Fixture f = new Fixture();
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME_UNCHARGED));
        f.carry(InventoryID.INV, items(ASTRAL, 60, NATURE, 40));
        f.baseline();
        f.carry(InventoryID.WORN, wornTome(ItemID.ZORYAS_TOME));
        f.carry(InventoryID.INV);
        f.chat(ChatMessageType.MESBOX, CHARGE_20);
        f.settle();
        return f;
    }

    private static long castQuantity(List<Transaction> rows, int item)
    {
        long total = 0;
        for (Transaction row : rows)
        {
            total += row.quantity(item, false);
        }
        return total;
    }

    /** The plugin's real chat + snapshot path with a fixed client, explicit ticks and prices. */
    private static final class Fixture
    {
        final Map<Integer, ItemContainer> containers = new HashMap<>();
        final Map<Integer, Integer> varbits = new HashMap<>();
        final Engine engine = engine();
        final ItemLookup lookup = new ItemLookup(null)
        {
            @Override ItemComposition composition(int id)
            {
                return ReviewFixesTest.proxy(ItemComposition.class, Map.of("getName", name(id)));
            }
        };
        final Valuation valuation = new Valuation(ReviewFixesTest.CONFIG, lookup::composition,
            (id, active) -> unit(id), id -> false, Valuation.Economy.NORMAL);
        final Client client;
        final Player player;
        final ReviewFixesTest.Plugin plugin = new ReviewFixesTest.Plugin();
        int tick = 100;
        int animation;
        long at = T0 + 2_000L;

        Fixture()
        {
            player = LootingBagMovementTest.proxy(Player.class, (method, args) ->
            {
                switch (method)
                {
                    case "getWorldLocation": return new WorldPoint(3_000, 3_000, 0);
                    case "getAnimation": return animation;
                    default: return null;
                }
            });
            client = LootingBagMovementTest.proxy(Client.class, (method, args) ->
            {
                switch (method)
                {
                    case "getItemContainer": return containers.get((int) args[0]);
                    case "getVarbitValue": return varbits.getOrDefault((int) args[0], 0);
                    case "getTickCount": return tick;
                    case "getGameState": return GameState.LOGGED_IN;
                    case "getLocalPlayer": return player;
                    case "getAccountHash": return 1L;
                    case "isClientThread": return true;
                    default: return null;
                }
            });
            plugin.engine = engine;
            plugin.client = client;
            plugin.config = ReviewFixesTest.CONFIG;
            plugin.lookup = lookup;
            plugin.containers = new SnapshotFactory(client, lookup);
            plugin.charges = new ChargeIntake(client, lookup, ReviewFixesTest.CONFIG, engine, valuation);
        }

        void carry(int container, Item... items)
        {
            containers.put(container, box(items));
        }

        void baseline()
        {
            engine.setBaseline(capture());
        }

        Snapshot capture()
        {
            return plugin.containers.capture(true, true);
        }

        Snapshot deathCapture()
        {
            return plugin.containers.captureDeathOwned();
        }

        void chat(ChatMessageType type, String text)
        {
            ChatMessage event = new ChatMessage();
            event.setType(type);
            event.setMessage(text);
            plugin.onChatMessage(event);
        }

        /** The tome's own right-click Charge option, before the rune loss and its message box. */
        void chargeClick()
        {
            plugin.charges.onMenuClick(LootingBagMovementTest.menu("Charge",
                MenuAction.ITEM_FIRST_OPTION, null, "Zorya's tome"), "charge", "zorya's tome");
        }

        /** The real Uncharge click whose returned runes are custody, never income. */
        void unchargeClick()
        {
            plugin.charges.onMenuClick(LootingBagMovementTest.menu("Uncharge",
                MenuAction.ITEM_FIRST_OPTION, null, "Zorya's tome"), "uncharge", "zorya's tome");
        }

        /** The real Check click, linking the next Check line to the worn tome. */
        void checkClick()
        {
            plugin.charges.onMenuClick(LootingBagMovementTest.menu("Check",
                MenuAction.ITEM_FIRST_OPTION, null, "Zorya's tome"), "check", "zorya's tome");
        }

        /** The local player's animation; the production subscriber reads the actor's new id. */
        void animate(int animationId)
        {
            animation = animationId;
            AnimationChanged event = new AnimationChanged();
            event.setActor(player);
            plugin.onAnimationChanged(event);
        }

        /** The local caster's spot anim; the production subscriber reads the actor's anims. */
        void graphic(int graphicId)
        {
            plugin.charges.onGraphic(graphicId, at);
        }

        /** One local attack on its own tick: the animation, then the production settle. */
        void attack()
        {
            animate(ATTACK_ANIMATION); settle(); tick++;
        }

        /** The production tick path: capture once, then settle the stabilized change. */
        Transaction settle()
        {
            Snapshot snapshot = capture();
            engine.markDirty();
            Transaction booked = null;
            for (int attempt = 0; attempt < 8 && booked == null; attempt++)
            {
                booked = engine.processIfDirty(snapshot, at, null);
                at += 600L;
            }
            return booked;
        }

        void ticks(int count)
        {
            for (int i = 0; i < count; i++)
            {
                settle();
            }
        }

        long net()
        {
            return engine.metrics(at + 600L).net;
        }

        long income()
        {
            return engine.metrics(at + 600L).income;
        }

        List<Transaction> counted()
        {
            List<Transaction> rows = new ArrayList<>();
            for (Transaction row : engine.session().transactions())
            {
                if (row.counts())
                {
                    rows.add(row);
                }
            }
            return rows;
        }
    }

    private static Engine engine()
    {
        JsonCodec.bind(new Gson());
        Engine engine = new Engine(deltas ->
        {
            List<Flow> flows = new ArrayList<>();
            deltas.forEach((id, quantity) -> flows.add(new Flow(id, name(id), quantity, unit(id),
                quantity * unit(id), PriceSource.GRAND_EXCHANGE)));
            return flows;
        }, new TransactionClassifier(), ReviewFixesTest.CONFIG);
        engine.ensureSession(T0);
        engine.setBaseline(FixtureReads.empty());
        return engine;
    }

    private static String name(int id)
    {
        switch (id)
        {
            case ASTRAL: return "Astral rune";
            case NATURE: return "Nature rune";
            case ItemID.ZORYAS_TOME: return "Zorya's tome";
            case ItemID.ZORYAS_TOME_UNCHARGED: return "Zorya's tome (uncharged)";
            default: return "Item " + id;
        }
    }

    private static int unit(int id)
    {
        return id == ASTRAL ? UNIT_ASTRAL : id == NATURE ? UNIT_NATURE : 100;
    }

    /** The tome is a two-handed weapon: the equipment container holds it in the weapon slot. */
    private static Item[] wornTome(int id)
    {
        Item[] slots = new Item[EquipmentInventorySlot.values().length];
        slots[EquipmentInventorySlot.WEAPON.getSlotIdx()] = new Item(id, 1);
        return slots;
    }

    private static Item[] items(int... idQuantity)
    {
        Item[] items = new Item[idQuantity.length / 2];
        for (int i = 0; i < items.length; i++)
        {
            items[i] = new Item(idQuantity[2 * i], idQuantity[2 * i + 1]);
        }
        return items;
    }

    private static ItemContainer box(Item[] items)
    {
        return LootingBagMovementTest.proxy(ItemContainer.class, (method, args) ->
        {
            switch (method)
            {
                case "getItems": return items;
                case "getItem":
                {
                    int slot = (int) args[0];
                    return slot >= 0 && slot < items.length ? items[slot] : null;
                }
                case "contains":
                {
                    int id = (int) args[0];
                    for (Item item : items)
                    {
                        if (item != null && item.getId() == id)
                        {
                            return true;
                        }
                    }
                    return false;
                }
                case "size": return items.length;
                default: return null;
            }
        });
    }
}

