package io.github.dbstjr3377.dungeontrain.sim;

import io.github.dbstjr3377.dungeontrain.core.*;
import java.util.*;

/** 빌드의 방향. 여기에 줄을 더하면 새 빌드가 생긴다. */
final class Themes {
    /** pool: 이 빌드다운 장신구. */
    record Theme(String name, List<String> weapons, Set<String> pool, Set<String> augments) {}

    static final List<Theme> ALL = new ArrayList<>();

    private Themes() {}

    /** tags의 태그가 있거나 extra에 적힌 장신구, 보조무기, 증강을 모은다. */
    private static void add(String name, String weapons, String tags, String extra) {
        Set<Tag> t = EnumSet.noneOf(Tag.class);
        for (String s : tags.split(" ")) if (!s.isEmpty()) t.add(Tag.valueOf(s));
        Set<String> ex = new HashSet<>(List.of(extra.split(" "))), pool = new LinkedHashSet<>(), aug = new LinkedHashSet<>();
        for (String id : Content.ACCESSORIES) if (ex.contains(id) || !Collections.disjoint(Registry.item(id).tags, t)) pool.add(id);
        for (AugmentDef a : Registry.augments()) if (!Content.BANNED.contains(a.id) && (ex.contains(a.id) || !Collections.disjoint(a.tags, t))) aug.add(a.id);
        for (String s : ex) if (!s.isEmpty() && Registry.item(s) == null && Registry.augment(s) == null) throw new IllegalArgumentException(s);
        // 태그 장신구가 모자라면 일반 등급 순수 스탯으로 채운다
        for (String id : Content.ACCESSORIES)
            if (pool.size() < 13 && Registry.item(id).rarity == Rarity.COMMON && Registry.item(id).effect == null) pool.add(id);
        ALL.add(new Theme(name, List.of(weapons.split(" ")), pool, aug));
    }

    static void load() {
        add("위력", "nothung bounty_greatsword sun_greatsword", "",
                "soldier_dog_tag tsuba_charm headsman_gloves copper_coin salamander_heart winter_queen_crown giant_heart guillotine_necklace "
                + "kaishaku_mask piggy_bank vampire_ring vampire_heart midas_glove gale_heart swordsaint_cape ember_ring "
                + "blunt_force beginning_to_end symphony_of_war colossal_blade killing_time");
        add("방어력", "storm_maul glacier_hammer old_sword", "TANK", "soldier_dog_tag");
        add("딜탱", "devil_blood_sword storm_maul bounty_greatsword nothung", "TANK VITALITY LIFESTEAL", "");
        add("체력", "wooden_maul devil_blood_sword sun_greatsword", "VITALITY", "frost_earring plague_doctor_mask worn_travel_boots glacier_heart");
        add("피흡", "devil_blood_sword crimson_scythe", "LIFESTEAL", "vampire_ring life_necklace heart_pebble giant_heart giant_fork duelist_ring");
        add("화상", "ashen_spear sun_greatsword", "BURN", "");
        add("감전", "thunder_katana storm_maul", "SHOCK", "");
        add("독", "viper_dagger rusty_dagger", "POISON", "needle_bracelet breeze_boots");
        add("출혈", "uchigatana crimson_scythe devil_blood_sword", "BLEED", "");
        add("냉기", "frost_katana glacier_hammer", "CHILL", "storm_feather duelist_ring");
        add("속성 혼합", "thunder_katana ashen_spear frost_katana", "BURN SHOCK POISON BLEED CHILL", "");
        add("CC기", "glacier_hammer eye_whip wooden_maul", "CHILL", "repulsor bull_rush apprentice_book archmage_orb sage_necklace guard_helmet storm_feather");
        add("타수", "eclipse_katana viper_dagger gilded_rapier thunder_katana", "SPEED",
                "copper_coil_bracelet storm_feather thorned_bracelet serrated_ring static_boots spark_cube thunderhead_crown thundergod_bell glacier_heart "
                + "rupture_fang swordsaint_cape typhoon light_em_up");
        add("고정 피해", "nothung gilded_rapier", "FIXED", "storm_feather copper_coil_bracelet duelist_ring deft");
        add("치명타", "eclipse_katana whip bounty_greatsword", "CRIT", "storm_feather tsuba_charm");
        add("원거리", "eye_whip whip sun_greatsword ashen_spear", "", "giant_fork hawk_eye bloodmoon_earring storm_feather breeze_boots worn_travel_boots "
                + "gale_heart apprentice_book archmage_orb duelist_ring static_boots sage_necklace salamander_heart wind_bell judgement_mask "
                + "skilled_spacing colossal_blade typhoon spellblade goliath storm_runner tap_dance");
        add("스킬", "sun_greatsword eye_whip nothung eclipse_katana", "SKILL", "frost_earring frostfire_earring winter_queen_crown superconductor_orb");
        add("카타나", "eclipse_katana thunder_katana frost_katana uchigatana practice_katana", "KATANA", "storm_feather keen_earring");
        add("처형", "bounty_greatsword eclipse_katana", "EXECUTE", "storm_feather soldier_dog_tag");
        add("황금", "gilded_rapier bounty_greatsword", "GOLD", "");
    }

    /** 섞지 않은 무작위 빌드. 아이템 값어치를 치우침 없이 재는 데 쓴다. */
    static Build random(Random r) {
        while (true) {
            String[] a = new String[Build.SIZE];
            a[0] = pick(Content.WEAPONS, r);
            a[1] = pick(Content.WEAPONS, r);
            a[2] = pick(Content.OFFHANDS, r);
            for (int i = 3; i < 3 + Build.ACC; i++) a[i] = pick(Content.ACCESSORIES, r);
            for (AugmentDef.Tier t : AugmentDef.Tier.values()) a[3 + Build.ACC + t.ordinal()] = pick(Content.AUGMENTS.get(t), r);
            Build b = new Build(a);
            if (b.legal()) return b;
        }
    }

    static String pick(List<String> l, Random r) { return l.get(r.nextInt(l.size())); }
}
