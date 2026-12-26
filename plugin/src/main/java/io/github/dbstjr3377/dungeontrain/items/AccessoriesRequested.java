package io.github.dbstjr3377.dungeontrain.items;

import io.github.dbstjr3377.dungeontrain.core.ItemDef;
import io.github.dbstjr3377.dungeontrain.core.Rarity;
import io.github.dbstjr3377.dungeontrain.core.Registry;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.Tag;

/** 사용자가 이름과 수치를 직접 정한 장신구. */
public final class AccessoriesRequested {
    private AccessoriesRequested() {}

    public static void register() {
        Registry.add(new ItemDef("giant_fork", "자이언트 포크", Rarity.LEGENDARY).tag(Tag.CRIT)
                .stat(Stat.CRIT_CHANCE, 25).stat(Stat.MEGA_CRIT_CHANCE, 14).stat(Stat.MEGA_CRIT_DAMAGE, 400));
    }
}
