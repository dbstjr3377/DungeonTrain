package io.github.dbstjr3377.dungeontrain.mob;

import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import java.util.function.Consumer;
import org.bukkit.entity.LivingEntity;

/** 소환된 몬스터 하나. */
public class MobUnit extends Combatant {
    public final MobDef def;
    /** 죽었을 때. 소환한 쪽(게임)이 정한다. 인자는 마지막 피해. */
    public Consumer<DamageInfo> onDeath = d -> {};

    public MobUnit(MobDef def) { this.def = def; }

    @Override public LivingEntity entity() { return null; }
    @Override public int side() { return MOB_SIDE; }
    @Override public double maxHp() { return def.hp(); }
    @Override public double defense() { return 0; }
    @Override public double baseDamage() { return def.damage(); }
    @Override protected void die(DamageInfo last) { onDeath.accept(last); }

    /** 보상 없이 없앤다. */
    public void remove() {}
}
