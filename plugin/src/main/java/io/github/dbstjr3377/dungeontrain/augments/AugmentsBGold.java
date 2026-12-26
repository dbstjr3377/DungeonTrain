package io.github.dbstjr3377.dungeontrain.augments;

import io.github.dbstjr3377.dungeontrain.augments.AugmentsBKit.Base;
import io.github.dbstjr3377.dungeontrain.augments.AugmentsBKit.Growth;
import io.github.dbstjr3377.dungeontrain.augments.AugmentsBKit.Sized;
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
import java.util.List;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;

final class AugmentsBGold {
    private AugmentsBGold() {}

    static void register() {
        Registry.add(new AugmentDef("tank_engine", "탱크 엔진", Tier.GOLD, Material.MINECART)
                .tag(Tag.VITALITY, Tag.TANK).stat(Stat.MAX_HP, 80)
                .effect("처치할 때마다 최대 체력 +5\n(플레이어는 +25, 최대 +300)\n쌓일수록 몸이 최대 15% 커진다", TankEngine::new));
        Registry.add(new AugmentDef("slow_cooker", "슬로우 쿠커", Tier.GOLD, Material.CAMPFIRE)
                .tag(Tag.BURN, Tag.VITALITY)
                .effect("1초마다 4블록 안의 적에게\n최대 체력의 0.7% 피해를 주고\n화상을 1중첩씩 4중첩까지 건다", SlowCooker::new));
        Registry.add(new AugmentDef("crimson_thirst", "핏빛 갈증", Tier.GOLD, Material.GHAST_TEAR)
                .tag(Tag.LIFESTEAL).stat(Stat.LIFESTEAL, 4)
                .effect("잃은 체력 1%마다 흡혈 +0.1%\n(최대 +8%)\n적을 처치하면 최대 체력 3% 회복", CrimsonThirst::new));
        Registry.add(new AugmentDef("dont_blink", "눈 깜빡하지 마", Tier.GOLD, Material.ENDER_EYE)
                .tag(Tag.SPEED).stat(Stat.MOVE_SPEED, 15)
                .effect("이동 속도 1%마다\n주는 피해 +0.6% (최대 +45%)", DontBlink::new));
        Registry.add(new AugmentDef("celestial_body", "천상의 신체", Tier.GOLD, Material.HEART_OF_THE_SEA)
                .tag(Tag.VITALITY).stat(Stat.MAX_HP, 400)
                .effect("주는 피해 -10%", CelestialBody::new));
        Registry.add(new AugmentDef("mountain_soul", "산의 영혼", Tier.GOLD, Material.POINTED_DRIPSTONE)
                .tag(Tag.TANK)
                .effect("4초 동안 피해를 받지 않으면\n최대 체력 18%의 보호막\n보호막이 있는 동안\n방어력 +12, 강인함 25%", MountainSoul::new));
        Registry.add(new AugmentDef("afterimage", "잔상", Tier.GOLD, Material.PHANTOM_MEMBRANE)
                .tag(Tag.SPEED).stat(Stat.DODGE, 14)
                .effect("회피하면 공격한 적의 뒤로\n순간이동해 3블록 안의 적에게\n무기 피해의 150% (쿨타임 3초)", Afterimage::new));
        Registry.add(new AugmentDef("bull_rush", "황소 돌진", Tier.GOLD, Material.GOAT_HORN)
                .tag(Tag.VITALITY, Tag.TANK).stat(Stat.MAX_HP, 100)
                .effect("사거리 밖, 8블록 안의 적을 향해\n공격하면 돌진한다. 부딪히면\n최대 체력의 4% 피해와 0.75초 기절\n최대 체력 10%의 보호막 (4초)\n쿨타임 6초", BullRush::new));
        Registry.add(new AugmentDef("gilded_armor", "황금 갑옷", Tier.GOLD, Material.GOLDEN_CHESTPLATE)
                .tag(Tag.GOLD, Tag.TANK).stat(Stat.GOLD_GAIN, 20).stat(Stat.MAX_HP, 50)
                .effect("가진 돈 15마다 방어력 +1\n(최대 +20)", GildedArmor::new));
    }

    private static final class TankEngine extends Sized {
        private final Growth growth = new Growth(300);

        TankEngine() { super("tank_engine"); }

        @Override double size() { return 0.15 * growth.progress(); }

        @Override public void onKill(Fighter self, Combatant victim) { growth.add(victim instanceof Fighter ? 25 : 5); }

        @Override public void onTick(Fighter self) {
            growth.tick(self);
            super.onTick(self);
        }

        @Override public void onBattleEnd(Fighter self) {
            super.onBattleEnd(self);
            growth.flush(self);
        }
    }

    private static final class SlowCooker implements Effect {
        private int ticks;

        @Override public void onTick(Fighter self) {
            if (++ticks % 4 != 0) return;
            List<Combatant> alive = AugmentsBKit.blast(self, self.location(), 4, self.maxHp() * 0.007, Status.BURN, false);
            if (alive.isEmpty()) return;
            for (Combatant c : alive) {
                int n = c.stacks(Status.BURN);
                if (n < 4) c.inflict(self, Status.BURN, 4, 1);
                else if (n == 4) c.statuses.get(Status.BURN).until = Combat.now() + 80; // 더 쌓지 않고 시간만 갱신
            }
            Fx.ring(self.location(), 4, Color.ORANGE);
        }
    }

    private static final class CrimsonThirst implements Effect {
        @Override public void stats(Fighter self, StatSheet s) {
            s.add(Stat.LIFESTEAL, Math.min(8, self.missingHpRatio() * 10));
        }

        @Override public void onKill(Fighter self, Combatant victim) { self.heal(self.maxHp() * 0.03); }
    }

    private static final class DontBlink implements Effect {
        @Override public void onDealing(Fighter self, DamageInfo d) {
            d.multiply(1 + Math.max(0, Math.min(45, self.stat(Stat.MOVE_SPEED) * 0.6)) / 100);
        }
    }

    private static final class CelestialBody implements Effect {
        @Override public void onDealing(Fighter self, DamageInfo d) { d.multiply(0.9); }
    }

    private static final class MountainSoul extends Base {
        @Override public void stats(Fighter self, StatSheet s) {
            if (self.shield() <= 0) return;
            s.add(Stat.DEFENSE, 12);
            s.add(Stat.TENACITY, 25);
        }

        @Override public void onTick(Fighter self) {
            if (!unhurtFor(4)) return;
            double want = self.maxHp() * 0.18, have = self.shield();
            if (have <= 0) Fx.sound(self.location(), Sound.ITEM_ARMOR_EQUIP_IRON, 0.7, 0.7);
            // 맞기 전까지는 계속 유지된다.
            self.addShield(Math.max(0, want - have), 8);
        }
    }

    private static final class Afterimage implements Effect {
        @Override public void onDodge(Fighter self, DamageInfo d) {
            if (d.source == null || !self.ready("afterimage", 3)) return;
            Fx.burst(self.center(), Particle.REVERSE_PORTAL, 25, 0.4);
            AugmentsBKit.blinkBehind(self, d.source);
            AugmentsBKit.blast(self, self.location(), 3, self.baseDamage() * 1.5, null, true);
            Fx.ring(self.location(), 3, Color.PURPLE);
            Fx.sound(self.location(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.8, 1.4);
        }
    }

    private static final class BullRush implements Effect {
        private long dashUntil;

        @Override public void onSwing(Fighter self, Swing swing) {
            double reach = swing.weapon.range * swing.rangeMult * (1 + self.stat(Stat.REACH) / 100);
            Combatant best = null;
            double bd = Double.MAX_VALUE;
            for (Combatant c : Combat.sector(self, 8, 60)) {
                double dist = self.distance(c) - c.entity().getWidth() / 2;
                if (dist <= reach) return;
                if (dist < bd && AugmentsBKit.canSee(self, c)) { bd = dist; best = c; }
            }
            if (best == null || !self.ready("bull_rush", 6)) return;
            AugmentsBKit.dashTo(self, best);
            self.addShield(self.maxHp() * 0.1, 4);
            dashUntil = Combat.now() + 20;
            Fx.sound(self.location(), Sound.ENTITY_RAVAGER_ROAR, 0.6, 1.4);
        }

        @Override public void onTick(Fighter self) {
            if (Combat.now() >= dashUntil || Combat.nearest(self, self.location(), 2, null) == null) return;
            dashUntil = 0;
            for (Combatant c : AugmentsBKit.blast(self, self.location(), 3, self.maxHp() * 0.04, null, true)) {
                c.inflict(self, Status.STUN, 0.75, 1);
                c.knockback(self.location(), 0.4);
            }
            Fx.burst(self.location().add(0, 0.3, 0), Particle.CLOUD, 25, 0.8);
            Fx.sound(self.location(), Sound.ENTITY_IRON_GOLEM_ATTACK, 1, 0.7);
        }
    }

    private static final class GildedArmor implements Effect {
        @Override public void stats(Fighter self, StatSheet s) { s.add(Stat.DEFENSE, Math.min(20, self.money / 15)); }
    }
}
