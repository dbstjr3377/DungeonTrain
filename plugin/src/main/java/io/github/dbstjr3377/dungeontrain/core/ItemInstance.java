package io.github.dbstjr3377.dungeontrain.core;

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

    public int sellPrice() {
        return (int) (def.rarity.price * 0.4 * levelMult());
    }
}
