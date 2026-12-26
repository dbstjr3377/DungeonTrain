package io.github.dbstjr3377.dungeontrain.core;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

/** 플레이어가 가진 아이템 하나. 강화 1마다 스탯(무기는 기본 피해도) +20%. */
public final class ItemInstance {
    public static final int MAX_LEVEL = 5;

    public final UUID uid = UUID.randomUUID();
    public final ItemDef def;
    public int level;

    public ItemInstance(ItemDef def) {
        this.def = def;
    }

    public double levelMult() {
        return 1 + 0.2 * level;
    }

    /** 강화가 반영된 스탯. 스탯이 없는 특수효과 아이템은 강화 1마다 위력 +5를 받는다. */
    public Map<Stat, Double> stats() {
        Map<Stat, Double> m = new EnumMap<>(Stat.class);
        def.stats.forEach((s, v) -> m.put(s, v * levelMult()));
        if (def.stats.isEmpty() && !def.isWeapon() && level > 0) m.put(Stat.POWER, 5.0 * level);
        return m;
    }

    public int sellPrice() {
        return (int) (def.rarity.price * 0.4 * levelMult());
    }
}
