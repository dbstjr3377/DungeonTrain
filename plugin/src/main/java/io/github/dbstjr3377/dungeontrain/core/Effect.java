package io.github.dbstjr3377.dungeontrain.core;

/**
 * 장신구, 무기, 증강의 특수효과. 장착할 때마다 새 인스턴스를 만들므로 필드에 상태를 둬도 된다.
 * 추가 피해는 {@link Combat#effect}로 주면 onHit이 다시 발동하지 않는다.
 */
public interface Effect {
    /** 조건부 스탯. 자주 불리므로 가볍게 만든다. self.stat()을 여기서 부르지 말고 s.get()을 쓴다. */
    default void stats(Fighter self, StatSheet s) {}

    default void onEquip(Fighter self) {}

    default void onUnequip(Fighter self) {}

    default void onSwing(Fighter self, Swing swing) {}

    /** 휘두르기로 맞은 적들에게 피해가 다 들어간 뒤. */
    default void onSwingEnd(Fighter self, Swing swing) {}

    /** 내가 피해를 주기 직전. d를 바꿀 수 있다. */
    default void onDealing(Fighter self, DamageInfo d) {}

    /** 내 직접 피해(공격, 스킬)가 들어간 뒤. */
    default void onHit(Fighter self, DamageInfo d) {}

    /** 내가 피해를 받기 직전. d.cancelled = true로 막을 수 있다. */
    default void onTaking(Fighter self, DamageInfo d) {}

    default void onHurt(Fighter self, DamageInfo d) {}

    /** 죽을 피해를 받았을 때. true를 돌려주면 죽지 않는다(체력은 1 이상으로 직접 맞춘다). */
    default boolean onLethal(Fighter self, DamageInfo d) { return false; }

    default void onKill(Fighter self, Combatant victim) {}

    default void onDodge(Fighter self, DamageInfo d) {}

    /** 무기 스킬을 쓴 직후. */
    default void onSkill(Fighter self) {}

    /** 회복한 뒤. amount는 실제 회복량. 여기서 다시 heal을 부르지 않는다. */
    default void onHeal(Fighter self, double amount) {}

    /** 내가 적에게 상태이상을 건 뒤. */
    default void onInflict(Fighter self, Combatant target, Status status, int stacks) {}

    /** 0.25초마다. */
    default void onTick(Fighter self) {}

    /** 전투(몬스터 방, 보스방, 결투)가 시작될 때. */
    default void onBattleStart(Fighter self) {}

    default void onBattleEnd(Fighter self) {}
}
