package io.github.dbstjr3377.dungeontrain.core;

import java.util.function.Consumer;

/** 무기를 들고 우클릭하면 나가는 스킬. */
public record Skill(String name, double cooldownSeconds, String description, Consumer<Fighter> cast) {}
