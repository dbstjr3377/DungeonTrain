package io.github.dbstjr3377.dungeontrain.augments;

import io.github.dbstjr3377.dungeontrain.core.AugmentDef;
import io.github.dbstjr3377.dungeontrain.core.AugmentDef.Tier;
import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo.Kind;
import io.github.dbstjr3377.dungeontrain.core.Effect;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.Fx;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import io.github.dbstjr3377.dungeontrain.core.Registry;
import io.github.dbstjr3377.dungeontrain.core.Skill;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.Status;
import io.github.dbstjr3377.dungeontrain.core.Swing;
import io.github.dbstjr3377.dungeontrain.core.Tag;
import io.github.dbstjr3377.dungeontrain.core.WeaponDef;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * 공격 계열 증강. 위력 환산 예산은 실버 약 30, 골드 약 50, 프리즘 약 90.
 * 버프와 쿨타임 key는 아이템과 겹치지 않게 "aug_"로 시작한다.
 */
public final class AugmentsA {
    private AugmentsA() {}

    public static void register() {
        silver();
        gold();
        prism();
    }

    // ---- 실버 ----

    private static void silver() {
        Registry.add(new AugmentDef("blunt_force", "무식한 힘", Tier.SILVER, Material.MACE)
                .stat(Stat.POWER, 28));

        Registry.add(new AugmentDef("deft", "날랜 손", Tier.SILVER, Material.FEATHER)
                .tag(Tag.SPEED).stat(Stat.ATTACK_SPEED, 30));

        Registry.add(new AugmentDef("its_critical", "급소 공부", Tier.SILVER, Material.SPYGLASS)
                .tag(Tag.CRIT).stat(Stat.CRIT_CHANCE, 20));

        Registry.add(new AugmentDef("light_em_up", "네 박자", Tier.SILVER, Material.REPEATER)
                .tag(Tag.SPEED)
                .effect("4번째 공격마다 피해가 2.2배", () -> new Effect() {
                    @Override public void onSwing(Fighter self, Swing swing) {
                        if (swing.count % 4 != 0) return;
                        swing.mult *= 2.2;
                        swing.empowered = true;
                    }
                }));

        Registry.add(new AugmentDef("executioner", "마무리 담당", Tier.SILVER, Material.IRON_AXE)
                .tag(Tag.EXECUTE, Tag.SKILL)
                .effect("체력 40% 이하인 적에게 피해 +50%\n적을 처치하면 스킬 재사용 2초 감소", () -> new Effect() {
                    @Override public void onDealing(Fighter self, DamageInfo d) {
                        if (d.target.hpRatio() <= 0.4) d.multiply(1.5);
                    }

                    @Override public void onKill(Fighter self, Combatant victim) { self.reduceSkillCooldown(2); }
                }));

        Registry.add(new AugmentDef("typhoon", "번개 화살", Tier.SILVER, Material.LIGHTNING_ROD)
                .tag(Tag.SHOCK, Tag.SPEED)
                .effect("공격이 맞으면 7블록 안의 다른 적에게\n번개를 쏴 기본 피해의 30%\n다른 적이 없으면 맞은 적에게 쏜다\n감전된 적에게는 60%", () -> new Effect() {
                    @Override public void onSwingEnd(Fighter self, Swing swing) {
                        if (swing.hits.isEmpty()) return;
                        Combatant t = null;
                        double best = Double.MAX_VALUE;
                        for (Combatant c : Combat.circle(self, self.location(), 7)) {
                            // 이번 공격에 안 맞은 적을 먼저, 그다음 가까운 순
                            double score = self.distance(c) + (swing.hits.contains(c) ? 100 : 0);
                            if (score < best) { best = score; t = c; }
                        }
                        if (t == null) return;
                        Fx.beam(self.center(), t.center(), Color.YELLOW);
                        Combat.effect(self, t, self.baseDamage() * (t.has(Status.SHOCK) ? 0.6 : 0.3), Status.SHOCK);
                    }
                }));

        Registry.add(new AugmentDef("spellblade", "주문 실은 검", Tier.SILVER, Material.GOLDEN_SWORD)
                .tag(Tag.SKILL).stat(Stat.HASTE, 15)
                .effect("스킬을 쓰면 5초 안의 다음 공격이\n피해 2.5배", () -> new Effect() {
                    @Override public void onSkill(Fighter self) { self.buff("aug_spellblade", null, 0, 5, 1); }

                    @Override public void onSwing(Fighter self, Swing swing) {
                        if (self.buffStacks("aug_spellblade") == 0) return;
                        self.clearBuff("aug_spellblade");
                        swing.mult *= 2.5;
                        swing.empowered = true;
                    }
                }));

        Registry.add(new AugmentDef("firebrand", "불씨 묻히기", Tier.SILVER, Material.BLAZE_POWDER)
                .tag(Tag.BURN)
                .effect("공격이 맞으면 3초 동안 화상 1중첩\n이 효과로는 5중첩까지만 쌓인다", () -> new Effect() {
                    @Override public void onHit(Fighter self, DamageInfo d) {
                        if (d.kind != Kind.ATTACK) return;
                        int before = d.target.stacks(Status.BURN);
                        d.target.inflict(self, Status.BURN, 3, 1);
                        // 이미 5중첩 이상이면 시간만 늘린다
                        Combatant.StatusState st = d.target.statuses.get(Status.BURN);
                        if (before >= 5 && st != null) st.stacks = before;
                    }
                }));
    }

    // ---- 골드 ----

    private static void gold() {
        Registry.add(new AugmentDef("titan_breaker", "덩칫값", Tier.GOLD, Material.ANVIL)
                .tag(Tag.SPEED)
                .effect("공격이 맞으면 대상 최대 체력의\n6%만큼 추가 피해\n한 번에 기본 피해의 50%까지", () -> new Effect() {
                    @Override public void onHit(Fighter self, DamageInfo d) {
                        if (d.kind != Kind.ATTACK) return;
                        Combat.effect(self, d.target, Math.min(d.target.maxHp() * 0.06, self.baseDamage() * 0.5));
                    }
                }));

        Registry.add(new AugmentDef("beginning_to_end", "처음부터 끝까지", Tier.GOLD, Material.CLOCK)
                .tag(Tag.EXECUTE).stat(Stat.POWER, 15)
                .effect("체력 75% 이상이거나\n30% 이하인 적에게 피해 +80%", () -> new Effect() {
                    @Override public void onDealing(Fighter self, DamageInfo d) {
                        double r = d.target.hpRatio();
                        if (r >= 0.75 || r <= 0.3) d.multiply(1.8);
                    }
                }));

        Registry.add(new AugmentDef("symphony_of_war", "전쟁 교향곡", Tier.GOLD, Material.GOAT_HORN)
                .tag(Tag.SPEED)
                .effect("공격이나 스킬이 맞을 때마다 4초 동안\n위력 +4, 공격 속도 +3%\n최대 8중첩 (위력 +32, 공격 속도 +24%)", () -> new Effect() {
                    @Override public void onHit(Fighter self, DamageInfo d) {
                        // 한 번 휘둘러 여럿을 맞혀도 1중첩
                        if (!self.ready("aug_symphony", 0.1)) return;
                        self.buff("aug_symphony_power", Stat.POWER, 4, 4, 8);
                        self.buff("aug_symphony_speed", Stat.ATTACK_SPEED, 3, 4, 8);
                    }
                }));

        Registry.add(new AugmentDef("mystic_punch", "신비한 주먹", Tier.GOLD, Material.AMETHYST_SHARD)
                .tag(Tag.SKILL, Tag.SPEED).stat(Stat.HASTE, 25)
                .effect("공격이 맞을 때마다\n스킬 재사용 0.7초 감소", () -> new Effect() {
                    @Override public void onHit(Fighter self, DamageInfo d) {
                        if (d.kind == Kind.ATTACK && self.ready("aug_mystic_punch", 0.1)) self.reduceSkillCooldown(0.7);
                    }
                }));

        Registry.add(new AugmentDef("critical_rhythm", "치명적인 박자", Tier.GOLD, Material.BELL)
                .tag(Tag.CRIT, Tag.SPEED).stat(Stat.CRIT_CHANCE, 20)
                .effect("치명타로 맞히면 3초 동안\n공격 속도 +10%, 최대 3중첩", () -> new Effect() {
                    @Override public void onHit(Fighter self, DamageInfo d) {
                        if (d.crit && self.ready("aug_critical_rhythm", 0.1))
                            self.buff("aug_critical_rhythm", Stat.ATTACK_SPEED, 10, 3, 3);
                    }
                }));

        Registry.add(new AugmentDef("vulnerability", "곪은 상처", Tier.GOLD, Material.FERMENTED_SPIDER_EYE)
                .tag(Tag.CRIT, Tag.BURN, Tag.POISON, Tag.BLEED).stat(Stat.STATUS_POWER, 30).stat(Stat.CRIT_CHANCE, 10)
                .effect("화상, 중독, 출혈 피해에도 치명타가 난다\n이 피해의 치명타 확률 +25%", () -> new Effect() {
                    @Override public void onDealing(Fighter self, DamageInfo d) {
                        if (d.kind != Kind.DOT) return;
                        d.canCrit = true;
                        d.bonusCritChance += 25;
                    }
                }));

        Registry.add(new AugmentDef("thread_the_needle", "바늘구멍", Tier.GOLD, Material.SPECTRAL_ARROW)
                .tag(Tag.FIXED).stat(Stat.FIXED_DAMAGE, 16)
                .effect("공격과 스킬이 방어력의 35%를 무시", () -> new Effect() {
                    @Override public void onDealing(Fighter self, DamageInfo d) {
                        double def = d.target.defense();
                        if (!d.isDirect() || d.ignoreDefense || def <= 0) return;
                        d.multiply((1 - Combat.defenseReduction(def * 0.65)) / (1 - Combat.defenseReduction(def)));
                    }
                }));

        Registry.add(new AugmentDef("skilled_spacing", "칼끝 거리", Tier.GOLD, Material.IRON_SPEAR)
                .tag(Tag.CRIT).stat(Stat.REACH, 25)
                .effect("2.5블록보다 먼 적에게 공격과 스킬의\n피해 +20%, 치명타 확률 +25%", () -> new Effect() {
                    @Override public void onDealing(Fighter self, DamageInfo d) {
                        if (!d.isDirect() || !self.online() || self.distance(d.target) <= 2.5) return;
                        d.multiply(1.2);
                        d.bonusCritChance += 25;
                    }
                }));

        Registry.add(new AugmentDef("iaido", "발도술", Tier.GOLD, Material.IRON_SWORD)
                .tag(Tag.KATANA, Tag.SKILL).stat(Stat.POWER, 10)
                .effect("공격이 준비된 뒤 0.8초 참거나 스킬을 쓰면\n다음 공격이 피해 2.5배, 범위 +30%\n카타나를 들고 있으면 3.2배", Iaido::new));
    }

    // ---- 프리즘 ----

    private static void prism() {
        Registry.add(new AugmentDef("jeweled_gauntlet", "보석 건틀릿", Tier.PRISM, Material.DIAMOND)
                .tag(Tag.SKILL, Tag.CRIT).stat(Stat.SKILL_POWER, 50).stat(Stat.HASTE, 30)
                .effect("스킬의 치명타 확률 +50%,\n치명타 피해량 +50%\n스킬이 치명타로 맞으면 재사용 2초 감소\n(1초에 한 번)", () -> new Effect() {
                    @Override public void onDealing(Fighter self, DamageInfo d) {
                        if (d.kind != Kind.SKILL) return;
                        d.bonusCritChance += 50;
                        d.bonusCritDamage += 50;
                    }

                    @Override public void onHit(Fighter self, DamageInfo d) {
                        if (d.kind == Kind.SKILL && d.crit && self.ready("aug_jeweled_gauntlet", 1)) self.reduceSkillCooldown(2);
                    }
                }));

        Registry.add(new AugmentDef("double_cast", "메아리 주문", Tier.PRISM, Material.ECHO_SHARD)
                .tag(Tag.SKILL).stat(Stat.HASTE, 40).stat(Stat.SKILL_POWER, 40)
                .effect("스킬을 쓰면 0.5초 뒤\n같은 스킬이 한 번 더 나간다", () -> new Effect() {
                    @Override public void onSkill(Fighter self) {
                        ItemInstance w = self.lastSkillWeapon;
                        Skill s = self.lastSkill;
                        // castSkill을 거치지 않으므로 onSkill이 다시 불리지 않는다
                        later(self, 10, () -> {
                            if (!self.equipped().contains(w) || self.has(Status.STUN)) return;
                            Fx.sound(self.location(), Sound.ENTITY_ILLUSIONER_CAST_SPELL, 0.6, 1.6);
                            self.withWeapon(w, () -> s.cast().accept(self));
                        });
                    }
                }));

        Registry.add(new AugmentDef("dual_wield", "두 번 베기", Tier.PRISM, Material.DIAMOND_SWORD)
                .tag(Tag.SPEED, Tag.FIXED).stat(Stat.ATTACK_SPEED, 20)
                .effect("공격이 맞으면 0.2초 뒤 맞은 적을\n60% 피해로 한 번 더 벤다\n치명타, 고정 피해, 적중 효과도 다시 발동", () -> new Effect() {
                    @Override public void onSwingEnd(Fighter self, Swing swing) {
                        if (swing.hits.isEmpty()) return;
                        List<Combatant> hits = List.copyOf(swing.hits);
                        double amount = self.baseDamage() * swing.mult * 0.6;
                        later(self, 4, () -> {
                            Fx.sound(self.location(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.6, 1.5);
                            for (Combatant t : hits) {
                                DamageInfo d = new DamageInfo(self, t, Kind.ATTACK, amount).element(swing.weapon.element);
                                d.empowered = swing.empowered;
                                Combat.deal(d);
                            }
                        });
                    }
                }));

        Registry.add(new AugmentDef("giant_slayer", "거인 학살자", Tier.PRISM, Material.RABBIT_FOOT)
                .tag(Tag.SPEED).stat(Stat.ATTACK_SPEED, 20)
                .effect("몸 크기가 30% 작아진다\n적의 키가 나보다 10% 클 때마다\n피해 +10%, 최대 +60%", () -> new Resize("giant_slayer", -0.3) {
                    @Override public void onDealing(Fighter self, DamageInfo d) {
                        if (!self.online()) return;
                        double taller = d.target.entity().getHeight() / self.entity().getHeight() - 1;
                        if (taller > 0) d.multiply(1 + Math.min(0.6, taller));
                    }
                }));

        Registry.add(new AugmentDef("colossal_blade", "거신의 검", Tier.PRISM, Material.HEAVY_CORE)
                .tag(Tag.CHILL).stat(Stat.POWER, 45).stat(Stat.REACH, 50).stat(Stat.ATTACK_SPEED, -15)
                .effect("몸 크기가 30% 커진다\n3번째 공격마다 땅을 울려 5블록 안의\n적에게 기본 피해의 100%, 냉기 2중첩(3초)", () -> new Resize("colossal_blade", 0.3) {
                    @Override public void onSwingEnd(Fighter self, Swing swing) {
                        if (swing.count % 3 != 0) return;
                        Location o = self.location();
                        Fx.ring(o, 5, Color.fromRGB(0x9FD8FF));
                        Fx.sound(o, Sound.ITEM_MACE_SMASH_GROUND, 0.8, 0.8);
                        for (Combatant t : Combat.circle(self, o, 5)) {
                            Combat.effect(self, t, self.baseDamage(), Status.CHILL);
                            t.inflict(self, Status.CHILL, 3, 2);
                        }
                    }
                }));

        Registry.add(new AugmentDef("draw_your_sword", "칼을 뽑아라", Tier.PRISM, Material.NETHERITE_SWORD)
                .tag(Tag.KATANA, Tag.BLEED, Tag.SPEED).stat(Stat.POWER, 15)
                .effect("스킬을 쓰거나 적을 처치하면 4초 동안\n공격 속도 +80%, 공격 범위 +30%,\n공격이 맞으면 출혈 1중첩(4초)\n장착한 카타나 아이템마다 0.5초 더(최대 2초)", DrawYourSword::new));

        Registry.add(new AugmentDef("killing_time", "사형 집행 시간", Tier.PRISM, Material.WITHER_SKELETON_SKULL)
                .tag(Tag.EXECUTE).stat(Stat.POWER, 35)
                .effect("공격이나 스킬로 체력이 15% 이하가 된\n적을 처형한다(플레이어는 8%)\n적을 처치하면 터져서 3.5블록 안의\n적에게 기본 피해의 150%", KillingTime::new));

        Registry.add(new AugmentDef("infernal_conduit", "지옥불 도관", Tier.PRISM, Material.FIRE_CHARGE)
                .tag(Tag.BURN, Tag.POISON, Tag.BLEED, Tag.SKILL).stat(Stat.STATUS_POWER, 50)
                .effect("공격이 맞으면 화상 1중첩, 스킬이 맞으면\n화상 5중첩(5초)\n화상, 중독, 출혈이 피해를 줄 때마다\n스킬 재사용 0.1초 감소\n(0.5초마다 최대 0.5초)", () -> new Effect() {
                    private long tick;
                    private int count;

                    @Override public void onHit(Fighter self, DamageInfo d) {
                        d.target.inflict(self, Status.BURN, 5, d.kind == Kind.SKILL ? 5 : 1);
                    }

                    @Override public void onDealing(Fighter self, DamageInfo d) {
                        if (d.kind != Kind.DOT) return;
                        // 지속 피해는 모두 같은 틱에 0.5초마다 들어온다
                        if (tick != Combat.now()) { tick = Combat.now(); count = 0; }
                        if (count++ < 5) self.reduceSkillCooldown(0.1);
                    }
                }));
    }

    // ---- 긴 효과 ----

    private static boolean katana(ItemInstance i) { return i.def.tags.contains(Tag.KATANA); }

    private static final class Iaido implements Effect {
        private static final int WAIT_TICKS = 16;
        private long chargedAt;
        private boolean announced = true;

        @Override public void onSwing(Fighter self, Swing swing) {
            long now = Combat.now();
            if (now >= chargedAt) {
                swing.mult *= swing.weapon.tags.contains(Tag.KATANA) ? 3.2 : 2.5;
                swing.rangeMult *= 1.3;
                swing.empowered = true;
                Fx.sound(self.location(), Sound.ITEM_TRIDENT_RETURN, 0.7, 1.8);
            }
            chargedAt = now + self.attackCooldownTicks(swing.weapon) + WAIT_TICKS;
            announced = false;
        }

        @Override public void onSkill(Fighter self) { chargedAt = Combat.now(); }

        /** 준비되면 본인에게만 소리로 알린다. */
        @Override public void onTick(Fighter self) {
            if (announced || Combat.now() < chargedAt) return;
            announced = true;
            Player p = self.player();
            p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_CHAIN, 0.8f, 1.8f);
        }
    }

    private static final class DrawYourSword implements Effect {
        private static final String SPEED = "aug_draw_sword_speed", REACH = "aug_draw_sword_reach";

        private void draw(Fighter self) {
            if (self.buffStacks(SPEED) == 0 && self.online())
                Fx.sound(self.location(), Sound.ITEM_TRIDENT_RETURN, 0.8, 1.4);
            long katanas = self.equipped().stream().filter(AugmentsA::katana).count();
            double seconds = 4 + Math.min(2, katanas * 0.5);
            self.buff(SPEED, Stat.ATTACK_SPEED, 80, seconds, 1);
            self.buff(REACH, Stat.REACH, 30, seconds, 1);
        }

        @Override public void onSkill(Fighter self) { draw(self); }

        @Override public void onKill(Fighter self, Combatant victim) { draw(self); }

        @Override public void onHit(Fighter self, DamageInfo d) {
            if (d.kind == Kind.ATTACK && self.buffStacks(SPEED) > 0) d.target.inflict(self, Status.BLEED, 4, 1);
        }
    }

    private static final class KillingTime implements Effect {
        @Override public void onHit(Fighter self, DamageInfo d) {
            Combatant t = d.target;
            if (t.dead || t.hp() <= 0 || t.hpRatio() > (t instanceof Fighter ? 0.08 : 0.15)) return;
            // 남은 체력만큼만 들어가도록 뒤에 곱해질 배율을 미리 나눈다
            double m = (100 + self.stat(Stat.POWER)) / 100
                    * (1 + 0.03 * t.stacks(Status.SHOCK) + (t.has(Status.VULNERABLE) ? 0.25 : 0));
            if (self.has(Status.WEAK)) m *= 0.75;
            if (t instanceof Fighter f) m *= (1 - Math.min(60, f.stat(Stat.DAMAGE_REDUCTION)) / 100) * Combat.pvpMultiplier;
            DamageInfo kill = new DamageInfo(self, t, Kind.EFFECT, (t.hp() + t.shield() + 1) / m);
            kill.ignoreDefense = true;
            kill.empowered = true;
            Combat.deal(kill);
        }

        /** 연쇄 폭발은 적이 한 번씩만 죽고 Combat.deal의 깊이 제한도 있어 끝난다. */
        @Override public void onKill(Fighter self, Combatant victim) {
            if (victim.entity() == null) return;
            Location o = victim.location();
            Fx.ring(o, 3.5, Color.RED);
            Fx.sound(o, Sound.ENTITY_GENERIC_EXPLODE, 0.5, 1.4);
            for (Combatant t : Combat.circle(self, o, 3.5)) Combat.effect(self, t, self.baseDamage() * 1.5);
        }
    }

    /** 몸 크기를 바꾼다. 게임이 끝나 {@link Fighter}가 등록에서 빠지면 스스로 되돌린다. */
    private static class Resize implements Effect {
        private final NamespacedKey key;
        private final double amount;

        Resize(String id, double amount) {
            this.key = new NamespacedKey("dungeontrain", "aug_" + id);
            this.amount = amount;
        }

        private void apply(Fighter self) {
            Player p = self.player();
            AttributeInstance scale = p == null ? null : p.getAttribute(Attribute.SCALE);
            if (scale == null || scale.getModifier(key) != null) return;
            scale.addTransientModifier(new AttributeModifier(key, amount, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            Bukkit.getScheduler().runTaskTimer(plugin(), task -> {
                if (p.isOnline() && Combat.fighter(p) == self) return;
                clear(p);
                task.cancel();
            }, 20, 20);
        }

        private void clear(Player p) {
            AttributeInstance scale = p == null ? null : p.getAttribute(Attribute.SCALE);
            if (scale != null) scale.removeModifier(key);
        }

        @Override public void onEquip(Fighter self) { apply(self); }

        @Override public void onTick(Fighter self) { apply(self); }

        @Override public void onUnequip(Fighter self) { clear(self.player()); }
    }

    private static JavaPlugin plugin() { return JavaPlugin.getProvidingPlugin(AugmentsA.class); }

    /** ticks 뒤에 아직 살아서 게임 중이면 실행한다. */
    private static void later(Fighter self, int ticks, Runnable r) {
        Bukkit.getScheduler().runTaskLater(plugin(), () -> {
            if (!self.dead && self.online() && Combat.fighter(self.player()) == self) r.run();
        }, ticks);
    }
}
