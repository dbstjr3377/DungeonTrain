package io.github.dbstjr3377.dungeontrain.augments;

import org.bukkit.entity.Player;

/** 방어, 유지, 유틸 계열 증강 25개(실버 9, 골드 9, 프리즘 7). 스탯은 stat()에, 나머지 수치는 설명에 적는다. */
public final class AugmentsB {
    private AugmentsB() {}

    public static void register() {
        AugmentsBSilver.register();
        AugmentsBGold.register();
        AugmentsBPrism.register();
    }

    /** 이 증강들이 바꾼 플레이어 크기를 되돌린다. 게임이 끝나 Fighter를 버릴 때 부른다. */
    public static void resetSize(Player p) { AugmentsBKit.clearSizes(p); }
}
