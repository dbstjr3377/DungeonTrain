package io.github.dbstjr3377.dungeontrain.items;

import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.ahead;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.around;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.bolt;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.closest;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.critHit;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.dash;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.dashThrough;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.hit;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.later;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.loop;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.lunge;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.plunge;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.pull;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.reachable;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.repeat;

import io.github.dbstjr3377.dungeontrain.engine.Danger;
import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.Fx;
import io.github.dbstjr3377.dungeontrain.core.Rarity;
import io.github.dbstjr3377.dungeontrain.core.Registry;
import io.github.dbstjr3377.dungeontrain.core.Skill;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.Status;
import io.github.dbstjr3377.dungeontrain.core.Tag;
import io.github.dbstjr3377.dungeontrain.core.WeaponDef;
import io.github.dbstjr3377.dungeontrain.core.WeaponDef.Shape;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.data.BlockData;
import org.bukkit.util.Vector;

/**
 * 무기 21개(나머지는 WeaponsArt). 수치는 전부 임시값이다.
 * 기본 스킬은 우클릭이고, 희귀와 전설은 점프 중 우클릭이나 쉬프트+좌클릭 스킬이 하나 더 있다.
 * F는 보조무기의 기본 스킬이 나가는 키다. 두 번째 스킬은 무기를 들고 있을 때만 쓴다.
 */
public final class Weapons {
    static final Color STEEL = Color.fromRGB(0xE6E6E6);
    static final Color WOOD = Color.fromRGB(0xB08A5A);
    static final Color BURN_COLOR = Color.fromRGB(0xFF7A26);
    static final Color CHILL_COLOR = Color.fromRGB(0x9CE4FF);
    static final Color POISON_COLOR = Color.fromRGB(0x7ED23C);
    static final Color SHOCK_COLOR = Color.fromRGB(0xFFE45C);
    static final Color BLOOD_COLOR = Color.fromRGB(0xB0122A);
    static final Color GOLD_COLOR = Color.fromRGB(0xF2C84B);
    static final Color EYE_COLOR = Color.fromRGB(0xC04BE0);
    static final Color MOON_COLOR = Color.fromRGB(0xD9C6FF);

    private Weapons() {}

    public static void register() {
        common();
        uncommon();
        rare();
        legendary();
    }

    // ---- 일반: 사거리 3, 초당 약 45 ----

    private static void common() {
        Registry.add(new WeaponDef("old_sword", "낡은 검", Rarity.COMMON, 31, 0.7, Shape.ARC, 3, 110)
                .tag(Tag.TANK).stat(Stat.DEFENSE, 3)
                .skill(new Skill("강하게 베기", 6, "앞 3.5블록을 크게 베어 220% 피해", self -> {
                    Location o = self.location();
                    Fx.arc(o, 3.5, 130, STEEL);
                    Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1, 0.8);
                    hit(self, Combat.sector(self, 3.5, 130), 2.2, t -> t.knockback(o, 0.7));
                })));

        Registry.add(new WeaponDef("practice_katana", "수련용 카타나", Rarity.COMMON, 26, 0.6, Shape.ARC, 3, 90)
                .tag(Tag.KATANA, Tag.CRIT).stat(Stat.CRIT_CHANCE, 4).knockback(0.2)
                .skill(new Skill("발도", 7, "4블록 돌진하며 스친 적에게 220% 피해", self -> {
                    Fx.sound(self.location(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1, 1.4);
                    dashThrough(self, 4, 2, STEEL, t -> hit(self, List.of(t), 2.2));
                })));

        Registry.add(new WeaponDef("rusty_dagger", "녹슨 단검", Rarity.COMMON, 16, 0.4, Shape.ARC, 3, 70)
                .tag(Tag.POISON, Tag.SPEED).knockback(0.1)
                .effect("맞히면 중독 1중첩(3초)", WeaponEffects.inflict(Status.POISON, 3, 1))
                .skill(new Skill("찌르고 빠지기", 5, "앞 3.5블록을 찔러 320% 피해, 뒤로 물러남", self -> {
                    Location o = self.location();
                    Fx.line(o, 3.5, POISON_COLOR);
                    Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1, 1.5);
                    hit(self, Combat.line(self, 3.5, 1.4), 3.2);
                    dash(self, -3);
                })));

        Registry.add(new WeaponDef("wooden_maul", "나무 망치", Rarity.COMMON, 54, 1.25, Shape.CIRCLE, 3, 0)
                .tag(Tag.VITALITY).stat(Stat.MAX_HP, 40).knockback(0.6)
                .skill(new Skill("내려찍기", 9, "주변 3.5블록에 150% 피해, 1초 기절", self -> {
                    Location o = self.location();
                    Fx.ring(o, 1.8, WOOD);
                    Fx.ring(o, 3.5, WOOD);
                    Fx.sound(o, Sound.ITEM_MACE_SMASH_GROUND, 1, 0.9);
                    hit(self, Combat.circle(self, o, 3.5), 1.5, t -> t.inflict(self, Status.STUN, 1, 1));
                })));

        Registry.add(new WeaponDef("iron_pike", "쇠 창", Rarity.COMMON, 35, 0.75, Shape.LINE, 3, 1.3)
                .tag(Tag.SKILL).stat(Stat.HASTE, 8)
                .skill(new Skill("창 내지르기", 6, "앞 6블록 직선에 200% 피해", self -> {
                    Location o = self.location();
                    Fx.line(o, 6, STEEL);
                    Fx.sound(o, Sound.ITEM_TRIDENT_THROW, 1, 1.1);
                    hit(self, Combat.line(self, 6, 1.4), 2, t -> t.knockback(o, 0.6));
                })));
    }

    // ---- 고급: 사거리 3.3~3.8(채찍은 6), 초당 약 60 ----

    private static void uncommon() {
        Registry.add(new WeaponDef("whip", "채찍", Rarity.UNCOMMON, 46, 0.85, Shape.LINE, 6, 1.4)
                .tag(Tag.CRIT).knockback(0.15)
                .effect("3.5블록 밖의 적을 맞히면\n치명타 확률 +25%", WeaponEffects.Whip::new)
                .skill(new Skill("휘감아 당기기", 8, "앞 7블록 적을 끌어와 200% 피해, 25%의 약화를 3초 남긴다", self -> {
                    Location o = self.location();
                    Fx.line(o, 7, WOOD);
                    Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1, 0.7);
                    hit(self, Combat.line(self, 7, 1.6), 2, t -> {
                        pull(self, t);
                        t.inflict(self, Status.WEAK, 3, Status.MARK_PERCENT);
                    });
                })));

        Registry.add(new WeaponDef("ashen_spear", "잿빛 창", Rarity.UNCOMMON, 36, 0.75, Shape.LINE, 3.8, 1.4)
                .tag(Tag.BURN)
                .effect("맞히면 화상 1중첩(4초)", WeaponEffects.inflict(Status.BURN, 4, 1))
                .skill(new Skill("잿불 창격", 9, "앞 6블록에 180% 피해, 남은 불길이 2초간 30%씩 4번", Weapons::ashenThrust)));

        Registry.add(new WeaponDef("frost_katana", "서리 카타나", Rarity.UNCOMMON, 34, 0.6, Shape.ARC, 3.4, 100)
                .tag(Tag.KATANA, Tag.CHILL).knockback(0.2)
                .effect("맞히면 냉기 1중첩(4초)", WeaponEffects.inflict(Status.CHILL, 4, 1))
                .skill(new Skill("서리 발도", 8, "4.5블록 돌진하며 스친 적에게 280% 피해, 냉기 4중첩", self -> {
                    Fx.sound(self.location(), Sound.BLOCK_GLASS_BREAK, 0.8, 1.5);
                    dashThrough(self, 4.5, 2.2, CHILL_COLOR, t -> {
                        Fx.burst(t.center(), Particle.SNOWFLAKE, 12, 0.3);
                        hit(self, List.of(t), 2.8, x -> x.inflict(self, Status.CHILL, 4, 4));
                    });
                })));

        Registry.add(new WeaponDef("viper_dagger", "독니 단검", Rarity.UNCOMMON, 20, 0.4, Shape.ARC, 3.3, 70)
                .tag(Tag.POISON, Tag.SPEED).stat(Stat.MOVE_SPEED, 5).knockback(0.1)
                .effect("맞히면 중독 2중첩(4초)", WeaponEffects.inflict(Status.POISON, 4, 2))
                .skill(new Skill("독안개", 10, "발밑 3.5블록에 3초간 독안개, 0.5초마다 60% 피해", self -> {
                    Location o = self.location();
                    Fx.sound(o, Sound.ENTITY_SPIDER_HURT, 1, 0.6);
                    repeat(self, 0, 6, 10, i -> {
                        Fx.ring(o, 3.5, POISON_COLOR);
                        Fx.burst(o.clone().add(0, 0.6, 0), Particle.SNEEZE, 25, 1.3);
                        hit(self, Combat.circle(self, o, 3.5), 0.6, Status.POISON, t -> {});
                    });
                })));

        Registry.add(new WeaponDef("storm_maul", "폭풍 망치", Rarity.UNCOMMON, 76, 1.4, Shape.CIRCLE, 3.4, 0)
                .tag(Tag.SHOCK, Tag.TANK).stat(Stat.DEFENSE, 5).knockback(0.6)
                .effect("3번째 공격마다 피해 130%,\n감전(4초)", WeaponEffects.StormMaul::new)
                .skill(new Skill("낙뢰", 10, "7블록 안 가까운 적 3명에게 170% 피해, 감전(4초)", self -> {
                    for (Combatant t : closest(self, self.location(), 7, 3)) {
                        bolt(t.location(), SHOCK_COLOR);
                        hit(self, List.of(t), 1.7, Status.SHOCK, x -> x.inflict(self, Status.SHOCK, 4, 1));
                    }
                })));

        Registry.add(new WeaponDef("gilded_rapier", "금박 레이피어", Rarity.UNCOMMON, 28, 0.5, Shape.LINE, 3.8, 1.2)
                .tag(Tag.GOLD, Tag.FIXED).stat(Stat.GOLD_GAIN, 10).knockback(0.1)
                .effect("가진 돈 100마다 고정 피해 +1\n(최대 +3)", WeaponEffects.GildedRapier::new)
                .skill(new Skill("금빛 연격", 8, "앞 4.5블록을 빠르게 5번 찔러 80%씩 피해", self ->
                        repeat(self, 0, 5, 3, i -> {
                            Location o = self.location();
                            Fx.line(o, 4.5, GOLD_COLOR);
                            Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_WEAK, 1, 1.3 + i * 0.12);
                            hit(self, Combat.line(self, 4.5, 1.4), 0.8);
                        }))));
    }

    /** 찌른 자리에 불길이 남는다. */
    private static void ashenThrust(Fighter self) {
        Location o = self.location();
        Fx.line(o, 6, BURN_COLOR);
        Fx.sound(o, Sound.ITEM_FIRECHARGE_USE, 1, 0.9);
        hit(self, Combat.line(self, 6, 1.6), 1.8);
        repeat(self, 10, 4, 10, i -> {
            Set<Combatant> in = new LinkedHashSet<>();
            for (double r = 1; r <= 6; r += 1.25) {
                Location p = ahead(o, r);
                Fx.burst(p.clone().add(0, 0.3, 0), Particle.FLAME, 5, 0.35);
                in.addAll(Combat.circle(self, p, 0.9));
            }
            hit(self, in, 0.3, Status.BURN, t -> {});
        });
    }

    /**
     * 거합. 우클릭하면 칼을 넣고 자세를 잡는다. 2초 안에 좌클릭이면 횡베기, 우클릭이면 종베기.
     * 칼을 넣을 때와 벨 때 모두 짧은 선딜레이가 있다. 벤 뒤 칼을 멈춘 동안까지는 끊을 수 없고, 거두는 동작은 다른 무기의 스킬로 끊을 수 있다.
     * act의 틱 수는 motions/uchigatana.json의 길이와 맞춘다.
     */
    private static void iaiStance(Fighter self) {
        Fx.sound(self.location(), Sound.ITEM_ARMOR_EQUIP_IRON, 0.9, 1.7);
        Fx.sound(self.location(), Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 0.35, 2);
        self.takeStance(0.25, 2, new Skill("횡베기", 6, "", Weapons::iaiAcross), new Skill("종베기", 6, "", Weapons::iaiDown));
    }

    private static void iaiAcross(Fighter self) {
        int hit = self.act("across", 4, 13, 26);
        Fx.sound(self.location(), Sound.ITEM_TRIDENT_RETURN, 0.7, 2);
        later(self, hit - 2, () -> lunge(self, 1.3)); // 베는 순간 앞으로 내딛는다
        later(self, hit, () -> {
            Location o = self.location();
            for (double r = 3.2; r <= 4.2; r += 0.5) Fx.arc(o, r, 170, r > 4 ? STEEL : BLOOD_COLOR);
            Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1, 0.8);
            Fx.sound(o, Sound.ITEM_TRIDENT_HIT, 0.6, 1.6);
            hit(self, Combat.sector(self, 4.2, 170), 2.95, t -> iaiBleed(self, t));
        });
    }

    private static void iaiDown(Fighter self) {
        int hit = self.act("down", 7, 17, 32);
        Fighter.Act down = self.act();
        Danger.cut(self, hit, 0.6, () -> self.act() == down);
        Fx.sound(self.location(), Sound.ITEM_TRIDENT_RETURN, 0.7, 1.6);
        later(self, hit - 2, () -> lunge(self, 1));
        later(self, hit, () -> {
            Location o = self.location();
            Vector f = Combat.flat(o);
            Location last = null;
            for (int a = 110; a >= -10; a -= 12) { // 머리 위에서 앞 바닥으로 내려오는 궤적
                double t = Math.toRadians(a);
                Location p = o.clone().add(f.clone().multiply(Math.max(0.6, Math.cos(t) * 5))).add(0, 0.6 + Math.sin(t) * 2.6, 0);
                if (last != null) Fx.beam(last, p, a > 30 ? STEEL : BLOOD_COLOR);
                last = p;
            }
            self.entity().swingMainHand();
            Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1, 0.7);
            Fx.sound(o, Sound.ITEM_TRIDENT_HIT, 0.7, 1.2);
            hit(self, Combat.line(self, 5.2, 1.8), 4.5, t -> iaiBleed(self, t));
        });
    }

    /** 거합은 출혈 2중첩. 하나는 맞힐 때마다 걸리는 타도의 기본 효과가 건다. */
    private static void iaiBleed(Fighter self, Combatant t) { t.inflict(self, Status.BLEED, 4, 1); }

    // ---- 희귀: 사거리 3.8~4.5(채찍은 6.5), 초당 약 85 ----

    private static void rare() {
        Registry.add(new WeaponDef("uchigatana", "타도", Rarity.RARE, 40, 0.55, Shape.ARC, 3.4, 100)
                .tag(Tag.KATANA, Tag.BLEED).knockback(0.2).stance()
                .effect("맞히면 출혈 1중첩(4초)", WeaponEffects.inflict(Status.BLEED, 4, 1))
                .skill(new Skill("거합", 6, "2초 동안 납도 자세. 좌클릭하면 1.3블록 내디디며 앞 4.2블록을 넓게 횡베기 295% 피해, 다시 우클릭하면 1블록 내디디며 앞 5블록 직선에 종베기 450% 피해. 출혈 2중첩(4초). 공격 속도만큼 동작이 빨라진다(타격까지 최소 0.5초)", Weapons::iaiStance)));

        Registry.add(new WeaponDef("crimson_scythe", "진홍 낫", Rarity.RARE, 60, 1.0, Shape.ARC, 4.2, 220)
                .tag(Tag.BLEED, Tag.LIFESTEAL).knockback(0.25)
                .effect("맞히면 출혈 1중첩(4초)\n출혈 중인 적을 맞히면 체력 3 회복", WeaponEffects.CrimsonScythe::new)
                .skill(new Skill("핏빛 수확", 10, "주변 4.5블록을 2번 돌려 베어 90%씩 피해", self ->
                        repeat(self, 0, 2, 6, i -> {
                            Location o = self.location();
                            Fx.arc(o, 4.5, 360, BLOOD_COLOR);
                            Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1, 0.7 + i * 0.15);
                            hit(self, Combat.circle(self, o, 4.5), 0.9);
                        })))
                .skill(new Skill("사신 강림", 11, "착지한 곳 주변 4.5블록에 160% 피해, 출혈 1중첩(4초)",
                        Weapons::reaperDescent, Skill.Key.AIR_RMB)));

        Registry.add(new WeaponDef("eye_whip", "눈 채찍", Rarity.RARE, 64, 0.85, Shape.LINE, 6.5, 1.6)
                .tag(Tag.SKILL).stat(Stat.HASTE, 10).knockback(0.15)
                .effect("4번째 공격마다 피해 130%,\n사거리 125%\n25%의 취약을 2초 남긴다", WeaponEffects.EyeWhip::new)
                .skill(new Skill("응시", 11, "앞 9블록 직선에 270% 피해, 1초 기절, 25%의 취약을 4초 남긴다", self -> {
                    Location o = self.location();
                    Fx.line(o, 9, EYE_COLOR);
                    Fx.burst(ahead(o, 1.5).add(0, 1.3, 0), Particle.SONIC_BOOM, 1, 0);
                    Fx.sound(o, Sound.ENTITY_WARDEN_SONIC_BOOM, 0.6, 1.5);
                    hit(self, Combat.line(self, 9, 2), 2.7, t -> {
                        Fx.ring(t.location(), 1, EYE_COLOR);
                        t.inflict(self, Status.STUN, 1, 1);
                        t.inflict(self, Status.VULNERABLE, 4, Status.MARK_PERCENT);
                    });
                }))
                .skill(new Skill("눈길 도약", 10, "앞 10블록의 가장 먼 적에게 붙어 2.5블록에 220% 피해, 25%의 취약을 4초 남긴다",
                        Weapons::gazeLeap, Skill.Key.SHIFT_LMB)));

        Registry.add(new WeaponDef("thunder_katana", "뇌절도", Rarity.RARE, 36, 0.5, Shape.ARC, 3.9, 100)
                .tag(Tag.KATANA, Tag.SHOCK, Tag.SPEED).element(Status.SHOCK).stat(Stat.MOVE_SPEED, 6).knockback(0.2)
                .effect("맞히면 감전(4초)\n5번째 공격마다 적 3명에게\n60% 번개 피해", WeaponEffects.ThunderKatana::new)
                .skill(new Skill("뇌절", 9, "5블록 돌진하며 250% 피해, 잠시 뒤 번개가 또 250%", self -> {
                    Fx.sound(self.location(), Sound.ITEM_TRIDENT_RIPTIDE_2, 0.8, 1.6);
                    List<Combatant> marked = new ArrayList<>();
                    dashThrough(self, 5, 2.2, SHOCK_COLOR, t -> {
                        marked.add(t);
                        hit(self, List.of(t), 2.5);
                    });
                    later(self, 16, () -> {
                        for (Combatant t : marked) {
                            if (!WeaponKit.alive(t)) continue;
                            bolt(t.location(), SHOCK_COLOR);
                            hit(self, List.of(t), 2.5);
                        }
                    });
                }))
                .skill(new Skill("일섬", 10, "앞 10블록 직선을 한 번에 베어 400% 피해, 감전(4초)",
                        Weapons::flashCut, Skill.Key.SHIFT_LMB)));

        Registry.add(new WeaponDef("bounty_greatsword", "현상금 대검", Rarity.RARE, 108, 1.35, Shape.ARC, 4.5, 140)
                .tag(Tag.EXECUTE, Tag.GOLD).knockback(0.6)
                .effect("체력 35% 이하인 적에게 피해 +40%\n처치하면 돈 +2", WeaponEffects.BountyGreatsword::new)
                .skill(new Skill("참수", 12, "뛰어올라 앞 4블록에 210% 피해, 처치하면 쿨타임 -6초", Weapons::behead))
                .skill(new Skill("목 치기", 11, "앞 4.5블록에 160% 피해, 적 체력이 낮으면 256%까지, 처치 시 돈 +3",
                        Weapons::neckStrike, Skill.Key.AIR_RMB)));

        Registry.add(new WeaponDef("glacier_hammer", "빙하 망치", Rarity.RARE, 104, 1.4, Shape.CIRCLE, 3.9, 0)
                .tag(Tag.CHILL, Tag.TANK).element(Status.CHILL).knockback(0.5)
                .effect("맞히면 냉기 2중첩(4초)\n맞힌 적마다 보호막 8(3초, 최대 80)", WeaponEffects.GlacierHammer::new)
                .skill(new Skill("빙하 강타", 12, "얼음 파동이 6.5블록까지 퍼져 180% 피해, 냉기 6중첩", self -> {
                    Location o = self.location();
                    Fx.sound(o, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1, 0.8);
                    Set<Combatant> seen = new HashSet<>();
                    repeat(self, 0, 3, 4, i -> {
                        double r = 2.5 + i * 2;
                        Fx.ring(o, r, CHILL_COLOR);
                        Fx.ring(o, r - 0.6, STEEL);
                        Fx.sound(o, Sound.BLOCK_GLASS_BREAK, 0.8, 0.7 + i * 0.2);
                        List<Combatant> in = Combat.circle(self, o, r);
                        in.removeIf(t -> !seen.add(t));
                        hit(self, in, 1.8, t -> {
                            Fx.burst(t.center(), Particle.SNOWFLAKE, 15, 0.4);
                            t.inflict(self, Status.CHILL, 4, 6);
                        });
                    });
                }))
                .skill(new Skill("빙산 낙하", 12, "착지한 곳 4블록에 130% 피해, 냉기 4중첩, 얼음 파편이 7블록까지 50%",
                        Weapons::icebergDrop, Skill.Key.AIR_RMB)));
    }

    /** 뛰어올랐다가 땅에 닿을 때(늦어도 1.2초 뒤) 내려친다. */
    private static void behead(Fighter self) {
        Location start = self.location();
        self.entity().setVelocity(Combat.flat(start).multiply(0.7).setY(0.55));
        Fx.sound(start, Sound.ENTITY_RAVAGER_ATTACK, 0.8, 0.8);
        loop(self, 5, 1, i -> {
            if (!self.entity().isOnGround() && i < 19) return true;
            Location c = ahead(self.location(), 1.5);
            Fx.ring(c, 2, GOLD_COLOR);
            Fx.ring(c, 4, STEEL);
            Fx.burst(c.clone().add(0, 0.5, 0), Particle.CLOUD, 20, 0.8);
            Fx.sound(c, Sound.BLOCK_ANVIL_LAND, 0.7, 0.6);
            List<Combatant> in = Combat.circle(self, c, 4);
            hit(self, in, 2.1);
            if (in.stream().anyMatch(t -> t.dead)) self.reduceSkillCooldown(6);
            return false;
        });
    }

    private static void reaperDescent(Fighter self) {
        plunge(self, 0.25, BLOOD_COLOR, o -> {
            Fx.arc(o, 4.5, 360, BLOOD_COLOR);
            Fx.ring(o, 3, Color.BLACK);
            around(o, 3.5, 8, p -> Fx.burst(p.add(0, 0.4, 0), Particle.SOUL, 2, 0.2));
            Fx.sound(o, Sound.ITEM_MACE_SMASH_GROUND, 0.8, 0.7);
            Fx.sound(o, Sound.ENTITY_WITHER_SKELETON_HURT, 0.7, 0.6);
            hit(self, Combat.circle(self, o, 4.5), 1.6, t -> t.inflict(self, Status.BLEED, 4, 1));
        });
    }

    /** 앞쪽에서 갈 수 있는 가장 먼 적 앞으로 간다. 그런 적이 없으면 앞으로 6칸. */
    private static void gazeLeap(Fighter self) {
        Location from = self.location(), before = self.center(), to = null;
        double far = 0;
        for (Combatant t : Combat.line(self, 10, 3)) {
            Vector v = t.location().toVector().subtract(from.toVector()).setY(0);
            double dist = v.length(), go = dist - t.entity().getWidth() / 2 - 0.9;
            if (dist <= far) continue;
            Location at = go > 0 ? reachable(self, v, go) : from;
            if (at.distance(from) < go - 0.3) continue; // 중간에 막혔다
            to = at;
            far = dist;
        }
        if (to == null) to = reachable(self, Combat.flat(from), 6);
        if (to != from) Combat.teleport(self.entity(), to);
        Location o = self.location();
        Fx.burst(before, Particle.REVERSE_PORTAL, 12, 0.3);
        Fx.beam(before, self.center(), EYE_COLOR);
        Fx.ring(o, 2.5, EYE_COLOR);
        Fx.sound(o, Sound.ENTITY_PLAYER_TELEPORT, 0.8, 1.3);
        hit(self, Combat.circle(self, o, 2.5), 2.2, t -> {
            Fx.ring(t.location(), 0.8, EYE_COLOR);
            t.inflict(self, Status.VULNERABLE, 4, Status.MARK_PERCENT);
        });
    }

    private static void flashCut(Fighter self) {
        Location o = self.location();
        Fx.line(o, 10, SHOCK_COLOR);
        later(self, 3, () -> Fx.line(o, 10, STEEL)); // 잔상
        Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1, 1.7);
        Fx.sound(o, Sound.ITEM_TRIDENT_THUNDER, 0.35, 1.9);
        hit(self, Combat.line(self, 10, 2), 4, t -> {
            Fx.burst(t.center(), Particle.ELECTRIC_SPARK, 10, 0.3);
            t.inflict(self, Status.SHOCK, 4, 1);
        });
    }

    private static void neckStrike(Fighter self) {
        plunge(self, 0.4, GOLD_COLOR, o -> {
            Fx.arc(o, 4.5, 120, STEEL);
            Fx.beam(ahead(o, 1.8).add(0, 2.6, 0), ahead(o, 4.3).add(0, 0.2, 0), GOLD_COLOR);
            Fx.sound(o, Sound.ITEM_MACE_SMASH_GROUND, 0.8, 0.8);
            Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1, 0.6);
            List<Combatant> in = Combat.sector(self, 4.5, 120);
            for (Combatant t : in) hit(self, List.of(t), 1.6 * (1 + 0.6 * t.missingHpRatio()));
            int kills = (int) in.stream().filter(t -> t.dead).count();
            if (kills == 0) return;
            self.addMoney(3 * kills);
            Fx.sound(o, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7, 0.8);
        });
    }

    /** 착지 피해 뒤에 얼음 파편 8개가 사방으로 퍼진다. 파편은 적마다 한 번만 맞는다. */
    private static void icebergDrop(Fighter self) {
        plunge(self, 0.25, CHILL_COLOR, o -> {
            BlockData ice = Material.PACKED_ICE.createBlockData();
            Fx.ring(o, 4, CHILL_COLOR);
            around(o, 2.5, 8, p -> p.getWorld().spawnParticle(Particle.BLOCK, p.add(0, 0.3, 0), 5, 0.3, 0.2, 0.3, 0, ice));
            Fx.sound(o, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 0.9, 0.9);
            Fx.sound(o, Sound.BLOCK_GLASS_BREAK, 0.9, 0.6);
            hit(self, Combat.circle(self, o, 4), 1.3, t -> t.inflict(self, Status.CHILL, 4, 4));
            Set<Combatant> seen = new HashSet<>();
            repeat(self, 3, 5, 1, i -> around(o, 1.4 + i * 1.4, 8, p -> {
                Vector out = p.toVector().subtract(o.toVector()).normalize().multiply(0.9);
                Fx.beam(p.clone().add(0, 0.5, 0), p.clone().add(out).add(0, 0.5, 0), CHILL_COLOR);
                List<Combatant> in = Combat.circle(self, p, 0.8);
                in.removeIf(t -> !seen.add(t));
                hit(self, in, 0.5);
            }));
        });
    }

    // ---- 전설: 사거리 4.5~5.5, 초당 약 120 ----

    private static void legendary() {
        Registry.add(new WeaponDef("nothung", "노퉁", Rarity.LEGENDARY, 68, 0.65, Shape.ARC, 4.8, 120)
                .tag(Tag.FIXED).stat(Stat.POWER, 8)
                .effect("공격을 맞힐 때마다 고정 피해 +0.7\n(5초, 최대 10중첩)", WeaponEffects.Nothung::new)
                .skill(new Skill("용살검", 11, "0.5초 뒤 앞 10블록에 350% 피해, 고정 피해 중첩마다 +20%", Weapons::dragonSlay))
                .skill(new Skill("검기 해방", 10, "앞 9블록에 검기 5줄로 240% 피해, 고정 피해 중첩을 소모해 하나당 +30%",
                        Weapons::bladeRelease, Skill.Key.SHIFT_LMB)));

        Registry.add(new WeaponDef("devil_blood_sword", "악마의 피 검", Rarity.LEGENDARY, 70, 0.6, Shape.ARC, 4.6, 130)
                .tag(Tag.LIFESTEAL, Tag.VITALITY, Tag.BLEED).stat(Stat.LIFESTEAL, 8)
                .effect("잃은 체력 1%마다 피해 +0.6%\n공격을 맞히면 현재 체력 2% 소모", WeaponEffects.DevilBloodSword::new)
                .skill(new Skill("피의 향연", 13, "현재 체력 15% 소모, 5블록에 320% 피해와 출혈 4중첩, 4초간 공속 +40%",
                        Weapons::bloodFeast))
                .skill(new Skill("피의 갑주", 14, "현재 체력 20%를 1.5배 보호막(5초)으로, 5블록을 밀치며 120% 피해",
                        Weapons::bloodArmor, Skill.Key.SHIFT_LMB)));

        Registry.add(new WeaponDef("eclipse_katana", "월식", Rarity.LEGENDARY, 52, 0.5, Shape.ARC, 4.6, 110)
                .tag(Tag.KATANA, Tag.CRIT, Tag.EXECUTE).stat(Stat.CRIT_CHANCE, 12).knockback(0.2)
                .effect("3번째 공격마다 8블록 검기(70%)\n체력 30% 이하인 적은 반드시 치명타", WeaponEffects.EclipseKatana::new)
                .skill(new Skill("월영난무", 14, "8블록 안을 8번 베어 60%씩, 마지막에 6블록 200% 피해", Weapons::moonDance))
                .skill(new Skill("월광 낙하", 12, "떨어지며 앞 5.5블록 반원을 베어 280% 피해, 반드시 치명타",
                        Weapons::moonfall, Skill.Key.AIR_RMB)));

        Registry.add(new WeaponDef("sun_greatsword", "태양 대검", Rarity.LEGENDARY, 132, 1.4, Shape.ARC, 5.4, 160)
                .tag(Tag.BURN, Tag.SKILL).element(Status.BURN).stat(Stat.HASTE, 15).knockback(0.6)
                .effect("3번째 공격마다 피해 140%,\n화상 3중첩(4초)", WeaponEffects.SunGreatsword::new)
                .skill(new Skill("낙일", 14, "앞 5블록에 태양을 떨궈 1초 뒤 5블록 250% 피해, 화상 3중첩", Weapons::fallingSun))
                .skill(new Skill("흑점 폭발", 13, "착지한 곳 4.5블록에 180%(화상 중이면 250%) 피해, 화상 2중첩(4초)",
                        Weapons::sunspot, Skill.Key.AIR_RMB)));
    }

    private static void dragonSlay(Fighter self) {
        Fx.sound(self.location(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.4, 1.4);
        repeat(self, 0, 6, 2, i -> {
            Location o = self.location();
            if (i < 5) {
                Fx.beam(o.clone().add(0, 2, 0), o.clone().add(0, 2.8 + i * 0.7, 0), GOLD_COLOR);
                Fx.burst(o.clone().add(0, 2.5, 0), Particle.END_ROD, 4, 0.3);
                return;
            }
            Location side = o.clone();
            side.setYaw(o.getYaw() + 90);
            for (double off = -1.2; off <= 1.2; off += 1.2) {
                Location l = ahead(side, off);
                l.setYaw(o.getYaw());
                Fx.line(l, 10, off == 0 ? STEEL : GOLD_COLOR);
            }
            for (int r = 2; r <= 10; r += 2) Fx.burst(ahead(o, r).add(0, 0.6, 0), Particle.EXPLOSION, 1, 0.2);
            Fx.sound(o, Sound.ENTITY_GENERIC_EXPLODE, 0.8, 1.2);
            hit(self, Combat.line(self, 10, 3), 3.5 + 0.2 * self.buffStacks(WeaponEffects.NOTHUNG_KEY),
                    t -> t.knockback(o, 0.8));
        });
    }

    private static void bloodFeast(Fighter self) {
        Location o = self.location();
        self.setHp(Math.max(1, self.hp() * 0.85));
        self.buff("devil_blood_sword", Stat.ATTACK_SPEED, 40, 4, 1);
        self.recalc();
        for (double r = 1; r <= 5; r += 2) Fx.ring(o, r, BLOOD_COLOR);
        Fx.sound(o, Sound.ENTITY_WITHER_SHOOT, 0.6, 0.7);
        List<Combatant> in = Combat.circle(self, o, 5);
        for (Combatant t : in) Fx.beam(t.center(), self.center(), BLOOD_COLOR);
        hit(self, in, 3.2, t -> t.inflict(self, Status.BLEED, 4, 4));
        repeat(self, 10, 7, 10, i -> Fx.burst(self.center(), Particle.DAMAGE_INDICATOR, 3, 0.4));
    }

    private static void moonDance(Fighter self) {
        Fx.sound(self.location(), Sound.ENTITY_EVOKER_CAST_SPELL, 0.7, 1.5);
        repeat(self, 0, 9, 2, i -> {
            Location o = self.location();
            if (i == 8) {
                Fx.ring(o, 6, MOON_COLOR);
                Fx.arc(o, 5, 360, BLOOD_COLOR);
                Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1, 0.7);
                hit(self, Combat.circle(self, o, 6), 2);
                return;
            }
            List<Combatant> in = Combat.circle(self, o, 8);
            if (in.isEmpty()) return;
            Combatant t = in.get(i % in.size());
            double a = Math.random() * Math.PI * 2, x = Math.cos(a) * 1.8, z = Math.sin(a) * 1.8, y = Math.random() - 0.5;
            Fx.beam(t.center().add(x, y, z), t.center().add(-x, -y, -z), MOON_COLOR);
            Fx.burst(t.center(), Particle.SWEEP_ATTACK, 1, 0);
            Fx.sound(t.location(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.7, 1.3 + i * 0.08);
            hit(self, List.of(t), 0.6);
        });
    }

    private static void fallingSun(Fighter self) {
        Location c = ahead(self.location(), 5);
        Fx.sound(c, Sound.ENTITY_BLAZE_SHOOT, 1, 0.5);
        repeat(self, 0, 21, 1, i -> {
            if (i < 20) {
                Location sun = c.clone().add(0, 8 - i * 0.38, 0);
                Fx.burst(sun, Particle.FLAME, 14, 0.55);
                Fx.burst(sun, Particle.LAVA, 1, 0.3);
                if (i % 5 == 0) Fx.ring(c, 5, BURN_COLOR);
                return;
            }
            for (double r = 1.5; r <= 5; r += 1.75) Fx.ring(c, r, GOLD_COLOR);
            Fx.burst(c.clone().add(0, 0.5, 0), Particle.EXPLOSION, 5, 1.5);
            Fx.burst(c.clone().add(0, 0.5, 0), Particle.FLAME, 80, 1.8);
            Fx.sound(c, Sound.ENTITY_GENERIC_EXPLODE, 1, 0.8);
            hit(self, Combat.circle(self, c, 5), 2.5, t -> {
                t.knockback(c, 0.8);
                t.inflict(self, Status.BURN, 4, 3);
            });
        });
    }

    /** 검기 5줄이 15도 간격으로 뻗는다. 여러 줄에 닿아도 적마다 한 번만 맞는다. */
    private static void bladeRelease(Fighter self) {
        Location o = self.location();
        double mult = 2.4 + 0.3 * self.buffStacks(WeaponEffects.NOTHUNG_KEY);
        self.clearBuff(WeaponEffects.NOTHUNG_KEY);
        self.recalc();
        Fx.sound(o, Sound.ENTITY_BREEZE_SHOOT, 0.8, 0.8);
        Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1, 0.7);
        Set<Combatant> seen = new HashSet<>();
        repeat(self, 0, 5, 1, i -> {
            for (int a = -30; a <= 30; a += 15) {
                Location dir = o.clone();
                dir.setYaw(o.getYaw() + a);
                Fx.arc(ahead(dir, 2 * i - 0.5), 1.5, 60, a == 0 ? STEEL : GOLD_COLOR);
                List<Combatant> in = Combat.circle(self, ahead(dir, 1 + 2 * i), 1.1);
                in.removeIf(t -> !seen.add(t));
                hit(self, in, mult, t -> Fx.burst(t.center(), Particle.CRIT, 8, 0.3));
            }
        });
    }

    private static void bloodArmor(Fighter self) {
        Location o = self.location();
        double before = self.hp();
        self.setHp(Math.max(1, before * 0.8));
        self.addShield((before - self.hp()) * 1.5, 5);
        for (double y = 0; y <= 1; y += 0.5) Fx.ring(o.clone().add(0, y, 0), 0.9, BLOOD_COLOR);
        Fx.ring(o, 3, BLOOD_COLOR);
        Fx.ring(o, 5, BLOOD_COLOR);
        Fx.sound(o, Sound.ENTITY_WARDEN_HEARTBEAT, 1, 1.2);
        Fx.sound(o, Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1, 0.7);
        hit(self, Combat.circle(self, o, 5), 1.2, t -> t.knockback(o, 1.3));
    }

    private static void moonfall(Fighter self) {
        plunge(self, 0.35, MOON_COLOR, o -> {
            // 가운데가 두꺼운 초승달
            Fx.arc(o, 5.5, 180, MOON_COLOR);
            Fx.arc(o, 5.1, 120, MOON_COLOR);
            Fx.arc(o, 4.7, 70, MOON_COLOR);
            Fx.burst(ahead(o, 4).add(0, 0.8, 0), Particle.END_ROD, 8, 0.8);
            Fx.sound(o, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1, 0.8);
            Fx.sound(o, Sound.ITEM_TRIDENT_RIPTIDE_1, 0.6, 1.5);
            critHit(self, Combat.sector(self, 5.5, 180), 2.8);
        });
    }

    private static void sunspot(Fighter self) {
        plunge(self, 0.25, BURN_COLOR, o -> {
            Fx.ring(o, 1.5, Color.BLACK);
            Fx.ring(o, 4.5, BURN_COLOR);
            around(o, 3, 10, p -> {
                Fx.burst(p.add(0, 0.4, 0), Particle.FLAME, 4, 0.25);
                Fx.burst(p, Particle.LAVA, 1, 0.1);
            });
            Fx.sound(o, Sound.ENTITY_GENERIC_EXPLODE, 0.9, 0.7);
            for (Combatant t : Combat.circle(self, o, 4.5))
                hit(self, List.of(t), t.has(Status.BURN) ? 2.5 : 1.8, x -> {
                    x.knockback(o, 0.6);
                    x.inflict(self, Status.BURN, 4, 2);
                });
        });
    }
}
