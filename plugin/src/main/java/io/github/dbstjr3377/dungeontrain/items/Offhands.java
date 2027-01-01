package io.github.dbstjr3377.dungeontrain.items;

import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.ahead;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.hit;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.repeat;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.Fx;
import io.github.dbstjr3377.dungeontrain.core.OffhandDef;
import io.github.dbstjr3377.dungeontrain.core.Rarity;
import io.github.dbstjr3377.dungeontrain.core.Registry;
import io.github.dbstjr3377.dungeontrain.core.Skill;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.Status;
import io.github.dbstjr3377.dungeontrain.core.Tag;
import java.util.List;
import java.util.function.Consumer;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;

/** 보조무기 8개. 수치와 능력은 임시값이다. */
public final class Offhands {
    private Offhands() {}

    private static Skill f(String name, double cooldown, String desc, Consumer<Fighter> cast) {
        return new Skill(name, cooldown, desc, cast, Skill.Key.F);
    }

    public static void register() {
        Registry.add(new OffhandDef("iron_shield", "강철 방패", Rarity.COMMON,
                f("막기", 10, "1.5초 동안 받는 피해 60% 감소", self -> {
                    self.buff("iron_shield", Stat.DAMAGE_REDUCTION, 60, 1.5, 1);
                    Fx.ring(self.location(), 1.2, Color.fromRGB(0xC9D3E0));
                    Fx.sound(self.location(), Sound.ITEM_SHIELD_BLOCK, 1, 0.8);
                })).tag(Tag.TANK).stat(Stat.DEFENSE, 5));

        Registry.add(new OffhandDef("throwing_knife", "투척 단검", Rarity.UNCOMMON,
                f("단검 투척", 8, "앞 9블록 직선에 180% 피해, 출혈 3중첩(4초)", self -> {
                    Fx.line(self.location(), 9, Color.fromRGB(0xE8EDF5));
                    Fx.sound(self.location(), Sound.ITEM_TRIDENT_THROW, 0.8, 1.5);
                    hit(self, Combat.line(self, 9, 1.2), 1.8, t -> t.inflict(self, Status.BLEED, 4, 3));
                })).tag(Tag.BLEED, Tag.CRIT).stat(Stat.CRIT_CHANCE, 6));

        Registry.add(new OffhandDef("powder_bomb", "화약 폭탄", Rarity.RARE,
                f("폭탄 투척", 12, "앞 5블록에 던져 0.8초 뒤 3.5블록에 300% 피해", self -> {
                    Location at = ahead(self.location(), 5);
                    Fx.sound(at, Sound.ENTITY_TNT_PRIMED, 1, 1.2);
                    repeat(self, 0, 5, 4, i -> {
                        Fx.ring(at, 3.5, Color.fromRGB(0xFF8A3D));
                        if (i < 4) return;
                        Fx.burst(at.clone().add(0, 0.6, 0), Particle.EXPLOSION, 3, 0.8);
                        Fx.sound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.8, 1.1);
                        hit(self, Combat.circle(self, at, 3.5), 3);
                    });
                })).tag(Tag.SKILL).stat(Stat.POWER, 15));

        Registry.add(new OffhandDef("guardian_lantern", "수호자의 등불", Rarity.LEGENDARY,
                f("수호의 빛", 16, "최대 체력 25% 보호막(4초), 주무기 스킬 쿨타임 2초 감소", self -> {
                    self.reduceSkillCooldown(2);
                    self.addShield(self.maxHp() * 0.25, 4);
                    Fx.burst(self.center(), Particle.END_ROD, 20, 0.6);
                    Fx.sound(self.location(), Sound.BLOCK_BEACON_ACTIVATE, 0.8, 1.6);
                })).tag(Tag.VITALITY, Tag.SKILL).stat(Stat.MAX_HP, 120));

        // ---- 아트 세션이 먼저 만든 모델에 맞춘 것 ----
        Registry.add(new OffhandDef("flame_torch", "횃불", Rarity.COMMON,
                f("불 휘두르기", 10, "앞 4블록 부채꼴에 110% 피해, 화상 2중첩(4초)", self -> {
                    Location o = self.location();
                    for (double r = 2; r <= 4; r += 1) Fx.arc(o, r, 100, Weapons.BURN_COLOR);
                    Fx.burst(ahead(o, 2.5).add(0, 0.8, 0), Particle.FLAME, 20, 0.7);
                    Fx.sound(o, Sound.ITEM_FIRECHARGE_USE, 0.9, 1);
                    hit(self, Combat.sector(self, 4, 100), 1.1, t -> t.inflict(self, Status.BURN, 4, 2));
                })).tag(Tag.BURN).stat(Stat.POWER, 4));

        Registry.add(new OffhandDef("ice_shield", "얼음 방패", Rarity.UNCOMMON,
                f("얼음 방벽", 12, "1.5초 동안 받는 피해 50% 감소, 주변 3.5블록에 70% 피해와 냉기 3중첩(4초)", self -> {
                    Location o = self.location();
                    self.buff("ice_shield", Stat.DAMAGE_REDUCTION, 50, 1.5, 1);
                    Fx.ring(o, 1.2, Color.WHITE);
                    Fx.ring(o, 3.5, Weapons.CHILL_COLOR);
                    Fx.sound(o, Sound.BLOCK_GLASS_PLACE, 1, 0.7);
                    hit(self, Combat.circle(self, o, 3.5), 0.7, t -> t.inflict(self, Status.CHILL, 4, 3));
                })).tag(Tag.TANK, Tag.CHILL).stat(Stat.DEFENSE, 5));

        Registry.add(new OffhandDef("thunder_shield", "천둥 방패", Rarity.RARE,
                f("천둥 반격", 13, "1.5초 동안 받는 피해 50% 감소, 끝나면 주변 4.5블록에 200% 감전 피해와 감전(4초)", self -> {
                    self.buff("thunder_shield", Stat.DAMAGE_REDUCTION, 50, 1.5, 1);
                    Fx.sound(self.location(), Sound.ITEM_SHIELD_BLOCK, 1, 1.3);
                    repeat(self, 0, 4, 10, i -> {
                        Location o = self.location();
                        Fx.ring(o, i < 3 ? 1.2 : 4.5, Weapons.SHOCK_COLOR);
                        if (i < 3) return;
                        Fx.sound(o, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.6, 1.4);
                        for (Combatant t : Combat.circle(self, o, 4.5)) WeaponKit.bolt(t.location(), Weapons.SHOCK_COLOR);
                        hit(self, Combat.circle(self, o, 4.5), 2, Status.SHOCK, t -> t.inflict(self, Status.SHOCK, 4, 1));
                    });
                })).tag(Tag.TANK, Tag.SHOCK).stat(Stat.DEFENSE, 7));

        Registry.add(new OffhandDef("demon_hand", "악마의 손", Rarity.LEGENDARY,
                f("지옥의 손아귀", 14, "앞 5블록 자리 3.8블록을 움켜쥐어 280% 피해, 0.8초 기절, 화상 3중첩. 맞은 적마다 최대 체력의 3% 회복(최대 9%)", self -> {
                    Location at = ahead(self.location(), 5);
                    Fx.sound(at, Sound.ENTITY_GHAST_SHOOT, 0.7, 0.6);
                    repeat(self, 0, 2, 7, i -> {
                        Fx.ring(at, 3.8 - i * 1.6, Weapons.BURN_COLOR);
                        if (i == 0) return;
                        WeaponKit.around(at, 2.2, 5, p -> Fx.beam(p, at.clone().add(0, 2.2, 0), Weapons.BURN_COLOR));
                        Fx.burst(at.clone().add(0, 0.8, 0), Particle.LAVA, 12, 0.8);
                        Fx.sound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.7, 0.7);
                        List<Combatant> in = Combat.circle(self, at, 3.8);
                        hit(self, in, 2.8, t -> {
                            t.inflict(self, Status.STUN, 0.8, 1);
                            t.inflict(self, Status.BURN, 4, 3);
                        });
                        if (!in.isEmpty()) self.heal(self.maxHp() * 0.03 * Math.min(3, in.size()));
                    });
                })).tag(Tag.BURN, Tag.LIFESTEAL).stat(Stat.POWER, 20));
    }
}
