package io.github.dbstjr3377.dungeontrain.core;

import java.util.function.Consumer;

/** 무기 스킬. 무기 하나에 키가 다른 스킬을 여러 개 둘 수 있다. */
public record Skill(String name, double cooldownSeconds, String description, Consumer<Fighter> cast, Key key) {
    /** 스킬을 쓰는 키. */
    public enum Key {
        RMB("우클릭"), AIR_RMB("점프 중 우클릭"), SHIFT_LMB("쉬프트+좌클릭"), F("F");

        public final String label;

        Key(String label) { this.label = label; }
    }

    public Skill(String name, double cooldownSeconds, String description, Consumer<Fighter> cast) {
        this(name, cooldownSeconds, description, cast, Key.RMB);
    }
}
