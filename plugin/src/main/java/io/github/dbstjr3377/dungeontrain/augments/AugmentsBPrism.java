package io.github.dbstjr3377.dungeontrain.augments;

import io.github.dbstjr3377.dungeontrain.augments.AugmentsBKit.Base;
import io.github.dbstjr3377.dungeontrain.augments.AugmentsBKit.Growth;
import io.github.dbstjr3377.dungeontrain.augments.AugmentsBKit.Sized;
import io.github.dbstjr3377.dungeontrain.augments.AugmentsBKit.Steps;
import io.github.dbstjr3377.dungeontrain.core.AugmentDef;
import io.github.dbstjr3377.dungeontrain.core.AugmentDef.Tier;
import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Effect;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.Fx;
import io.github.dbstjr3377.dungeontrain.core.Registry;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.StatSheet;
import io.github.dbstjr3377.dungeontrain.core.Status;
import io.github.dbstjr3377.dungeontrain.core.Swing;
import io.github.dbstjr3377.dungeontrain.core.Tag;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;

final class AugmentsBPrism {
    private AugmentsBPrism() {}

    static void register() {
        Registry.add(new AugmentDef("goliath", "골리앗", Tier.PRISM, Material.IRON_BLOCK)
                .tag(Tag.VITALITY, Tag.TANK).stat(Stat.MAX_HP_PCT, 45).stat(Stat.REACH, 20)
                .effect("몸이 30% 커지고\n주는 피해 +15%", Goliath::new));
        Registry.add(new AugmentDef("circle_of_death", "죽음의 고리", Tier.PRISM, Material.WITHER_ROSE)
                .tag(Tag.LIFESTEAL, Tag.VITALITY).stat(Stat.LIFESTEAL, 6).stat(Stat.HP_REGEN, 6)
                .effect("체력을 회복하면 회복량의 120%를\n8블록 안의 가장 가까운 적에게\n피해로 준다", CircleOfDeath::new));
        Registry.add(new AugmentDef("nesting_doll", "마트료시카", Tier.PRISM, Material.TOTEM_OF_UNDYING)
                .tag(Tag.TANK, Tag.SPEED)
                .effect("전투마다 2번, 죽을 때 더 작은\n몸으로 부활한다 (체력 50%, 25%)\n부활하면 1.5초 무적, 4블록 안에\n최대 체력의 20% 피해\n부활마다 크기 -20%, 이동 속도 +15%\n회피 +8%, 주는 피해 +15%", NestingDoll::new));
        Registry.add(new AugmentDef("heartsteel", "강철심장", Tier.PRISM, Material.NETHERITE_CHESTPLATE)
                .tag(Tag.VITALITY).stat(Stat.MAX_HP, 100)
                .effect("3.5초마다 다음에 맞히는 공격이\n최대 체력의 15%를 더 주고\n최대 체력 +3 (최대 +400)\n쌓일수록 몸이 최대 20% 커진다", Heartsteel::new));
        Registry.add(new AugmentDef("absolute_zero", "절대 영도", Tier.PRISM, Material.SNOWBALL)
                .tag(Tag.CHILL, Tag.TANK).stat(Stat.MAX_HP, 150)
                .effect("1초마다 5블록 안의 적에게\n냉기 2중첩 (플레이어는 1중첩)\n기절한 적을 때리면 얼음이 깨져\n3블록 안에 최대 체력의 14% 피해\n(쿨타임 0.75초)", AbsoluteZero::new));
        Registry.add(new AugmentDef("thorn_fortress", "가시 요새", Tier.PRISM, Material.CACTUS)
                .tag(Tag.TANK).stat(Stat.DEFENSE, 15)
                .effect("맞으면 4블록 안의 모든 적에게\n받은 피해의 40% + 최대 체력의 3%\n(쿨타임 0.5초)\n1초 동안 걷지 않고 버티면\n받는 피해 -25%, 전투 중이면\n초당 최대 체력 1% 회복\n방어 태그 하나마다 방어력 +2", ThornFortress::new));
        Registry.add(new AugmentDef("storm_runner", "폭풍 질주", Tier.PRISM, Material.WIND_CHARGE)
                .tag(Tag.SPEED).stat(Stat.MOVE_SPEED, 30)
                .effect("움직이는 동안 회피 +15%\n10블록을 달릴 때마다 충격파를\n모아 3.5블록 안의 적에게\n무기 피해의 100% + 이동 속도의\n절반만큼 (속도 30%면 115%)", StormRunner::new));
    }

    private static final class Goliath extends Sized {
        Goliath() { super("goliath"); }

        @Override double size() { return 0.3; }

        @Override public void onDealing(Fighter self, DamageInfo d) { d.multiply(1.15); }
    }

    private static final class CircleOfDeath implements Effect {
        private double stored;
        private int ticks;

        @Override public void onHeal(Fighter self, double amount) {
            // 한 번에 쏟아지는 양이 최대 체력만큼을 넘지 않게 한다.
            stored = Math.min(self.maxHp(), stored + amount * 1.2);
        }

        /** 회복할 때마다 때리면 숫자가 너무 많아서 0.5초마다 모아서 준다. */
        @Override public void onTick(Fighter self) {
            if (++ticks % 2 != 0 || stored < 5) return;
            Combatant t = Combat.nearest(self, self.location(), 8, null);
            if (t == null) { stored = 0; return; }
            double v = stored;
            stored = 0;
            Fx.beam(self.center(), t.center(), Color.MAROON);
            AugmentsBKit.hit(self, t, v, null, false);
        }

        @Override public void onBattleStart(Fighter self) { stored = 0; }
    }

    private static final class NestingDoll extends Sized {
        private int deaths;
        private long safeUntil;

        NestingDoll() { super("nesting_doll"); }

        @Override double size() { return -0.2 * deaths; }

        @Override public void stats(Fighter self, StatSheet s) {
            s.add(Stat.MOVE_SPEED, 15 * deaths);
            s.add(Stat.DODGE, 8 * deaths);
        }

        @Override public void onDealing(Fighter self, DamageInfo d) { d.multiply(1 + 0.15 * deaths); }

        @Override public void onTaking(Fighter self, DamageInfo d) {
            if (Combat.now() < safeUntil) d.cancelled = true;
        }

        @Override public void onBattleStart(Fighter self) {
            super.onBattleStart(self);
            reset(self);
        }

        @Override public void onBattleEnd(Fighter self) {
            super.onBattleEnd(self);
            reset(self);
        }

        private void reset(Fighter self) {
            deaths = 0;
            safeUntil = 0;
            resize(self);
        }

        @Override public boolean onLethal(Fighter self, DamageInfo d) {
            if (deaths >= 2) return false;
            deaths++;
            self.clearStatuses();
            self.setHp(self.maxHp() * (deaths == 1 ? 0.5 : 0.25));
            safeUntil = Combat.now() + 30;
            resize(self);
            for (Combatant c : AugmentsBKit.blast(self, self.location(), 4, self.maxHp() * 0.2, null, true))
                c.knockback(self.location(), 0.9);
            Fx.ring(self.location(), 4, Color.YELLOW);
            Fx.burst(self.center(), Particle.TOTEM_OF_UNDYING, 60, 0.6);
            Fx.sound(self.location(), Sound.ITEM_TOTEM_USE, 0.8, 1 + 0.25 * deaths);
            return true;
        }
    }

    private static final class Heartsteel extends Sized {
        private final Growth growth = new Growth(400);

        Heartsteel() { super("heartsteel"); }

        @Override double size() { return 0.2 * growth.progress(); }

        @Override public void onSwingEnd(Fighter self, Swing swing) {
            if (swing.hits.isEmpty() || !self.ready("heartsteel", 3.5)) return;
            for (Combatant c : swing.hits) {
                if (c.dead) continue;
                Fx.burst(c.center(), Particle.CRIT, 12, 0.3);
                AugmentsBKit.hit(self, c, self.maxHp() * 0.15, null, true);
            }
            growth.add(3);
            Fx.sound(self.location(), Sound.BLOCK_ANVIL_LAND, 0.5, 0.6);
        }

        @Override public void onTick(Fighter self) {
            growth.tick(self);
            super.onTick(self);
        }

        @Override public void onBattleEnd(Fighter self) {
            super.onBattleEnd(self);
            growth.flush(self);
        }
    }

    private static final class AbsoluteZero implements Effect {
        private int ticks;

        @Override public void onTick(Fighter self) {
            if (++ticks % 4 != 0) return;
            boolean any = false;
            for (Combatant c : Combat.circle(self, self.location(), 5)) {
                any = true;
                // 기절한 동안에는 쌓지 않아서 바로 다시 얼지 않는다.
                if (!c.has(Status.STUN)) c.inflict(self, Status.CHILL, 4, c instanceof Fighter ? 1 : 2);
            }
            if (any) Fx.ring(self.location(), 5, Color.AQUA);
        }

        @Override public void onHit(Fighter self, DamageInfo d) {
            if (d.target.dead || !d.target.has(Status.STUN) || !self.ready("absolute_zero", 0.75)) return;
            Fx.burst(d.target.center(), Particle.SNOWFLAKE, 30, 0.6);
            Fx.sound(d.target.location(), Sound.BLOCK_GLASS_BREAK, 1, 0.8);
            AugmentsBKit.blast(self, d.target.location(), 3, self.maxHp() * 0.14, Status.CHILL, true);
        }
    }

    private static final class ThornFortress extends Base {
        private final Steps steps = new Steps();
        private int still;

        @Override public void stats(Fighter self, StatSheet s) {
            s.add(Stat.DEFENSE, 2 * self.countTag(Tag.TANK));
            if (still >= 4) s.add(Stat.DAMAGE_REDUCTION, 25);
        }

        @Override public void onTick(Fighter self) {
            // 걸으면 0.25초에 1블록쯤 움직인다. 살짝 밀리는 정도는 봐준다.
            still = steps.next(self) < 0.5 ? still + 1 : 0;
            if (still < 4 || still % 4 != 0) return;
            if (battle) self.heal(self.maxHp() * 0.01);
            if (still == 4) {
                Fx.ring(self.location(), 1.2, Color.GREEN);
                Fx.sound(self.location(), Sound.ITEM_SHIELD_BLOCK, 0.6, 0.7);
            }
        }

        @Override public void onHurt(Fighter self, DamageInfo d) {
            // 직접 맞았을 때만. 가시끼리 주고받지 않는다.
            if (!d.isDirect() || !self.ready("thorn_fortress", 0.5)) return;
            AugmentsBKit.blast(self, self.location(), 4, d.amount * 0.4 + self.maxHp() * 0.03, null, false);
            Fx.ring(self.location(), 4, Color.GREEN);
            Fx.sound(self.location(), Sound.ENCHANT_THORNS_HIT, 0.7, 0.8);
        }
    }

    private static final class StormRunner implements Effect {
        private final Steps steps = new Steps();
        private double charge;
        private boolean moving;

        @Override public void stats(Fighter self, StatSheet s) { if (moving) s.add(Stat.DODGE, 15); }

        @Override public void onTick(Fighter self) {
            double d = steps.next(self);
            moving = d > 0.5;
            charge = Math.min(10, charge + d);
            if (charge < 10 || Combat.nearest(self, self.location(), 3.5, null) == null) return;
            charge = 0;
            double mult = 1 + Math.max(0, self.stat(Stat.MOVE_SPEED)) / 200;
            AugmentsBKit.blast(self, self.location(), 3.5, self.baseDamage() * mult, null, true);
            Fx.ring(self.location(), 3.5, Color.WHITE);
            Fx.burst(self.center(), Particle.GUST, 2, 0.6);
            Fx.sound(self.location(), Sound.ENTITY_BREEZE_WIND_BURST, 0.8, 1.3);
        }
    }
}
