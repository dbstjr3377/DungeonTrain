package io.github.dbstjr3377.dungeontrain.core;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Material;

/** 증강. 등급은 실버, 골드, 프리즘. */
public final class AugmentDef {
    public enum Tier {
        SILVER("실버", NamedTextColor.GRAY), GOLD("골드", NamedTextColor.GOLD), PRISM("프리즘", NamedTextColor.LIGHT_PURPLE);

        public final String label;
        public final TextColor color;

        Tier(String label, TextColor color) {
            this.label = label;
            this.color = color;
        }
    }

    public final String id;
    public final String name;
    public final Tier tier;
    public final Material icon;
    public final Set<Tag> tags = EnumSet.noneOf(Tag.class);
    public final Map<Stat, Double> stats = new EnumMap<>(Stat.class);
    public List<String> description = List.of();
    public Supplier<Effect> effect;

    public AugmentDef(String id, String name, Tier tier, Material icon) {
        this.id = id;
        this.name = name;
        this.tier = tier;
        this.icon = icon;
    }

    public AugmentDef tag(Tag... t) { tags.addAll(List.of(t)); return this; }

    public AugmentDef stat(Stat s, double v) { stats.merge(s, v, Double::sum); return this; }

    public AugmentDef effect(String desc, Supplier<Effect> e) {
        description = List.of(desc.split("\n"));
        effect = e;
        return this;
    }
}
