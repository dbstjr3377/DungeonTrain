package io.github.dbstjr3377.dungeontrain.items;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Effect;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.ItemDef;
import io.github.dbstjr3377.dungeontrain.core.Rarity;
import io.github.dbstjr3377.dungeontrain.core.Registry;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.StatSheet;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** 치명타, 신속, 방어, 체력, 흡혈, 스킬, 고정피해, 황금 장신구 40개. */
public final class AccessoriesB {
    private AccessoriesB() {}

    public static void register() {
        AccessoriesBAttack.register();
        AccessoriesBGuard.register();
    }

    static ItemDef add(Rarity r, String id, String name) {
        return Registry.add(new ItemDef(id, name, r));
    }

    /** 스탯만 바꾸는 효과. */
    static Supplier<Effect> stats(BiConsumer<Fighter, StatSheet> f) {
        return () -> new Effect() {
            @Override public void stats(Fighter self, StatSheet s) { f.accept(self, s); }
        };
    }

    /** 위력과 방어력에 영향받지 않는 추가 피해. */
    static void fixedDamage(Fighter self, Combatant target, double amount) {
        double power = Math.max(1, 100 + self.stat(Stat.POWER)) / 100;
        DamageInfo d = new DamageInfo(self, target, DamageInfo.Kind.EFFECT, amount / power);
        d.ignoreDefense = true;
        Combat.deal(d);
    }
}
