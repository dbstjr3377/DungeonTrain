package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Status;
import java.util.List;
import java.util.function.UnaryOperator;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;

/** 피해 숫자의 색, 크기, 글자 구성. */
final class DamageTextStyle {
    /** plugin/tools/gen_font.py가 만드는 외곽선 폰트. */
    private static final Key FONT = Key.key("dungeontrain", "damage");
    private static final String EMPOWER_ICON = "\ue001";
    /** 외곽선이 겹치도록 글자를 당기는 음수 폭 문자. 모든 글자 뒤에 붙인다. */
    private static final String KERN = "\ue010";

    static final TextColor NORMAL = TextColor.color(0xE86A6A);
    static final TextColor CRIT = TextColor.color(0xFFDB3B);
    static final TextColor MEGA = TextColor.color(0xFFB012);
    static final TextColor FIXED = TextColor.color(0xFFFFFF);
    static final TextColor EMPOWER = TextColor.color(0xF0C766);
    static final TextColor DODGE = TextColor.color(0xD5DEE8);

    /** 움직이는 숫자의 색 번호. core/text.vsh의 DAMAGE와 순서와 값이 같다. */
    private static final List<TextColor> MOVING = List.of(NORMAL, CRIT, MEGA, FIXED, EMPOWER, DODGE, element(Status.BURN), element(Status.POISON),
            element(Status.BLEED), element(Status.SHOCK), element(Status.CHILL));

    /** core/text.vsh가 움직여 줄 글자의 색: 빨강 0xD7은 표시, 초록은 101 + 방향 1비트 + 색 번호 4비트, 파랑은 시작 시각(250틱 안에서).
     * 셰이더가 받는 GameTime은 24000틱마다 0으로 돌아가므로 주기는 24000의 약수여야 한다. 아니면 20분 뒤부터 숫자가 보이지 않는다. */
    static TextColor moving(TextColor color, int side, long time) {
        return TextColor.color(0xD7, 0xA0 | (side > 0 ? 16 : 0) | MOVING.indexOf(color), (int) Math.floorMod(time, 250L));
    }

    /** 모든 피해 숫자에 곱하는 크기. */
    static final double SCALE = 1.7;
    private static final double MIN_SIZE = 0.09 * SCALE;
    private static final double MAX_SIZE = 0.49 * SCALE;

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

    /** 한 숫자로 합친 피해. 색은 앞에 더한 것을 따르고, 하나라도 치명타나 강화면 표시한다. hot은 숫자까지 치명타 색으로 칠할지다. weight는 직접 피해 1, 추가 효과 0.8, 지속 피해 0.65. */
    record Sum(double amount, TextColor color, boolean hot, boolean crit, boolean megaCrit, boolean empowered, double weight) {
        /** d가 null이면 다른 피해에 딸린 고정 피해. */
        static Sum of(double amount, TextColor color, DamageInfo d) {
            if (d == null) return new Sum(amount, color, false, false, false, false, 0.65);
            return new Sum(amount, color, d.crit, d.crit, d.megaCrit, d.empowered, d.isDirect() ? 1 : d.kind == DamageInfo.Kind.EFFECT ? 0.8 : 0.65);
        }

        /** 치명타여도 숫자는 속성 색 그대로 둔다. */
        Sum ownColor() { return new Sum(amount, color, false, crit, megaCrit, empowered, weight); }

        Sum plus(Sum o) {
            return o == null ? this : new Sum(amount + o.amount, color, hot || o.hot, crit || o.crit, megaCrit || o.megaCrit, empowered || o.empowered, Math.max(weight, o.weight));
        }

        /** 숫자 높이(블록, 4블록 거리 기준). */
        double size(double maxHp) {
            return Math.clamp(DamageTextStyle.size(amount, maxHp) * (megaCrit ? 1.5 : crit ? 1.25 : 1) * weight, MIN_SIZE, MAX_SIZE);
        }

        /** 나타나는 순간 커지는 배율. */
        double punch() { return megaCrit ? 2.2 : crit ? 1.9 : weight < 0.7 ? 1.2 : 1.55; }
    }

    /** 피해 숫자. label이 false면 치명타 글자를 붙이지 않는다. pack이 false면 폰트가 없는 화면이라 아이콘을 빼고 기본 글꼴로 만든다. */
    static Component number(Sum d, boolean label, boolean pack, UnaryOperator<TextColor> paint) {
        Component c = plain((int) Math.round(d.amount), paint.apply(!d.hot ? d.color : d.megaCrit ? MEGA : CRIT), pack);
        if (pack && d.empowered) c = text(EMPOWER_ICON, paint.apply(EMPOWER), true).append(c);
        if (!d.crit || !label) return c;
        return text(d.megaCrit ? "MEGACRIT!" : "CRIT!", paint.apply(d.megaCrit ? MEGA : CRIT), pack)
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
        return Math.clamp((0.085 + 0.0312 * Math.log(1 + amount / 4) + 0.09 * Math.sqrt(ratio)) * SCALE, MIN_SIZE, MAX_SIZE);
    }
}
