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
    /** 메가 크리티컬. true면 crit도 true다. */
    public boolean megaCrit;
    public boolean ignoreDefense;
    /** 위력의 영향을 몇 배로 받는지. */
    public double powerScale = 1;
    /** 정해진 피해. 위력, 스킬 피해가 적용되지 않는다(상태이상 피해, 출혈 폭발, 빙결 해제). */
    public boolean flat;
    public boolean cancelled;
    /** 속성. 피해 숫자 색을 정한다. null이면 일반 피해. */
    public Status element;
    /** 피해 가운데 속성 피해로 바뀐 몫(0~1)과 그 속성. 총량은 그대로고, 숫자가 둘로 나뉘어 뜬다. */
    public double converted;
    public Status convertedTo;
    /** 강화된 공격(n번째 공격, 다음 공격 강화 등). 피해 숫자에 아이콘이 붙는다. */
    public boolean empowered;
    /** amount에 포함된 고정 피해. 피해가 들어간 뒤에만 채워진다. */
    public double fixed;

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

    /** 순간적으로 강화된 공격일 때 쓴다. 피해를 곱하고 강화 아이콘을 붙인다. */
    public DamageInfo empower(double m) {
        empowered = true;
        return multiply(m);
    }

    public DamageInfo element(Status s) {
        element = s;
        return this;
    }

    /** 상시 배율처럼 표시할 필요가 없을 때 쓴다. */
    public DamageInfo multiply(double m) {
        amount *= m;
        return this;
    }
}
