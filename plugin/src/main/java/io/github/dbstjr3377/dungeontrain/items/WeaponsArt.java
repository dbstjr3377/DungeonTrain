package io.github.dbstjr3377.dungeontrain.items;

import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.ahead;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.alive;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.around;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.bolt;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.critHit;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.aimed;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.dash;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.dashThrough;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.hit;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.later;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.loop;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.lunge;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.plunge;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.reachable;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.repeat;
import static io.github.dbstjr3377.dungeontrain.items.Weapons.BLOOD_COLOR;
import static io.github.dbstjr3377.dungeontrain.items.Weapons.BURN_COLOR;
import static io.github.dbstjr3377.dungeontrain.items.Weapons.CHILL_COLOR;
import static io.github.dbstjr3377.dungeontrain.items.Weapons.GOLD_COLOR;
import static io.github.dbstjr3377.dungeontrain.items.Weapons.POISON_COLOR;
import static io.github.dbstjr3377.dungeontrain.items.Weapons.SHOCK_COLOR;
import static io.github.dbstjr3377.dungeontrain.items.Weapons.STEEL;
import static io.github.dbstjr3377.dungeontrain.items.Weapons.WOOD;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Effect;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.Fx;
import io.github.dbstjr3377.dungeontrain.core.Rarity;
import io.github.dbstjr3377.dungeontrain.core.Registry;
import io.github.dbstjr3377.dungeontrain.core.Skill;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.Status;
import io.github.dbstjr3377.dungeontrain.core.Swing;
import io.github.dbstjr3377.dungeontrain.core.Tag;
import io.github.dbstjr3377.dungeontrain.core.Trace;
import io.github.dbstjr3377.dungeontrain.core.WeaponDef;
import io.github.dbstjr3377.dungeontrain.core.WeaponDef.Shape;
import io.github.dbstjr3377.dungeontrain.core.WeaponDef.Strike;
import io.github.dbstjr3377.dungeontrain.engine.Danger;
import io.github.dbstjr3377.dungeontrain.engine.Gash;
import io.github.dbstjr3377.dungeontrain.engine.Lava;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/** 아트 세션이 먼저 만든 모델에 맞춰 능력을 붙인 무기 25개. 수치와 능력은 전부 임시값이고, 등급별 기준은 Weapons와 같다. */
public final class WeaponsArt {
    private static final Color VIOLET = Color.fromRGB(0x8F7BFF);
    private static final Color INK = Color.fromRGB(0x17161C);
    private static final Color LEAF = Color.fromRGB(0x8BD450);

    private WeaponsArt() {}

    public static void register() {
        common();
        uncommon();
        rare();
        legendary();
    }

    private static WeaponDef add(String id, String name, Rarity r, double damage, double seconds, Shape shape, double range, double size) {
        WeaponDef w = new WeaponDef(id, name, r, damage, seconds, shape, range, size);
        Registry.add(w);
        return w;
    }

    private static Skill rmb(String name, double cooldown, String desc, Consumer<Fighter> cast) { return new Skill(name, cooldown, desc, cast); }

    private static void slash(Location o, double range, double angle, Color c, double pitch) {
        Fx.arc(o, range, angle, c);
        Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1, pitch);
    }

    private static void arrow(Location o, double range, Color c) {
        Fx.line(o, range, c);
        Fx.burst(ahead(o, range).add(0, 1, 0), Particle.CRIT, 4, 0.1);
        Fx.sound(o, Sound.ENTITY_ARROW_SHOOT, 0.9, 1.1);
    }

    // ---- 자주 쓰는 패시브 ----

    /** n번째 공격마다 강화되고, 맞은 적이 있으면 after를 부른다. */
    private static Supplier<Effect> every(int n, double mult, Consumer<Fighter> after) {
        return () -> new Effect() {
            @Override public void onSwing(Fighter self, Swing s) {
                if (s.count % n != 0 || mult == 1) return;
                s.empowered = true;
                s.mult *= mult;
            }

            @Override public void onSwingEnd(Fighter self, Swing s) { if (s.count % n == 0 && !s.hits.isEmpty()) after.accept(self); }
        };
    }

    private static Supplier<Effect> everyInflict(int n, double mult, Status s, double seconds, int stacks) {
        return () -> new WeaponEffects.EveryNth(n, mult, 1, s, seconds, stacks);
    }

    /** 활: 쏠 때마다 화살이 날아간 줄을 그린다. far 블록보다 멀면 치명타 확률이 오른다. */
    private static Supplier<Effect> bow(double range, Color c, double far, double crit) {
        return () -> new Effect() {
            @Override public void onSwing(Fighter self, Swing s) { arrow(self.location(), range, c); }

            @Override public void onDealing(Fighter self, DamageInfo d) {
                if (crit > 0 && d.isDirect() && self.distance(d.target) >= far) d.bonusCritChance += crit;
            }
        };
    }

    // ---- 일반 ----

    private static void common() {
        add("beginner_sword", "초보자의 검", Rarity.COMMON, 31, 0.7, Shape.ARC, 3.1, 110)
                .tag(Tag.VITALITY).stat(Stat.MAX_HP, 30)
                .skill(rmb("두 번 베기", 6, "앞 3.4블록을 두 번 베어 110%씩 피해", self -> repeat(self, 0, 2, 5, i -> {
                    slash(self.location(), 3.4, 120, STEEL, 1 + i * 0.2);
                    hit(self, Combat.sector(self, 3.4, 120), 1.1);
                })));

        add("katana", "카타나", Rarity.COMMON, 26, 0.58, Shape.ARC, 3, 95)
                .tag(Tag.KATANA, Tag.SPEED).stat(Stat.MOVE_SPEED, 3).knockback(0.2)
                .skill(rmb("세 갈래 베기", 7, "앞 3.5블록을 빠르게 3번 베어 75%씩 피해", self -> repeat(self, 0, 3, 3, i -> {
                    slash(self.location(), 3.5, 100, STEEL, 1.3 + i * 0.15);
                    hit(self, Combat.sector(self, 3.5, 100), 0.75);
                })));

        add("rapier", "레이피어", Rarity.COMMON, 23, 0.5, Shape.LINE, 3.5, 1.1)
                .tag(Tag.CRIT).stat(Stat.CRIT_CHANCE, 4).knockback(0.1)
                .skill(rmb("런지", 6, "앞으로 파고들며 5블록 직선에 230% 피해", self -> {
                    Location o = self.location();
                    Fx.line(o, 5, GOLD_COLOR);
                    Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1, 1.4);
                    hit(self, Combat.line(self, 5, 1.3), 2.3);
                    dash(self, 2);
                }));

        add("beginner_bow", "초보자의 활", Rarity.COMMON, 38, 0.85, Shape.LINE, 9, 1)
                .tag(Tag.SKILL).knockback(0.1)
                .effect("9블록까지 닿는 화살을 쏜다", bow(9, WOOD, 0, 0))
                .skill(rmb("세 발 쏘기", 8, "앞 10블록에 화살 3발, 70%씩 피해", self -> repeat(self, 0, 3, 4, i -> {
                    arrow(self.location(), 10, WOOD);
                    hit(self, Combat.line(self, 10, 1.1), 0.7);
                })));

        add("rusty_greatsword", "녹슨 대검", Rarity.COMMON, 57, 1.3, Shape.ARC, 3.3, 130)
                .tag(Tag.TANK).stat(Stat.DEFENSE, 2).knockback(0.5)
                .skill(rmb("녹슨 회전", 9, "주변 3.6블록에 170% 피해, 출혈 2중첩(4초)", self -> {
                    Location o = self.location();
                    slash(o, 3.6, 360, STEEL, 0.6);
                    hit(self, Combat.circle(self, o, 3.6), 1.7, t -> t.inflict(self, Status.BLEED, 4, 2));
                }));

        add("ashen_spear_b", "숯불 창", Rarity.COMMON, 34, 0.78, Shape.LINE, 3.2, 1.3)
                .tag(Tag.BURN)
                .skill(rmb("불씨 찌르기", 7, "앞 5블록 직선에 190% 피해, 화상 2중첩(4초)", self -> {
                    Location o = self.location();
                    Fx.line(o, 5, BURN_COLOR);
                    Fx.burst(ahead(o, 4).add(0, 0.8, 0), Particle.FLAME, 12, 0.3);
                    Fx.sound(o, Sound.ITEM_FIRECHARGE_USE, 0.8, 1.2);
                    hit(self, Combat.line(self, 5, 1.4), 1.9, t -> t.inflict(self, Status.BURN, 4, 2));
                }));
    }

    // ---- 고급 ----

    private static void uncommon() {
        add("claymore", "클레이모어", Rarity.UNCOMMON, 78, 1.3, Shape.ARC, 3.8, 140)
                .tag(Tag.TANK).stat(Stat.DEFENSE, 4).knockback(0.6)
                .skill(rmb("회전 베기", 10, "주변 4블록을 두 바퀴 돌려 베어 110%씩 피해", self -> repeat(self, 0, 2, 7, i -> {
                    slash(self.location(), 4, 360, STEEL, 0.7 + i * 0.1);
                    hit(self, Combat.circle(self, self.location(), 4), 1.1);
                })));

        add("heavy_blade", "아이언클래드의 대검", Rarity.UNCOMMON, 90, 1.5, Shape.ARC, 3.7, 120)
                .tag(Tag.VITALITY).stat(Stat.MAX_HP, 55).knockback(0.7)
                .skill(new Skill("내려베기", 8, "커서를 올려놓은 3블록 안의 적 하나에게 140% 피해. 위력의 영향을 3배로 받는다", self -> {
                    Combatant t = aimed(self, 3);
                    Location o = self.location();
                    self.entity().swingMainHand();
                    Fx.chop(o, 3, STEEL);
                    Fx.burst(t.center(), Particle.CRIT, 12, 0.3);
                    Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1, 0.6);
                    Fx.sound(o, Sound.ITEM_MACE_SMASH_GROUND, 0.8, 0.9);
                    DamageInfo d = new DamageInfo(self, t, DamageInfo.Kind.SKILL, self.baseDamage() * 1.4);
                    d.powerScale = 3;
                    Combat.deal(d);
                }, Skill.Key.RMB, self -> aimed(self, 3) != null))
                .skill(new Skill("회전베기", 6, "주변 4블록을 한 바퀴 돌려 베어 110% 피해", self -> {
                    self.entity().swingMainHand();
                    slash(self.location(), 4, 360, STEEL, 0.7);
                    hit(self, Combat.circle(self, self.location(), 4), 1.1);
                }, Skill.Key.SHIFT_RMB));

        add("venom_shiv_a", "독 단검", Rarity.UNCOMMON, 24, 0.45, Shape.ARC, 3.3, 85)
                .tag(Tag.POISON).knockback(0.1)
                .effect("맞히면 중독 1중첩(4초)\n중독된 적에게 주는 피해 +15%", () -> new Effect() {
                    @Override public void onDealing(Fighter self, DamageInfo d) { if (d.isDirect() && d.target.has(Status.POISON)) d.multiply(1.15); }

                    @Override public void onHit(Fighter self, DamageInfo d) { d.target.inflict(self, Status.POISON, 4, 1); }
                })
                .skill(rmb("맹독 찌르기", 9, "앞 4블록 직선에 200% 피해, 중독 6중첩(4초)", self -> {
                    Location o = self.location();
                    Fx.line(o, 4, POISON_COLOR);
                    Fx.sound(o, Sound.ENTITY_SPIDER_HURT, 0.8, 1.4);
                    hit(self, Combat.line(self, 4, 1.5), 2, t -> t.inflict(self, Status.POISON, 4, 6));
                }));

        add("grass_blade", "풀 검", Rarity.UNCOMMON, 34, 0.62, Shape.ARC, 3.4, 100)
                .tag(Tag.POISON, Tag.VITALITY).stat(Stat.HP_REGEN, 2).knockback(0.2)
                .effect("맞히면 중독 1중첩(3초)", WeaponEffects.inflict(Status.POISON, 3, 1))
                .skill(rmb("풀잎 날리기", 8, "앞 8블록 직선에 풀잎 칼날, 190% 피해, 중독 3중첩(4초)", self -> {
                    Location o = self.location();
                    for (double r = 1.5; r <= 8; r += 1.6) Fx.arc(ahead(o, r - 1), 1, 70, LEAF);
                    Fx.sound(o, Sound.BLOCK_GRASS_BREAK, 1, 0.8);
                    Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.8, 1.5);
                    hit(self, Combat.line(self, 8, 1.6), 1.9, t -> t.inflict(self, Status.POISON, 4, 3));
                }));

        add("spiked_club", "가시 방망이", Rarity.UNCOMMON, 70, 1.35, Shape.CIRCLE, 3.3, 0)
                .tag(Tag.BLEED, Tag.VITALITY).stat(Stat.MAX_HP, 40).knockback(0.6)
                .effect("맞히면 출혈 1중첩(4초)", WeaponEffects.inflict(Status.BLEED, 4, 1))
                .skill(rmb("가시 강타", 10, "주변 3.8블록에 150% 피해, 출혈 2중첩(4초)", self -> {
                    Location o = self.location();
                    Fx.ring(o, 2, WOOD);
                    Fx.ring(o, 3.8, BLOOD_COLOR);
                    Fx.sound(o, Sound.ITEM_MACE_SMASH_GROUND, 1, 0.8);
                    hit(self, Combat.circle(self, o, 3.8), 1.5, t -> t.inflict(self, Status.BLEED, 4, 2));
                }));

        add("hell_poker", "지옥 불쏘시개", Rarity.UNCOMMON, 35, 0.7, Shape.ARC, 3.5, 80)
                .tag(Tag.BURN, Tag.SPEED).stat(Stat.BURN_STACKS, 4).convert(Status.BURN, 40)
                .combo(new Strike(Shape.ARC, 3.5, 80, 1, 1), new Strike(Shape.ARC, 3.5, 80, 0.5, 2),
                        new Strike(Shape.ARC, 3.5, 80, 1, 1), new Strike(Shape.LINE, 2.8, 1.4, 1.4, 1))
                .effect("평타 피해의 40%는 화염 피해\n평타가 4타 콤보로 이어진다\n(100%, 50% 두 번, 100%, 종베기 140%)\n맞히면 화상 1중첩(4초)", WeaponEffects.inflict(Status.BURN, 4, 1))
                .skill(rmb("불씨 발도", 4, "앞으로 3블록 돌진하며 앞 4블록을 넓게 횡베기 150% 피해, 화상 2중첩(4초)", self -> {
                    Fx.sound(self.location(), Sound.ITEM_TRIDENT_RETURN, 0.7, 1.8);
                    lunge(self, 3);
                    later(self, 4, () -> { // 거의 다 나아갔을 때 벤다
                        Location o = self.location();
                        for (double r = 3; r <= 4; r += 0.5) Fx.arc(o, r, 150, BURN_COLOR);
                        self.entity().swingMainHand();
                        Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1, 0.8);
                        Fx.sound(o, Sound.ENTITY_BLAZE_SHOOT, 0.7, 1.4);
                        hit(self, Combat.sector(self, 4, 150), 1.5, t -> t.inflict(self, Status.BURN, 4, 2));
                    });
                }));

        add("electric_eel", "전기뱀장어", Rarity.UNCOMMON, 42, 0.75, Shape.LINE, 3.8, 1.5)
                .tag(Tag.SHOCK)
                .effect("3번째 공격마다 피해 120%,\n감전(4초)", everyInflict(3, 1.2, Status.SHOCK, 4, 1))
                .skill(rmb("방전", 10, "주변 4.2블록에 170% 감전 피해, 감전(4초)", self -> {
                    Location o = self.location();
                    Fx.ring(o, 4.2, SHOCK_COLOR);
                    around(o, 3, 8, p -> Fx.beam(self.center(), p.add(0, 0.6, 0), SHOCK_COLOR));
                    Fx.sound(o, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.5, 1.7);
                    hit(self, Combat.circle(self, o, 4.2), 1.7, Status.SHOCK, t -> t.inflict(self, Status.SHOCK, 4, 1));
                }));

        add("vine_sword", "덩굴검", Rarity.UNCOMMON, 42, 0.7, Shape.ARC, 3.6, 100)
                .tag(Tag.SKILL, Tag.POISON).stat(Stat.HASTE, 8)
                .skill(rmb("덩굴 묶기", 10, "앞 7블록 직선에 200% 피해, 0.8초 기절, 중독 4중첩(4초)", self -> {
                    Location o = self.location();
                    Fx.line(o, 7, LEAF);
                    Fx.sound(o, Sound.BLOCK_VINE_STEP, 1, 0.6);
                    hit(self, Combat.line(self, 7, 1.6), 2, t -> {
                        for (double y = 0; y <= 1.2; y += 0.6) Fx.ring(t.location().add(0, y, 0), 0.6, LEAF);
                        t.inflict(self, Status.STUN, 0.8, 1);
                        t.inflict(self, Status.POISON, 4, 4);
                    });
                }));
    }

    /** 반지름 안의 적에게 비처럼 빗줄기를 떨어뜨린다. 한 번에 모두 맞는다. */
    private static void rain(Fighter self, double radius, int times, double mult, Consumer<Combatant> after) {
        Fx.sound(self.location(), Sound.WEATHER_RAIN_ABOVE, 1, 1.2);
        repeat(self, 0, times, 4, i -> {
            Location o = self.location();
            Fx.ring(o, radius, VIOLET);
            for (int k = 0; k < 8; k++) {
                double a = Math.random() * Math.PI * 2, r = Math.sqrt(Math.random()) * radius;
                Location p = o.clone().add(Math.cos(a) * r, 0, Math.sin(a) * r);
                Fx.beam(p.clone().add(0.3, 2.6, 0), p.clone().add(0, 0.2, 0), VIOLET);
            }
            Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.7, 1.4 + i * 0.07);
            hit(self, Combat.circle(self, o, radius), mult, after == null ? t -> {} : after);
        });
    }

    // ---- 희귀 ----

    private static void rare() {
        add("marksman_bow", "명사수의 활", Rarity.RARE, 76, 0.95, Shape.LINE, 11, 1)
                .tag(Tag.CRIT, Tag.SKILL).stat(Stat.CRIT_CHANCE, 8).knockback(0.1)
                .effect("11블록까지 닿는 화살을 쏜다\n6블록 밖의 적에게 치명타 확률 +20%", bow(11, BLOOD_COLOR, 6, 20))
                .skill(rmb("관통 사격", 11, "0.4초 뒤 앞 14블록을 꿰뚫어 320% 피해", self -> {
                    Fx.sound(self.location(), Sound.ITEM_CROSSBOW_LOADING_MIDDLE, 1, 0.9);
                    later(self, 8, () -> {
                        arrow(self.location(), 14, GOLD_COLOR);
                        Fx.sound(self.location(), Sound.ITEM_TRIDENT_THROW, 0.8, 1.3);
                        hit(self, Combat.line(self, 14, 1.6), 3.2);
                    });
                }))
                .skill(new Skill("물러나 쏘기", 9, "뒤로 물러나며 앞 10블록에 210% 피해", self -> {
                    arrow(self.location(), 10, BLOOD_COLOR);
                    hit(self, Combat.line(self, 10, 1.4), 2.1);
                    dash(self, -4);
                }, Skill.Key.SHIFT_LMB));

        add("icicle_blade", "아이시클 블레이드", Rarity.RARE, 62, 0.85, Shape.ARC, 4, 120)
                .tag(Tag.CHILL, Tag.SKILL).stat(Stat.HASTE, 8)
                .effect("맞히면 냉기 1중첩(4초)", WeaponEffects.inflict(Status.CHILL, 4, 1))
                .skill(rmb("고드름 비", 12, "앞 5블록 자리 4블록에 고드름이 4번 떨어져 65%씩 피해, 냉기 1중첩", self -> {
                    Location c = ahead(self.location(), 5);
                    repeat(self, 4, 4, 5, i -> {
                        Fx.ring(c, 4, CHILL_COLOR);
                        around(c, 1 + (i % 2) * 1.8, 6, p -> {
                            Fx.beam(p.clone().add(0, 3, 0), p, CHILL_COLOR);
                            Fx.burst(p, Particle.SNOWFLAKE, 3, 0.2);
                        });
                        Fx.sound(c, Sound.BLOCK_GLASS_BREAK, 0.8, 1 + i * 0.1);
                        hit(self, Combat.circle(self, c, 4), 0.65, t -> t.inflict(self, Status.CHILL, 4, 1));
                    });
                }))
                .skill(new Skill("빙주 낙하", 11, "착지한 곳 4블록에 190% 피해, 냉기 3중첩(4초)", self -> plunge(self, 0.25, CHILL_COLOR, o -> {
                    Fx.ring(o, 2, STEEL);
                    Fx.ring(o, 4, CHILL_COLOR);
                    Fx.sound(o, Sound.BLOCK_GLASS_BREAK, 1, 0.6);
                    hit(self, Combat.circle(self, o, 4), 1.9, t -> t.inflict(self, Status.CHILL, 4, 3));
                }), Skill.Key.AIR_RMB));

        add("muramasa", "무라마사", Rarity.RARE, 42, 0.55, Shape.ARC, 3.9, 100)
                .tag(Tag.KATANA, Tag.LIFESTEAL, Tag.BLEED).stat(Stat.LIFESTEAL, 3).knockback(0.2)
                .effect("4번째 공격마다 피해 140%,\n출혈 2중첩(4초)", everyInflict(4, 1.4, Status.BLEED, 4, 2))
                .skill(rmb("피를 부르는 칼", 10, "5블록 돌진하며 스친 적에게 290% 피해, 출혈 2중첩(4초)", self -> {
                    Fx.sound(self.location(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1, 1.2);
                    dashThrough(self, 5, 2.2, BLOOD_COLOR, t -> hit(self, List.of(t), 2.9, x -> x.inflict(self, Status.BLEED, 4, 2)));
                }))
                .skill(new Skill("요도 난무", 11, "앞 4.3블록을 5번 베어 60%씩 피해", self -> repeat(self, 0, 5, 3, i -> {
                    slash(self.location(), 4.3, 110, i % 2 == 0 ? BLOOD_COLOR : INK, 1.2 + i * 0.1);
                    hit(self, Combat.sector(self, 4.3, 110), 0.6);
                }), Skill.Key.SHIFT_LMB));

        add("howoo_katana", "괵도 호우", Rarity.RARE, 48, 0.6, Shape.ARC, 4, 110)
                .tag(Tag.KATANA, Tag.SKILL).stat(Stat.HASTE, 12).knockback(0.2)
                .effect("스킬을 쓰면 다음 공격 3번의\n피해 +35%", () -> new Effect() {
                    private int left;

                    @Override public void onSkill(Fighter self) { left = 3; }

                    @Override public void onSwing(Fighter self, Swing s) {
                        if (left <= 0) return;
                        left--;
                        s.empowered = true;
                        s.mult *= 1.35;
                    }
                })
                .skill(rmb("호우", 11, "0.2초마다 주변 5.5블록에 칼비를 내려 6번, 50%씩 피해", self -> rain(self, 5.5, 6, 0.5, null)))
                .skill(new Skill("먹구름 베기", 11, "앞 9블록 직선에 260% 피해, 25%의 약화를 3초 남긴다", self -> {
                    Location o = self.location();
                    Fx.line(o, 9, VIOLET);
                    Fx.burst(ahead(o, 5).add(0, 1, 0), Particle.LARGE_SMOKE, 20, 1.2);
                    Fx.sound(o, Sound.ITEM_TRIDENT_THUNDER, 0.3, 1.6);
                    hit(self, Combat.line(self, 9, 1.8), 2.6, t -> t.inflict(self, Status.WEAK, 3, Status.MARK_PERCENT));
                }, Skill.Key.SHIFT_LMB));

        add("fairy_guitar", "요정 기타", Rarity.RARE, 64, 0.8, Shape.CIRCLE, 3.9, 0)
                .tag(Tag.SKILL, Tag.VITALITY).stat(Stat.HASTE, 10).stat(Stat.HP_REGEN, 2).knockback(0.2)
                .effect("4번째 공격을 맞힐 때마다\n최대 체력의 2% 회복", every(4, 1, self -> {
                    Fx.burst(self.center().add(0, 1, 0), Particle.NOTE, 4, 0.4);
                    self.heal(self.maxHp() * 0.02);
                }))
                .skill(rmb("요정의 선율", 13, "주변 5블록에 180% 피해, 최대 체력의 6% 회복, 5초 동안 공격 속도 +20%", self -> {
                    Location o = self.location();
                    around(o, 4, 10, p -> Fx.burst(p.add(0, 1, 0), Particle.NOTE, 1, 0.2));
                    Fx.ring(o, 5, LEAF);
                    for (int i = 0; i < 3; i++) {
                        float pitch = 1 + i * 0.26f;
                        later(self, i * 3 + 1, () -> Fx.sound(self.location(), Sound.BLOCK_NOTE_BLOCK_GUITAR, 1, pitch));
                    }
                    self.heal(self.maxHp() * 0.06);
                    self.buff("fairy_guitar", Stat.ATTACK_SPEED, 20, 5, 1);
                    hit(self, Combat.circle(self, o, 5), 1.8);
                }))
                .skill(new Skill("불협화음", 11, "앞 8블록에 240% 피해, 25%의 약화를 3초 남긴다", self -> {
                    Location o = self.location();
                    for (double r = 2; r <= 8; r += 2) Fx.arc(ahead(o, r - 1.5), 1.5, 110, LEAF);
                    Fx.sound(o, Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 1, 0.6);
                    Fx.sound(o, Sound.BLOCK_NOTE_BLOCK_GUITAR, 1, 0.55);
                    hit(self, Combat.line(self, 8, 2.6), 2.4, t -> t.inflict(self, Status.WEAK, 3, Status.MARK_PERCENT));
                }, Skill.Key.SHIFT_LMB));
    }

    // ---- 전설 ----

    private static void legendary() {
        add("dragonscale_blade", "토룡의 비늘검", Rarity.LEGENDARY, 114, 0.95, Shape.ARC, 4.1, 130)
                .tag(Tag.TANK, Tag.BURN).stat(Stat.DEFENSE, 6).knockback(0.4)
                .effect("평타 피해의 40%는 화염 피해\n공격이나 스킬에 맞으면\n다음 공격 피해 +50%(3초마다)", () -> new Effect() {
                    private boolean angry;

                    @Override public void onHurt(Fighter self, DamageInfo d) {
                        if (d.isDirect() && !angry && self.ready("dragonscale_blade", 3)) angry = true;
                    }

                    @Override public void onSwing(Fighter self, Swing s) {
                        if (!angry) return;
                        angry = false;
                        s.empowered = true;
                        s.mult *= 1.5;
                    }
                })
                .convert(Status.BURN, 40)
                .skill(rmb("용암 길로틴", 12, "앞으로 뛰어올라 내리꽂아 4블록에 170% 피해. 그 자리 4블록에 3초 동안 용암 장판, 0.5초마다 20% 화염 피해와 화상 1중첩(4초). 내리꽂고 0.5초 뒤부터 1초 안에 다시 우클릭하면 앞 5.5블록 직선을 내려찍어 260% 피해", WeaponsArt::magmaGuillotine));

        add("thorn_sword", "이빨검", Rarity.LEGENDARY, 84, 0.75, Shape.ARC, 4.2, 130)
                .tag(Tag.BLEED, Tag.SKILL).stat(Stat.HASTE, 12).knockback(0.15)
                .combo(new Strike(Shape.ARC, 4.2, 130, 1 / 3.0, 3, 2, true)).bite().blink()
                .effect("평타 한 번에 3번 때린다\n(한 번마다 1/3 피해)", () -> new Effect() {
                    @Override public void onSwing(Fighter self, Swing s) { if (self.spendPrimed()) bloodEdge(self); }
                })
                .skill(new Skill("벼려낸 칼날", 5, "칼이 붉게 번쩍인다. 다음 기본공격에 앞 7블록(반지름 3.5블록 원)을 붉은 참격이 8번 갈라 한 번마다 35% 피해", self -> {
                    self.prime();
                    Location o = self.location();
                    Fx.sound(o, Sound.ITEM_TRIDENT_RETURN, 0.9, 0.6);
                    Fx.sound(o, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.6, 1.6);
                }, Skill.Key.RMB, self -> !self.primed(self.weapon())));

        add("mjolnir", "묠니르", Rarity.LEGENDARY, 144, 1.35, Shape.CIRCLE, 4.7, 0)
                .tag(Tag.SHOCK, Tag.TANK).stat(Stat.DEFENSE, 8).knockback(0.6)
                .effect("3번째 공격마다 피해 130%, 감전(4초),\n번개가 떨어진다", () -> new WeaponEffects.EveryNth(3, 1.3, 1, Status.SHOCK, 4, 1) {
                    @Override void show(Combatant t) { bolt(t.location(), SHOCK_COLOR); }
                })
                .skill(rmb("망치 던지기", 12, "앞 11블록으로 던져 200%, 돌아오며 또 120% 피해", WeaponsArt::hammerThrow))
                .skill(new Skill("천둥 강림", 14, "착지한 곳 5.5블록에 220% 감전 피해, 1초 기절, 감전(4초)", self -> plunge(self, 0.25, SHOCK_COLOR, o -> {
                    bolt(o, SHOCK_COLOR);
                    Fx.ring(o, 3, STEEL);
                    Fx.ring(o, 5.5, SHOCK_COLOR);
                    Fx.sound(o, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.5, 1.2);
                    Fx.sound(o, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1, 0.8);
                    hit(self, Combat.circle(self, o, 5.5), 2.2, Status.SHOCK, t -> {
                        t.inflict(self, Status.STUN, 1, 1);
                        t.inflict(self, Status.SHOCK, 4, 1);
                    });
                }), Skill.Key.AIR_RMB));

        add("muk", "묵", Rarity.LEGENDARY, 64, 0.6, Shape.ARC, 4.7, 120)
                .tag(Tag.KATANA, Tag.CRIT, Tag.SKILL).stat(Stat.CRIT_DAMAGE, 25).knockback(0.2)
                .effect("맞히면 10%의 취약을 3초 남긴다", WeaponEffects.inflict(Status.VULNERABLE, 3, 10))
                .skill(rmb("일필", 11, "0.3초 뒤 앞 11블록에 한 획을 그어 380% 피해", self -> {
                    Fx.sound(self.location(), Sound.ITEM_TRIDENT_RETURN, 0.7, 1.2);
                    later(self, 6, () -> {
                        Location o = self.location(), side = o.clone();
                        side.setYaw(o.getYaw() + 90);
                        for (double off = -0.5; off <= 0.5; off += 0.5) {
                            Location l = ahead(side, off);
                            l.setYaw(o.getYaw());
                            Fx.line(l, 11, INK);
                        }
                        Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1, 0.6);
                        hit(self, Combat.line(self, 11, 2), 3.8, t -> Fx.burst(t.center(), Particle.SQUID_INK, 10, 0.3));
                    });
                }))
                .skill(new Skill("먹 번짐", 14, "발밑에서 먹이 6블록까지 번지며 3번, 95%씩 피해, 25%의 약화를 3초 남긴다", self -> {
                    Location o = self.location();
                    repeat(self, 0, 3, 7, i -> {
                        double r = 2 + i * 2;
                        for (double q = r; q > r - 1.5 && q > 0.5; q -= 0.5) Fx.ring(o, q, INK);
                        Fx.sound(o, Sound.ENTITY_SQUID_SQUIRT, 1, 0.7 + i * 0.1);
                        hit(self, Combat.circle(self, o, 6), 0.95, t -> t.inflict(self, Status.WEAK, 3, Status.MARK_PERCENT));
                    });
                }, Skill.Key.SHIFT_LMB));

        add("scarlet", "스칼렛", Rarity.LEGENDARY, 70, 0.65, Shape.ARC, 4.7, 120)
                .tag(Tag.CRIT, Tag.LIFESTEAL).stat(Stat.CRIT_CHANCE, 10).stat(Stat.LIFESTEAL, 4)
                .effect("치명타로 맞히면 4초 동안\n공격 속도 +5%(최대 5중첩)", () -> new Effect() {
                    @Override public void onHit(Fighter self, DamageInfo d) { if (d.crit) self.buff("scarlet", Stat.ATTACK_SPEED, 5, 4, 5); }
                })
                .skill(rmb("진홍 섬광", 11, "6블록 돌진하며 스친 적에게 330% 피해", self -> {
                    Fx.sound(self.location(), Sound.ITEM_TRIDENT_RIPTIDE_1, 0.7, 1.7);
                    dashThrough(self, 6, 2.3, BLOOD_COLOR, t -> {
                        Fx.burst(t.center(), Particle.CRIT, 10, 0.3);
                        hit(self, List.of(t), 3.3);
                    });
                }))
                .skill(new Skill("진홍 낙화", 12, "떨어지며 앞 5.5블록을 크게 베어 270% 피해, 반드시 치명타", self -> plunge(self, 0.35, BLOOD_COLOR, o -> {
                    for (double r = 4.5; r <= 5.5; r += 0.5) Fx.arc(o, r, 150, r > 5 ? GOLD_COLOR : BLOOD_COLOR);
                    Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1, 0.8);
                    critHit(self, Combat.sector(self, 5.5, 150), 2.7);
                }), Skill.Key.AIR_RMB));

        add("swift_sword", "쾌검", Rarity.LEGENDARY, 36, 0.35, Shape.ARC, 4.5, 100)
                .tag(Tag.SPEED).stat(Stat.MOVE_SPEED, 10).stat(Stat.ATTACK_SPEED, 8).knockback(0.1)
                .effect("8번째 공격을 맞힐 때마다\n앞 8블록에 검기(기본 피해의 150%)", every(8, 1, self -> {
                    Location o = self.location();
                    for (double r = 1.5; r <= 8; r += 1.3) Fx.arc(ahead(o, r - 1), 1.3, 80, GOLD_COLOR);
                    Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1, 1.7);
                    for (Combatant t : Combat.line(self, 8, 2)) Combat.effect(self, t, self.baseDamage() * 1.5);
                }))
                .skill(rmb("쾌속 연참", 12, "앞 4.8블록을 10번 베어 55%씩 피해", self -> repeat(self, 0, 10, 2, i -> {
                    Location o = self.location();
                    Fx.arc(o, 3.6 + (i % 3) * 0.6, 100, i % 2 == 0 ? GOLD_COLOR : STEEL);
                    Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.6, 1.4 + i * 0.05);
                    hit(self, Combat.sector(self, 4.8, 110), 0.55);
                })))
                .skill(new Skill("순보", 8, "앞으로 6블록 순간이동하며 지나간 적에게 300% 피해", WeaponsArt::blink, Skill.Key.SHIFT_LMB));
    }

    /** 던진 망치가 끝까지 갔다가 돌아온다. 갈 때와 올 때 적마다 한 번씩 맞는다. */
    private static void hammerThrow(Fighter self) {
        Location o = self.location();
        Fx.sound(o, Sound.ITEM_TRIDENT_THROW, 1, 0.7);
        Set<Combatant> out = new HashSet<>(), back = new HashSet<>();
        repeat(self, 0, 14, 1, i -> {
            boolean going = i < 7;
            Location at = ahead(o, going ? 1.5 + i * 1.6 : 11.1 - (i - 7) * 1.6);
            Fx.ring(at.clone().add(0, 0.8, 0), 0.7, going ? STEEL : SHOCK_COLOR);
            Fx.burst(at.clone().add(0, 1, 0), Particle.ELECTRIC_SPARK, 4, 0.3);
            if (i == 7) Fx.sound(at, Sound.ITEM_TRIDENT_RETURN, 1, 0.8);
            Set<Combatant> seen = going ? out : back;
            List<Combatant> in = Combat.circle(self, at, 1.5);
            in.removeIf(t -> !seen.add(t));
            hit(self, in, going ? 2 : 1.2, t -> t.inflict(self, Status.SHOCK, 4, 1));
        });
    }

    private static void blink(Fighter self) {
        Location from = self.location(), before = self.center(), to = reachable(self, Combat.flat(from), 6);
        double length = to.distance(from);
        List<Combatant> in = length < 0.5 ? Combat.sector(self, 3, 90) : Combat.line(self, length + 1, 2);
        Combat.teleport(self.entity(), to);
        Fx.beam(before, self.center(), GOLD_COLOR);
        Fx.sound(to, Sound.ENTITY_PLAYER_TELEPORT, 0.7, 1.8);
        in.removeIf(t -> !alive(t));
        hit(self, in, 3, t -> Fx.burst(t.center(), Particle.SWEEP_ATTACK, 1, 0));
    }

    /** 벼려낸 칼날의 붉은 참격. 자리와 방향은 휘두른 순간 정해진다. 참격의 길이는 맞는 원의 지름과 같다. */
    private static void bloodEdge(Fighter self) {
        Location c = ahead(self.location(), EDGE_RADIUS);
        int side = self.attackCount % 2 == 0 ? 1 : -1;
        repeat(self, 1, EDGE_ROLL.length, 2, i -> Trace.with("thorn_sword:벼려낸 칼날", () -> {
            Gash.cut(c.clone().add(0, 1.1, 0), EDGE_RADIUS * 2, side * EDGE_ROLL[i], side * EDGE_TURN[i], EDGE_WIDE[i]);
            Fx.sound(c, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.9, 1.3 + 0.08 * i);
            if (i % 2 == 0) Fx.sound(c, Sound.ITEM_TRIDENT_HIT, 0.6, 1.5);
            hit(self, Combat.circle(self, c, EDGE_RADIUS), 0.35);
        }));
    }

    private static final double EDGE_RADIUS = 3.5;
    /** 참격마다 기운 각도와, 앞뒤로 비튼 각도. 바로 앞의 것과 늘 크게 엇갈린다. */
    private static final int[] EDGE_ROLL = {25, -4, 82, 12, -28, 98, -52, 50}, EDGE_TURN = {20, -45, 0, 50, -25, 0, 30, -15};
    private static final double[] EDGE_WIDE = {1, 0.7, 1.15, 0.8, 1, 0.6, 1.1, 0.8};

    /**
     * 용암 길로틴. 짧게 웅크렸다가 뛰어올라 칼을 내리꽂는다. 0.5초 굳은 뒤에는 어떤 행동으로든 끊을 수 있고, 그때부터 1초 안에 한 번 더 누르면 후려친다.
     * 내리꽂은 자리에는 용암 장판이 남는다. 틱 수는 motions/dragonscale_blade.json(tools/gen_motion.py)과 맞춘다.
     */
    private static void magmaGuillotine(Fighter self) {
        Fighter.Act leap = self.actFixed("leap", 40, 40); // 땅에 닿으면 착지 동작이 이어받는다
        Location from = self.location();
        // 내리꽂을 자리는 누른 순간 정해진다. 앞의 적을 지나치거나 벽을 뚫지 않는다
        double near = Combat.line(self, 7, 3).stream().mapToDouble(c -> c.location().distance(from)).min().orElse(7);
        double go = Math.clamp(near - 1.6, 0.4, 4.5);
        RayTraceResult wall = from.getWorld().rayTraceBlocks(from.clone().add(0, 0.6, 0), Combat.flat(from), go + 0.5, FluidCollisionMode.NEVER, true);
        if (wall != null) go = Math.max(0, wall.getHitPosition().distance(from.clone().add(0, 0.6, 0).toVector()) - 0.5);
        Location land = ahead(from, go);
        double push = go / 4.9; // 뛰어 있는 동안 처음 속도의 약 4.9배만큼 간다
        Danger.circle(self, ahead(land, 1.5), LEAP_HIT, () -> self.act() == leap);
        Fx.sound(from, Sound.ENTITY_BLAZE_AMBIENT, 0.8, 0.6);
        Fx.sound(from, Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1, 0.6);
        loop(self, 1, 1, i -> {
            if (self.act() != leap) return false; // 기절하면 끊긴다
            int t = i + 1;
            Location at = self.location();
            if (t < 13) Fx.burst(at.clone().add(0, 0.5, 0), Particle.FLAME, 2, 0.35);
            if (t == 5) {
                self.entity().setVelocity(Combat.flat(land).multiply(push).setY(0.62));
                Fx.sound(at, Sound.ENTITY_RAVAGER_ATTACK, 0.8, 0.7);
                Fx.burst(at, Particle.LAVA, 4, 0.3);
            }
            if (t == 13) { // 떨어지는 두세 틱 동안 정한 자리로 들어간다
                Vector v = land.toVector().subtract(at.toVector()).setY(0).multiply(0.36);
                if (v.length() > 0.9) v.normalize().multiply(0.9);
                self.entity().setVelocity(v.setY(-1.1));
            }
            if (t < 14 || !self.entity().isOnGround() && t < 32) return true;
            Location o = land.clone();
            o.setY(at.getY());
            guillotineLand(self, o);
            return false;
        });
    }

    /** 누르고 나서 내리꽂을 때까지의 틱. 땅이 평평할 때의 값이다. */
    private static final int LEAP_HIT = 16;

    private static void guillotineLand(Fighter self, Location o) {
        Location c = ahead(o, 1.5);
        self.recover("land", 10, 20);
        self.allowRecast(new Skill("용암 길로틴 후려치기", 12, "", WeaponsArt::guillotineSmash), 10, 20);
        hit(self, Combat.circle(self, c, 4), 1.7, t -> t.knockback(c, 0.3));
        Lava.pool(c, 4, 60);
        Lava.spout(ahead(o, 3), 1.6, 0);
        for (int k = 0; k < 7; k++) { // 눈앞을 가리지 않게 앞쪽과 옆에서만 솟는다
            Location dir = o.clone();
            dir.setYaw(o.getYaw() - 105 + 35 * k);
            Lava.spout(ahead(dir, 2.6 + k % 2 * 0.9), 0.75 + k % 3 * 0.2, 1 + k % 3);
        }
        Fx.burst(c, Particle.LAVA, 14, 1.2);
        Fx.sound(c, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1, 0.7);
        Fx.sound(c, Sound.ITEM_FIRECHARGE_USE, 1, 0.6);
        Fx.sound(c, Sound.BLOCK_LAVA_POP, 1, 0.6);
        repeat(self, 10, 6, 10, i -> {
            if (i % 2 == 0) Fx.sound(c, Sound.BLOCK_LAVA_AMBIENT, 0.8, 0.9);
            hit(self, Combat.circle(self, c, 4), 0.2, Status.BURN, t -> t.inflict(self, Status.BURN, 4, 1));
        });
    }

    /** 두 팔을 곧게 들었다가 앞으로 내려찍는다. 자리와 방향은 누른 순간 정해진다. */
    private static void guillotineSmash(Fighter self) {
        Fighter.Act smash = self.actFixed("smash", 16, 22);
        Location o = self.location();
        RayTraceResult ground = o.getWorld().rayTraceBlocks(o.clone().add(0, 0.1, 0), new Vector(0, -1, 0), 4, FluidCollisionMode.NEVER, true);
        if (ground != null) o.setY(ground.getHitPosition().getY()); // 떠 있을 때 눌렀으면 바로 아래 땅에 선다
        self.entity().setVelocity(new Vector(0, self.entity().isOnGround() ? 0 : -0.6, 0)); // 움직이던 힘을 없앤다
        Danger.box(self, o, 9, () -> self.act() == smash);
        loop(self, 1, 1, i -> {
            if (self.act() != smash) return false;
            if (i == 5) Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1, 0.5);
            if (i < 8) return true;
            hit(self, Combat.line(self, o, 5.5, 2.5), 2.6, t -> t.knockback(o, 0.7));
            Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1, 0.5);
            Fx.sound(o, Sound.ITEM_MACE_SMASH_GROUND, 1, 0.8);
            return false;
        });
    }
}
