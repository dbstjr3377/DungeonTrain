package io.github.dbstjr3377.dungeontrain.mob;

import org.bukkit.entity.EntityType;

/** 몬스터 정의. 몹 담당이 자유롭게 바꾼다. */
public record MobDef(String id, String name, EntityType type, double hp, double damage, boolean boss) {}
