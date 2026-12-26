package io.github.dbstjr3377.dungeontrain.core;

/** 시너지 태그. 같은 태그를 모을수록 추천 점수가 올라간다. */
public enum Tag {
    KATANA("카타나"), BURN("화상"), SHOCK("감전"), POISON("독"), BLEED("출혈"), CHILL("냉기"),
    CRIT("치명타"), SPEED("신속"), TANK("방어"), VITALITY("체력"), LIFESTEAL("흡혈"), SKILL("스킬"),
    EXECUTE("처형"), FIXED("고정피해"), GOLD("황금");

    public final String label;

    Tag(String label) {
        this.label = label;
    }
}
