package io.github.dbstjr3377.dungeontrain.core;

import java.util.function.Consumer;
import java.util.function.Predicate;

/** 무기 스킬. 무기 하나에 키가 다른 스킬을 여러 개 둘 수 있다. usable이 false면 눌러도 나가지 않고 쿨타임도 돌지 않는다. */
public record Skill(String name, double cooldownSeconds, String description, Consumer<Fighter> cast, Key key, Predicate<Fighter> usable) {
    /** 스킬을 쓰는 키. */
    public enum Key {
        RMB("우클릭"), AIR_RMB("점프 중 우클릭"), SHIFT_LMB("쉬프트+좌클릭"), SHIFT_RMB("쉬프트+우클릭"), F("F");

        public final String label;

        Key(String label) { this.label = label; }
    }

    public Skill(String name, double cooldownSeconds, String description, Consumer<Fighter> cast) {
        this(name, cooldownSeconds, description, cast, Key.RMB);
    }

    public Skill(String name, double cooldownSeconds, String description, Consumer<Fighter> cast, Key key) {
        this(name, cooldownSeconds, description, cast, key, f -> true);
    }
}
