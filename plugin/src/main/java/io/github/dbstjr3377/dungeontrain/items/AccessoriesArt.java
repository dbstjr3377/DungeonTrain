package io.github.dbstjr3377.dungeontrain.items;

import static io.github.dbstjr3377.dungeontrain.core.Rarity.*;
import static io.github.dbstjr3377.dungeontrain.core.Stat.*;

import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Effect;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.Status;
import io.github.dbstjr3377.dungeontrain.core.Tag;

/** 아트 세션이 먼저 만든 모델에 맞춰 능력을 붙인 장신구 6개. 수치와 능력은 임시값이다. */
public final class AccessoriesArt {
    private AccessoriesArt() {}

    public static void register() {
        AccessoriesB.add(COMMON, "brass_helmet", "황동 투구").tag(Tag.TANK).stat(DEFENSE, 3).stat(MAX_HP, 30);
        AccessoriesB.add(COMMON, "iron_pauldron", "철 어깨갑옷").tag(Tag.TANK).stat(DEFENSE, 4.5).stat(MAX_HP, 12);

        AccessoriesB.add(UNCOMMON, "chestplate", "흉갑").tag(Tag.TANK).stat(DEFENSE, 6).stat(MAX_HP, 20)
                .effect("전투가 시작되고 8초 동안\n방어력 +6", () -> new Effect() {
                    @Override public void onBattleStart(Fighter self) { self.buff("chestplate", DEFENSE, 6, 8, 1); }
                });
        AccessoriesB.add(UNCOMMON, "brass_gauntlet", "황동 건틀릿").tag(Tag.TANK, Tag.SPEED).stat(DEFENSE, 3).stat(ATTACK_SPEED, 6)
                .effect("공격이 맞으면 3초 동안\n방어력 +1.5(최대 4중첩)", () -> new Effect() {
                    @Override public void onHit(Fighter self, DamageInfo d) { self.buff("brass_gauntlet", DEFENSE, 1.5, 3, 4); }
                });
        AccessoriesB.add(UNCOMMON, "eye_pendant", "눈 펜던트").tag(Tag.CRIT).stat(CRIT_CHANCE, 7)
                .effect("공격이 맞으면 15%의 취약을\n2초 남긴다(4초마다)", () -> new Effect() {
                    @Override public void onHit(Fighter self, DamageInfo d) {
                        if (self.ready("eye_pendant", 4)) d.target.inflict(self, Status.VULNERABLE, 2, 15);
                    }
                });

        AccessoriesB.add(RARE, "gold_crown", "왕관").tag(Tag.GOLD).stat(GOLD_GAIN, 15).stat(LUCK, 10)
                .effect("가진 돈 100마다 위력 +4\n(최대 +24)", AccessoriesB.stats((self, s) -> s.add(POWER, Math.min(24, self.money / 100 * 4))));
    }
}
