package io.github.dbstjr3377.dungeontrain.core;

import java.util.List;

/** 무기 휘두르기 한 번. onSwing에서 mult와 rangeMult를 바꿀 수 있다. */
public final class Swing {
    public final WeaponDef weapon;
    /** 이 무기로 몇 번째 공격인지. 1부터 센다. "3번째 공격마다"는 count % 3 == 0. */
    public final int count;
    public double mult = 1;
    public double rangeMult = 1;
    /** true면 이 휘두르기의 피해 숫자에 강화 아이콘이 붙는다. "3번째 공격마다 강화" 같은 효과에 쓴다. */
    public boolean empowered;
    /** onSwingEnd에서만 채워진다. 맞은 적 목록. */
    public List<Combatant> hits = List.of();

    public Swing(WeaponDef weapon, int count) {
        this.weapon = weapon;
        this.count = count;
    }
}
