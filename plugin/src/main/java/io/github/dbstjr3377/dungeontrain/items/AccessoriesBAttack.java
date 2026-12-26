package io.github.dbstjr3377.dungeontrain.items;

import static io.github.dbstjr3377.dungeontrain.items.AccessoriesB.add;
import static io.github.dbstjr3377.dungeontrain.items.AccessoriesB.fixedDamage;
import static io.github.dbstjr3377.dungeontrain.items.AccessoriesB.stats;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Effect;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.Fx;
import io.github.dbstjr3377.dungeontrain.core.Rarity;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.StatSheet;
import io.github.dbstjr3377.dungeontrain.core.Swing;
import io.github.dbstjr3377.dungeontrain.core.Tag;
import org.bukkit.Particle;
import org.bukkit.Sound;

/** 치명타, 신속, 고정피해, 황금 장신구. */
final class AccessoriesBAttack {
    private AccessoriesBAttack() {}

    static void register() {
        crit();
        speed();
        fixed();
        gold();
    }

    private static void crit() {
        add(Rarity.COMMON, "keen_earring", "예리한 귀걸이").tag(Tag.CRIT)
                .stat(Stat.CRIT_CHANCE, 7);

        add(Rarity.UNCOMMON, "duelist_ring", "결투가의 반지").tag(Tag.CRIT, Tag.SPEED)
                .stat(Stat.CRIT_CHANCE, 7).stat(Stat.ATTACK_SPEED, 8);

        add(Rarity.UNCOMMON, "gambler_dice", "도박꾼의 주사위").tag(Tag.CRIT, Tag.GOLD)
                .stat(Stat.CRIT_CHANCE, 6)
                .effect("치명타로 적을 처치하면 돈 3을 얻는다", () -> new Effect() {
                    @Override public void onHit(Fighter self, DamageInfo d) {
                        // onHit은 사망 처리보다 먼저 불리므로 체력으로 처치를 판단한다
                        if (d.crit && d.target.hp() <= 0) self.addMoney(3);
                    }
                });

        add(Rarity.RARE, "hawk_eye", "매의 눈").tag(Tag.CRIT)
                .stat(Stat.CRIT_CHANCE, 10.5)
                .effect("#치명타 아이템 하나당\n치명타 피해량 +12%",
                        stats((self, s) -> s.add(Stat.CRIT_DAMAGE, 12 * self.countTag(Tag.CRIT))));

        add(Rarity.RARE, "shatter_crystal", "파편 수정").tag(Tag.CRIT)
                .effect("치명타가 나면 파편이 터져\n대상 주변 3블록의 적 모두에게\n기본 피해의 45% 피해 (쿨타임 0.5초)", () -> new Effect() {
                    @Override public void onHit(Fighter self, DamageInfo d) {
                        if (!d.crit || !self.ready("shatter_crystal", 0.5)) return;
                        Fx.burst(d.target.center(), Particle.ENCHANTED_HIT, 15, 0.8);
                        Fx.sound(d.target.location(), Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 0.7, 1.3);
                        for (Combatant c : Combat.circle(self, d.target.location(), 3))
                            Combat.effect(self, c, self.baseDamage() * 0.45);
                    }
                });

        add(Rarity.LEGENDARY, "judgement_mask", "심판자의 가면").tag(Tag.CRIT)
                .effect("치명타 확률 1%당 치명타 피해량 +1%\n(최대 100%)\n치명타가 나지 않을 때마다 다음\n치명타 확률 +20%, 치명타가 나면 초기화", () -> new Effect() {
                    private int missed;

                    @Override public void stats(Fighter self, StatSheet s) {
                        s.add(Stat.CRIT_DAMAGE, Math.clamp(s.get(Stat.CRIT_CHANCE), 0, 100));
                    }

                    @Override public void onDealing(Fighter self, DamageInfo d) {
                        if (d.canCrit) d.bonusCritChance += 20 * missed;
                    }

                    @Override public void onHit(Fighter self, DamageInfo d) {
                        missed = d.crit ? 0 : Math.min(5, missed + 1);
                    }
                });
    }

    private static void speed() {
        add(Rarity.COMMON, "breeze_boots", "산들바람 장화").tag(Tag.SPEED)
                .stat(Stat.ATTACK_SPEED, 5).stat(Stat.MOVE_SPEED, 3.5);

        add(Rarity.UNCOMMON, "mirage_cape", "신기루 망토").tag(Tag.SPEED)
                .stat(Stat.DODGE, 4.5)
                .effect("회피하거나 적을 처치하면 4초 동안\n공격 속도 +15%, 이동 속도 +10%", () -> new Effect() {
                    private void haste(Fighter self) {
                        self.buff("mirage_cape_attack", Stat.ATTACK_SPEED, 15, 4, 1);
                        self.buff("mirage_cape_move", Stat.MOVE_SPEED, 10, 4, 1);
                    }

                    @Override public void onDodge(Fighter self, DamageInfo d) { haste(self); }

                    @Override public void onKill(Fighter self, Combatant victim) { haste(self); }
                });

        add(Rarity.UNCOMMON, "wind_bell", "바람의 방울").tag(Tag.SPEED)
                .stat(Stat.ATTACK_SPEED, 4).stat(Stat.MOVE_SPEED, 3.5)
                .effect("#신속 아이템 하나당 공격 속도 +5%",
                        stats((self, s) -> s.add(Stat.ATTACK_SPEED, 5 * self.countTag(Tag.SPEED))));

        add(Rarity.LEGENDARY, "gale_heart", "질풍의 심장").tag(Tag.SPEED)
                .stat(Stat.ATTACK_SPEED, 12).stat(Stat.MOVE_SPEED, 8.5)
                .effect("이동 속도 1%당 위력 +1.5\n5번째 공격마다 강화되어\n피해 +60%, 범위 +25%", () -> new Effect() {
                    @Override public void stats(Fighter self, StatSheet s) {
                        s.add(Stat.POWER, 1.5 * Math.max(0, s.get(Stat.MOVE_SPEED)));
                    }

                    @Override public void onSwing(Fighter self, Swing swing) {
                        if (swing.count % 5 != 0) return;
                        swing.empowered = true;
                        swing.mult *= 1.6;
                        swing.rangeMult *= 1.25;
                    }
                });
    }

    private static void fixed() {
        add(Rarity.COMMON, "lead_ring", "납덩이 반지").tag(Tag.FIXED)
                .stat(Stat.FIXED_DAMAGE, 1.8);

        add(Rarity.COMMON, "nail_cube", "못 박힌 상자").tag(Tag.FIXED)
                .stat(Stat.FIXED_DAMAGE, 0.9)
                .effect("4번째 공격마다 강화되어\n내 고정 피해의 2배를 추가로 준다", () -> new Effect() {
                    @Override public void onSwing(Fighter self, Swing swing) {
                        if (swing.count % 4 == 0) swing.empowered = true;
                    }

                    @Override public void onSwingEnd(Fighter self, Swing swing) {
                        double v = self.stat(Stat.FIXED_DAMAGE) * 2;
                        if (swing.count % 4 != 0 || v <= 0) return;
                        for (Combatant c : swing.hits) fixedDamage(self, c, v);
                    }
                });

        add(Rarity.UNCOMMON, "needle_bracelet", "바늘 팔찌").tag(Tag.FIXED, Tag.SPEED)
                .stat(Stat.FIXED_DAMAGE, 1.8).stat(Stat.ATTACK_SPEED, 8);

        add(Rarity.RARE, "iron_rosary", "쇠구슬 묵주").tag(Tag.FIXED)
                .stat(Stat.FIXED_DAMAGE, 2.6)
                .effect("#고정피해 아이템 하나당 고정 피해 +1.2",
                        stats((self, s) -> s.add(Stat.FIXED_DAMAGE, 1.2 * self.countTag(Tag.FIXED))));

        add(Rarity.RARE, "piercing_eye", "꿰뚫는 눈").tag(Tag.FIXED)
                .effect("든 무기 기본 피해의 30%만큼\n고정 피해가 늘어난다",
                        stats((self, s) -> s.add(Stat.FIXED_DAMAGE, 0.3 * self.baseDamage())));
    }

    private static void gold() {
        add(Rarity.COMMON, "copper_coin", "구리 동전").tag(Tag.GOLD)
                .stat(Stat.GOLD_GAIN, 10).stat(Stat.POWER, 5);

        add(Rarity.UNCOMMON, "piggy_bank", "돼지 저금통").tag(Tag.GOLD)
                .stat(Stat.GOLD_GAIN, 18)
                .effect("#황금 아이템 하나당 위력 +4, 행운 +3", stats((self, s) -> {
                    int n = self.countTag(Tag.GOLD);
                    s.add(Stat.POWER, 4 * n).add(Stat.LUCK, 3 * n);
                }));

        add(Rarity.RARE, "royal_belt", "왕실 허리띠").tag(Tag.GOLD, Tag.VITALITY)
                .stat(Stat.MAX_HP, 105).stat(Stat.GOLD_GAIN, 16).stat(Stat.LUCK, 14);

        add(Rarity.LEGENDARY, "midas_glove", "미다스의 장갑").tag(Tag.GOLD)
                .effect("가진 돈 8당 위력 +1 (최대 60)\n공격이 맞으면 10% 확률로\n돈 1을 얻는다", () -> new Effect() {
                    @Override public void stats(Fighter self, StatSheet s) {
                        s.add(Stat.POWER, Math.min(60, self.money / 8));
                    }

                    @Override public void onSwingEnd(Fighter self, Swing swing) {
                        if (swing.hits.isEmpty() || !Combat.chance(10)) return;
                        self.addMoney(1);
                        Fx.burst(swing.hits.getFirst().center(), Particle.WAX_ON, 6, 0.4);
                    }
                });
    }
}
