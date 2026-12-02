package com.gpmanager;

import java.util.List;
import net.runelite.api.gameval.ItemID;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Codex's overall 1.7.0 review (2026-11-07), kept as regressions after the temporary crystal
 * cleanup was retired (2026-11-18): crystal Revert Reviews now stay for the owner, and a Hardcore
 * death's deleted grave (looting-bag stock included) is lost, never reclaimable. Its two
 * bond-cleanup findings retired with that cleanup (2026-11-08).
 */
public class ReleaseReviewFixesTest {
    java.util.function.LongSupplier previous;

    @Before public void clock() {
        previous = SafeMath.clock;
        SafeMath.clock = () -> ProductionRecipeTest.T0;
    }
    @After public void restoreClock() { SafeMath.clock = previous; }

    @Test public void crystalRevertReviewIsLeftForTheOwner() {
        var engine = CrystalRevertMigrationTest.engine();
        var row = CrystalRevertMigrationTest.review(CrystalRevertMigrationTest.AXE,
                CrystalRevertMigrationTest.SEED,
                CrystalRevertMigrationTest.flow(385, "Shark", 1, 900));
        engine.session().addTransaction(row, 2000, false);
        engine.recheck();
        assertEquals(Correction.AUTO, row.correction());
        assertTrue(ReviewRules.needsReview(row));
    }

    @Test public void hardcoreDeletedGearMustNotNeutralizeLaterReplacementLoot() {
        int whip = HardcoreWorldPricesTest.WHIP;
        // No Hardcore estimate: the death keeps its alch fallback (the new estimate has its own
        // coverage in HardcoreWorldPricesTest).
        long[] quote = {0L};
        var valuation = HardcoreWorldPricesTest.valuation(Valuation.Economy.HARDCORE,
                (id, active) -> quote[0]);
        var fixture = new ProductionRecentTest.Fixture(java.util.Map.of(whip, 1L));
        fixture.engine.valuation = valuation;
        fixture.engine.markPvmDeath(8, java.util.Map.of(whip, 1L), java.util.Map.of(), fixture.engine.events.owner);
        fixture.become(java.util.Map.of());
        assertEquals("the deleted whip was booked as a loss", -72_000L, fixture.live().net);
        var saved = JsonCodec.gson().fromJson(JsonCodec.gson().toJson(fixture.engine.savedState()), SavedState.class);
        fixture.engine.restore(saved, fixture.at + 600);
        // A reload pauses for recovery until login resumes tracking, as the live client does.
        fixture.engine.resume(fixture.at + 600, PauseReason.IDLE, PauseReason.RECOVERY);
        fixture.engine.setBaseline(new Snapshot(java.util.Map.of()));
        quote[0] = HardcoreWorldPricesTest.MAIN_QUOTE;
        valuation.setEconomy(Valuation.Economy.NORMAL);
        fixture.become(java.util.Map.of(whip, 1L));
        assertEquals("a later pickup after Transfer is new loot, not a return of the destroyed whip",
                2_000_000L - 72_000L, fixture.live().net);
    }

    @Test public void hardcoreDeathMustBookKnownLootingBagContents() {
        int bag = ItemID.LOOTING_BAG, whip = HardcoreWorldPricesTest.WHIP;
        // The bag itself has no estimate here; its learned contents carry the death's value.
        var valuation = HardcoreWorldPricesTest.valuation(Valuation.Economy.HARDCORE,
                (id, active) -> 0L);
        valuation.learn(whip, 2_500_000L, 1);
        var fixture = new ProductionRecentTest.Fixture(java.util.Map.of(bag, 1L));
        fixture.engine.valuation = valuation;
        fixture.engine.markPvmDeath(8, java.util.Map.of(bag, 1L), java.util.Map.of(whip, 1L), fixture.engine.events.owner);
        fixture.become(java.util.Map.of());
        assertEquals("the known contents were deleted with the bag", -2_500_000L, fixture.live().net);
    }

    @Test public void crystalRevertReviewSurvivesReloadWithoutAShardRow() {
        var engine = CrystalRevertMigrationTest.engine();
        var row = CrystalRevertMigrationTest.review(CrystalRevertMigrationTest.AXE,
                CrystalRevertMigrationTest.SEED, CrystalRevertMigrationTest.DRAGON);
        engine.session().addTransaction(row, 2000, false);
        engine.recheck();
        var saved = JsonCodec.gson().fromJson(JsonCodec.gson().toJson(engine.savedState()), SavedState.class);
        var restored = CrystalRevertMigrationTest.engine();
        restored.restore(saved, ProductionRecipeTest.T0 + 2000);
        restored.recheck();
        assertEquals(Correction.AUTO, restored.session().lookup(row.id()).correction());
        assertEquals(0L, restored.session().transactions().stream()
                .filter(t -> t.flows().stream().anyMatch(f -> f.item == ItemID.PRIF_CRYSTAL_SHARD)).count());
    }
}

