package com.gpmanager;

import com.gpmanager.ChargeCheck.ChargedItem;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.SpotanimID;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The charged-item catalogue (charged_items.tsv), written out here with RuneLite's named
 * constants, must match what the plugin loads: every id, trigger, recipe, unit and name, row by
 * row. The row-shape tests and the custody register are documented in
 * docs/design/CHARGED_ITEMS.md.
 */
public class ChargeCatalogueTest
{
    private static final Object[] SEAS = {ItemID.DEATHRUNE, 1L, ItemID.CHAOSRUNE, 1L, ItemID.FIRERUNE, 5L,
        ItemID.COINS, 10L};
    private static final Object[] SWAMP = {ItemID.DEATHRUNE, 1L, ItemID.CHAOSRUNE, 1L, ItemID.FIRERUNE, 5L,
        ItemID.SNAKEBOSS_SCALE, 1L};
    private static final int[] NONE = {};

    @Test
    public void everyRowMatchesRuneLiteConstants()
    {
        List<ChargedItem> checked = new ArrayList<>();
        row(checked, ChargedItem.TRIDENT_SEAS, "Trident of the Seas", true, "TRIDENT", ActionKind.CAST, 1,
            ints(SpotanimID.SLAYER_TOTS_CASTING), NONE, SEAS, null,
            List.of("trident of the seas (full)", "uncharged trident"),
            ints(ItemID.TOTS, ItemID.TOTS_CHARGED, ItemID.TOTS_UNCHARGED, ItemID.TOTS_CHARGED_ORN, ItemID.TOTS_ORN,
                ItemID.TOTS_UNCHARGED_ORN));
        row(checked, ChargedItem.TRIDENT_SWAMP, "Trident of the Swamp", true, "TRIDENT", ActionKind.CAST, 1,
            ints(SpotanimID.TOXIC_TOTS_CASTING), NONE, SWAMP, null, List.of("uncharged toxic trident"),
            ints(ItemID.TOXIC_TOTS_CHARGED, ItemID.TOXIC_TOTS_UNCHARGED, ItemID.TOXIC_TOTS_CHARGED_ORN,
                ItemID.TOXIC_TOTS_UNCHARGED_ORN));
        row(checked, ChargedItem.TRIDENT_SWAMP_ENHANCED, "Trident of the Swamp (e)", true, "TRIDENT", ActionKind.CAST, 1,
            ints(SpotanimID.TOXIC_TOTS_CASTING), NONE, SWAMP, null, List.of("uncharged toxic trident (e)"),
            ints(ItemID.TOXIC_TOTS_I_CHARGED, ItemID.TOXIC_TOTS_I_UNCHARGED, ItemID.TOXIC_TOTS_I_CHARGED_ORN,
                ItemID.TOXIC_TOTS_I_UNCHARGED_ORN));
        row(checked, ChargedItem.TRIDENT_SEAS_ENHANCED, "Trident of the Seas (e)", true, "TRIDENT", ActionKind.CAST, 1,
            ints(SpotanimID.SLAYER_TOTS_CASTING), NONE, SEAS, null, List.of("uncharged trident (e)"),
            ints(ItemID.TOTS_I_CHARGED, ItemID.TOTS_I_UNCHARGED, ItemID.TOTS_I_CHARGED_ORN,
                ItemID.TOTS_I_UNCHARGED_ORN));
        row(checked, ChargedItem.BLOWPIPE, "Toxic blowpipe", true, "BLOWPIPE", ActionKind.CAST, 1, NONE, NONE, new Object[0],
            new long[]{ItemID.SNAKEBOSS_SCALE, 2L, 3L}, List.of(),
            ints(ItemID.TOXIC_BLOWPIPE, ItemID.TOXIC_BLOWPIPE_LOADED, ItemID.TOXIC_BLOWPIPE_ORNAMENT,
                ItemID.TOXIC_BLOWPIPE_LOADED_ORNAMENT));
        row(checked, ChargedItem.SHADOW, "Tumeken's shadow", true, "CHARGES", ActionKind.CAST, 1,
            ints(SpotanimID.TUMEKENS_SHADOW_CASTING), NONE, new Object[]{ItemID.SOULRUNE, 2L, ItemID.CHAOSRUNE, 5L},
            null, List.of(), ints(ItemID.TUMEKENS_SHADOW, ItemID.TUMEKENS_SHADOW_UNCHARGED));
        int[] sanguinesti = ints(SpotanimID.SANGUINESTI_STAFF_CASTING, SpotanimID.SANGUINESTI_STAFF_CASTING_JUSTICIAR);
        row(checked, ChargedItem.SANGUINESTI, "Sanguinesti staff", true, "CHARGES", ActionKind.CAST, 1, sanguinesti, NONE,
            new Object[]{ItemID.BLOODRUNE, 2L}, null, List.of(),
            ints(ItemID.SANGUINESTI_STAFF, ItemID.SANGUINESTI_STAFF_UNCHARGED));
        row(checked, ChargedItem.SANGUINESTI_HOLY, "Holy sanguinesti staff", true, "CHARGES", ActionKind.CAST, 1, sanguinesti, NONE,
            new Object[]{ItemID.BLOODRUNE, 2L}, null, List.of(),
            ints(ItemID.SANGUINESTI_STAFF_OR, ItemID.SANGUINESTI_STAFF_UNCHARGED_OR));
        row(checked, ChargedItem.WARPED, "Warped sceptre", true, "CHARGES", ActionKind.CAST, 1, ints(SpotanimID.VFX_WARPED_SCEPTRE_CAST),
            NONE, new Object[]{ItemID.CHAOSRUNE, 2L, ItemID.EARTHRUNE, 5L}, null, List.of(),
            ints(ItemID.WARPED_SCEPTRE, ItemID.WARPED_SCEPTRE_UNCHARGED));
        row(checked, ChargedItem.VENATOR, "Venator bow", true, "CHARGES", ActionKind.FIRE, 1, ints(SpotanimID.ARROW_VENATOR01_LAUNCH01),
            NONE, new Object[]{ItemID.ANCIENT_ESSENCE, 1L}, null, List.of(),
            ints(ItemID.VENATOR_BOW, ItemID.VENATOR_BOW_UNCHARGED));
        row(checked, ChargedItem.VENATOR_ECHO, "Echo venator bow", true, "CHARGES", ActionKind.FIRE, 1,
            ints(SpotanimID.ARROW_VENATOR01_LAUNCH01), NONE, new Object[]{ItemID.ANCIENT_ESSENCE, 1L}, null, List.of(),
            ints(ItemID.VENATOR_BOW_ORNAMENT, ItemID.VENATOR_BOW_ORNAMENT_UNCHARGED));
        row(checked, ChargedItem.EYE_OF_AYAK, "Eye of Ayak", true, "EYE", ActionKind.CAST, 1, NONE, NONE,
            new Object[]{ItemID.DEMON_TEAR, 1L}, null, List.of(), ints(ItemID.EYE_OF_AYAK, ItemID.EYE_OF_AYAK_UNCHARGED));
        row(checked, ChargedItem.ZORYA, "Zorya's tome", true, "TOME", ActionKind.CAST, 1,
            ints(SpotanimID.VFX_ZORYA_TOME_STANDARD_SPOTANIM, SpotanimID.VFX_ZORYA_TOME_STANDARD_SPOTANIM_FEMALE,
                SpotanimID.VFX_ZORYA_TOME_SPEC_SPOTANIM, SpotanimID.VFX_ZORYA_TOME_SPEC_SPOTANIM_FEMALE),
            ints(AnimationID.TFA_HUMAN_ZORYA_TOME_ATTACK, AnimationID.TFA_HUMAN_ZORYA_TOME_ATTACK_FEMALE,
                AnimationID.TFA_HUMAN_ZORYA_TOME_SPECIAL_ATTACK,
                AnimationID.TFA_HUMAN_ZORYA_TOME_SPECIAL_ATTACK_FEMALE),
            new Object[]{ItemID.ASTRALRUNE, 3L, ItemID.NATURERUNE, 2L}, null, List.of(),
            ints(ItemID.ZORYAS_TOME, ItemID.ZORYAS_TOME_UNCHARGED));
        row(checked, ChargedItem.SCYTHE, "Scythe of vitur", true, "NONE", ActionKind.SUPPLIES, 1, NONE, NONE,
            new Object[]{ItemID.BLOODRUNE, 2L}, new long[]{ItemID.VIAL_BLOOD, 1L, 100L}, List.of(),
            ints(ItemID.SCYTHE_OF_VITUR, ItemID.SCYTHE_OF_VITUR_UNCHARGED, ItemID.SCYTHE_OF_VITUR_OR,
                ItemID.SCYTHE_OF_VITUR_UNCHARGED_OR, ItemID.SCYTHE_OF_VITUR_BL, ItemID.SCYTHE_OF_VITUR_UNCHARGED_BL));
        row(checked, ChargedItem.ATES, "Pendant of Ates", true, "ATES", ActionKind.CAST, 1, NONE, NONE,
            new Object[]{ItemID.FROZEN_TEAR, 1L}, null, List.of(),
            ints(ItemID.PENDANT_OF_ATES, ItemID.PENDANT_OF_ATES_EMPTY));
        row(checked, ChargedItem.SAILORS_AMULET, "Sailors' amulet", true, "AMULET", ActionKind.CAST, 10, NONE, NONE,
            new Object[]{ItemID.LAWRUNE, 1L, ItemID.WATERRUNE, 10L}, null, List.of(),
            ints(ItemID.SAILORS_AMULET, ItemID.SAILORS_AMULET_EMPTY));
        row(checked, ChargedItem.TOME_OF_FIRE, "Tome of fire", true, "TOME", ActionKind.CAST, 20, NONE, NONE,
            new Object[]{ItemID.WINT_BURNT_PAGE, 1L}, null, List.of(),
            ints(ItemID.TOME_OF_FIRE, ItemID.TOME_OF_FIRE_UNCHARGED));
        Object[] shard = {ItemID.PRIF_CRYSTAL_SHARD, 1L};
        row(checked, ChargedItem.CRYSTAL_BOW, "Crystal bow", true, "CRYSTAL", ActionKind.FIRE, 100, NONE, ints(AnimationID.HUMAN_BOW),
            shard, null, List.of(), ints(ItemID.CRYSTAL_BOW, ItemID.CRYSTAL_BOW_INACTIVE, ItemID.CRYSTAL_BOW_2500));
        row(checked, ChargedItem.CRYSTAL_HALBERD, "Crystal halberd", true, "CRYSTAL", ActionKind.SUPPLIES, 100, NONE,
            ints(AnimationID.HUMAN_SPEAR_SPIKE, AnimationID.HUMAN_SCYTHE_SWEEP, AnimationID.DRAGON_HALBERD_SPECIAL_ATTACK),
            shard, null, List.of(),
            ints(ItemID.CRYSTAL_HALBERD, ItemID.CRYSTAL_HALBERD_INACTIVE, ItemID.CRYSTAL_HALBERD_2500));
        row(checked, ChargedItem.BOWFA, "Bow of Faerdhinen", true, "CRYSTAL", ActionKind.FIRE, 100,
            ints(SpotanimID.SP_ATTACK_ARROW_LAUNCH_FAERDHINEN), NONE, shard, null, List.of(),
            ints(ItemID.BOW_OF_FAERDHINEN, ItemID.BOW_OF_FAERDHINEN_INACTIVE));
        row(checked, ChargedItem.SAELDOR, "Blade of Saeldor", true, "CRYSTAL", ActionKind.SUPPLIES, 100, NONE,
            ints(AnimationID.HUMAN_SWORD_SLASH, AnimationID.HUMAN_SWORD_LUNGE), shard, null, List.of(),
            ints(ItemID.BLADE_OF_SAELDOR, ItemID.BLADE_OF_SAELDOR_INACTIVE));
        row(checked, ChargedItem.BLOOD_FURY, "Blood fury", true, "FURY", ActionKind.SUPPLIES, 10_000, NONE, NONE,
            new Object[]{ItemID.BLOOD_SHARD, 1L}, null, List.of(), ints(ItemID.BLOOD_AMULET));
        Object[] ether = {ItemID.WILD_CAVE_SHARD, 1L};
        int[] casts = ints(AnimationID.HUMAN_CASTSTRIKE_STAFF, AnimationID.HUMAN_CASTWAVE_STAFF,
            AnimationID.HUMAN_CASTWAVE_STAFF_WALKMERGE, AnimationID.HUMAN_CASTING, AnimationID.ZAROS_CASTING,
            AnimationID.ZAROS_VERTICAL_CASTING, AnimationID.HUMAN_CAST_SURGE);
        row(checked, ChargedItem.CRAW, "Craw's bow", true, "REVENANT", ActionKind.FIRE, 1, NONE, ints(AnimationID.HUMAN_BOW), ether, null,
            List.of("craw's bow (u)"), ints(ItemID.WILD_CAVE_BOW_CHARGED, ItemID.WILD_CAVE_BOW_UNCHARGED));
        row(checked, ChargedItem.WEBWEAVER, "Webweaver bow", true, "REVENANT", ActionKind.FIRE, 1, NONE,
            ints(AnimationID.HUMAN_BOW, AnimationID.HUMAN_SPECIAL01_WEBWEAVER), ether, null, List.of("webweaver bow (u)"),
            ints(ItemID.WILD_CAVE_WEBWEAVER_CHARGED, ItemID.WILD_CAVE_WEBWEAVER_UNCHARGED));
        row(checked, ChargedItem.VIGGORA, "Viggora's chainmace", true, "REVENANT", ActionKind.SUPPLIES, 1, NONE,
            ints(AnimationID.WILD_CAVE_CHAINMACE_CRUSH), ether, null, List.of("viggora's chainmace (u)"),
            ints(ItemID.WILD_CAVE_CHAINMACE_CHARGED, ItemID.WILD_CAVE_CHAINMACE_UNCHARGED));
        row(checked, ChargedItem.URSINE, "Ursine chainmace", true, "REVENANT", ActionKind.SUPPLIES, 1, NONE,
            ints(AnimationID.WILD_CAVE_CHAINMACE_CRUSH, AnimationID.HUMAN_SPECIAL02_URSINE), ether, null,
            List.of("ursine chainmace (u)"), ints(ItemID.WILD_CAVE_URSINE_CHARGED, ItemID.WILD_CAVE_URSINE_UNCHARGED));
        row(checked, ChargedItem.THAMMARON, "Thammaron's sceptre", true, "REVENANT", ActionKind.CAST, 1, NONE, casts, ether, null,
            List.of("thammaron's sceptre (u)", "thammaron's sceptre (a)", "thammaron's sceptre (au)"),
            ints(ItemID.WILD_CAVE_SCEPTRE_CHARGED, ItemID.WILD_CAVE_SCEPTRE_UNCHARGED,
                ItemID.WILD_CAVE_SCEPTRE_CHARGED_RECOL, ItemID.WILD_CAVE_SCEPTRE_UNCHARGED_RECOL));
        int[] accursed = java.util.Arrays.copyOf(casts, casts.length + 1);
        accursed[casts.length] = AnimationID.HUMAN_SPECIAL_ACCURSED;
        row(checked, ChargedItem.ACCURSED, "Accursed sceptre", true, "REVENANT", ActionKind.CAST, 1, NONE, accursed, ether, null,
            List.of("accursed sceptre (u)", "accursed sceptre (a)", "accursed sceptre (au)"),
            ints(ItemID.WILD_CAVE_ACCURSED_CHARGED, ItemID.WILD_CAVE_ACCURSED_UNCHARGED,
                ItemID.WILD_CAVE_ACCURSED_CHARGED_RECOL, ItemID.WILD_CAVE_ACCURSED_UNCHARGED_RECOL));
        row(checked, ChargedItem.MEMOIRS, "Kharedst's memoirs", true, "MEMOIRS", ActionKind.CAST, 1, NONE, NONE,
            new Object[]{ItemID.LAWRUNE, 1L, ItemID.BODYRUNE, 1L, ItemID.MINDRUNE, 1L, ItemID.SOULRUNE, 1L}, null,
            List.of("book of the dead"), ints(ItemID.VEOS_KHAREDSTS_MEMOIRS, ItemID.BOOK_OF_THE_DEAD));
        row(checked, ChargedItem.BRYOPHYTA, "Bryophyta's staff", true, "CHARGES", ActionKind.CAST, 1,
            ints(SpotanimID.LOWLVLALCHEMY_CASTING, SpotanimID.HIGHLVLALCHEMY_CASTING, SpotanimID.SUPERHEATITEM_CASTING,
                SpotanimID.SPOTANIM_CASTLOWLVLALCHEMY_FIRE, SpotanimID.SPOTANIM_CASTHIGHLVLALCHEMY_FIRE),
            NONE, new Object[]{ItemID.NATURERUNE, 1L}, null, List.of(),
            ints(ItemID.NATURE_STAFF_UNCHARGED, ItemID.NATURE_STAFF_CHARGED));
        row(checked, ChargedItem.TOXIC_STAFF, "Toxic staff of the dead", true, "SCALES", ActionKind.CAST, 1, NONE, NONE,
            new Object[]{ItemID.SNAKEBOSS_SCALE, 1L}, null, List.of(), ints(ItemID.TOXIC_SOTD_CHARGED, ItemID.TOXIC_SOTD));
        row(checked, ChargedItem.SERPENTINE_HELM, "Serpentine helm", true, "SCALES", ActionKind.SUPPLIES, 1, NONE, NONE,
            new Object[]{ItemID.SNAKEBOSS_SCALE, 1L}, null, List.of("tanzanite helm", "magma helm"),
            ints(ItemID.SERPENTINE_HELM_CHARGED, ItemID.SERPENTINE_HELM, ItemID.SERPENTINE_HELM_CHARGED_CYAN,
                ItemID.SERPENTINE_HELM_CYAN, ItemID.SERPENTINE_HELM_CHARGED_RED, ItemID.SERPENTINE_HELM_RED));
        row(checked, ChargedItem.CRYSTAL_HELM, "Crystal helm", true, "CRYSTAL", ActionKind.SUPPLIES, 100, NONE, NONE,
            shard, null, List.of(),
            ints(ItemID.CRYSTAL_HELMET, ItemID.CRYSTAL_HELMET_INACTIVE, ItemID.CRYSTAL_HELMET_HEFIN,
                ItemID.CRYSTAL_HELMET_INACTIVE_HEFIN, ItemID.CRYSTAL_HELMET_ITHELL, ItemID.CRYSTAL_HELMET_INACTIVE_ITHELL,
                ItemID.CRYSTAL_HELMET_IORWERTH, ItemID.CRYSTAL_HELMET_INACTIVE_IORWERTH, ItemID.CRYSTAL_HELMET_TRAHAEARN,
                ItemID.CRYSTAL_HELMET_INACTIVE_TRAHAEARN, ItemID.CRYSTAL_HELMET_CADARN, ItemID.CRYSTAL_HELMET_INACTIVE_CADARN,
                ItemID.CRYSTAL_HELMET_CRWYS, ItemID.CRYSTAL_HELMET_INACTIVE_CRWYS, ItemID.CRYSTAL_HELMET_AMLODD,
                ItemID.CRYSTAL_HELMET_INACTIVE_AMLODD));
        row(checked, ChargedItem.CRYSTAL_BODY, "Crystal body", true, "CRYSTAL", ActionKind.SUPPLIES, 100, NONE, NONE,
            shard, null, List.of(),
            ints(ItemID.CRYSTAL_CHESTPLATE, ItemID.CRYSTAL_CHESTPLATE_INACTIVE, ItemID.CRYSTAL_CHESTPLATE_HEFIN,
                ItemID.CRYSTAL_CHESTPLATE_INACTIVE_HEFIN, ItemID.CRYSTAL_CHESTPLATE_ITHELL,
                ItemID.CRYSTAL_CHESTPLATE_INACTIVE_ITHELL, ItemID.CRYSTAL_CHESTPLATE_IORWERTH,
                ItemID.CRYSTAL_CHESTPLATE_INACTIVE_IORWERTH, ItemID.CRYSTAL_CHESTPLATE_TRAHAEARN,
                ItemID.CRYSTAL_CHESTPLATE_INACTIVE_TRAHAEARN, ItemID.CRYSTAL_CHESTPLATE_CADARN,
                ItemID.CRYSTAL_CHESTPLATE_INACTIVE_CADARN, ItemID.CRYSTAL_CHESTPLATE_CRWYS,
                ItemID.CRYSTAL_CHESTPLATE_INACTIVE_CRWYS, ItemID.CRYSTAL_CHESTPLATE_AMLODD,
                ItemID.CRYSTAL_CHESTPLATE_INACTIVE_AMLODD));
        row(checked, ChargedItem.CRYSTAL_LEGS, "Crystal legs", true, "CRYSTAL", ActionKind.SUPPLIES, 100, NONE, NONE,
            shard, null, List.of(),
            ints(ItemID.CRYSTAL_PLATELEGS, ItemID.CRYSTAL_PLATELEGS_INACTIVE, ItemID.CRYSTAL_PLATELEGS_HEFIN,
                ItemID.CRYSTAL_PLATELEGS_INACTIVE_HEFIN, ItemID.CRYSTAL_PLATELEGS_ITHELL,
                ItemID.CRYSTAL_PLATELEGS_INACTIVE_ITHELL, ItemID.CRYSTAL_PLATELEGS_IORWERTH,
                ItemID.CRYSTAL_PLATELEGS_INACTIVE_IORWERTH, ItemID.CRYSTAL_PLATELEGS_TRAHAEARN,
                ItemID.CRYSTAL_PLATELEGS_INACTIVE_TRAHAEARN, ItemID.CRYSTAL_PLATELEGS_CADARN,
                ItemID.CRYSTAL_PLATELEGS_INACTIVE_CADARN, ItemID.CRYSTAL_PLATELEGS_CRWYS,
                ItemID.CRYSTAL_PLATELEGS_INACTIVE_CRWYS, ItemID.CRYSTAL_PLATELEGS_AMLODD,
                ItemID.CRYSTAL_PLATELEGS_INACTIVE_AMLODD));
        row(checked, ChargedItem.CRYSTAL_SHIELD, "Crystal shield", true, "CRYSTAL", ActionKind.SUPPLIES, 100, NONE, NONE,
            shard, null, List.of(),
            ints(ItemID.CRYSTAL_SHIELD, ItemID.CRYSTAL_SHIELD_INACTIVE, ItemID.CRYSTAL_SHIELD_2500));
        row(checked, ChargedItem.SUFFERING, "Ring of suffering", true, "SUFFERING", ActionKind.SUPPLIES, 40, NONE, NONE,
            new Object[]{ItemID.RING_OF_RECOIL, 1L}, null, List.of(),
            ints(ItemID.ZENYTE_RING_ENCHANTED, ItemID.ZENYTE_RING_ENCHANTED_RECOIL,
                ItemID.NZONE_ZENYTE_RING_ENCHANTED, ItemID.NZONE_ZENYTE_RING_ENCHANTED_RECOIL,
                ItemID.SW_ZENYTE_RING_ENCHANTED, ItemID.SW_ZENYTE_RING_ENCHANTED_RECOIL,
                ItemID.PVPA_ZENYTE_RING_ENCHANTED, ItemID.PVPA_ZENYTE_RING_ENCHANTED_RECOIL));
        row(checked, ChargedItem.TONALZTICS, "Tonalztics of Ralos", true, "CHARGES", ActionKind.FIRE, 1, NONE, NONE,
            new Object[]{ItemID.SUNFIRESPLINTER, 1L}, null, List.of(),
            ints(ItemID.TONALZTICS_OF_RALOS_UNCHARGED, ItemID.TONALZTICS_OF_RALOS_CHARGED));
        row(checked, ChargedItem.TOME_OF_WATER, "Tome of Water", true, "TOME", ActionKind.CAST, 20, NONE, NONE,
            new Object[]{ItemID.SOAKED_PAGE, 1L}, null, List.of(),
            ints(ItemID.TOME_OF_WATER, ItemID.TOME_OF_WATER_UNCHARGED));
        row(checked, ChargedItem.TOME_OF_EARTH, "Tome of Earth", true, "TOME", ActionKind.CAST, 20, NONE, NONE,
            new Object[]{ItemID.SOILED_PAGE, 1L}, null, List.of(),
            ints(ItemID.TOME_OF_EARTH, ItemID.TOME_OF_EARTH_UNCHARGED));
        row(checked, ChargedItem.ETHEREUM, "Bracelet of ethereum", true, "ETHEREUM", ActionKind.SUPPLIES, 1, NONE, NONE,
            new Object[]{ItemID.WILD_CAVE_SHARD, 1L}, null, List.of(),
            ints(ItemID.WILD_CAVE_BRACELET_CHARGED, ItemID.WILD_CAVE_BRACELET_UNCHARGED));
        row(checked, ChargedItem.BONE_STAFF, "Bone staff", true, "CHARGES", ActionKind.CAST, 1, NONE, casts,
            new Object[]{ItemID.CHAOSRUNE, 1L}, null, List.of(), ints(ItemID.RAT_BONE_STAFF));
        row(checked, ChargedItem.CRYSTAL_AXE, "Crystal axe", true, "CRYSTAL", ActionKind.SUPPLIES, 100, NONE, NONE,
            shard, null, List.of(),
            ints(ItemID.CRYSTAL_AXE, ItemID.CRYSTAL_AXE_INACTIVE, ItemID.CRYSTAL_AXE_2H,
                ItemID.CRYSTAL_AXE_2H_INACTIVE));
        row(checked, ChargedItem.CRYSTAL_PICKAXE, "Crystal pickaxe", true, "CRYSTAL", ActionKind.SUPPLIES, 100, NONE, NONE,
            shard, null, List.of(), ints(ItemID.CRYSTAL_PICKAXE, ItemID.CRYSTAL_PICKAXE_INACTIVE));
        row(checked, ChargedItem.CRYSTAL_HARPOON, "Crystal harpoon", true, "CRYSTAL", ActionKind.SUPPLIES, 100, NONE, NONE,
            shard, null, List.of(), ints(ItemID.CRYSTAL_HARPOON, ItemID.CRYSTAL_HARPOON_INACTIVE));
        row(checked, ChargedItem.ECHO_BOOTS, "Echo boots", true, "ECHO", ActionKind.SUPPLIES, 6000, NONE, NONE,
            new Object[]{ItemID.ECHO_CRYSTAL, 1L}, null, List.of(),
            ints(ItemID.ECHO_BOOTS, ItemID.GUARDIAN_BOOTS));
        row(checked, ChargedItem.SLAYER_STAFF_E, "Slayer's staff (e)", true, "SLAYER", ActionKind.SUPPLIES, 2500, NONE, NONE,
            new Object[]{ItemID.SLAYER_ENCHANTMENT, 1L}, null, List.of(),
            ints(ItemID.SLAYER_STAFF_ENCHANTED, ItemID.SLAYER_STAFF));
        row(checked, ChargedItem.INFERNAL_AXE, "Infernal axe", true, "INFERNAL", ActionKind.SUPPLIES, 5000, NONE, NONE,
            new Object[]{ItemID.SMOULDERING_STONE, 1L, ItemID.DRAGON_AXE, 1L}, null, List.of(),
            ints(ItemID.INFERNAL_AXE, ItemID.INFERNAL_AXE_EMPTY));
        row(checked, ChargedItem.INFERNAL_PICKAXE, "Infernal pickaxe", true, "INFERNAL", ActionKind.SUPPLIES, 5000, NONE, NONE,
            new Object[]{ItemID.SMOULDERING_STONE, 1L, ItemID.DRAGON_PICKAXE, 1L}, null, List.of(),
            ints(ItemID.INFERNAL_PICKAXE, ItemID.INFERNAL_PICKAXE_EMPTY));
        row(checked, ChargedItem.INFERNAL_HARPOON, "Infernal harpoon", true, "INFERNAL", ActionKind.SUPPLIES, 5000, NONE, NONE,
            new Object[]{ItemID.SMOULDERING_STONE, 1L, ItemID.DRAGON_HARPOON, 1L}, null, List.of(),
            ints(ItemID.INFERNAL_HARPOON, ItemID.INFERNAL_HARPOON_EMPTY));
        row(checked, ChargedItem.DIZANAS, "Dizana's quiver", true, "CHARGES", ActionKind.FIRE, 1, NONE, NONE,
            new Object[]{ItemID.SUNFIRESPLINTER, 1L}, null,
            List.of("dizana's quiver (l)", "dizana's quiver (uncharged)", "dizana's quiver (l) (uncharged)"),
            ints(ItemID.DIZANAS_QUIVER_UNCHARGED, ItemID.DIZANAS_QUIVER_UNCHARGED_TROUVER,
                ItemID.DIZANAS_QUIVER_CHARGED, ItemID.DIZANAS_QUIVER_CHARGED_TROUVER));
        row(checked, ChargedItem.ENDURANCE, "Ring of endurance", true, "ENDURANCE", ActionKind.SUPPLIES, 1, NONE, NONE,
            new Object[]{ItemID._4DOSESTAMINA, 1L, ItemID._3DOSESTAMINA, 1L, ItemID._2DOSESTAMINA, 1L,
                ItemID._1DOSESTAMINA, 1L, ItemID._4DOSE2STAMINA, 1L, ItemID._3DOSE2STAMINA, 1L,
                ItemID._2DOSE2STAMINA, 1L, ItemID._1DOSE2STAMINA, 1L, ItemID.BRUTAL_2DOSESTAMINA, 1L,
                ItemID.BRUTAL_1DOSESTAMINA, 1L}, null, List.of("ring of endurance (uncharged)"),
            ints(ItemID.RING_OF_ENDURANCE, ItemID.RING_OF_ENDURANCE_NOCHARGES));
        assertEquals("every family has exactly one checked row", Arrays.asList(ChargedItem.values()), checked);
    }

    @Test
    public void checkShapesFollowTheFamily()
    {
        for (ChargedItem variant : ChargedItem.values())
        {
            boolean special = variant == ChargedItem.BLOWPIPE
                || variant == ChargedItem.EYE_OF_AYAK
                || variant == ChargedItem.ZORYA
                || variant.isCommittedLoad();
            if (special)
            {
                assertNull(variant.name(), variant.getCheck());
            }
            else
            {
                assertNotNull(variant.name(), variant.getCheck());
            }
        }
    }

    /** Only the refundless loads book at load (committed_loads.tsv): the crystal pieces' shards and the ring of suffering's recoils. */
    @Test
    public void committedLoadsAreExactlyTheRefundlessLoads()
    {
        for (ChargedItem variant : ChargedItem.values())
        {
            boolean expected = variant == ChargedItem.CRYSTAL_HELM
                || variant == ChargedItem.CRYSTAL_BODY
                || variant == ChargedItem.CRYSTAL_LEGS
                || variant == ChargedItem.CRYSTAL_SHIELD
                || variant == ChargedItem.SUFFERING
                || variant == ChargedItem.ENDURANCE
                || variant == ChargedItem.ETHEREUM
                || variant == ChargedItem.CRYSTAL_AXE
                || variant == ChargedItem.CRYSTAL_PICKAXE
                || variant == ChargedItem.CRYSTAL_HARPOON
                || variant == ChargedItem.ECHO_BOOTS
                || variant == ChargedItem.SLAYER_STAFF_E
                || variant == ChargedItem.INFERNAL_AXE
                || variant == ChargedItem.INFERNAL_PICKAXE
                || variant == ChargedItem.INFERNAL_HARPOON;
            assertEquals(variant.name(), expected, variant.isCommittedLoad());
        }
    }

    /**
     * Every row is one complete catalogue entry: the 13 columns parse, every id is RuneLite's
     * named constant, the enum covers exactly the rows, and menu identity resolves to exactly one
     * variant. An implemented row names a count source (Check, graphic or animation) unless it is
     * a committed load or one of the two code-learned specials. An unimplemented row may stay for
     * naming only, but it must carry no booking trigger (Check pattern, graphic, animation, recipe
     * or fraction).
     */
    @Test
    public void everyCatalogueRowIsCompleteAndMirrorsTheEnum() throws ReflectiveOperationException
    {
        List<String[]> rows = GameData.rows("charged_items");
        assertEquals("one row per enum constant", ChargedItem.values().length, rows.size());
        Set<String> keys = new HashSet<>(), names = new HashSet<>();
        Set<Integer> itemIds = new HashSet<>();
        for (int index = 0; index < rows.size(); index++)
        {
            String[] fields = rows.get(index);
            String at = "row " + (index + 1);
            assertEquals(at + " has 13 columns", 13, fields.length);
            ChargedItem variant = Arrays.stream(ChargedItem.values())
                .filter(value -> value.name().equals(fields[0]))
                .findFirst().orElseThrow(() -> new AssertionError(at + " has no enum constant " + fields[0]));
            assertTrue(at + " key syntax", fields[0].matches("[A-Z][A-Z0-9_]*"));
            assertTrue(at + " unique key", keys.add(fields[0]));
            assertFalse(at + " name", fields[1].trim().isEmpty());
            assertTrue(at + " unique name", names.add(fields[1].toLowerCase(Locale.ROOT)));
            assertEquals(at + " display name", fields[1], variant.getDisplayName());
            assertTrue(at + " implemented literal", fields[2].equals("true") || fields[2].equals("false"));
            assertEquals(at + " implemented", Boolean.parseBoolean(fields[2]), variant.isImplemented());
            assertFalse(at + " family", fields[3].trim().isEmpty());
            assertEquals(at + " action", ActionKind.valueOf(fields[4]), variant.getAction());
            assertTrue(at + " units", Integer.parseInt(fields[5]) > 0);
            assertEquals(at + " units", Integer.parseInt(fields[5]), variant.getUnits());
            checkPattern(fields[6], at);
            assertEquals(at + " Check shape", "-".equals(fields[6]), variant.getCheck() == null);
            assertNamedIds(SpotanimID.class, fields[7], at + " graphics");
            assertNamedIds(AnimationID.class, fields[8], at + " animations");
            assertEquals(at + " recipe", recipe(fields[9], at), variant.getRecipe());
            long[] fraction = fraction(fields[10], at);
            if (fraction == null)
            {
                assertNull(at + " fraction", variant.getFraction());
            }
            else
            {
                assertArrayEquals(at + " fraction", fraction, variant.getFraction());
            }
            assertEquals(at + " aliases", aliases(fields[11], at), variant.getAliases());
            for (String alias : variant.getAliases())
            {
                assertEquals(at + " resolves alias " + alias, variant, ChargeCheck.supportedForName(alias));
            }
            List<Integer> declared = assertNamedIds(ItemID.class, fields[12], at + " item ids");
            assertFalse(at + " has an item id", declared.isEmpty());
            for (int id : declared)
            {
                assertTrue(at + " unique item id " + id, itemIds.add(id));
                assertEquals(at + " resolves item id " + id, variant, ChargeCheck.supported(id));
            }
            assertEquals(at + " resolves its name", variant, ChargeCheck.supportedForName(fields[1]));
            assertEquals(at + " names its variant", variant, ChargeCheck.namedVariant(fields[1]));
            if (variant.isImplemented() && !variant.isCommittedLoad() && variant.getCheck() == null
                && variant.getGraphics().length == 0 && variant.getAnimations().length == 0)
            {
                // The two code-learned exceptions: the blowpipe's shot animation and the eye's
                // same-tick magic-XP cast trigger are pinned in ChargeIntake, not the table.
                assertTrue(at + " must name a count source",
                    variant == ChargedItem.BLOWPIPE || variant == ChargedItem.EYE_OF_AYAK);
            }
            if (!variant.isImplemented())
            {
                assertNull(at + " unimplemented Check", variant.getCheck());
                assertArrayEquals(at + " unimplemented graphics", NONE, variant.getGraphics());
                assertArrayEquals(at + " unimplemented animations", NONE, variant.getAnimations());
                assertTrue(at + " unimplemented recipe", variant.getRecipe().isEmpty());
                assertNull(at + " unimplemented fraction", variant.getFraction());
                assertFalse(at + " unimplemented committed load", variant.isCommittedLoad());
                assertNull(at + " unimplemented menu identity", ChargeCheck.supportedForName(fields[1]));
                for (String alias : variant.getAliases())
                {
                    assertNull(at + " unimplemented alias identity " + alias, ChargeCheck.supportedForName(alias));
                }
            }
        }
        Set<String> constants = new HashSet<>();
        for (ChargedItem variant : ChargedItem.values())
        {
            constants.add(variant.name());
        }
        assertEquals("every enum constant has exactly one row", constants, keys);
    }

    /**
     * The optional companion tables agree with the catalogue: a committed load is a real row with
     * no Check or per-use trigger, a stored counter conserves the row's recipe, a named spell is
     * the same item, a wear_gear piece pairs one charged and one inert state, and a currency row
     * keeps its documented proxy shape.
     */
    @Test
    public void companionRowsAgreeWithTheCatalogue() throws ReflectiveOperationException
    {
        Map<String, ChargedItem> byKey = new LinkedHashMap<>();
        Map<Integer, ChargedItem> byId = new LinkedHashMap<>();
        for (ChargedItem variant : ChargedItem.values())
        {
            byKey.put(variant.name(), variant);
            for (int id : variant.getItemIds())
            {
                byId.put(id, variant);
            }
        }

        Set<String> committed = new HashSet<>();
        for (String[] row : GameData.rows("committed_loads"))
        {
            assertEquals("committed_loads row shape", 1, row.length);
            ChargedItem variant = byKey.get(row[0]);
            assertNotNull("unknown committed load " + row[0], variant);
            assertTrue(row[0] + " must be implemented", variant.isImplemented());
            assertTrue(row[0] + " is listed twice", committed.add(row[0]));
            assertNull(row[0] + " keeps no Check", variant.getCheck());
            assertArrayEquals(row[0] + " books no graphic trigger", NONE, variant.getGraphics());
            assertArrayEquals(row[0] + " books no animation trigger", NONE, variant.getAnimations());
            assertTrue(row[0] + " must load a component",
                !variant.getRecipe().isEmpty() || variant.getFraction() != null);
        }
        for (ChargedItem variant : ChargedItem.values())
        {
            assertEquals(variant.name(), committed.contains(variant.name()), variant.isCommittedLoad());
        }

        for (String[] row : GameData.rows("stored_charges"))
        {
            int item = Integer.parseInt(row[0].substring(0, row[0].indexOf('=')));
            String varbit = row[1].substring(row[1].indexOf('=') + 1);
            assertEquals(row[0], Integer.parseInt(row[1].substring(0, row[1].indexOf('='))),
                VarbitID.class.getField(varbit).getInt(null));
            if (!byId.containsKey(item))
            {
                continue;
            }
            ChargedItem variant = byId.get(item);
            long perSet = Long.parseLong(row[2]);
            Map<Integer, Long> expected = new LinkedHashMap<>();
            for (int i = 3; i + 1 < row.length; i += 2)
            {
                long quantity = Long.parseLong(row[i]);
                int component = Integer.parseInt(row[i + 1].substring(0, row[i + 1].indexOf('=')));
                assertEquals(row[i + 1] + " divides evenly per set", 0L, quantity % perSet);
                assertNull(row[i + 1] + " repeats", expected.put(component, quantity / perSet));
            }
            assertEquals("stored charges agree with " + variant.name(), expected, variant.getRecipe());
        }

        for (String[] row : GameData.rows("spells"))
        {
            if (!row[1].startsWith("-"))
            {
                continue;
            }
            int id = Integer.parseInt(row[1].substring(1));
            assertTrue(row[0] + " names a real item id", id > 0);
            ChargedItem variant = ChargeCheck.supported(id);
            if (variant != null)
            {
                assertEquals(row[0] + " is the catalogue item", variant.getDisplayName(), row[0]);
            }
        }

        Map<String, Set<ChargedItem>> pieces = new LinkedHashMap<>();
        Map<String, List<String>> states = new LinkedHashMap<>();
        for (String[] row : GameData.rows("wear_gear"))
        {
            int id = Integer.parseInt(row[0]);
            assertEquals(row[0] + " names " + row[2], id, ItemID.class.getField(row[2]).getInt(null));
            ChargedItem variant = byId.get(id);
            if (variant == null)
            {
                continue;
            }
            pieces.computeIfAbsent(row[1], ignored -> new LinkedHashSet<>()).add(variant);
            states.computeIfAbsent(row[1], ignored -> new ArrayList<>()).add(row[2]);
        }
        for (var piece : pieces.entrySet())
        {
            assertEquals(piece.getKey() + " spans two charged items", 1, piece.getValue().size());
            List<String> pair = states.get(piece.getKey());
            assertEquals(piece.getKey() + " pairs two states", 2, pair.size());
            long inert = pair.stream().filter(name -> name.contains("UNCHARGED")
                || name.contains("NOCHARGES") || name.contains("EMPTY")).count();
            assertEquals(piece.getKey() + " has one inert state", 1L, inert);
        }

        for (String[] row : GameData.rows("currencies"))
        {
            int id = Integer.parseInt(row[0]);
            if (!byId.containsKey(id))
            {
                continue;
            }
            assertTrue(id + " is a guarded currency", CurrencyProxyCatalogue.CURRENCIES.contains(id));
            assertTrue(id + " currency row shape", row.length == 2 || row.length == 4);
            if (row.length == 4)
            {
                assertTrue(id + " proxy id", Integer.parseInt(row[1]) > 0);
                for (String unit : row[2].split("/"))
                {
                    assertTrue(id + " units", Long.parseLong(unit) > 0);
                }
            }
            else
            {
                assertEquals(row[1], id, ItemID.class.getField(row[1]).getInt(null));
            }
        }
    }

    /**
     * Every row that can spend components names its custody decision: a committed load
     * (refundless, so no return exists), a real uncharge/return test, or a written exemption.
     * A new row fails here until the decision is recorded, so it cannot silently skip custody.
     */
    @Test
    public void everyChargeSpenderIsCommittedTestedOrExempt()
    {
        Map<String, String> register = custodyRegister();
        Set<String> catalogue = new LinkedHashSet<>();
        for (ChargedItem variant : ChargedItem.values())
        {
            catalogue.add(variant.name());
        }
        assertEquals("one custody decision per catalogue row", catalogue, register.keySet());
        for (ChargedItem variant : ChargedItem.values())
        {
            String decision = register.get(variant.name());
            assertNotNull(variant.name() + " has no custody decision", decision);
            boolean spends = !variant.getRecipe().isEmpty() || variant.getFraction() != null;
            if (!spends)
            {
                continue;
            }
            if ("committed".equals(decision))
            {
                assertTrue(variant.name() + " must be in committed_loads.tsv", variant.isCommittedLoad());
            }
            else
            {
                assertFalse(variant.name() + " must leave the uncharge/return path", variant.isCommittedLoad());
            }
            if (decision.startsWith("test:"))
            {
                String[] target = decision.substring("test:".length()).split("#");
                assertEquals(variant.name() + " test target", 2, target.length);
                assertTrue(variant.name() + " names a real test: " + decision,
                    testMethodExists(target[0], target[1]));
            }
            if (decision.startsWith("exempt:"))
            {
                assertTrue(variant.name() + " needs a written exemption", decision.length() > 30);
                // An exemption may still cite the test that proves its special path (Bryophyta).
                var reference = java.util.regex.Pattern.compile("(\\w+Test)#(\\w+)").matcher(decision);
                while (reference.find())
                {
                    assertTrue(variant.name() + " cites a real test: " + reference.group(),
                        testMethodExists(reference.group(1), reference.group(2)));
                }
            }
        }
    }

    /** The shared return watch covers every component-spending row without a dedicated case. */
    private static final String SHARED_RETURN = "exempt: the shared uncharge/return watch "
        + "(ChargeIntake.armCheck and watchReturn) covers its components; no item-specific custody "
        + "case exists yet (gap recorded 2026-12-04)";

    /**
     * The custody register mirrored in docs/design/CHARGED_ITEMS.md. Committed loads are locked by
     * committedLoadsAreExactlyTheRefundlessLoads; test: entries name real JUnit methods; exempt:
     * entries carry a written reason.
     */
    private static Map<String, String> custodyRegister()
    {
        Map<String, String> register = new LinkedHashMap<>();
        for (String key : List.of("CRYSTAL_HELM", "CRYSTAL_BODY", "CRYSTAL_LEGS", "CRYSTAL_SHIELD",
            "SUFFERING", "ENDURANCE", "ETHEREUM", "CRYSTAL_AXE", "CRYSTAL_PICKAXE", "CRYSTAL_HARPOON",
            "ECHO_BOOTS", "SLAYER_STAFF_E", "INFERNAL_AXE", "INFERNAL_PICKAXE", "INFERNAL_HARPOON"))
        {
            register.put(key, "committed");
        }
        register.put("TRIDENT_SEAS", "test:ChargeUnloadTest#anUnchargeClickMakesTheReturnedComponentsNeutral");
        register.put("ZORYA", "test:ZoryaUnchargeTest#unchargingAnUnknownCountTomeReturnsTheRunesWithoutARowAndKeepsTheAttackCost");
        register.put("BRYOPHYTA", "exempt: uncharge destroys the stored nature runes, so the chat count "
            + "books a measured spend (ChugBarrelTest#uncharingBryophytasStaffSpendsTheRunesItDestroys); "
            + "no neutral return exists");
        for (String key : List.of("TRIDENT_SWAMP", "TRIDENT_SWAMP_ENHANCED", "TRIDENT_SEAS_ENHANCED",
            "BLOWPIPE", "SHADOW", "SANGUINESTI", "SANGUINESTI_HOLY", "WARPED", "VENATOR", "VENATOR_ECHO",
            "EYE_OF_AYAK", "SCYTHE", "ATES", "SAILORS_AMULET", "TOME_OF_FIRE", "CRYSTAL_BOW",
            "CRYSTAL_HALBERD", "BOWFA", "SAELDOR", "BLOOD_FURY", "CRAW", "WEBWEAVER", "VIGGORA", "URSINE",
            "THAMMARON", "ACCURSED", "MEMOIRS", "TOXIC_STAFF", "SERPENTINE_HELM", "TONALZTICS",
            "TOME_OF_WATER", "TOME_OF_EARTH", "BONE_STAFF", "DIZANAS"))
        {
            register.put(key, SHARED_RETURN);
        }
        return register;
    }

    private static boolean testMethodExists(String simpleName, String method)
    {
        try (Stream<Path> files = Files.walk(Paths.get("src/test/java")))
        {
            Path source = files.filter(path -> path.getFileName().toString().equals(simpleName + ".java"))
                .findFirst().orElse(null);
            return source != null && Files.readString(source).contains(method + "(");
        }
        catch (IOException failed)
        {
            throw new UncheckedIOException(failed);
        }
    }

    /** The Check cell is a pattern key plus its count group and single-charge group. */
    private static void checkPattern(String cell, String at)
    {
        if ("-".equals(cell))
        {
            return;
        }
        String[] fields = cell.split(" ");
        assertEquals(at + " Check needs a pattern and two groups", 3, fields.length);
        java.util.regex.Pattern pattern = GameData.pattern(fields[0]);
        int groups = pattern.matcher("").groupCount();
        int count = Integer.parseInt(fields[1]), one = Integer.parseInt(fields[2]);
        assertTrue(at + " count group", count >= 1 && count <= groups);
        assertTrue(at + " single-charge group", one >= 0 && one <= groups);
    }

    /** An ids cell is number=GAMEVAL_NAME pairs; each number must be that constant's value. */
    private static List<Integer> assertNamedIds(Class<?> constants, String cell, String at)
        throws ReflectiveOperationException
    {
        List<Integer> ids = new ArrayList<>();
        if ("-".equals(cell))
        {
            return ids;
        }
        for (String part : cell.split(","))
        {
            int split = part.indexOf('=');
            assertTrue(at + " needs number=GAMEVAL_NAME: " + part, split > 0 && split < part.length() - 1);
            int id = Integer.parseInt(part.substring(0, split));
            String name = part.substring(split + 1);
            assertEquals(at + " " + name, id, constants.getField(name).getInt(null));
            ids.add(id);
        }
        return ids;
    }

    /** A recipe cell is qty*item pairs; "-" is empty. */
    private static Map<Integer, Long> recipe(String cell, String at) throws ReflectiveOperationException
    {
        Map<Integer, Long> recipe = new LinkedHashMap<>();
        if ("-".equals(cell))
        {
            return recipe;
        }
        for (String part : cell.split(" "))
        {
            int star = part.indexOf('*'), equals = part.indexOf('=');
            assertTrue(at + " recipe part: " + part, star > 0 && equals > star);
            long quantity = Long.parseLong(part.substring(0, star));
            int id = Integer.parseInt(part.substring(star + 1, equals));
            String name = part.substring(equals + 1);
            assertEquals(at + " " + name, id, ItemID.class.getField(name).getInt(null));
            assertTrue(at + " recipe quantity: " + part, quantity > 0);
            assertNull(at + " repeats recipe component " + id, recipe.put(id, quantity));
        }
        return recipe;
    }

    /** A fraction cell is num/den*item, returned as {item, numerator, denominator}; "-" is null. */
    private static long[] fraction(String cell, String at) throws ReflectiveOperationException
    {
        if ("-".equals(cell))
        {
            return null;
        }
        int slash = cell.indexOf('/'), star = cell.indexOf('*'), equals = cell.indexOf('=');
        assertTrue(at + " fraction shape: " + cell, slash > 0 && star > slash && equals > star);
        long numerator = Long.parseLong(cell.substring(0, slash));
        long denominator = Long.parseLong(cell.substring(slash + 1, star));
        int id = Integer.parseInt(cell.substring(star + 1, equals));
        String name = cell.substring(equals + 1);
        assertEquals(at + " " + name, id, ItemID.class.getField(name).getInt(null));
        assertTrue(at + " fraction range: " + cell, numerator > 0 && denominator > 0 && numerator <= denominator);
        return new long[] {id, numerator, denominator};
    }

    /** Aliases are lowercase, unique, semicolon-separated menu targets; "-" is empty. */
    private static List<String> aliases(String cell, String at)
    {
        if ("-".equals(cell))
        {
            return List.of();
        }
        List<String> aliases = new ArrayList<>();
        for (String alias : cell.split(";"))
        {
            assertFalse(at + " empty alias", alias.trim().isEmpty());
            assertEquals(at + " alias case: " + alias, alias.toLowerCase(Locale.ROOT), alias);
            assertFalse(at + " duplicate alias: " + alias, aliases.contains(alias));
            aliases.add(alias);
        }
        return aliases;
    }

    private static void row(List<ChargedItem> checked, ChargedItem variant, String name, boolean implemented, String family, ActionKind action,
        int units, int[] graphics, int[] animations, Object[] recipe, long[] fraction, List<String> aliases,
        int[] items)
    {
        String at = variant.name();
        assertEquals(at, name, variant.getDisplayName());
        assertEquals(at, implemented, variant.isImplemented());
        assertEquals(at, family, variant.getFamily());
        assertEquals(at, action, variant.getAction());
        assertEquals(at, units, variant.getUnits());
        assertArrayEquals(at, graphics, variant.getGraphics());
        assertArrayEquals(at, animations, variant.getAnimations());
        Map<Integer, Long> expected = new LinkedHashMap<>();
        for (int i = 0; i < recipe.length; i += 2)
        {
            expected.put((Integer) recipe[i], (Long) recipe[i + 1]);
        }
        assertEquals(at, new ArrayList<>(expected.entrySet()), new ArrayList<>(variant.getRecipe().entrySet()));
        assertArrayEquals(at, fraction, variant.getFraction());
        assertEquals(at, aliases, variant.getAliases());
        assertArrayEquals(at, items, variant.getItemIds());
        checked.add(variant);
    }

    private static int[] ints(int... values)
    {
        return values;
    }
}
