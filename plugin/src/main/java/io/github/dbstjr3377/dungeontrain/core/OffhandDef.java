package io.github.dbstjr3377.dungeontrain.core;

/** 보조무기. 주무기와 다른 칸에 끼우고, 무엇을 들고 있든 F로 스킬을 쓴다. 피해는 든 주무기 기준이다. */
public final class OffhandDef extends ItemDef {
    public final Skill skill;

    public OffhandDef(String id, String name, Rarity rarity, Skill skill) {
        super(id, name, rarity);
        this.skill = skill;
    }
}
