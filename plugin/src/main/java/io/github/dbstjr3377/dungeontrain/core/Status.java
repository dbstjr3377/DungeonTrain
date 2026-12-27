package io.github.dbstjr3377.dungeontrain.core;

/**
 * 상태이상. 처리는 {@link Combatant}에서 한다. 방어력은 감전만 무시한다.
 * 피해는 초당 값이고 "상태이상 피해" 스탯으로 늘어난다. 위력과 치명타는 적용되지 않는다.
 */
public enum Status {
    /** 중첩마다 피해를 따로 가진다. 걸린 적은 중첩 수와 상관없이 위력 -15. */
    BURN("화상", 5),
    POISON("중독", 20),
    /** 5중첩에서 또 걸리면 터진다. */
    BLEED("출혈", 5),
    SHOCK("감전", 1),
    /** 중첩당 이동 속도 -5%. 5중첩에서 또 걸리면 빙결된다. */
    CHILL("냉기", 5),
    /** 행동 불가. 겹치면 더 긴 쪽이 남는다. */
    STUN("기절", 1),
    /** 기절과 같지만 직접 맞으면 풀리면서 피해를 입는다. */
    FREEZE("빙결", 1),
    /** 받는 피해가 늘어난다. 걸 때 중첩 수 자리에 %를 적는다. 서로 다른 것이 겹치면 곱하고, 같은 아이템이 또 걸면 시간만 늘어난다. */
    VULNERABLE("취약", 1),
    /** 주는 피해가 줄어든다. 거는 방법은 취약과 같다. */
    WEAK("약화", 1);

    // ---- 기획에서 정한 값 ----
    static final double BURN_DAMAGE = 5, BURN_POWER = 15;
    static final double POISON_DAMAGE = 1;
    static final double BLEED_DAMAGE = 1;
    /** 출혈이 터질 때의 피해: 최대 체력의 비율(보스와 플레이어는 따로) + 고정값. */
    static final double BURST_RATIO = 0.15, BURST_RATIO_STURDY = 0.105, BURST_FLAT = 100;
    /** 몬스터(보스 포함)에게 출혈이 터질 때 한 번에 주는 피해의 최댓값. 취약이나 장신구의 피해 증가는 자른 뒤에 곱한다. */
    static final double BURST_MAX_MOB = 270;
    static final double SHOCK_DAMAGE = 18;
    static final double FREEZE_SECONDS = 3, FREEZE_SECONDS_PLAYER = 2;
    /** 빙결이 풀릴 때의 피해(보스와 플레이어는 따로). 고정 피해가 아니라 냉기 피해라서 방어력으로 줄어든다. */
    static final double THAW_DAMAGE = 100, THAW_DAMAGE_STURDY = 75;

    // ---- 기획 미정. 임시값 ----
    /** 취약과 약화의 %. 아이템마다 정해지면 거는 곳에서 바꾼다. */
    public static final int MARK_PERCENT = 25;

    public final String label;
    public final int maxStacks;

    /** 중첩 대신 %를 가지는 상태. */
    public boolean isMark() { return this == VULNERABLE || this == WEAK; }

    Status(String label, int maxStacks) {
        this.label = label;
        this.maxStacks = maxStacks;
    }
}
