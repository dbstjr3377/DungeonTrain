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
import io.github.dbstjr3377.dungeontrain.core.Tag;
import io.github.dbstjr3377.dungeontrain.core.WeaponDef;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;

/** {@link AccessoriesA}의 특수효과. */
final class AccessoriesAEffects {
    private static final Color FIRE = Color.fromRGB(0xFF7A1F);
    private static final Color BOLT = Color.fromRGB(0xFFE95A);
    private static final Color VENOM = Color.fromRGB(0x6FCF3A);
    private static final Color ICE = Color.fromRGB(0x9BE4FF);
    private static final Color STEEL = Color.fromRGB(0xE6EEF5);

    private AccessoriesAEffects() {}

    // ---- 공통 ----

    /** 속성 추가 피해. 지속 피해처럼 "상태이상 피해" 스탯이 적용된다. */
    private static void elem(Fighter self, Combatant target, double mult, Status s) {
        DamageInfo d = new DamageInfo(self, target, DamageInfo.Kind.EFFECT,
                self.baseDamage() * mult * (1 + self.stat(Stat.STATUS_POWER) / 100)).element(s);
        Combat.deal(d);
    }

    /** 중첩을 최대 n개 없애고 없앤 수를 돌려준다. */
    private static int consume(Combatant t, Status s, int n) {
        int now = t.stacks(s);
        if (now <= n) {
            t.clear(s);
            return now;
        }
        t.statuses.get(s).stacks = now - n;
        return n;
    }

    /** 속성 피해(지속 피해와 터지는 피해)를 태그 하나당 pct%만큼 늘린다. */
    private static void perTag(Fighter self, DamageInfo d, Status s, Tag tag, double pct) {
        if (!d.isDirect() && d.element == s) d.multiply(1 + self.countTag(tag) * pct / 100);
    }

    private static boolean katana(Fighter self) {
        return self.weapon() != null && self.weapon().def.tags.contains(Tag.KATANA);
    }

    /** 적중 시 확률로 상태이상. */
    static Effect inflict(double chance, double seconds, int stacks, Status... statuses) {
        return new Effect() {
            @Override public void onHit(Fighter self, DamageInfo d) {
                if (Combat.chance(chance)) for (Status s : statuses) d.target.inflict(self, s, seconds, stacks);
            }
        };
    }

    // ---- 고급 ----

    static final class SparkCube implements Effect {
        @Override public void onSwing(Fighter self, Swing swing) {
            if (swing.count % 4 == 0) swing.empowered = true;
        }

        @Override public void onSwingEnd(Fighter self, Swing swing) {
            if (swing.count % 4 != 0 || swing.hits.isEmpty()) return;
            Combatant first = swing.hits.getFirst();
            if (first.entity() == null) return;
            Location at = first.location(), from = first.center();
            Fx.sound(at, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.4, 1.8);
            bolt(self, first);
            Combat.circle(self, at, 5).stream().filter(c -> c != first)
                    .sorted(java.util.Comparator.comparingDouble(c -> c.location().distanceSquared(at)))
                    .limit(2).forEach(c -> {
                        Fx.beam(from, c.center(), BOLT);
                        bolt(self, c);
                    });
        }

        private void bolt(Fighter self, Combatant c) {
            if (c.dead) return;
            c.inflict(self, Status.SHOCK, 3, 1);
            elem(self, c, 0.5, Status.SHOCK);
        }
    }

    static final class UndyingLantern implements Effect {
        @Override public void onKill(Fighter self, Combatant victim) {
            if (!victim.has(Status.BURN) || victim.entity() == null) return;
            Location at = victim.location();
            Fx.ring(at, 2.5, FIRE);
            for (Combatant c : Combat.circle(self, at, 2.5)) c.inflict(self, Status.BURN, 4, 2);
        }
    }

    static final class ThornedBracelet implements Effect {
        @Override public void onDealing(Fighter self, DamageInfo d) {
            if (d.isDirect()) d.multiply(1 + 0.02 * d.target.stacks(Status.BLEED));
        }
    }

    static final class QuickdrawSheath implements Effect {
        private long last;

        @Override public void onSwing(Fighter self, Swing swing) {
            if (Combat.now() - last >= 50) {
                swing.mult *= katana(self) ? 1.5 : 1.3;
                swing.empowered = true;
                Fx.sound(self.location(), Sound.ITEM_TRIDENT_RETURN, 0.6, 1.8);
            }
            last = Combat.now();
        }

        @Override public void onKill(Fighter self, Combatant victim) { last = 0; }
    }

    static final class CarrionSkull implements Effect {
        @Override public void onDealing(Fighter self, DamageInfo d) {
            if (d.target.hpRatio() <= 0.35) d.multiply(1.25);
        }
    }

    // ---- 희귀 ----

    static final class BlastFurnaceCore implements Effect {
        @Override public void onHit(Fighter self, DamageInfo d) {
            if (Combat.chance(40)) d.target.inflict(self, Status.BURN, 3, 1);
            if (d.target.stacks(Status.BURN) < 5 || !self.ready("blast_furnace_core", 5)) return;
            int n = consume(d.target, Status.BURN, 10);
            Location at = d.target.location();
            Fx.ring(at, 3, FIRE);
            Fx.burst(at.clone().add(0, 1, 0), Particle.LAVA, 14, 0.5);
            Fx.sound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.6, 1.3);
            for (Combatant c : Combat.circle(self, at, 3)) elem(self, c, 0.5 * n, Status.BURN);
        }
    }

    static final class RuptureFang implements Effect {
        @Override public void onHit(Fighter self, DamageInfo d) {
            if (Combat.chance(40)) d.target.inflict(self, Status.BLEED, 3, 1);
        }

        @Override public void onSwing(Fighter self, Swing swing) {
            if (swing.count % 7 == 0) swing.empowered = true;
        }

        @Override public void onSwingEnd(Fighter self, Swing swing) {
            if (swing.count % 7 != 0) return;
            for (Combatant c : swing.hits) {
                int n = c.dead || c.entity() == null ? 0 : consume(c, Status.BLEED, 10);
                if (n == 0) continue;
                Fx.burst(c.center(), Particle.DAMAGE_INDICATOR, n, 0.4);
                Fx.sound(c.location(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.8, 0.6);
                elem(self, c, 0.6 * n, Status.BLEED);
            }
        }
    }

    static final class MoonbladeTsuba implements Effect {
        @Override public void onSwing(Fighter self, Swing swing) {
            if (swing.count % 3 == 0) swing.empowered = true;
        }

        @Override public void onSwingEnd(Fighter self, Swing swing) {
            if (swing.count % 3 != 0) return;
            Fx.line(self.location(), 5, STEEL);
            Fx.sound(self.location(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.7, 1.6);
            for (Combatant c : Combat.line(self, 5, 1.6)) {
                c.inflict(self, Status.BLEED, 3, 1);
                Combat.effect(self, c, self.baseDamage() * 0.5);
            }
        }
    }

    static final class MiasmaCenser implements Effect {
        @Override public void onKill(Fighter self, Combatant victim) {
            int n = victim.stacks(Status.POISON);
            if (n == 0 || victim.entity() == null) return;
            Location at = victim.location();
            Fx.ring(at, 3, VENOM);
            Fx.sound(at, Sound.ENTITY_SPLASH_POTION_BREAK, 0.6, 0.7);
            for (Combatant c : Combat.circle(self, at, 3)) {
                c.inflict(self, Status.POISON, 4, (n + 1) / 2);
                elem(self, c, 0.05 * n, Status.POISON);
            }
        }
    }

    /** 감전에 중첩이 없어져서 임시로 이 효과가 감전을 건 횟수를 센다. */
    static final class ThunderheadCrown implements Effect {
        private int charge;

        @Override public void onHit(Fighter self, DamageInfo d) {
            Combatant t = d.target;
            if (Combat.chance(60)) {
                t.inflict(self, Status.SHOCK, 3, 1);
                charge++;
            }
            if (charge < 10 || !self.ready("thunderhead_crown", 6)) return;
            charge = 0;
            Location at = t.location();
            Fx.beam(at.clone().add(0, 6, 0), at, BOLT);
            Fx.ring(at, 3, BOLT);
            Fx.sound(at, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.7, 1.2);
            for (Combatant c : Combat.circle(self, at, 3)) elem(self, c, 1.5, Status.SHOCK);
        }
    }

    static final class GlacierHeart implements Effect {
        @Override public void onHit(Fighter self, DamageInfo d) {
            if (Combat.chance(40)) d.target.inflict(self, Status.CHILL, 3, 1);
        }

        @Override public void onInflict(Fighter self, Combatant target, Status status, int stacks) {
            if (status != Status.STUN && status != Status.FREEZE || !self.ready("glacier_heart", 3)) return;
            Location at = target.location();
            Fx.ring(at, 3, ICE);
            Fx.burst(target.center(), Particle.SNOWFLAKE, 30, 0.6);
            Fx.sound(at, Sound.BLOCK_GLASS_BREAK, 0.9, 0.8);
            for (Combatant c : Combat.circle(self, at, 3)) elem(self, c, 0.9, Status.CHILL);
        }
    }

    static final class PyromancerBook implements Effect {
        @Override public void onHit(Fighter self, DamageInfo d) {
            if (Combat.chance(25)) d.target.inflict(self, Status.BURN, 3, 1);
        }

        @Override public void onDealing(Fighter self, DamageInfo d) { perTag(self, d, Status.BURN, Tag.BURN, 10); }
    }

    static final class BloodMoonAmulet implements Effect {
        @Override public void onDealing(Fighter self, DamageInfo d) {
            perTag(self, d, Status.BLEED, Tag.BLEED, 10);
            if (d.isDirect() && d.target.has(Status.BLEED)) d.multiply(1 + 0.02 * self.countTag(Tag.BLEED));
        }
    }

    // ---- 전설 ----

    static final class BoilingBloodHeart implements Effect {
        private boolean busy;

        @Override public void onInflict(Fighter self, Combatant target, Status status, int stacks) {
            Status other = status == Status.BURN ? Status.BLEED : status == Status.BLEED ? Status.BURN : null;
            if (busy || other == null) return;
            busy = true;
            try {
                target.inflict(self, other, 3, 1);
            } finally {
                busy = false;
            }
        }

        @Override public void onDealing(Fighter self, DamageInfo d) {
            if (d.kind == DamageInfo.Kind.DOT && d.target.has(Status.BURN) && d.target.has(Status.BLEED)) d.multiply(1.25);
        }
    }

    static final class HydraSkull implements Effect {
        @Override public void onHit(Fighter self, DamageInfo d) {
            Combatant t = d.target;
            t.inflict(self, Status.POISON, 4, 1);
            if (t.stacks(Status.POISON) < 20 || !self.ready("hydra_skull", 10)) return;
            consume(t, Status.POISON, 10);
            Fx.burst(t.center(), Particle.ITEM_SLIME, 30, 0.6);
            Fx.sound(t.location(), Sound.ENTITY_WITHER_SHOOT, 0.4, 1.4);
            elem(self, t, 3, Status.POISON);
        }

        @Override public void onDealing(Fighter self, DamageInfo d) { perTag(self, d, Status.POISON, Tag.POISON, 10); }
    }

    static final class ThundergodBell implements Effect {
        @Override public void onHit(Fighter self, DamageInfo d) {
            d.target.inflict(self, Status.SHOCK, 3, 1);
            if (!self.ready("thundergod_bell", 1.5)) return;
            double mult = 0.15 * self.countTag(Tag.SHOCK);
            Fx.sound(d.target.location(), Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.4, 1.5);
            for (Combatant c : Combat.circle(self, self.location(), 6)) {
                if (!c.has(Status.SHOCK)) continue;
                Location at = c.location();
                Fx.beam(at.clone().add(0, 5, 0), at, BOLT);
                elem(self, c, mult, Status.SHOCK);
            }
        }
    }

    static final class WinterQueenCrown implements Effect {
        @Override public void onHit(Fighter self, DamageInfo d) { d.target.inflict(self, Status.CHILL, 3, 1); }

        @Override public void onDealing(Fighter self, DamageInfo d) {
            if (d.target.has(Status.CHILL) || d.target.has(Status.STUN)) d.multiply(1 + 0.05 * self.countTag(Tag.CHILL));
        }
    }

    static final class SwordsaintCape implements Effect {
        @Override public void stats(Fighter self, StatSheet s) {
            int n = self.countTag(Tag.KATANA);
            s.add(Stat.POWER, 2 * n).add(Stat.ATTACK_SPEED, 2 * n);
        }

        @Override public void onSwing(Fighter self, Swing swing) {
            if (swing.count % 4 != 0 || !katana(self)) return;
            swing.mult *= 1.5;
            swing.empowered = true;
        }
    }

    static final class ReaperHood implements Effect {
        @Override public void onDealing(Fighter self, DamageInfo d) { d.multiply(1 + 0.5 * d.target.missingHpRatio()); }

        @Override public void onHit(Fighter self, DamageInfo d) {
            Combatant t = d.target;
            double line = 0.05 + 0.015 * self.countTag(Tag.EXECUTE);
            if (t.dead || t.hp() <= 0 || t.hpRatio() > line) return;
            // 남은 체력만큼 피해를 준다. 위력이 다시 곱해지므로 미리 나눈다.
            double amount = (t.hp() + t.shield()) / self.powerMult();
            DamageInfo x = new DamageInfo(self, t, DamageInfo.Kind.EFFECT, amount + 1);
            x.ignoreDefense = true;
            x.empowered = true;
            Fx.burst(t.center(), Particle.SOUL, 12, 0.4);
            Fx.sound(t.location(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1, 0.5);
            Combat.deal(x);
        }

        @Override public void onKill(Fighter self, Combatant victim) {
            self.buff("reaper_hood_speed", Stat.ATTACK_SPEED, 20, 3, 1);
            self.buff("reaper_hood_move", Stat.MOVE_SPEED, 14, 3, 1);
        }
    }
}
