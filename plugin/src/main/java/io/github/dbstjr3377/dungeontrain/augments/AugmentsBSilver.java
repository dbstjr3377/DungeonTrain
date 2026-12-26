package io.github.dbstjr3377.dungeontrain.augments;

import io.github.dbstjr3377.dungeontrain.augments.AugmentsBKit.Base;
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

final class AugmentsBSilver {
    private AugmentsBSilver() {}

    static void register() {
        Registry.add(new AugmentDef("protein_shake", "단백질 셰이크", Tier.SILVER, Material.MILK_BUCKET)
                .tag(Tag.VITALITY).stat(Stat.MAX_HP, 120).stat(Stat.HP_REGEN, 3)
                .effect("최대 체력 100마다\n회복 효과 +4% (최대 +60%)", ProteinShake::new));
        Registry.add(new AugmentDef("homeguard", "홈가드", Tier.SILVER, Material.GOLDEN_BOOTS)
                .tag(Tag.SPEED)
                .effect("3초 동안 피해를 받지 않으면\n이동 속도 +30%, 다음에 맞히는\n공격의 피해 +50%", Homeguard::new));
        Registry.add(new AugmentDef("tap_dance", "탭댄스", Tier.SILVER, Material.NOTE_BLOCK)
                .tag(Tag.SPEED)
                .effect("공격이 적중하면 3초 동안\n이동 속도 +4% (6번 중첩)\n6중첩이면 회피 +12%", TapDance::new));
        Registry.add(new AugmentDef("restless_recovery", "쉼 없는 회복", Tier.SILVER, Material.RABBIT_FOOT)
                .tag(Tag.SPEED, Tag.VITALITY).stat(Stat.MOVE_SPEED, 6)
                .effect("전투 중 1블록 움직일 때마다\n최대 체력의 0.2% 회복", RestlessRecovery::new));
        Registry.add(new AugmentDef("escape_plan", "탈출 계획", Tier.SILVER, Material.ENDER_PEARL)
                .tag(Tag.TANK, Tag.SPEED)
                .effect("체력이 30% 아래로 떨어지면\n최대 체력 30%의 보호막(5초)과\n이동 속도 +40%(4초)를 얻고\n4초 동안 35% 작아진다\n전투마다 1번", EscapePlan::new));
        Registry.add(new AugmentDef("first_aid_kit", "구급상자", Tier.SILVER, Material.GLISTERING_MELON_SLICE)
                .tag(Tag.VITALITY, Tag.TANK)
                .effect("전투 시작: 최대 체력 20%의\n보호막 (20초)\n전투 끝: 최대 체력 20% 회복", FirstAidKit::new));
        Registry.add(new AugmentDef("frost_skin", "얼음 피부", Tier.SILVER, Material.BLUE_ICE)
                .tag(Tag.CHILL, Tag.TANK).stat(Stat.DEFENSE, 6)
                .effect("나를 때린 적에게 냉기 2중첩 (3초)\n냉기에 걸리거나 기절한 적에게\n받는 피해 -10%", FrostSkin::new));
        Registry.add(new AugmentDef("donation", "기부", Tier.SILVER, Material.EMERALD)
                .tag(Tag.GOLD).stat(Stat.GOLD_GAIN, 10).stat(Stat.LUCK, 15)
                .effect("바로 돈 150을 얻는다", Donation::new));
        Registry.add(new AugmentDef("repulsor", "밀쳐내기", Tier.SILVER, Material.PISTON)
                .tag(Tag.TANK).stat(Stat.MAX_HP, 50)
                .effect("체력이 60%, 30% 아래로 떨어질 때\n5블록 안의 적을 밀쳐내고\n무기 피해의 100%를 주며\n0.75초 기절시킨다\n전투마다 한 번씩", Repulsor::new));
    }

    private static final class ProteinShake implements Effect {
        @Override public void stats(Fighter self, StatSheet s) {
            s.add(Stat.HEAL_POWER, Math.min(60, self.maxHp() / 100 * 4));
        }
    }

    private static final class Homeguard extends Base {
        private long spentAt = -10_000;
        private boolean boosted;

        @Override public void stats(Fighter self, StatSheet s) {
            if (unhurtFor(3)) s.add(Stat.MOVE_SPEED, 30);
        }

        @Override public void onSwing(Fighter self, Swing swing) {
            boosted = unhurtFor(3) && Combat.now() - spentAt >= 60;
            if (!boosted) return;
            swing.mult *= 1.5;
            swing.empowered = true;
        }

        @Override public void onSwingEnd(Fighter self, Swing swing) {
            if (boosted && !swing.hits.isEmpty()) spentAt = Combat.now();
            boosted = false;
        }
    }

    private static final class TapDance implements Effect {
        @Override public void stats(Fighter self, StatSheet s) {
            if (self.buffStacks("tap_dance") >= 6) s.add(Stat.DODGE, 12);
        }

        @Override public void onSwingEnd(Fighter self, Swing swing) {
            if (!swing.hits.isEmpty()) self.buff("tap_dance", Stat.MOVE_SPEED, 4, 3, 6);
        }
    }

    private static final class RestlessRecovery extends Base {
        private final Steps steps = new Steps();
        private double walked;
        private int ticks;

        @Override public void onTick(Fighter self) {
            double d = steps.next(self);
            if (!battle) { walked = 0; return; }
            walked += d;
            if (++ticks % 4 == 0 && walked > 0) {
                self.heal(self.maxHp() * 0.002 * walked);
                walked = 0;
            }
        }
    }

    private static final class EscapePlan extends Sized {
        private boolean used;
        private long smallUntil;

        EscapePlan() { super("escape_plan"); }

        @Override double size() { return Combat.now() < smallUntil ? -0.35 : 0; }

        @Override public void onBattleStart(Fighter self) {
            super.onBattleStart(self);
            used = false;
        }

        @Override public void onBattleEnd(Fighter self) {
            super.onBattleEnd(self);
            used = false;
            smallUntil = 0;
            resize(self);
        }

        @Override public void onHurt(Fighter self, DamageInfo d) {
            if (used || self.hp() <= 0 || self.hpRatio() >= 0.3) return;
            used = true;
            self.addShield(self.maxHp() * 0.3, 5);
            self.buff("escape_plan", Stat.MOVE_SPEED, 40, 4, 1);
            smallUntil = Combat.now() + 80;
            resize(self);
            Fx.burst(self.center(), Particle.POOF, 20, 0.4);
            Fx.sound(self.location(), Sound.ENTITY_BREEZE_JUMP, 1, 1.4);
        }
    }

    private static final class FirstAidKit implements Effect {
        @Override public void onBattleStart(Fighter self) { self.addShield(self.maxHp() * 0.2, 20); }

        @Override public void onBattleEnd(Fighter self) { self.heal(self.maxHp() * 0.2); }
    }

    private static final class FrostSkin implements Effect {
        @Override public void onTaking(Fighter self, DamageInfo d) {
            if (d.source != null && (d.source.has(Status.CHILL) || d.source.has(Status.STUN))) d.multiply(0.9);
        }

        @Override public void onHurt(Fighter self, DamageInfo d) {
            if (d.isDirect() && d.source != null) d.source.inflict(self, Status.CHILL, 3, 2);
        }
    }

    private static final class Donation implements Effect {
        @Override public void onEquip(Fighter self) { self.money += 150; }
    }

    private static final class Repulsor implements Effect {
        private static final double[] LINES = {0.6, 0.3};
        private int used;

        @Override public void onBattleStart(Fighter self) { used = 0; }

        @Override public void onBattleEnd(Fighter self) { used = 0; }

        @Override public void onHurt(Fighter self, DamageInfo d) {
            if (used >= LINES.length || self.hp() <= 0 || self.hpRatio() >= LINES[used]) return;
            // 한 번에 두 기준을 다 넘으면 한 번만 터진다.
            while (used < LINES.length && self.hpRatio() < LINES[used]) used++;
            for (Combatant c : AugmentsBKit.blast(self, self.location(), 5, self.baseDamage(), null, true)) {
                c.knockback(self.location(), 1.1);
                c.inflict(self, Status.STUN, 0.75, 1);
            }
            Fx.ring(self.location(), 5, Color.WHITE);
            Fx.burst(self.center(), Particle.GUST, 3, 0.5);
            Fx.sound(self.location(), Sound.ENTITY_WIND_CHARGE_WIND_BURST, 1, 0.8);
        }
    }
}
