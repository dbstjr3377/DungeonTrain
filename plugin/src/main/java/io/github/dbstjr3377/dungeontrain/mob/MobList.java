package io.github.dbstjr3377.dungeontrain.mob;

import static io.github.dbstjr3377.dungeontrain.mob.Attack.blast;
import static io.github.dbstjr3377.dungeontrain.mob.Attack.cross;
import static io.github.dbstjr3377.dungeontrain.mob.Attack.dash;
import static io.github.dbstjr3377.dungeontrain.mob.Attack.donut;
import static io.github.dbstjr3377.dungeontrain.mob.Attack.line;
import static io.github.dbstjr3377.dungeontrain.mob.Attack.sector;
import static io.github.dbstjr3377.dungeontrain.mob.Attack.slam;
import static io.github.dbstjr3377.dungeontrain.mob.MobDef.boss;
import static io.github.dbstjr3377.dungeontrain.mob.MobDef.mob;

import io.github.dbstjr3377.dungeontrain.core.Status;
import java.util.List;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;

/** 몬스터와 보스 목록. 수치는 전부 1스테이지 기준. */
final class MobList {
    private MobList() {}

    /** 스테이지 묶음 하나에 나오는 종류. basic은 근접, ranged는 원거리, elite는 크고 느린 몬스터. */
    record Pool(List<MobDef> basic, List<MobDef> ranged, List<MobDef> elite) {}

    // ---- 무덤 ----
    static final MobDef ROTTEN_ZOMBIE = mob("rotten_zombie", "썩은 좀비", EntityType.ZOMBIE, 120, 34,
            sector(2.8, 100, 1, 12, 34));
    static final MobDef BONE_SPEARMAN = mob("bone_spearman", "해골 창병", EntityType.SKELETON, 105, 36,
            line(4.2, 1.2, 1, 12, 36))
            .wear(Material.IRON_SPEAR, Material.CHAINMAIL_HELMET, null, null);
    static final MobDef LEAPING_SPIDER = mob("leaping_spider", "덮치는 거미", EntityType.SPIDER, 95, 34,
            dash(6, 1.6, 1, 13, 48), sector(2.4, 110, 0.9, 11, 34)).body(0.31, 0.9, 1);
    static final MobDef BONE_ARCHER = mob("bone_archer", "해골 궁수", EntityType.SKELETON, 90, 32,
            line(12, 1.1, 1, 14, 48)).body(0.25, 1, 1).keep(7)
            .wear(Material.BOW, null, null, null);
    static final MobDef GRAVE_BRUTE = mob("grave_brute", "무덤 거한", EntityType.ZOMBIE, 160, 48,
            slam(3.2, 1, 14, 46).push(0.5)).body(0.22, 1.45, 0.4)
            .wear(Material.STONE_AXE, null, Material.LEATHER_CHESTPLATE, Color.fromRGB(0x4A3B2A));

    // ---- 사막과 늪 ----
    static final MobDef VENOM_SPIDER = mob("venom_spider", "독거미", EntityType.CAVE_SPIDER, 95, 30,
            sector(2.5, 100, 1, 11, 30).inflict(Status.POISON, 4, 4)).body(0.33, 1.3, 1);
    static final MobDef SAND_HUSK = mob("sand_husk", "사막 망자", EntityType.HUSK, 130, 36,
            sector(3, 120, 1, 12, 36).inflict(Status.WEAK, Status.MARK_PERCENT, 2))
            .wear(Material.GOLDEN_SWORD, null, null, null);
    static final MobDef AXE_RAIDER = mob("axe_raider", "도끼 약탈자", EntityType.VINDICATOR, 125, 40,
            dash(7, 1.6, 1, 14, 50), sector(3, 90, 1, 12, 36)).body(0.29, 1, 0.8)
            .wear(Material.IRON_AXE, null, null, null);
    static final MobDef CROSSBOW_RAIDER = mob("crossbow_raider", "쇠뇌 약탈자", EntityType.PILLAGER, 95, 36,
            line(14, 1.1, 1, 14, 50)).body(0.25, 1, 1).keep(8)
            .wear(Material.CROSSBOW, null, null, null);
    static final MobDef SWAMP_WITCH = mob("swamp_witch", "늪 마녀", EntityType.WITCH, 100, 32,
            blast(2.2, 10, 1, 14, 54).inflict(Status.POISON, 5, 4)).body(0.24, 1, 1).keep(7);
    static final MobDef SAND_GIANT = mob("sand_giant", "모래 거한", EntityType.HUSK, 160, 48,
            slam(3.4, 1, 14, 50).push(0.5), line(5, 2, 0.9, 14, 40)).body(0.22, 1.5, 0.3)
            .wear(Material.MACE, null, Material.GOLDEN_CHESTPLATE, null);

    // ---- 얼음 ----
    static final MobDef FROZEN_CORPSE = mob("frozen_corpse", "얼어붙은 시체", EntityType.ZOMBIE_VILLAGER, 130, 34,
            sector(2.9, 110, 1, 12, 34).inflict(Status.CHILL, 2, 3))
            .wear(Material.IRON_SWORD, Material.BLUE_ICE, null, null);
    static final MobDef DROWNED_LANCER = mob("drowned_lancer", "익사한 창병", EntityType.DROWNED, 125, 38,
            line(4.8, 1.3, 1, 12, 36).inflict(Status.CHILL, 2, 3))
            .wear(Material.TRIDENT, null, null, null);
    static final MobDef FROST_ARCHER = mob("frost_archer", "서리 궁수", EntityType.STRAY, 95, 32,
            line(13, 1.2, 1, 14, 48).inflict(Status.CHILL, 3, 3)).body(0.25, 1, 1).keep(7.5)
            .wear(Material.BOW, null, null, null);
    static final MobDef ICE_GOLEM = mob("ice_golem", "얼음 골렘", EntityType.IRON_GOLEM, 160, 50,
            slam(3.4, 1, 14, 50).inflict(Status.CHILL, 3, 3).push(0.5)).body(0.23, 0.85, 0.2);

    // ---- 불과 심연 ----
    static final MobDef HELL_PIGLIN = mob("hell_piglin", "지옥 돼지 전사", EntityType.ZOMBIFIED_PIGLIN, 135, 38,
            dash(6.5, 1.6, 1, 13, 48).inflict(Status.BURN, 2, 3), sector(3, 100, 1, 12, 34)).body(0.3, 1, 0.8)
            .wear(Material.GOLDEN_AXE, null, null, null);
    static final MobDef BLACK_KNIGHT = mob("black_knight", "검은 기사", EntityType.WITHER_SKELETON, 140, 40,
            sector(3.2, 110, 1, 12, 34).inflict(Status.BLEED, 3, 3)).body(0.29, 0.95, 0.7)
            .wear(Material.NETHERITE_SWORD, Material.NETHERITE_HELMET, null, null);
    static final MobDef EMBER_SPIRIT = mob("ember_spirit", "불꽃 정령", EntityType.BLAZE, 100, 34,
            blast(2.2, 11, 1, 13, 50).inflict(Status.BURN, 3, 3)).body(0.26, 1, 1).keep(7);
    static final MobDef DARK_PRIEST = mob("dark_priest", "암흑 사제", EntityType.EVOKER, 105, 34,
            blast(2, 11, 1, 14, 56).count(3).inflict(Status.VULNERABLE, Status.MARK_PERCENT, 3)).body(0.25, 1, 1).keep(7.5);
    static final MobDef FLAME_BRUTE = mob("flame_brute", "화염 거한", EntityType.ZOMBIFIED_PIGLIN, 160, 50,
            slam(3.4, 1, 14, 48).inflict(Status.BURN, 3, 3).push(0.5), line(5, 2, 0.9, 14, 40)).body(0.23, 1.5, 0.3)
            .wear(Material.MACE, Material.GOLDEN_HELMET, Material.NETHERITE_CHESTPLATE, null);

    /** 두 스테이지마다 다음 묶음. 마지막 묶음은 계속 쓴다. */
    static final List<Pool> POOLS = List.of(
            new Pool(List.of(ROTTEN_ZOMBIE, BONE_SPEARMAN, LEAPING_SPIDER), List.of(BONE_ARCHER), List.of(GRAVE_BRUTE)),
            new Pool(List.of(SAND_HUSK, VENOM_SPIDER, AXE_RAIDER), List.of(CROSSBOW_RAIDER, SWAMP_WITCH), List.of(SAND_GIANT)),
            new Pool(List.of(FROZEN_CORPSE, DROWNED_LANCER, AXE_RAIDER), List.of(FROST_ARCHER), List.of(ICE_GOLEM)),
            new Pool(List.of(HELL_PIGLIN, BLACK_KNIGHT), List.of(EMBER_SPIRIT, DARK_PRIEST), List.of(FLAME_BRUTE)));

    // ---- 보스 ----
    /** 스테이지 순서. 끝나면 처음부터 다시. */
    static final List<MobDef> BOSSES = List.of(
            boss("boss_gravekeeper", "무덤지기", EntityType.ZOMBIE, 1800, 75,
                    sector(4.2, 130, 0.9, 16, 32), slam(4.6, 1.3, 21, 38).push(0.6), dash(9, 2.2, 1.1, 18, 38))
                    .body(0.29, 2, 0)
                    .wear(Material.IRON_SHOVEL, Material.IRON_HELMET, Material.LEATHER_CHESTPLATE, Color.fromRGB(0x2E3A2A)),
            boss("boss_bone_general", "해골 대장군", EntityType.SKELETON, 1750, 72,
                    line(12, 1.8, 0.9, 16, 30).repeat(1), sector(4.2, 150, 1, 15, 30), blast(2.3, 12, 1, 20, 36).count(4))
                    .body(0.3, 1.9, 0)
                    .wear(Material.DIAMOND_SPEAR, Material.GOLDEN_HELMET, Material.CHAINMAIL_CHESTPLATE, null),
            boss("boss_spider_queen", "거미 여왕", EntityType.SPIDER, 1800, 70,
                    sector(4.4, 110, 0.9, 15, 28).inflict(Status.POISON, 5, 4), dash(10, 2.8, 1.2, 16, 34),
                    blast(2.5, 13, 0.9, 20, 34).count(4).inflict(Status.POISON, 6, 4))
                    .body(0.33, 2, 0),
            boss("boss_desert_tyrant", "사막의 폭군", EntityType.HUSK, 1900, 78,
                    slam(4.8, 1.3, 21, 36).inflict(Status.WEAK, Status.MARK_PERCENT, 3).push(0.6), cross(9, 2, 1, 18, 34),
                    dash(9, 2.2, 1.1, 17, 36), sector(4.2, 120, 0.9, 15, 30))
                    .body(0.29, 2, 0)
                    .wear(Material.MACE, Material.GOLDEN_HELMET, Material.GOLDEN_CHESTPLATE, null),
            boss("boss_siege_beast", "공성 야수", EntityType.RAVAGER, 2000, 80,
                    dash(12, 2.8, 1.2, 18, 30).repeat(1).push(0.6), sector(4.8, 120, 1, 16, 32).push(0.5),
                    donut(3.2, 8, 1.1, 21, 36))
                    .body(0.3, 1.1, 0),
            boss("boss_flame_lord", "불꽃 군주", EntityType.BLAZE, 1750, 72,
                    blast(2.5, 14, 1, 19, 34).count(5).inflict(Status.BURN, 3, 4),
                    cross(10, 1.8, 1.1, 18, 34).inflict(Status.BURN, 3, 3),
                    slam(4.8, 1.2, 19, 34).inflict(Status.BURN, 3, 3).push(0.5))
                    .body(0.29, 2, 0).keep(5),
            boss("boss_frost_giant", "서리 거인", EntityType.IRON_GOLEM, 2050, 80,
                    slam(5, 1.3, 21, 36).inflict(Status.CHILL, 4, 3).push(0.6),
                    line(10, 2.6, 1.1, 18, 34).inflict(Status.CHILL, 4, 3),
                    donut(3.2, 8, 1, 21, 34).inflict(Status.CHILL, 4, 3), sector(4.6, 110, 0.9, 16, 30))
                    .body(0.29, 1.35, 0),
            boss("boss_black_commander", "검은 기사단장", EntityType.WITHER_SKELETON, 1900, 78,
                    sector(4.4, 120, 0.85, 15, 32).repeat(2).inflict(Status.BLEED, 3, 4), dash(10, 2.2, 1.2, 16, 34),
                    cross(9, 2, 1.1, 18, 34))
                    .body(0.32, 1.6, 0)
                    .wear(Material.NETHERITE_SWORD, Material.NETHERITE_HELMET, Material.NETHERITE_CHESTPLATE, null),
            boss("boss_abyss_priest", "심연의 대사제", EntityType.EVOKER, 1850, 76,
                    blast(2.4, 14, 1, 19, 34).count(6).inflict(Status.VULNERABLE, Status.MARK_PERCENT, 4),
                    donut(3.2, 9, 1.1, 21, 36), cross(11, 1.8, 1.1, 18, 34),
                    slam(4.8, 1.3, 19, 34).push(0.6))
                    .body(0.28, 1.8, 0).keep(6));
}
