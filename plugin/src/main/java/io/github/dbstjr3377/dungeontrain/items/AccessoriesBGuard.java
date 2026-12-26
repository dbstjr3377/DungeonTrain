package io.github.dbstjr3377.dungeontrain.items;

import static io.github.dbstjr3377.dungeontrain.items.AccessoriesB.add;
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
import io.github.dbstjr3377.dungeontrain.core.Status;
import io.github.dbstjr3377.dungeontrain.core.Swing;
import io.github.dbstjr3377.dungeontrain.core.Tag;
import org.bukkit.Color;
import org.bukkit.Particle;
import org.bukkit.Sound;

/** 방어, 체력, 흡혈, 스킬 장신구. */
final class AccessoriesBGuard {
    /** 전투당 한 번. 쿨타임은 전투가 끝나면 지워진다. */
    private static final double ONCE_PER_BATTLE = 100_000;

    private AccessoriesBGuard() {}

    static void register() {
        tank();
        vitality();
        lifesteal();
        skill();
    }

    private static void tank() {
        add(Rarity.COMMON, "iron_bracelet", "무쇠 팔찌").tag(Tag.TANK)
                .stat(Stat.DEFENSE, 5);

        add(Rarity.COMMON, "small_buckler", "손방패").tag(Tag.TANK, Tag.VITALITY)
                .stat(Stat.DEFENSE, 2.5).stat(Stat.MAX_HP, 35);

        add(Rarity.UNCOMMON, "guard_helmet", "근위병의 투구").tag(Tag.TANK)
                .stat(Stat.DEFENSE, 6).stat(Stat.TENACITY, 9);

        add(Rarity.UNCOMMON, "legion_shield", "군단의 방패").tag(Tag.TANK)
                .stat(Stat.DEFENSE, 4.5)
                .effect("#방어 아이템 하나당 방어력 +2.5",
                        stats((self, s) -> s.add(Stat.DEFENSE, 2.5 * self.countTag(Tag.TANK))));

        add(Rarity.LEGENDARY, "fortress_amulet", "요새의 부적").tag(Tag.TANK)
                .stat(Stat.DEFENSE, 8).stat(Stat.MAX_HP, 56)
                .effect("공격이 맞으면 방어력 1당\n기본 피해의 0.8% 추가 피해\n맞으면 공격한 적에게 방어력 1당\n기본 피해의 4%를 되돌려준다", () -> new Effect() {
                    private void strike(Fighter self, Combatant target, double perDefense) {
                        double def = self.stat(Stat.DEFENSE);
                        if (def > 0) Combat.effect(self, target, self.baseDamage() * def * perDefense);
                    }

                    @Override public void onHit(Fighter self, DamageInfo d) {
                        if (d.kind == DamageInfo.Kind.ATTACK) strike(self, d.target, 0.008);
                    }

                    @Override public void onHurt(Fighter self, DamageInfo d) {
                        if (d.source != null && d.isDirect()) strike(self, d.source, 0.04);
                    }
                });
    }

    private static void vitality() {
        add(Rarity.COMMON, "heart_pebble", "심장 조약돌").tag(Tag.VITALITY)
                .stat(Stat.MAX_HP, 70);

        add(Rarity.COMMON, "herb_potion", "약초 물약병").tag(Tag.VITALITY)
                .stat(Stat.MAX_HP, 35)
                .effect("적을 처치하면 최대 체력의 1.5% 회복", () -> new Effect() {
                    @Override public void onKill(Fighter self, Combatant victim) { self.heal(self.maxHp() * 0.015); }
                });

        add(Rarity.UNCOMMON, "life_necklace", "생명의 목걸이").tag(Tag.VITALITY)
                .stat(Stat.MAX_HP, 42).stat(Stat.HP_REGEN, 1)
                .effect("#체력 아이템 하나당 최대 체력 +35",
                        stats((self, s) -> s.add(Stat.MAX_HP, 35 * self.countTag(Tag.VITALITY))));

        add(Rarity.RARE, "giant_heart", "거인의 심장").tag(Tag.VITALITY)
                .stat(Stat.MAX_HP, 105)
                .effect("최대 체력 100당 위력 +3", stats((self, s) ->
                        s.add(Stat.POWER, 0.03 * s.get(Stat.MAX_HP) * (1 + s.get(Stat.MAX_HP_PCT) / 100))));

        add(Rarity.LEGENDARY, "rebirth_feather", "환생의 깃털").tag(Tag.VITALITY)
                .effect("전투당 한 번, 죽을 피해를 받으면\n체력 40%로 버티고 3초 동안\n최대 체력의 30% 보호막을 얻는다\n이때 5블록 안 적에게\n기본 피해의 300% 화염 피해", () -> new Effect() {
                    @Override public boolean onLethal(Fighter self, DamageInfo d) {
                        if (!self.ready("rebirth_feather", ONCE_PER_BATTLE)) return false;
                        self.setHp(self.maxHp() * 0.4);
                        self.addShield(self.maxHp() * 0.3, 3);
                        Fx.burst(self.center(), Particle.TOTEM_OF_UNDYING, 50, 0.6);
                        Fx.ring(self.location(), 5, Color.ORANGE);
                        Fx.sound(self.location(), Sound.ITEM_TOTEM_USE, 0.8, 1.2);
                        for (Combatant c : Combat.circle(self, self.location(), 5))
                            Combat.effect(self, c, self.baseDamage() * 3, Status.BURN);
                        return true;
                    }
                });
    }

    private static void lifesteal() {
        add(Rarity.COMMON, "bat_fang", "박쥐 송곳니").tag(Tag.LIFESTEAL)
                .stat(Stat.LIFESTEAL, 1.5);

        add(Rarity.UNCOMMON, "vampire_ring", "흡혈귀의 반지").tag(Tag.LIFESTEAL)
                .stat(Stat.LIFESTEAL, 1.5).stat(Stat.POWER, 8);

        add(Rarity.RARE, "bloodmoon_earring", "붉은 달 귀걸이").tag(Tag.LIFESTEAL, Tag.CRIT)
                .stat(Stat.LIFESTEAL, 2.2).stat(Stat.CRIT_CHANCE, 10.5);

        add(Rarity.RARE, "vampire_heart", "흡혈귀의 심장").tag(Tag.LIFESTEAL)
                .stat(Stat.LIFESTEAL, 2.2)
                .effect("#흡혈 아이템 하나당 흡혈 +0.5%, 위력 +4", stats((self, s) -> {
                    int n = self.countTag(Tag.LIFESTEAL);
                    s.add(Stat.LIFESTEAL, 0.5 * n).add(Stat.POWER, 4 * n);
                }));

        add(Rarity.RARE, "overflow_chalice", "넘치는 성배").tag(Tag.LIFESTEAL, Tag.TANK)
                .effect("직접 입힌 피해의 (2% + 흡혈)만큼\n5초짜리 보호막을 얻는다\n(최대 체력의 20%까지)\n보호막이 있는 동안 위력 +15", () -> new Effect() {
                    @Override public void stats(Fighter self, StatSheet s) {
                        if (self.shield() > 0) s.add(Stat.POWER, 15);
                    }

                    @Override public void onHit(Fighter self, DamageInfo d) {
                        double room = self.maxHp() * 0.2 - self.shield();
                        double gain = d.amount * (2 + Math.max(0, self.stat(Stat.LIFESTEAL))) / 100;
                        self.addShield(Math.max(0, Math.min(room, gain)), 5);
                    }
                });
    }

    private static void skill() {
        add(Rarity.COMMON, "apprentice_book", "견습생의 마법책").tag(Tag.SKILL)
                .stat(Stat.HASTE, 12);

        add(Rarity.COMMON, "charged_glove", "충전 장갑").tag(Tag.SKILL)
                .stat(Stat.HASTE, 6)
                .effect("스킬을 쓰면 다음 공격이 강화되어\n피해 +60%", () -> new Effect() {
                    private boolean charged;

                    @Override public void onSkill(Fighter self) { charged = true; }

                    @Override public void onSwing(Fighter self, Swing swing) {
                        if (!charged) return;
                        swing.empowered = true;
                        swing.mult *= 1.6;
                    }

                    // 빗나가면 충전이 남는다
                    @Override public void onSwingEnd(Fighter self, Swing swing) {
                        if (!swing.hits.isEmpty()) charged = false;
                    }

                    @Override public void onBattleEnd(Fighter self) { charged = false; }
                });

        add(Rarity.UNCOMMON, "sage_necklace", "현자의 목걸이").tag(Tag.SKILL)
                .stat(Stat.HASTE, 12).stat(Stat.SKILL_POWER, 13);

        add(Rarity.UNCOMMON, "echo_lantern", "메아리 등불").tag(Tag.SKILL)
                .effect("스킬을 쓰면 4블록 안 모든 적에게\n기본 피해의 130% 피해", () -> new Effect() {
                    @Override public void onSkill(Fighter self) {
                        Fx.ring(self.location(), 4, Color.AQUA);
                        for (Combatant c : Combat.circle(self, self.location(), 4))
                            Combat.effect(self, c, self.baseDamage() * 1.3);
                    }
                });

        add(Rarity.RARE, "archmage_orb", "대마법사의 보주").tag(Tag.SKILL)
                .stat(Stat.HASTE, 18)
                .effect("#스킬 아이템 하나당 스킬 피해 +12%",
                        stats((self, s) -> s.add(Stat.SKILL_POWER, 12 * self.countTag(Tag.SKILL))));

        add(Rarity.LEGENDARY, "chrono_ring", "시간의 고리").tag(Tag.SKILL, Tag.SPEED)
                .effect("공격이 맞을 때마다\n스킬 쿨타임 0.2초 감소\n스킬을 쓰면 25% 확률로\n쿨타임이 바로 돌아온다", () -> new Effect() {
                    @Override public void onSwingEnd(Fighter self, Swing swing) {
                        if (!swing.hits.isEmpty()) self.reduceSkillCooldown(0.2);
                    }

                    @Override public void onSkill(Fighter self) {
                        if (!Combat.chance(25)) return;
                        self.reduceSkillCooldown(1000);
                        Fx.burst(self.center(), Particle.END_ROD, 12, 0.4);
                        Fx.sound(self.location(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8, 1.6);
                    }
                });
    }
}
