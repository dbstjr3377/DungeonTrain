package io.github.dbstjr3377.dungeontrain.core;

import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;

public enum Rarity {
    COMMON("일반", NamedTextColor.WHITE, 40),
    UNCOMMON("고급", NamedTextColor.GREEN, 80),
    RARE("희귀", NamedTextColor.AQUA, 150),
    LEGENDARY("전설", NamedTextColor.GOLD, 300);

    public final String label;
    public final TextColor color;
    public final int price;

    Rarity(String label, TextColor color, int price) {
        this.label = label;
        this.color = color;
        this.price = price;
    }

    /** 스테이지가 오를수록 높은 등급이 잘 나온다. luck 1마다 고급 이상 가중치 +1%. */
    public static Rarity roll(int stage, double luck) {
        double k = 1 + luck / 100.0;
        double[] w = {
            Math.max(5, 70 - stage * 9),
            (25 + stage * 2) * k,
            (5 + stage * 4) * k,
            Math.max(0, -1 + stage * 2) * k
        };
        double r = ThreadLocalRandom.current().nextDouble(w[0] + w[1] + w[2] + w[3]);
        for (int i = 0; i < 4; i++) if ((r -= w[i]) < 0) return values()[i];
        return COMMON;
    }
}
