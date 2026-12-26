package io.github.dbstjr3377.dungeontrain.core;

/** 피해 한 번. 효과가 onDealing/onTaking에서 값을 바꿀 수 있다. */
public final class DamageInfo {
    public enum Kind { ATTACK, SKILL, EFFECT, DOT }

    public final Combatant source; // null일 수 있다
    public final Combatant target;
    public final Kind kind;
    /** 위력, 치명타, 방어력 적용 전 피해. onHit/onHurt에서는 실제로 들어간 피해. */
    public double amount;
    public boolean canCrit;
    public double bonusCritChance;
    public double bonusCritDamage;
    public boolean crit;
    public boolean ignoreDefense;
    public boolean cancelled;

    public DamageInfo(Combatant source, Combatant target, Kind kind, double amount) {
        this.source = source;
        this.target = target;
        this.kind = kind;
        this.amount = amount;
        this.canCrit = isDirect();
    }

    /** 무기 공격이나 스킬로 직접 맞힌 피해. 추가 효과는 보통 이때만 발동한다. */
    public boolean isDirect() {
        return kind == Kind.ATTACK || kind == Kind.SKILL;
    }

    public DamageInfo multiply(double m) {
        amount *= m;
        return this;
    }
}
