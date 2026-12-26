package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.AugmentDef;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.ItemDef;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/** 아이템과 증강을 ItemStack으로 바꾼다. */
public final class ItemRenderer {
    private ItemRenderer() {}

    /** 손에 드는 무기. 공격 쿨타임과 사거리 컴포넌트가 들어간다. */
    public static ItemStack weapon(Fighter f, ItemInstance item) { return new ItemStack(Material.PAPER); }

    /** 메뉴에 보여줄 아이콘(이름, 등급, 태그, 스탯, 설명). */
    public static ItemStack icon(ItemInstance item) { return icon(item.def); }

    public static ItemStack icon(ItemDef def) { return new ItemStack(Material.PAPER); }

    public static ItemStack icon(AugmentDef def) { return new ItemStack(def.icon); }
}
