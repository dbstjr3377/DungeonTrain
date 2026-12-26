package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Status;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;

/** 피해 숫자의 색, 크기, 글자 구성. */
final class DamageTextStyle {
    /** plugin/tools/gen_font.py가 만드는 외곽선 폰트. */
    private static final Key FONT = Key.key("dungeontrain", "damage");
    private static final String CRIT_ICON = "\ue000";
    private static final String EMPOWER_ICON = "\ue001";
    /** 외곽선이 겹치도록 글자를 당기는 음수 폭 문자. 모든 글자 뒤에 붙인다. */
    private static final String KERN = "\ue010";

    static final TextColor NORMAL = TextColor.color(0xE86A6A);
    static final TextColor CRIT = TextColor.color(0xFFDB3B);
    static final TextColor MEGA = TextColor.color(0xFF5426);
    static final TextColor FIXED = TextColor.color(0xFFFFFF);
    static final TextColor EMPOWER = TextColor.color(0xFFB03B);
    static final TextColor DODGE = TextColor.color(0xD5DEE8);

    private static final double MIN_SIZE = 0.09;
    private static final double MAX_SIZE = 0.42;

    private DamageTextStyle() {}

    static TextColor element(Status s) {
        if (s == null) return NORMAL;
        return switch (s) {
            case BURN -> TextColor.color(0xFF9136);
            case POISON -> TextColor.color(0x63D64B);
            case BLEED -> TextColor.color(0xC4202F);
            case SHOCK -> TextColor.color(0x8C86FF);
            case CHILL -> TextColor.color(0x7CD9FF);
            default -> NORMAL;
        };
    }

    /** 피해 숫자. pack이 false면 폰트가 없는 화면이라 아이콘을 빼고 기본 글꼴로 만든다. */
    static Component number(DamageInfo d, int value, boolean pack) {
        TextColor color = d.crit ? CRIT : element(d.element);
        Component c = plain(value, color, pack);
        if (pack && d.empowered) c = text(EMPOWER_ICON, EMPOWER, true).append(c);
        if (pack && d.crit) c = text(CRIT_ICON, d.megaCrit ? MEGA : CRIT, true).append(c);
        if (!d.crit) return c;
        return text(d.megaCrit ? "MEGACRIT!" : "CRIT!", d.megaCrit ? MEGA : CRIT, pack)
                .append(Component.newline()).append(c);
    }

    static Component plain(int value, TextColor color, boolean pack) {
        return text(Integer.toString(value), color, pack);
    }

    private static Component text(String s, TextColor color, boolean pack) {
        if (!pack) return Component.text(s, color);
        StringBuilder b = new StringBuilder(s.length() * 2);
        for (int i = 0; i < s.length(); i++) b.append(s.charAt(i)).append(KERN);
        return Component.text(b.toString(), color).font(FONT);
    }

    /** 숫자 높이(블록, 4블록 거리 기준). 피해의 절대값과 대상 최대 체력에 대한 비율로 정한다. */
    static double size(double amount, double maxHp) {
        double ratio = maxHp <= 0 ? 0 : Math.min(1, amount / maxHp);
        return Math.clamp(0.085 + 0.026 * Math.log(1 + amount / 12) + 0.075 * Math.sqrt(ratio), MIN_SIZE, MAX_SIZE);
    }

    static double size(DamageInfo d, double amount) {
        double s = size(amount, d.target.maxHp()) * (d.megaCrit ? 1.5 : d.crit ? 1.25 : 1);
        if (d.kind == DamageInfo.Kind.EFFECT) s *= 0.8;
        if (d.kind == DamageInfo.Kind.DOT) s *= 0.65;
        return Math.clamp(s, MIN_SIZE, MAX_SIZE);
    }
}
