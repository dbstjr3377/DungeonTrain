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
    /** 자세(Fighter.takeStance)를 잡는 동안 손에 든 모습을 모델 <id>_stance로 바꾼다. */
    public boolean stanceModel;
    /** 기본 스킬(우클릭). */
    public Skill skill;
    /** 기본 스킬을 포함한 모든 스킬. */
    public final List<Skill> skills = new ArrayList<>();
    /** 평타와 스킬이 속성 피해인 특별한 무기만 정한다. 상태이상을 거는 것과는 상관없다. 보통은 null(일반 피해). */
    public Status element;

    /** 평타 피해 가운데 속성 피해로 바뀌는 몫(0~1)과 그 속성. */
    public double converted;
    public Status convertedTo;

    /** 콤보의 한 타. hits번을 gap틱마다 때리고, 한 번마다 mult배의 피해를 준다. oneSwing이면 한 번 휘두른 참격 하나가 여러 번 때린다. */
    public record Strike(Shape shape, double range, double size, double mult, int hits, int gap, boolean oneSwing) {
        public Strike(Shape shape, double range, double size, double mult, int hits) { this(shape, range, size, mult, hits, 4, false); }
    }

    /** 평타를 점으로 그리지 않고 톱니 참격 모델(engine/Gash)로 보여준다. 그림의 각도에 맞춰 size는 130이어야 한다. */
    public boolean bite;

    /** 평타가 차례로 도는 콤보. 비어 있으면 늘 같은 평타다. */
    public List<Strike> combo = List.of();

    /**
     * 모든 무기 피해와 몬스터 체력에 곱하는 값. 플레이어끼리의 싸움만 따로 줄이지 않고 둘을 같이 낮춘다.
     * 등록할 때 적는 피해는 곱하기 전 값이다. 고정 피해처럼 무기 피해에서 나오지 않는 수치는 이 배율에 맞춰 적는다.
     */
    public static final double DAMAGE_SCALE = 0.35;

    public WeaponDef(String id, String name, Rarity rarity, double damage, double cooldownSeconds,
                     Shape shape, double range, double size) {
        super(id, name, rarity);
        this.damage = damage * DAMAGE_SCALE;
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

    /** 평타 피해의 percent%를 속성 피해로 바꾼다. */
    public WeaponDef convert(Status s, double percent) { convertedTo = s; converted = percent / 100; return this; }

    public WeaponDef combo(Strike... s) { combo = List.of(s); return this; }

    /** 이 무기로 count번째(1부터) 평타. */
    public Strike strike(int count) { return combo.isEmpty() ? new Strike(shape, range, size, 1, 1) : combo.get((count - 1) % combo.size()); }

    /** 초당 공격력. 콤보 무기는 한 바퀴를 평균 낸다. */
    public double dps() { return damage * combo.stream().mapToDouble(s -> s.mult * s.hits).average().orElse(1) / cooldownSeconds; }

    public WeaponDef bite() { bite = true; return this; }

    /** 기술을 담을 때(Fighter.prime) 손에 든 칼이 단색으로 번쩍였다가 서서히 돌아온다. 아이템을 바꾸면 손이 내려갔다 올라오므로, 모델(items/<id>)이 쿨다운의 남은 양을 보고 그림만 바꾼다. */
    public boolean blink;

    public WeaponDef blink() { blink = true; return this; }

    /** 기술을 담은(Fighter.prime) 뒤의 좌클릭에 평타 대신 나가는 것. */
    public java.util.function.Consumer<Fighter> release;

    public WeaponDef release(java.util.function.Consumer<Fighter> r) { release = r; return this; }

    public WeaponDef stance() { stanceModel = true; return this; }

    public WeaponDef knockback(double k) { knockback = k; return this; }
}
