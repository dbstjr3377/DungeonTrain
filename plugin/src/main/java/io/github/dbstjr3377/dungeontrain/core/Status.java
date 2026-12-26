package io.github.dbstjr3377.dungeontrain.core;

/** 상태이상. 중첩당 효과는 {@link Combatant}에서 처리한다. */
public enum Status {
    BURN("화상", 10),        // 중첩당 초당 (시전자 기본 피해의 8%) 피해, 방어력 무시
    POISON("중독", 20),      // 중첩당 초당 (시전자 기본 피해의 4%) 피해, 방어력 무시
    BLEED("출혈", 10),       // 중첩당 초당 (시전자 기본 피해의 6%) 피해
    SHOCK("감전", 10),       // 중첩당 받는 피해 +3%, 이 추가분은 방어력 무시
    CHILL("냉기", 10),       // 중첩당 이동 속도 -5%. 10중첩이 되면 1.5초 기절하고 사라진다
    STUN("기절", 1),         // 행동 불가
    VULNERABLE("취약", 1),   // 받는 피해 +25%
    WEAK("약화", 1);         // 주는 피해 -25%

    public final String label;
    public final int maxStacks;

    Status(String label, int maxStacks) {
        this.label = label;
        this.maxStacks = maxStacks;
    }
}
