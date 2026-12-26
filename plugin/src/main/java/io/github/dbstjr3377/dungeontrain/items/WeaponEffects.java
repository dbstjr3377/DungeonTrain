package io.github.dbstjr3377.dungeontrain.items;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Effect;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.Fx;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.StatSheet;
import io.github.dbstjr3377.dungeontrain.core.Status;
import io.github.dbstjr3377.dungeontrain.core.Swing;
import java.util.function.Supplier;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;

/** 무기 패시브. 들고 있을 때만 켜진다. 수치를 바꾸면 Weapons의 설명도 같이 바꾼다. */
final class WeaponEffects {
    private WeaponEffects() {}

    static final String NOTHUNG_KEY = "nothung";

    /** 공격이나 스킬로 맞힐 때마다 상태이상. */
    static Supplier<Effect> inflict(Status s, double seconds, int stacks) {
        return () -> new Effect() {
            @Override public void onHit(Fighter self, DamageInfo d) { d.target.inflict(self, s, seconds, stacks); }
        };
    }

    /** n번째 공격마다 강화되고 맞은 적에게 상태이상을 건다. */
    static class EveryNth implements Effect {
        final int n;
        final double mult, rangeMult, seconds;
        final Status status;
        final int stacks;

        EveryNth(int n, double mult, double rangeMult, Status status, double seconds, int stacks) {
            this.n = n;
            this.mult = mult;
            this.rangeMult = rangeMult;
            this.status = status;
            this.seconds = seconds;
            this.stacks = stacks;
        }

        @Override public void onSwing(Fighter self, Swing swing) {
            if (swing.count % n != 0) return;
            swing.empowered = true;
            swing.mult *= mult;
            swing.rangeMult *= rangeMult;
        }

        @Override public void onSwingEnd(Fighter self, Swing swing) {
            if (swing.count % n != 0) return;
            for (Combatant t : swing.hits) {
                if (!WeaponKit.alive(t)) continue;
                t.inflict(self, status, seconds, stacks);
                show(t);
            }
        }

        void show(Combatant t) {}
    }

    static final class Whip implements Effect {
        @Override public void onDealing(Fighter self, DamageInfo d) {
            if (d.isDirect() && self.distance(d.target) >= 3.5) d.bonusCritChance += 25;
        }
    }

    static final class StormMaul extends EveryNth {
        StormMaul() { super(3, 1.3, 1, Status.SHOCK, 4, 1); }

        @Override void show(Combatant t) { WeaponKit.bolt(t.location(), Weapons.SHOCK_COLOR); }
    }

    static final class GildedRapier implements Effect {
        @Override public void stats(Fighter self, StatSheet s) {
            s.add(Stat.FIXED_DAMAGE, Math.min(3, self.money / 100));
        }
    }

    static final class CrimsonScythe implements Effect {
        @Override public void onHit(Fighter self, DamageInfo d) {
            if (d.target.has(Status.BLEED)) self.heal(3);
            d.target.inflict(self, Status.BLEED, 4, 1);
        }
    }

    static final class EyeWhip extends EveryNth {
        EyeWhip() { super(4, 1.3, 1.25, Status.VULNERABLE, 2, Status.MARK_PERCENT); }

        @Override void show(Combatant t) { Fx.ring(t.location(), 0.8, Weapons.EYE_COLOR); }
    }

    static final class ThunderKatana implements Effect {
        @Override public void onHit(Fighter self, DamageInfo d) { d.target.inflict(self, Status.SHOCK, 4, 1); }

        @Override public void onSwingEnd(Fighter self, Swing swing) {
            if (swing.count % 5 != 0 || swing.hits.isEmpty()) return;
            Combatant first = swing.hits.getFirst();
            if (first.entity() == null) return;
            for (Combatant t : WeaponKit.closest(self, first.location(), 5, 3)) {
                Fx.beam(self.center(), t.center(), Weapons.SHOCK_COLOR);
                Combat.effect(self, t, self.baseDamage() * 0.6, Status.SHOCK);
            }
            Fx.sound(self.location(), Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.4, 1.8);
        }
    }

    static final class BountyGreatsword implements Effect {
        @Override public void onDealing(Fighter self, DamageInfo d) {
            if (d.target.hpRatio() <= 0.35) d.multiply(1.4);
        }

        @Override public void onKill(Fighter self, Combatant victim) { self.addMoney(2); }
    }

    static final class GlacierHammer implements Effect {
        @Override public void onHit(Fighter self, DamageInfo d) { d.target.inflict(self, Status.CHILL, 4, 2); }

        @Override public void onSwingEnd(Fighter self, Swing swing) {
            double add = Math.min(8 * swing.hits.size(), 80 - self.shield());
            if (add > 0) self.addShield(add, 3);
        }
    }

    static final class Nothung implements Effect {
        @Override public void onSwingEnd(Fighter self, Swing swing) {
            if (!swing.hits.isEmpty()) self.buff(NOTHUNG_KEY, Stat.FIXED_DAMAGE, 0.7, 5, 10);
        }

        @Override public void onUnequip(Fighter self) { self.clearBuff(NOTHUNG_KEY); }
    }

    static final class DevilBloodSword implements Effect {
        @Override public void onDealing(Fighter self, DamageInfo d) {
            if (d.isDirect()) d.multiply(1 + 0.6 * self.missingHpRatio());
        }

        @Override public void onSwingEnd(Fighter self, Swing swing) {
            if (!swing.hits.isEmpty() && !self.dead) self.setHp(Math.max(1, self.hp() * 0.98));
        }
    }

    static final class EclipseKatana implements Effect {
        @Override public void onDealing(Fighter self, DamageInfo d) {
            if (d.isDirect() && d.target.hpRatio() <= 0.3) d.bonusCritChance += 100;
        }

        @Override public void onSwingEnd(Fighter self, Swing swing) {
            if (swing.count % 3 != 0 || !WeaponKit.alive(self)) return;
            Location o = self.location();
            for (int r = 3; r <= 8; r += 2) Fx.arc(WeaponKit.ahead(o, r - 2), 2, 70, Weapons.MOON_COLOR);
            Fx.sound(o, Sound.ENTITY_BREEZE_SHOOT, 0.5, 1.6);
            for (Combatant t : Combat.line(self, 8, 2)) Combat.effect(self, t, self.baseDamage() * 0.7);
        }
    }

    static final class SunGreatsword extends EveryNth {
        SunGreatsword() { super(3, 1.4, 1, Status.BURN, 4, 3); }

        @Override void show(Combatant t) { Fx.burst(t.center(), Particle.LAVA, 6, 0.3); }
    }
}
