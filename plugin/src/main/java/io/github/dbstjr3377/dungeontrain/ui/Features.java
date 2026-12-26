package io.github.dbstjr3377.dungeontrain.ui;

import io.github.dbstjr3377.dungeontrain.arena.RoomArea;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import java.util.List;

/** 몬스터가 없는 방의 파밍 요소. 방 가운데에 물체를 세우고 우클릭하면 메뉴가 열린다. */
public final class Features {
    public enum Kind {
        DINER("식당"), REST("휴식"), SHOP("상점"), MYSTERY("물음표방"), CHEST("상자"), STATUE("석상"),
        CURSED_CHEST("저주상자"), DEVIL("악마방"), ANGEL("천사방"), SLOT("슬롯방"), SACRIFICE("희생방");

        public final String label;

        Kind(String label) { this.label = label; }
    }

    /** 방에 세운 요소. 몬스터를 부르는 선택지는 spawnFight에 맡긴다. */
    public interface Host {
        int stage();

        List<Fighter> fighters();

        /** 문을 닫고 이 방에서 몬스터 count마리와 싸우게 한다. 이기면 onWin. */
        void fight(int count, Runnable onWin);
    }

    private Features() {}

    /** 7번방에 나올 요소를 고른다. */
    public static Kind randomKind(int stage) { return Kind.SHOP; }

    public static void place(Kind kind, RoomArea area, Host host) {}

    /** 이 방에 세운 것을 치운다. */
    public static void clear(RoomArea area) {}
}
