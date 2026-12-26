package io.github.dbstjr3377.dungeontrain.mob;

import java.util.List;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;

/**
 * 몬스터 정의. hp와 damage는 1스테이지 값.
 * keep: 0이면 붙어서 싸우고, 0보다 크면 그 거리를 유지한다. weight: 넉백 배율(0이면 면역).
 */
public record MobDef(String id, String name, EntityType type, double hp, double damage, boolean boss,
                     double speed, double scale, double keep, double weight,
                     Material hand, Material head, Material chest, Color dye, List<Attack> attacks) {

    static MobDef mob(String id, String name, EntityType type, double hp, double damage, Attack... attacks) {
        return new MobDef(id, name, type, hp, damage, false, 0.28, 1, 0, 1, null, null, null, null, List.of(attacks));
    }

    static MobDef boss(String id, String name, EntityType type, double hp, double damage, Attack... attacks) {
        return new MobDef(id, name, type, hp, damage, true, 0.3, 2, 0, 0, null, null, null, null, List.of(attacks));
    }

    MobDef body(double speed, double scale, double weight) {
        return new MobDef(id, name, type, hp, damage, boss, speed, scale, keep, weight, hand, head, chest, dye, attacks);
    }

    /** 거리를 유지하며 싸운다. */
    MobDef keep(double distance) {
        return new MobDef(id, name, type, hp, damage, boss, speed, scale, distance, weight, hand, head, chest, dye, attacks);
    }

    /** 장비. 없는 것은 null. dye는 가죽 장비 색. */
    MobDef wear(Material hand, Material head, Material chest, Color dye) {
        return new MobDef(id, name, type, hp, damage, boss, speed, scale, keep, weight, hand, head, chest, dye, attacks);
    }

    /** 붙어서 싸울 때 멈추는 거리. */
    double near() {
        return attacks.stream().mapToDouble(Attack::start).min().orElse(2) * 0.85;
    }
}
