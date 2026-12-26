package io.github.dbstjr3377.dungeontrain.core;

import java.util.Map;

/** 스탯 합계. 강인함만 곱으로 합친다. */
public final class StatSheet {
    private final double[] v = new double[Stat.values().length];

    public StatSheet() {
        for (Stat s : Stat.values()) v[s.ordinal()] = s.base;
    }

    public StatSheet add(Stat s, double amount) {
        if (s == Stat.TENACITY) {
            double t = v[s.ordinal()];
            v[s.ordinal()] = 100 - (100 - t) * (100 - Math.min(100, amount)) / 100;
        } else {
            v[s.ordinal()] += amount;
        }
        return this;
    }

    public void addAll(Map<Stat, Double> m, double mult) {
        m.forEach((s, a) -> add(s, a * mult));
    }

    public double get(Stat s) {
        return v[s.ordinal()];
    }
}
