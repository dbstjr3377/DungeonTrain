package io.github.dbstjr3377.dungeontrain.sim;

import io.github.dbstjr3377.dungeontrain.core.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 장비 한 벌. 주무기 2, 보조무기 1, 장신구 8, 증강 3(실버, 골드, 프리즘 하나씩). 빈 칸은 null. */
final class Build {
    static final int ACC = 8, AUG = 3, SIZE = 3 + ACC + AUG;
    /** 식사를 얼마나 했는지. 1이면 8번. */
    static double meals = 1;
    /** 0 주무기, 1 두 번째 무기, 2 보조무기, 3~10 장신구, 11~13 증강. */
    final String[] id;

    Build(String[] id) { this.id = id; }

    static Build parse(String s) {
        String[] a = Arrays.copyOf(s.split(",", -1), SIZE);
        for (int i = 0; i < SIZE; i++) if (a[i] != null && (a[i].isEmpty() || a[i].equals("-"))) a[i] = null;
        return new Build(a);
    }

    Build with(int slot, String what) {
        String[] a = id.clone();
        a[slot] = what;
        return new Build(a);
    }

    boolean has(String x) { return Arrays.asList(id).contains(x); }

    @Override public String toString() {
        List<String> l = new ArrayList<>();
        for (String s : id) l.add(s == null ? "-" : s);
        return String.join(",", l);
    }

    /** 한 판에서 나올 만한 구성인지: 장신구는 전설 3개, 희귀 3개까지. 무기는 전설 1개까지. 같은 것은 하나만. */
    boolean legal() {
        int legend = 0, rare = 0;
        for (int i = 0; i < SIZE; i++)
            for (int j = i + 1; j < SIZE; j++) if (id[i] != null && id[i].equals(id[j])) return false;
        for (int i = 3; i < 3 + ACC; i++) {
            if (id[i] == null) continue;
            Rarity r = Registry.item(id[i]).rarity;
            if (r == Rarity.LEGENDARY) legend++;
            if (r == Rarity.RARE) rare++;
        }
        boolean two = id[0] != null && id[1] != null && Registry.item(id[0]).rarity == Rarity.LEGENDARY
                && Registry.item(id[1]).rarity == Rarity.LEGENDARY;
        return legend <= 3 && rare <= 3 && !two;
    }

    Fighter fighter(SimPlayer p, int team) {
        Fighter f = new Fighter(p, team, 2, ACC);
        f.money = 1000;
        for (int i = 0; i < 2; i++) if (id[i] != null) f.weapons[i] = new ItemInstance(Registry.item(id[i]));
        if (id[2] != null) f.offhand[0] = new ItemInstance(Registry.item(id[2]));
        for (int i = 0; i < ACC; i++) if (id[3 + i] != null) f.accessories[i] = new ItemInstance(Registry.item(id[3 + i]));
        for (int i = 0; i < AUG; i++) if (id[3 + ACC + i] != null) f.augments.add(Registry.augment(id[3 + ACC + i]));
        Content.MEALS.forEach((k, v) -> f.permanent.put(k, v * meals));
        return f;
    }
}
