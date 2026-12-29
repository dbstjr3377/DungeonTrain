package io.github.dbstjr3377.dungeontrain.sim;

import io.github.dbstjr3377.dungeontrain.core.*;
import io.github.dbstjr3377.dungeontrain.ui.Foods;
import io.github.dbstjr3377.dungeontrain.ui.Rewards;
import java.util.*;

/**
 * 몬스터 방을 건너뛴 판. 스테이지마다 나올 보상을 게임의 보상 코드로 뽑아 전략대로 고르고, 정한 라운드에서 결투만 한다.
 * 전략 = 모으는 태그 하나 + 끼려는 갑옷 수. 보상을 모두 챙기고 몬스터에게 맞지 않는 것은 아니라고 본다(안 맞기 상자는 절반만 받는다).
 */
final class Rounds {
    static final int[] DUELS = {2, 4, 5, 6};
    static final int[] LIMITS = {0, 1, 2, 3, 4, 6, 8};
    private final Random r;

    Rounds(Random r) { this.r = r; }

    final class Player {
        final Tag tag = Tag.values()[r.nextInt(Tag.values().length)];
        final int limit = LIMITS[r.nextInt(LIMITS.length)];
        final Fighter f = new Fighter(SimWorld.make(SimPlayer.class), 0, 2, Build.ACC);
        final Pilot.Style style = Pilot.Style.ALL[r.nextInt(4)];

        Player() {
            f.onDrop = i -> {};
            List<ItemDef> w = new ArrayList<>(Registry.weapons().stream().filter(d -> d.rarity == Rarity.COMMON).toList());
            Collections.shuffle(w, r);
            f.weapons[0] = new ItemInstance(best(w.subList(0, 3)));
        }

        /** 갑옷은 목표 수까지는 먼저 찾고, 넘으면 끼지 않는다. 방어와 체력 태그 전략이 아니면 다른 방어 장신구는 태그 없는 것으로 친다. */
        double score(ItemDef d, int armors) {
            double s = d.rarity.ordinal() * 1.6 + r.nextDouble() * 0.6;
            if (Defense.ARMOR.contains(d.id)) return armors < limit ? s + 3 : -5;
            if (d.tags.contains(tag)) s += 2;
            for (Tag t : d.tags) if (t != tag) s += Math.min(1, 0.25 * f.countTag(t));
            return s;
        }

        int armors() { return (int) Arrays.stream(f.accessories).filter(i -> i != null && Defense.ARMOR.contains(i.def.id)).count(); }

        double worth(ItemInstance i) {
            boolean a = Defense.ARMOR.contains(i.def.id);
            return score(i.def, a ? armors() - 1 : armors()) + 0.8 * i.level;
        }

        ItemDef best(List<ItemDef> l) {
            int n = armors();
            ItemDef b = null;
            double v = -100;
            for (ItemDef d : l) {
                double s = score(d, n);
                if (s > v) { v = s; b = d; }
            }
            return b;
        }

        /** 빈 칸에 끼거나 제일 못한 것과 바꾼다. 남는 것은 판다. */
        void gain(ItemDef d) {
            if (d == null) return;
            ItemInstance now = new ItemInstance(d);
            ItemInstance[] slots = f.slotsFor(d);
            int at = -1;
            double low = score(d, armors());
            if (low < -1) { f.money += now.sellPrice(); return; }
            for (int i = 0; i < slots.length; i++) if (slots[i] == null) { slots[i] = now; f.refresh(); return; }
            for (int i = 0; i < slots.length; i++) {
                double w = worth(slots[i]);
                if (w < low) { low = w; at = i; }
            }
            if (at < 0) { f.money += now.sellPrice(); return; }
            f.money += slots[at].sellPrice();
            slots[at] = now;
            f.refresh();
        }

        void eat(int stage) {
            for (int k = 0; k < 2; k++) {
                List<Foods.Food> l = Foods.ALL.stream().filter(x -> !x.special()).toList();
                Foods.Food a = l.get(r.nextInt(l.size()));
                int price = (int) (a.price() * (1 + Foods.PRICE_PER_STAGE * (stage - 1)));
                if (f.money < price) return;
                f.money -= price;
                a.stats().forEach((s, v) -> f.permanent.merge(s, v * (1 + Foods.STAT_PER_STAGE * (stage - 1)), Double::sum));
            }
        }

        void stage(int s) {
            f.recalc();
            f.money += (int) (37 * (4.5 + s) + 5 * (40 + 15 * s) + 40 + 10 * s);
            for (int i = 0; i < 5; i++) for (ItemDef d : Rewards.random(f, s, r.nextInt(100) < 40 ? 2 : 1)) gain(d); // 방 상자
            eat(s);
            for (ItemDef d : Rewards.random(f, s, 3)) // 상점
                if (f.money >= d.rarity.price && score(d, armors()) > 3) { f.money -= d.rarity.price; gain(d); }
            if (r.nextInt(3) > 0) gain(best(Rewards.recommended(f, s))); // 7번 방은 대개 아이템 하나쯤
            for (int i = 0; i < 2; i++) gain(best(Rewards.recommended(f, s))); // 보스
            if (r.nextBoolean()) gain(best(Rewards.random(f, s, 3))); // 안 맞기 상자
            ItemInstance up = f.weapons[0]; // 휴식: 강화
            for (ItemInstance i : f.weapons) if (i != null && i.def.rarity.ordinal() >= up.def.rarity.ordinal() && i.level < 5) up = i;
            if (up.level < 5) up.level++;
            if (s % 2 == 1 && f.augments.size() < 4) augment(s);
            f.refresh();
            f.recalc();
        }

        void augment(int s) {
            double silver = Math.max(5, 80 - s * 14), gold = 20 + s * 6, prism = Math.max(0, s * 5 - 2), x = r.nextDouble() * (silver + gold + prism);
            AugmentDef.Tier t = AugmentDef.Tier.values()[x < silver ? 0 : x < silver + gold ? 1 : 2];
            List<AugmentDef> l = new ArrayList<>(Registry.augments().stream().filter(a -> a.tier == t && !f.augments.contains(a)).toList());
            Collections.shuffle(l, r);
            l = l.subList(0, Math.min(3, l.size()));
            l.sort(Comparator.comparingDouble(a -> -(a.tags.contains(tag) ? 3 : 0) - a.tags.stream().mapToDouble(q -> 0.3 * f.countTag(q)).sum() - r.nextDouble()));
            f.addAugment(l.getFirst());
        }

        List<String> ids() {
            List<String> l = new ArrayList<>();
            for (ItemInstance i : f.equipped()) l.add(i.def.id);
            for (AugmentDef a : f.augments) l.add(a.id);
            return l;
        }
    }

    static List<String> run(int shard) {
        List<String> out = new ArrayList<>();
        int games = Integer.getInteger("sim.games", 1500);
        Rounds rounds = new Rounds(new Random(500 + shard));
        for (int g = 0; g < games; g++) {
            Player[] p = {rounds.new Player(), rounds.new Player()};
            int next = 0;
            for (int s = 1; s <= 6; s++) {
                for (Player x : p) x.stage(s);
                if (next < DUELS.length && DUELS[next] == s) {
                    next++;
                    Fight.Duel d = Fight.duel(p[0].f, p[0].style, p[1].f, p[1].style);
                    for (int i = 0; i < 2; i++) {
                        Fighter f = p[i].f;
                        StringBuilder stats = new StringBuilder();
                        for (Stat t : Stat.values()) stats.append(t.name()).append('=').append(Math.round(f.stat(t) * 10) / 10.0).append(' ');
                        out.add(String.join("\t", "" + s, p[i].tag.label, "" + p[i].limit, "" + p[i].armors(), d.winner() < 0 ? "0.5" : d.winner() == i ? "1" : "0",
                                "" + d.seconds(), "" + (i == 0 ? d.hp0() : d.hp1()), "" + Math.round(f.maxHp()), "" + Math.round(f.defense() * 10) / 10.0,
                                String.join(",", p[i].ids()), stats.toString().trim(), shard + "-" + g));
                    }
                }
            }
        }
        return out;
    }
}
