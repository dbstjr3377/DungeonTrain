package io.github.dbstjr3377.dungeontrain.core;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** 장신구 정의. 무기는 {@link WeaponDef}. */
public class ItemDef {
    /** 순수 스탯 : 특수효과 : 스탯+효과 = 4 : 2 : 4 */
    public enum Type { STAT, EFFECT, HYBRID }

    public final String id;
    public final String name;
    public final Rarity rarity;
    public final Set<Tag> tags = EnumSet.noneOf(Tag.class);
    public final Map<Stat, Double> stats = new EnumMap<>(Stat.class);
    public final List<String> description = new ArrayList<>();
    public Supplier<Effect> effect;

    public ItemDef(String id, String name, Rarity rarity) {
        if (!id.matches("[a-z0-9_]+")) throw new IllegalArgumentException("잘못된 id: " + id);
        this.id = id;
        this.name = name;
        this.rarity = rarity;
    }

    public ItemDef tag(Tag... t) {
        tags.addAll(List.of(t));
        return this;
    }

    public ItemDef stat(Stat s, double v) {
        stats.merge(s, v, Double::sum);
        return this;
    }

    /** 설명은 한 줄에 30자 안쪽. 수치를 꼭 적는다. */
    public ItemDef effect(String desc, Supplier<Effect> e) {
        description.addAll(List.of(desc.split("\n")));
        effect = e;
        return this;
    }

    public Type type() {
        return effect == null ? Type.STAT : stats.isEmpty() ? Type.EFFECT : Type.HYBRID;
    }

    public boolean isWeapon() {
        return this instanceof WeaponDef;
    }
}
