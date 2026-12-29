package io.github.dbstjr3377.dungeontrain.items;

import static io.github.dbstjr3377.dungeontrain.core.Rarity.*;
import static io.github.dbstjr3377.dungeontrain.core.Stat.*;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Effect;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.Status;
import io.github.dbstjr3377.dungeontrain.core.Swing;
import io.github.dbstjr3377.dungeontrain.core.Tag;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 갑옷 장신구 30개. 방어력과 최대 체력이 중심이고 9개는 순수 스탯이다.
 * 부위 구분이 없어 여러 개를 같이 낄 수 있다. 효과는 모두 버티는 쪽이고 다른 아이템과의 조합을 요구하지 않는다.
 */
public final class Armors {
    /** 전투당 한 번. 쿨타임은 전투가 끝나면 지워진다. */
    private static final double ONCE_PER_BATTLE = 100_000;

    private Armors() {}

    public static void register() {
        common();
        uncommon();
        rare();
        legendary();
    }

    // ---- 자주 쓰는 효과 ----

    /** 조건에 맞는 피해를 percent%만큼 줄인다. */
    private static Supplier<Effect> less(double percent, Predicate<DamageInfo> when) {
        return () -> new Effect() {
            @Override public void onTaking(Fighter self, DamageInfo d) { if (when.test(d)) d.multiply(1 - percent / 100); }
        };
    }

    /** 직접 맞으면 때린 적에게 기본 피해의 ratio배. 약 0.5초마다(0.5초부터는 쿨타임 칸에 떠서 조금 짧게 둔다). */
    private static Supplier<Effect> thorns(String id, double ratio) {
        return () -> new Effect() {
            @Override public void onHurt(Fighter self, DamageInfo d) {
                if (d.source != null && d.isDirect() && self.ready(id, 0.45)) Combat.effect(self, d.source, self.baseDamage() * ratio);
            }
        };
    }

    // ---- 목록 ----

    private static void common() {
        AccessoriesB.add(COMMON, "leather_armor", "가죽 갑옷").tag(Tag.TANK).stat(DEFENSE, 5).stat(MAX_HP, 60);
        AccessoriesB.add(COMMON, "chain_vest", "사슬 조끼").tag(Tag.TANK).stat(DEFENSE, 9);
        AccessoriesB.add(COMMON, "padded_vest", "누비 조끼").tag(Tag.VITALITY).stat(MAX_HP, 110);
        AccessoriesB.add(COMMON, "iron_greaves", "무쇠 각반").tag(Tag.TANK).stat(DEFENSE, 7).stat(MAX_HP, 30);
        AccessoriesB.add(COMMON, "traveler_coat", "여행자의 외투").tag(Tag.VITALITY).stat(MAX_HP, 80).stat(MOVE_SPEED, 2.5);

        AccessoriesB.add(COMMON, "wooden_pauldrons", "나무 견갑").tag(Tag.TANK).stat(DEFENSE, 5).stat(MAX_HP, 25)
                .effect("전투가 시작되고 5초 동안\n받는 피해 -15%", () -> new Effect() {
                    private long until;

                    @Override public void onBattleStart(Fighter self) { until = Combat.now() + 100; }

                    @Override public void onTaking(Fighter self, DamageInfo d) { if (Combat.now() < until) d.multiply(0.85); }
                });
        AccessoriesB.add(COMMON, "patched_armor", "누더기 갑옷").tag(Tag.VITALITY).stat(DEFENSE, 2).stat(MAX_HP, 60)
                .effect("4초 동안 피해를 받지 않으면\n초당 최대 체력의 1.5% 회복", () -> new Effect() {
                    private long hurtAt;

                    @Override public void onBattleStart(Fighter self) { hurtAt = Combat.now(); }

                    @Override public void onHurt(Fighter self, DamageInfo d) { hurtAt = Combat.now(); }

                    @Override public void onTick(Fighter self) { // 0.25초마다
                        if (Combat.now() - hurtAt >= 80) self.heal(self.maxHp() * 0.015 / 4);
                    }
                });
        AccessoriesB.add(COMMON, "studded_gauntlets", "징 박힌 건틀릿").tag(Tag.TANK).stat(DEFENSE, 6)
                .effect("공격이나 스킬에 맞으면\n3초 동안 방어력 +5", () -> new Effect() {
                    @Override public void onHurt(Fighter self, DamageInfo d) {
                        if (d.isDirect()) self.buff("studded_gauntlets", DEFENSE, 5, 3, 1);
                    }
                });
        AccessoriesB.add(COMMON, "bone_armor", "뼈 갑옷").tag(Tag.TANK).stat(DEFENSE, 5).stat(MAX_HP, 30)
                .effect("공격이나 스킬에 맞으면 때린 적에게\n기본 피해의 15%(0.5초마다)", thorns("bone_armor", 0.15));
        AccessoriesB.add(COMMON, "shepherd_cloak", "양치기의 망토").tag(Tag.VITALITY).stat(MAX_HP, 65)
                .effect("전투가 시작되면 10초 동안\n최대 체력의 7% 보호막", () -> new Effect() {
                    @Override public void onBattleStart(Fighter self) { self.addShield(self.maxHp() * 0.07, 10); }
                });
    }

    private static void uncommon() {
        AccessoriesB.add(UNCOMMON, "scale_mail", "비늘 갑옷").tag(Tag.TANK).stat(DEFENSE, 8).stat(MAX_HP, 90);
        AccessoriesB.add(UNCOMMON, "knight_cuirass", "기사의 흉갑").tag(Tag.TANK).stat(DEFENSE, 14);

        AccessoriesB.add(UNCOMMON, "bear_hide", "곰 가죽 외투").tag(Tag.VITALITY).stat(MAX_HP, 115)
                .effect("체력이 35% 이하면\n받는 피해 -15%", () -> new Effect() {
                    @Override public void onTaking(Fighter self, DamageInfo d) { if (self.hpRatio() <= 0.35) d.multiply(0.85); }
                });
        AccessoriesB.add(UNCOMMON, "warden_mail", "감시자의 사슬갑옷").tag(Tag.TANK).stat(DEFENSE, 8).stat(MAX_HP, 45)
                .effect("기절하거나 빙결된 동안\n받는 피해 -35%", () -> new Effect() {
                    @Override public void onTaking(Fighter self, DamageInfo d) { if (self.has(Status.STUN)) d.multiply(0.65); }
                });
        AccessoriesB.add(UNCOMMON, "spiked_armor", "가시 갑옷").tag(Tag.TANK).stat(DEFENSE, 9).stat(MAX_HP, 40)
                .effect("공격이나 스킬에 맞으면 때린 적에게\n기본 피해의 30%(0.5초마다)", thorns("spiked_armor", 0.3));
        AccessoriesB.add(UNCOMMON, "duelist_vest", "결투가의 조끼").tag(Tag.TANK).stat(DEFENSE, 7).stat(MAX_HP, 60)
                .effect("치명타로 받는 피해 -20%", less(20, d -> d.crit));
        AccessoriesB.add(UNCOMMON, "furlined_armor", "털안감 갑옷").tag(Tag.VITALITY).stat(DEFENSE, 5).stat(MAX_HP, 80)
                .effect("상태이상으로 받는 피해 -25%\n(출혈 폭발, 빙결 해제 포함)",
                        less(25, d -> d.kind == DamageInfo.Kind.DOT || d.flat && d.element != null));
        AccessoriesB.add(UNCOMMON, "guardian_tabard", "수호자의 휘장").tag(Tag.TANK).stat(DEFENSE, 7).stat(MAX_HP, 60)
                .effect("공격이나 스킬 한 번의 피해를\n50% 줄인다(5초마다)", () -> new Effect() {
                    @Override public void onTaking(Fighter self, DamageInfo d) {
                        if (d.isDirect() && self.ready("guardian_tabard", 5)) d.multiply(0.5);
                    }
                });
        AccessoriesB.add(UNCOMMON, "medic_vest", "위생병의 조끼").tag(Tag.VITALITY).stat(MAX_HP, 110)
                .effect("전투당 한 번, 체력이\n50% 이하가 되면 최대 체력의 10% 회복", () -> new Effect() {
                    @Override public void onHurt(Fighter self, DamageInfo d) {
                        if (self.hp() > 0 && self.hpRatio() <= 0.5 && self.ready("medic_vest", ONCE_PER_BATTLE)) self.heal(self.maxHp() * 0.1);
                    }
                });
    }

    private static void rare() {
        AccessoriesB.add(RARE, "plate_armor", "판금 갑옷").tag(Tag.TANK).stat(DEFENSE, 12).stat(MAX_HP, 130);

        AccessoriesB.add(RARE, "obsidian_armor", "흑요석 갑옷").tag(Tag.TANK).stat(DEFENSE, 14)
                .effect("한 번에 최대 체력의 15%를 넘게\n받는 피해는 넘는 만큼을 40% 줄인다\n(방어력을 빼기 전 기준)", () -> new Effect() {
                    @Override public void onTaking(Fighter self, DamageInfo d) {
                        double line = self.maxHp() * 0.15;
                        if (d.amount > line) d.amount = line + (d.amount - line) * 0.6;
                    }
                });
        AccessoriesB.add(RARE, "turtle_shell", "거북 등껍질").tag(Tag.TANK).stat(DEFENSE, 12).stat(MAX_HP, 70)
                .effect("1.5초 동안 공격하지 않으면\n다음 공격까지 받는 피해 -25%", () -> new Effect() {
                    private long swungAt;

                    @Override public void onBattleStart(Fighter self) { swungAt = Combat.now(); }

                    @Override public void onSwing(Fighter self, Swing swing) { swungAt = Combat.now(); }

                    @Override public void onSkill(Fighter self) { swungAt = Combat.now(); }

                    @Override public void onTaking(Fighter self, DamageInfo d) { if (Combat.now() - swungAt >= 30) d.multiply(0.75); }
                });
        AccessoriesB.add(RARE, "troll_hide", "트롤 가죽").tag(Tag.VITALITY).stat(MAX_HP, 160)
                .effect("초당 최대 체력의 0.8% 회복", () -> new Effect() {
                    @Override public void onTick(Fighter self) { self.heal(self.maxHp() * 0.008 / 4); }
                });
        AccessoriesB.add(RARE, "runic_armor", "룬 갑옷").tag(Tag.TANK).stat(DEFENSE, 10).stat(MAX_HP, 80)
                .effect("스킬로 받는 피해 -20%", less(20, d -> d.kind == DamageInfo.Kind.SKILL));
        AccessoriesB.add(RARE, "mirror_plate", "거울 판금").tag(Tag.TANK).stat(DEFENSE, 11).stat(MAX_HP, 80)
                .effect("공격이나 스킬로 받은 피해의\n10%를 때린 적에게 돌려준다", () -> new Effect() {
                    @Override public void onHurt(Fighter self, DamageInfo d) {
                        if (d.source == null || !d.isDirect()) return;
                        DamageInfo back = new DamageInfo(self, d.source, DamageInfo.Kind.EFFECT, d.amount * 0.1);
                        back.flat = true;
                        Combat.deal(back);
                    }
                });
        AccessoriesB.add(RARE, "sentinel_armor", "파수꾼의 갑옷").tag(Tag.TANK).stat(DEFENSE, 9).stat(MAX_HP, 80)
                .effect("공격이나 스킬에 맞을 때마다\n4초 동안 방어력 +2(최대 5중첩)", () -> new Effect() {
                    @Override public void onHurt(Fighter self, DamageInfo d) {
                        if (d.isDirect()) self.buff("sentinel_armor", DEFENSE, 2, 4, 5);
                    }
                });
    }

    private static void legendary() {
        AccessoriesB.add(LEGENDARY, "dragonscale_armor", "용비늘 갑옷").tag(Tag.TANK).stat(DEFENSE, 18).stat(MAX_HP, 220);

        AccessoriesB.add(LEGENDARY, "colossus_plate", "거신의 판금").tag(Tag.TANK).stat(DEFENSE, 13).stat(MAX_HP, 150)
                .effect("잃은 체력 10%마다\n받는 피해 -3%(최대 -24%)", () -> new Effect() {
                    @Override public void onTaking(Fighter self, DamageInfo d) {
                        d.multiply(1 - Math.min(0.24, 0.03 * Math.floor(self.missingHpRatio() * 10)));
                    }
                });
        AccessoriesB.add(LEGENDARY, "immortal_armor", "불멸의 갑주").tag(Tag.TANK).stat(DEFENSE, 13).stat(MAX_HP, 140)
                .effect("전투당 한 번, 체력이 35% 이하가 되면\n3초 동안 받는 피해 -60%", () -> new Effect() {
                    private long until;

                    @Override public void onBattleStart(Fighter self) { until = 0; }

                    @Override public void onHurt(Fighter self, DamageInfo d) {
                        if (self.hp() > 0 && self.hpRatio() <= 0.35 && self.ready("immortal_armor", ONCE_PER_BATTLE)) until = Combat.now() + 60;
                    }

                    @Override public void onTaking(Fighter self, DamageInfo d) { if (Combat.now() < until) d.multiply(0.4); }
                });
        AccessoriesB.add(LEGENDARY, "saint_robe", "성자의 예복").tag(Tag.VITALITY).stat(DEFENSE, 5).stat(MAX_HP, 200)
                .effect("전투 중 8초마다 6초 동안\n최대 체력의 10% 보호막", () -> new Effect() {
                    private boolean fighting;

                    @Override public void onBattleStart(Fighter self) { fighting = true; }

                    @Override public void onBattleEnd(Fighter self) { fighting = false; }

                    @Override public void onTick(Fighter self) {
                        if (fighting && self.ready("saint_robe", 8)) self.addShield(self.maxHp() * 0.1, 6);
                    }
                });
    }
}
