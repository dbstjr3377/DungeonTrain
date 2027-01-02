package io.github.dbstjr3377.dungeontrain.core;

/** 스탯. 퍼센트 스탯도 값은 13이면 13%로 적는다. */
public enum Stat {
    POWER("위력", 0, false),
    CRIT_CHANCE("치명타 확률", 0, true),
    CRIT_DAMAGE("치명타 피해량", 200, true),
    MEGA_CRIT_CHANCE("메가 크리티컬 확률", 0, true), // 치명타가 났을 때 메가 크리티컬로 바뀔 확률
    MEGA_CRIT_DAMAGE("메가 크리티컬 피해량", 0, true), // 메가 크리티컬일 때 치명타 기본 200% 대신 들어간다. 그 위에 더한 추가 치명타 피해량은 그대로 더해진다
    ATTACK_SPEED("공격 속도", 0, true),
    HASTE("스킬 가속", 0, false),
    DEFENSE("방어력", 0, false),
    TENACITY("강인함", 0, true), // 더하지 않고 곱한다
    MAX_HP("최대 체력", 500, false),
    MAX_HP_PCT("최대 체력", 0, true),
    HP_REGEN("초당 체력 회복", 0, false),
    HEAL_POWER("회복 효과", 0, true),
    LIFESTEAL("흡혈", 0, true),
    MOVE_SPEED("이동 속도", 0, true),
    REACH("공격 범위", 0, true),
    DODGE("회피", 0, true),
    FIXED_DAMAGE("고정 피해", 0, false), // 공격이 맞을 때마다 더해지며 방어력 등을 무시한다
    SKILL_POWER("스킬 피해", 0, true),
    STATUS_POWER("상태이상 피해", 0, true),
    DAMAGE_REDUCTION("받는 피해 감소", 0, true),
    BURN_STACKS("거는 화상 최대 중첩", 0, false),
    GOLD_GAIN("돈 획득", 0, true),
    LUCK("행운", 0, false); // 1마다 고급 이상이 나올 가중치가 1% 커진다

    public final String label;
    public final double base;
    public final boolean percent;

    Stat(String label, double base, boolean percent) {
        this.label = label;
        this.base = base;
        this.percent = percent;
    }

    public String format(double v) {
        String n = v == Math.rint(v) ? String.valueOf((long) v) : String.format("%.1f", v);
        return label + " " + (v >= 0 ? "+" : "") + n + (percent ? "%" : "");
    }
}
