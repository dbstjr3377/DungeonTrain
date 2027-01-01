package io.github.dbstjr3377.dungeontrain.items;

import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.ahead;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.alive;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.around;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.bolt;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.closest;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.critHit;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.dash;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.dashThrough;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.hit;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.later;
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
import io.github.dbstjr3377.dungeontrain.core.WeaponDef;
import io.github.dbstjr3377.dungeontrain.core.WeaponDef.Shape;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.util.Vector;

/** 아트 세션이 먼저 만든 모델에 맞춰 능력을 붙인 무기 29개. 수치와 능력은 전부 임시값이고, 등급별 기준은 Weapons와 같다. */
public final class WeaponsArt {
    private static final Color VIOLET = Color.fromRGB(0x8F7BFF);
    private static final Color INK = Color.fromRGB(0x17161C);
    private static final Color PLASMA = Color.fromRGB(0x7FF2F0);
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

        add("beginner_bow", "초보자의 활", Rarity.COMMON, 30, 0.9, Shape.LINE, 9, 1)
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

        add("heavy_blade", "대검", Rarity.UNCOMMON, 90, 1.5, Shape.ARC, 3.7, 120)
                .tag(Tag.VITALITY).stat(Stat.MAX_HP, 55).knockback(0.7)
                .skill(rmb("내려베기", 10, "0.4초 뒤 앞 5.5블록 직선을 내려쳐 230% 피해", self -> {
                    Fx.sound(self.location(), Sound.ITEM_TRIDENT_RETURN, 0.8, 0.6);
                    later(self, 8, () -> {
                        Location o = self.location();
                        Fx.line(o, 5.5, STEEL);
                        Fx.burst(ahead(o, 4).add(0, 0.3, 0), Particle.CLOUD, 15, 0.7);
                        Fx.sound(o, Sound.ITEM_MACE_SMASH_GROUND, 1, 0.8);
                        hit(self, Combat.line(self, 5.5, 2), 2.3, t -> t.knockback(o, 0.7));
                    });
                }));

        add("ninja_blade", "닌자 칼", Rarity.UNCOMMON, 24, 0.42, Shape.ARC, 3.3, 80)
                .tag(Tag.SPEED, Tag.CRIT).stat(Stat.CRIT_CHANCE, 7).stat(Stat.MOVE_SPEED, 4).knockback(0.1)
                .skill(rmb("그림자 이동", 9, "7블록 안 가까운 적의 뒤로 순간이동해 260% 피해, 반드시 치명타. 적이 없으면 앞으로 5블록", WeaponsArt::shadowStep));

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

        add("spiked_club", "가시 방망이", Rarity.UNCOMMON, 74, 1.35, Shape.CIRCLE, 3.3, 0)
                .tag(Tag.BLEED, Tag.VITALITY).stat(Stat.MAX_HP, 40).knockback(0.6)
                .effect("맞히면 출혈 1중첩(4초)", WeaponEffects.inflict(Status.BLEED, 4, 1))
                .skill(rmb("가시 강타", 10, "주변 3.8블록에 150% 피해, 출혈 2중첩(4초)", self -> {
                    Location o = self.location();
                    Fx.ring(o, 2, WOOD);
                    Fx.ring(o, 3.8, BLOOD_COLOR);
                    Fx.sound(o, Sound.ITEM_MACE_SMASH_GROUND, 1, 0.8);
                    hit(self, Combat.circle(self, o, 3.8), 1.5, t -> t.inflict(self, Status.BLEED, 4, 2));
                }));

        add("hell_poker", "불쏘시개", Rarity.UNCOMMON, 35, 0.7, Shape.ARC, 3.5, 80)
                .tag(Tag.BURN, Tag.SPEED)
                .effect("맞히면 화상 1중첩(4초)", WeaponEffects.inflict(Status.BURN, 4, 1))
                .skill(rmb("불씨 흩뿌리기", 9, "앞 5블록 부채꼴에 180% 피해, 화상 2중첩(4초)", self -> {
                    Location o = self.location();
                    for (double r = 2; r <= 5; r += 1.5) Fx.arc(o, r, 70, BURN_COLOR);
                    Fx.burst(ahead(o, 3).add(0, 0.8, 0), Particle.FLAME, 25, 0.9);
                    Fx.sound(o, Sound.ENTITY_BLAZE_SHOOT, 0.8, 1.2);
                    hit(self, Combat.sector(self, 5, 70), 1.8, t -> t.inflict(self, Status.BURN, 4, 2));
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

        add("vine_sword", "덩굴검", Rarity.UNCOMMON, 38, 0.7, Shape.ARC, 3.6, 100)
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

        add("howoo_blade", "괵도 호우(첫 시안)", Rarity.UNCOMMON, 33, 0.6, Shape.ARC, 3.5, 100)
                .tag(Tag.KATANA, Tag.SKILL).stat(Stat.HASTE, 8).knockback(0.2)
                .skill(rmb("소나기", 9, "0.2초마다 주변 4.5블록의 적을 내리쳐 4번, 65%씩 피해", self -> rain(self, 4.5, 4, 0.65, null)));
    }

    /** 가까운 적의 등 뒤로. 벽 너머로는 가지 않는다. */
    private static void shadowStep(Fighter self) {
        Location from = self.location();
        Fx.burst(self.center(), Particle.LARGE_SMOKE, 15, 0.3);
        List<Combatant> near = closest(self, from, 7, 1);
        Combatant t = near.isEmpty() ? null : near.getFirst();
        Vector v = t == null ? Combat.flat(from) : t.location().toVector().subtract(from.toVector()).setY(0);
        if (v.lengthSquared() < 0.01) v = Combat.flat(from);
        Location to = reachable(self, v, t == null ? 5 : v.length() + 1.3);
        if (t != null) to.setDirection(t.location().toVector().subtract(to.toVector()).setY(0));
        Combat.teleport(self.entity(), to);
        Fx.sound(to, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6, 1.6);
        Fx.sound(to, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1, 1.3);
        if (t != null && self.distance(t) <= 3.5) critHit(self, List.of(t), 2.6);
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
        add("marksman_bow", "명사수의 활", Rarity.RARE, 56, 0.95, Shape.LINE, 11, 1)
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

        add("dragonscale_blade", "비늘검", Rarity.RARE, 74, 0.95, Shape.ARC, 4.1, 130)
                .tag(Tag.TANK, Tag.BURN).stat(Stat.DEFENSE, 6).knockback(0.4)
                .effect("공격이나 스킬에 맞으면\n다음 공격 피해 +50%(3초마다)", () -> new Effect() {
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
                .skill(rmb("비늘 폭풍", 12, "4초 동안 방어력 +12, 주변 4.5블록을 3번 긁어 80%씩 피해", self -> {
                    self.buff("dragonscale_blade", Stat.DEFENSE, 12, 4, 1);
                    Fx.sound(self.location(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1, 0.8);
                    repeat(self, 0, 3, 5, i -> {
                        slash(self.location(), 4.5, 360, i % 2 == 0 ? INK : BURN_COLOR, 0.8);
                        hit(self, Combat.circle(self, self.location(), 4.5), 0.8);
                    });
                }))
                .skill(new Skill("용꼬리 치기", 11, "앞 5.5블록을 넓게 휩쓸어 220% 피해, 화상 2중첩(4초), 밀어낸다", self -> {
                    Location o = self.location();
                    for (double r = 4.5; r <= 5.5; r += 0.5) Fx.arc(o, r, 160, BURN_COLOR);
                    Fx.sound(o, Sound.ENTITY_ENDER_DRAGON_FLAP, 0.8, 0.9);
                    hit(self, Combat.sector(self, 5.5, 160), 2.2, t -> {
                        t.knockback(o, 1);
                        t.inflict(self, Status.BURN, 4, 2);
                    });
                }, Skill.Key.SHIFT_LMB));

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

        add("howoo_katana", "괵도 호우", Rarity.RARE, 45, 0.6, Shape.ARC, 4, 110)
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

        add("tooth_sword", "이빨검", Rarity.RARE, 47, 0.65, Shape.ARC, 4, 110)
                .tag(Tag.BLEED, Tag.EXECUTE)
                .effect("맞히면 출혈 1중첩(4초)\n체력 40% 이하인 적에게 피해 +25%", () -> new Effect() {
                    @Override public void onDealing(Fighter self, DamageInfo d) { if (d.isDirect() && d.target.hpRatio() <= 0.4) d.multiply(1.25); }

                    @Override public void onHit(Fighter self, DamageInfo d) { d.target.inflict(self, Status.BLEED, 4, 1); }
                })
                .skill(rmb("물어뜯기", 10, "앞 4.2블록에 260% 피해, 맞히면 최대 체력의 4% 회복", self -> {
                    Location o = self.location();
                    Fx.arc(o, 4.2, 90, STEEL);
                    Fx.arc(o, 3.4, 90, BLOOD_COLOR);
                    Fx.sound(o, Sound.ENTITY_EVOKER_FANGS_ATTACK, 1, 0.8);
                    List<Combatant> in = Combat.sector(self, 4.2, 90);
                    hit(self, in, 2.6);
                    if (!in.isEmpty()) self.heal(self.maxHp() * 0.04);
                }))
                .skill(new Skill("포식", 11, "착지한 곳 4블록에 180% 피해, 출혈 2중첩(4초)", self -> plunge(self, 0.35, BLOOD_COLOR, o -> {
                    Fx.ring(o, 4, BLOOD_COLOR);
                    around(o, 2.5, 8, p -> Fx.beam(p, p.clone().add(0, 1, 0), STEEL));
                    Fx.sound(o, Sound.ENTITY_EVOKER_FANGS_ATTACK, 1, 0.6);
                    hit(self, Combat.circle(self, o, 4), 1.8, t -> t.inflict(self, Status.BLEED, 4, 2));
                }), Skill.Key.AIR_RMB));

        add("thorn_sword", "가시검", Rarity.RARE, 78, 1.0, Shape.ARC, 4.2, 130)
                .tag(Tag.TANK, Tag.BLEED).stat(Stat.DEFENSE, 5).knockback(0.4)
                .effect("공격이나 스킬에 맞으면 때린 적에게\n기본 피해의 30%(0.5초마다)", () -> new Effect() {
                    @Override public void onHurt(Fighter self, DamageInfo d) {
                        if (d.source != null && d.isDirect() && self.ready("thorn_sword", 0.45)) Combat.effect(self, d.source, self.baseDamage() * 0.3);
                    }
                })
                .skill(rmb("가시밭", 12, "발밑 4블록에 3초 동안 가시밭, 0.5초마다 45% 피해", self -> {
                    Location o = self.location();
                    Fx.sound(o, Sound.BLOCK_SWEET_BERRY_BUSH_PLACE, 1, 0.6);
                    repeat(self, 0, 6, 10, i -> {
                        Fx.ring(o, 4, INK);
                        around(o, 1.2 + (i % 2) * 1.6, 8, p -> Fx.beam(p, p.clone().add(0, 0.8, 0), INK));
                        hit(self, Combat.circle(self, o, 4), 0.45);
                    });
                }))
                .skill(new Skill("가시 낙하", 11, "착지한 곳 4블록에 180% 피해, 출혈 2중첩(4초)", self -> plunge(self, 0.25, INK, o -> {
                    Fx.ring(o, 4, INK);
                    around(o, 3, 10, p -> Fx.beam(p, p.clone().add(0, 1.2, 0), BLOOD_COLOR));
                    Fx.sound(o, Sound.ITEM_MACE_SMASH_GROUND, 0.9, 0.8);
                    hit(self, Combat.circle(self, o, 4), 1.8, t -> t.inflict(self, Status.BLEED, 4, 2));
                }), Skill.Key.AIR_RMB));

        add("fairy_guitar", "요정 기타", Rarity.RARE, 56, 0.8, Shape.CIRCLE, 3.9, 0)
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

        add("plasma_katana", "플라즈마 카타나", Rarity.LEGENDARY, 51, 0.5, Shape.ARC, 4.6, 110)
                .tag(Tag.KATANA, Tag.SHOCK, Tag.SKILL).element(Status.SHOCK).stat(Stat.HASTE, 12).knockback(0.2)
                .effect("4번째 공격을 맞힐 때마다 앞 9블록 직선에\n기본 피해의 70% 감전 피해", every(4, 1, self -> {
                    Fx.line(self.location(), 9, PLASMA);
                    Fx.sound(self.location(), Sound.BLOCK_BEACON_POWER_SELECT, 0.5, 2);
                    for (Combatant t : Combat.line(self, 9, 1.4)) Combat.effect(self, t, self.baseDamage() * 0.7, Status.SHOCK);
                }))
                .skill(rmb("플라즈마 절단", 12, "앞 10블록 직선을 베어 330% 피해, 남은 빛이 2초 동안 35%씩 4번", self -> {
                    Location o = self.location();
                    Fx.line(o, 10, STEEL);
                    Fx.sound(o, Sound.ENTITY_WARDEN_SONIC_BOOM, 0.4, 2);
                    List<Combatant> first = Combat.line(self, 10, 1.8);
                    hit(self, first, 3.3);
                    repeat(self, 10, 4, 10, i -> {
                        Set<Combatant> in = new HashSet<>();
                        Fx.line(o, 10, PLASMA);
                        for (double r = 1; r <= 10; r += 1.5) in.addAll(Combat.circle(self, ahead(o, r), 0.9));
                        hit(self, in, 0.35);
                    });
                }))
                .skill(new Skill("과부하", 14, "주변 5블록에 220% 피해, 4초 동안 공격 속도 +30%", self -> {
                    Location o = self.location();
                    Fx.ring(o, 5, PLASMA);
                    around(o, 3.5, 10, p -> Fx.beam(self.center(), p.add(0, 1, 0), PLASMA));
                    Fx.sound(o, Sound.BLOCK_BEACON_ACTIVATE, 1, 1.8);
                    self.buff("plasma_katana", Stat.ATTACK_SPEED, 30, 4, 1);
                    hit(self, Combat.circle(self, o, 5), 2.2, t -> t.inflict(self, Status.SHOCK, 4, 1));
                }, Skill.Key.SHIFT_LMB));

        add("muk", "묵", Rarity.LEGENDARY, 60, 0.6, Shape.ARC, 4.7, 120)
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

        add("swift_sword", "쾌검", Rarity.LEGENDARY, 34, 0.35, Shape.ARC, 4.5, 100)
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
}
