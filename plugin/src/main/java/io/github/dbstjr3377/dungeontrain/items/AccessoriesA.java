package io.github.dbstjr3377.dungeontrain.items;

import static io.github.dbstjr3377.dungeontrain.core.Rarity.*;
import static io.github.dbstjr3377.dungeontrain.core.Stat.*;

import io.github.dbstjr3377.dungeontrain.core.ItemDef;
import io.github.dbstjr3377.dungeontrain.core.Rarity;
import io.github.dbstjr3377.dungeontrain.core.Registry;
import io.github.dbstjr3377.dungeontrain.core.Status;
import io.github.dbstjr3377.dungeontrain.core.Tag;
import io.github.dbstjr3377.dungeontrain.items.AccessoriesAEffects.*;

/** 화상, 감전, 독, 출혈, 냉기, 카타나, 처형 장신구 40개. "적중"은 공격과 스킬이 맞은 것이다. */
public final class AccessoriesA {
    private AccessoriesA() {}

    private static ItemDef item(String id, String name, Rarity rarity, Tag... tags) {
        return Registry.add(new ItemDef(id, name, rarity).tag(tags));
    }

    public static void register() {
        common();
        uncommon();
        rare();
        legendary();
    }

    private static void common() {
        item("ember_ring", "불씨 반지", COMMON, Tag.BURN).stat(POWER, 5).stat(STATUS_POWER, 8);
        item("copper_coil_bracelet", "구리 코일 팔찌", COMMON, Tag.SHOCK).stat(ATTACK_SPEED, 7).stat(MOVE_SPEED, 2);
        item("toxic_vial", "독액 병", COMMON, Tag.POISON).stat(STATUS_POWER, 16);
        item("beast_fang", "짐승 송곳니", COMMON, Tag.BLEED).stat(ATTACK_SPEED, 5).stat(STATUS_POWER, 8);
        item("frost_earring", "서리 귀걸이", COMMON, Tag.CHILL).stat(HASTE, 6).stat(MAX_HP, 35);
        item("tsuba_charm", "코등이 부적", COMMON, Tag.KATANA).stat(POWER, 6).stat(ATTACK_SPEED, 4);
        item("headsman_gloves", "망나니 장갑", COMMON, Tag.EXECUTE).stat(POWER, 6).stat(FIXED_DAMAGE, 0.7);
        item("worn_travel_boots", "낡은 여행 장화", COMMON).stat(MOVE_SPEED, 3.5).stat(MAX_HP, 35);
        item("soldier_dog_tag", "병사의 인식표", COMMON).stat(POWER, 5).stat(DEFENSE, 2.5);
        item("flint_gloves", "부싯돌 장갑", COMMON, Tag.BURN).stat(POWER, 5)
                .effect("적중 시 20% 확률로 화상 1중첩(3초)", () -> AccessoriesAEffects.inflict(20, 3, 1, Status.BURN));
        item("serrated_ring", "톱니 반지", COMMON, Tag.BLEED).stat(ATTACK_SPEED, 5)
                .effect("적중 시 20% 확률로 출혈 1중첩(3초)", () -> AccessoriesAEffects.inflict(20, 3, 1, Status.BLEED));
        item("static_boots", "정전기 장화", COMMON, Tag.SHOCK).stat(MOVE_SPEED, 3.5)
                .effect("적중 시 25% 확률로 감전 1중첩(3초)", () -> AccessoriesAEffects.inflict(25, 3, 1, Status.SHOCK));
    }

    private static void uncommon() {
        item("plague_doctor_mask", "역병 의사 가면", UNCOMMON, Tag.POISON).stat(STATUS_POWER, 16).stat(MAX_HP, 56);
        item("storm_feather", "폭풍 깃털", UNCOMMON, Tag.SHOCK).stat(ATTACK_SPEED, 11).stat(MOVE_SPEED, 5);
        item("twin_sheath_belt", "쌍칼집 허리띠", UNCOMMON, Tag.KATANA, Tag.BLEED).stat(ATTACK_SPEED, 8).stat(STATUS_POWER, 16);
        item("guillotine_necklace", "단두대 목걸이", UNCOMMON, Tag.EXECUTE).stat(POWER, 10).stat(FIXED_DAMAGE, 1.4);
        item("frostfire_earring", "서리불꽃 귀걸이", UNCOMMON, Tag.BURN, Tag.CHILL).stat(STATUS_POWER, 16).stat(HASTE, 10);
        item("venom_gland", "맹독 주머니", UNCOMMON, Tag.POISON)
                .effect("적중 시 35% 확률로 중독 2중첩(3초)", () -> AccessoriesAEffects.inflict(35, 3, 2, Status.POISON));
        item("spark_cube", "방전 큐브", UNCOMMON, Tag.SHOCK)
                .effect("4번째 공격마다 맞은 적 하나와\n그 주변 적 2명에게 번개가 튄다.\n기본 피해의 50%, 감전 1중첩(3초)", SparkCube::new);
        item("undying_lantern", "꺼지지 않는 등불", UNCOMMON, Tag.BURN).stat(STATUS_POWER, 14)
                .effect("화상에 걸린 적이 죽으면\n2.5블록 안의 적에게 화상 2중첩(4초)", UndyingLantern::new);
        item("thorned_bracelet", "가시 팔찌", UNCOMMON, Tag.BLEED).stat(ATTACK_SPEED, 9)
                .effect("적의 출혈 1중첩마다 그 적에게 주는\n공격과 스킬 피해 +2%", ThornedBracelet::new);
        item("superconductor_orb", "초전도 구슬", UNCOMMON, Tag.CHILL, Tag.SHOCK).stat(HASTE, 11)
                .effect("적중 시 30% 확률로\n냉기와 감전 1중첩씩(3초)",
                        () -> AccessoriesAEffects.inflict(30, 3, 1, Status.CHILL, Status.SHOCK));
        item("quickdraw_sheath", "발도 칼집", UNCOMMON, Tag.KATANA).stat(POWER, 9)
                .effect("적을 처치하거나 2.5초 동안\n공격하지 않으면 다음 공격 피해 +30%\n(카타나를 들고 있으면 +50%)", QuickdrawSheath::new);
        item("carrion_skull", "시체 독수리 해골", UNCOMMON, Tag.EXECUTE, Tag.POISON).stat(POWER, 9)
                .effect("체력 35% 이하인 적에게 주는\n모든 피해 +25%(지속 피해 포함)", CarrionSkull::new);
    }

    private static void rare() {
        item("salamander_heart", "불도마뱀 심장", RARE, Tag.BURN).stat(POWER, 15).stat(STATUS_POWER, 24);
        item("kaishaku_mask", "참수인의 가면", RARE, Tag.KATANA, Tag.EXECUTE)
                .stat(POWER, 14).stat(ATTACK_SPEED, 8).stat(FIXED_DAMAGE, 1.4);
        item("blast_furnace_core", "용광로 핵", RARE, Tag.BURN)
                .effect("적중 시 40% 확률로 화상 1중첩(3초).\n5중첩 이상이면 모두 태워\n3블록 안의 적에게 중첩당\n기본 피해의 50% 폭발(5초마다)", BlastFurnaceCore::new);
        item("rupture_fang", "파열 송곳니", RARE, Tag.BLEED)
                .effect("적중 시 40% 확률로 출혈 1중첩(3초).\n7번째 공격마다 맞은 적의\n출혈을 모두 터뜨려 중첩당\n기본 피해의 60% 피해", RuptureFang::new);
        item("moonblade_tsuba", "반월 코등이", RARE, Tag.KATANA, Tag.BLEED)
                .effect("3번째 공격마다 앞 5블록에 검기.\n기본 피해의 50%, 출혈 1중첩(3초)", MoonbladeTsuba::new);
        item("miasma_censer", "역병 향로", RARE, Tag.POISON).stat(STATUS_POWER, 24)
                .effect("중독된 적이 죽으면 3블록 안의\n적에게 중첩의 절반을 옮기고(4초)\n중첩당 기본 피해의 5% 피해", MiasmaCenser::new);
        item("thunderhead_crown", "먹구름 왕관", RARE, Tag.SHOCK).stat(ATTACK_SPEED, 15)
                .effect("적중 시 60% 확률로 감전 1중첩(3초).\n10중첩이 되면 5중첩을 방전시켜\n3블록 안의 적에게\n기본 피해의 150%(6초마다)", ThunderheadCrown::new);
        item("glacier_heart", "빙하 심장", RARE, Tag.CHILL).stat(HASTE, 9).stat(MAX_HP, 52)
                .effect("적중 시 냉기 1중첩(3초).\n적을 기절시키면 얼음이 터져\n3블록 안의 적에게\n기본 피해의 180%(3초마다)", GlacierHeart::new);
        item("pyromancer_book", "화염술사의 서", RARE, Tag.BURN).stat(STATUS_POWER, 24)
                .effect("적중 시 25% 확률로 화상 1중첩(3초).\n#화상 하나당 화상 피해 +10%", PyromancerBook::new);
        item("blood_moon_amulet", "핏빛 달 부적", RARE, Tag.BLEED).stat(ATTACK_SPEED, 8).stat(STATUS_POWER, 11)
                .effect("#출혈 하나당 출혈 피해 +10%,\n출혈에 걸린 적에게 주는\n공격과 스킬 피해 +2%", BloodMoonAmulet::new);
    }

    private static void legendary() {
        item("boiling_blood_heart", "끓는 피의 심장", LEGENDARY, Tag.BURN, Tag.BLEED).stat(STATUS_POWER, 24).stat(ATTACK_SPEED, 9)
                .effect("화상을 걸면 출혈도, 출혈을 걸면\n화상도 1중첩 함께 건다(3초).\n둘 다 걸린 적은 지속 피해 +25%", BoilingBloodHeart::new);
        item("hydra_skull", "히드라의 머리뼈", LEGENDARY, Tag.POISON)
                .effect("적중 시 중독 1중첩(4초).\n#독 하나당 중독 피해 +10%.\n20중첩이 되면 10중첩을 터뜨려\n기본 피해의 300%(10초마다)", HydraSkull::new);
        item("thundergod_bell", "뇌신의 방울", LEGENDARY, Tag.SHOCK)
                .effect("적중 시 감전 1중첩(3초).\n1.5초마다 적중 시 6블록 안의\n감전된 적 모두에게 번개.\n#감전 하나당 기본 피해의 15%", ThundergodBell::new);
        item("winter_queen_crown", "겨울 여왕의 왕관", LEGENDARY, Tag.CHILL).stat(HASTE, 14).stat(POWER, 12)
                .effect("적중 시 냉기 1중첩(3초).\n냉기에 걸리거나 기절한 적에게\n주는 피해가 #냉기 하나당 +5%", WinterQueenCrown::new);
        item("swordsaint_cape", "검성의 하오리", LEGENDARY, Tag.KATANA).stat(POWER, 14).stat(ATTACK_SPEED, 10)
                .effect("#카타나 하나당 위력 +2, 공격 속도 +2%.\n카타나를 들고 있으면\n4번째 공격마다 피해 +50%", SwordsaintCape::new);
        item("reaper_hood", "사신의 두건", LEGENDARY, Tag.EXECUTE)
                .effect("적이 잃은 체력만큼 피해 증가(최대 +50%).\n적중 시 체력이 (5% + #처형 하나당 1.5%)\n이하인 적을 처형한다. 처치하면 3초간\n공격 속도 +20%, 이동 속도 +14%", ReaperHood::new);
    }
}
