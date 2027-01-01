package io.github.dbstjr3377.dungeontrain.items;

import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.ahead;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.hit;
import static io.github.dbstjr3377.dungeontrain.items.WeaponKit.repeat;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.Fx;
import io.github.dbstjr3377.dungeontrain.core.OffhandDef;
import io.github.dbstjr3377.dungeontrain.core.Rarity;
import io.github.dbstjr3377.dungeontrain.core.Registry;
import io.github.dbstjr3377.dungeontrain.core.Skill;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.Status;
import io.github.dbstjr3377.dungeontrain.core.Tag;
import java.util.function.Consumer;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;

/** 보조무기. 보조무기 칸을 시험해 보려고 만든 임시 4종. */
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
    }
}
