package io.github.dbstjr3377.dungeontrain.core;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** 무기. 모든 공격은 범위 공격이다. */
public final class WeaponDef extends ItemDef {
    public enum Shape {
        ARC,    // 앞쪽 부채꼴. size = 각도
        LINE,   // 앞쪽 직선(관통). size = 폭
        CIRCLE  // 자기 주변 원. size는 쓰지 않는다
    }

    public final double damage;
    public final double cooldownSeconds;
    public final Shape shape;
    /** 블록 단위 사거리. 일반 등급은 3. */
    public final double range;
    public final double size;
    public double knockback = 0.35;
    /** 기본 스킬(우클릭). 보조무기로 있을 때 F로 나가는 것도 이 스킬이다. */
    public Skill skill;
    /** 기본 스킬을 포함한 모든 스킬. */
    public final List<Skill> skills = new ArrayList<>();
    /** 평타와 스킬이 속성 피해인 특별한 무기만 정한다. 상태이상을 거는 것과는 상관없다. 보통은 null(일반 피해). */
    public Status element;

    public WeaponDef(String id, String name, Rarity rarity, double damage, double cooldownSeconds,
                     Shape shape, double range, double size) {
        super(id, name, rarity);
        this.damage = damage;
        this.cooldownSeconds = cooldownSeconds;
        this.shape = shape;
        this.range = range;
        this.size = size;
    }

    @Override public WeaponDef tag(Tag... t) { super.tag(t); return this; }

    @Override public WeaponDef stat(Stat s, double v) { super.stat(s, v); return this; }

    @Override public WeaponDef effect(String desc, Supplier<Effect> e) { super.effect(desc, e); return this; }

    public WeaponDef skill(Skill s) {
        if (skill(s.key()) != null) throw new IllegalStateException(id + ": 같은 키의 스킬이 둘입니다");
        if (skill == null) skill = s;
        skills.add(s);
        return this;
    }

    /** 이 키로 나가는 스킬. 없으면 null. */
    public Skill skill(Skill.Key key) {
        for (Skill s : skills) if (s.key() == key) return s;
        return null;
    }

    public WeaponDef element(Status s) { element = s; return this; }

    public WeaponDef knockback(double k) { knockback = k; return this; }
}
