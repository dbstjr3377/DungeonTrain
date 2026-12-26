package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.Skill;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

/**
 * 던그리드식 툴팁. 이름 1배, 종류와 스킬 이름 0.7배, 나머지 0.5배.
 * 좌표는 툴팁 왼쪽 위가 (0, 0)이다. 가로는 반 칸 단위(half)로 센다. 폰트와 그림은 plugin/tools/gen_tooltip.py가 만든다.
 */
final class Tooltip {
    static final Key STYLE = Key.key("dungeontrain", "item");
    private static final int MIN_WIDTH = 150, ROW = 8, ICON_SPACE = 31, SIDE_SPACE = 27;
    private static final int[] PANEL_HEIGHTS = {36, 46, 56};
    private static final TextColor SKILL_NAME = TextColor.color(0xFFE14D);

    private record Glyph(String text, int width) {}

    private static final Map<Integer, Integer> WIDTHS = new HashMap<>();
    private static final Map<String, Glyph> IMAGES = new HashMap<>();

    static {
        read("/tip_widths.properties").forEach((w, codes) -> {
            for (String c : codes.toString().split(",")) WIDTHS.put(Integer.parseInt(c, 16), Integer.parseInt(w.toString()));
        });
        read("/tip_glyphs.properties").forEach((name, v) -> {
            String[] a = v.toString().split(",");
            IMAGES.put(name.toString(), new Glyph(Character.toString(Integer.parseInt(a[0], 16)), Integer.parseInt(a[1])));
        });
    }

    /** 한 줄. 쓸 때마다 커서를 옮긴다. */
    private static final class Line {
        final TextComponent.Builder out = Component.text().decoration(TextDecoration.ITALIC, false).shadowColor(ShadowColor.none());
        int cursor;

        void move(int to) {
            int d = to - cursor;
            if (d == 0) return;
            StringBuilder s = new StringBuilder();
            int n = Math.abs(d);
            if ((n & 1) != 0) s.append(d > 0 ? '\uf820' : '\uf821');
            n >>= 1;
            for (int i = 0; n > 0; i++, n >>= 1) if ((n & 1) != 0) s.append((char) ((d > 0 ? 0xF800 : 0xF810) + i));
            out.append(Component.text(s.toString(), Style.style().font(font("hud_space")).build()));
            cursor = to;
        }
    }

    private final List<Line> lines = new ArrayList<>();
    private final int width;
    /** 다음 0.5배 글자의 기준선. 폰트를 다섯 벌만 두려고 늘 홀수로 맞춘다. */
    private int baseline = 23;

    Tooltip(String name, TextColor color, String category) {
        width = Math.max(MIN_WIDTH, dots(name) + 12 + mid(category));
        text(0, 0, "tip_title", 1, name, color);
        text(0, (width - mid(category)) * 2, "tip_mid_5", 0.7, category, NamedTextColor.WHITE);
    }

    private static Properties read(String path) {
        Properties p = new Properties();
        try (Reader r = new InputStreamReader(Tooltip.class.getResourceAsStream(path), StandardCharsets.UTF_8)) {
            p.load(r);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return p;
    }

    private static Key font(String name) { return Key.key("dungeontrain", name); }

    /** 1배에서의 폭. */
    private static int dots(String s) { return s.codePoints().map(c -> WIDTHS.getOrDefault(c, 14)).sum(); }

    /** 0.7배에서의 폭. */
    private static int mid(String s) { return (int) Math.ceil(dots(s) * 0.7); }

    private Line line(int i) {
        while (lines.size() <= i) lines.add(new Line());
        return lines.get(i);
    }

    private void text(int line, int x, String font, double scale, String s, TextColor c) {
        Line l = line(line);
        l.move(x);
        l.out.append(Component.text(s, Style.style().font(font(font)).color(c).build()));
        l.cursor += (int) Math.round(dots(s) * scale * 2);
    }

    /** 0.5배 글자. 첫 줄 뒤에는 2칸이 더 떨어져 있다. */
    private void half(int x, int base, String s, TextColor c) {
        int d = base - 9;
        text(d / 10, x, "tip_half_" + d % 10, 0.5, s, c);
    }

    private void image(int line, int x, String name) {
        Glyph g = IMAGES.get(name);
        if (g == null) return;
        Line l = line(line);
        l.move(x * 2);
        l.out.append(Component.text(g.text, Style.style().font(font("tip_image")).color(NamedTextColor.WHITE).build()));
        l.cursor += (g.width + 1) * 2;
    }

    /** 0.5배 한 줄. 길면 나눈다. */
    Tooltip row(String s, TextColor c) {
        for (String t : wrap(s, width)) {
            half(0, baseline, t, c);
            baseline += ROW;
        }
        return this;
    }

    /** "이름 : 값" 한 줄. */
    Tooltip pair(String label, String value, TextColor valueColor) {
        half(0, baseline, label + " : ", NamedTextColor.WHITE);
        half(dots(label + " : "), baseline, value, valueColor);
        baseline += ROW;
        return this;
    }

    Tooltip gap() {
        baseline += 4;
        return this;
    }

    /** 스킬 칸: 왼쪽 아이콘, 이름과 설명, 오른쪽 위 키, 그 아래 쿨타임. */
    Tooltip skill(String icon, Skill s) {
        // 배경은 바로 윗줄에 그린다. 같은 줄에 그리면 글자와 겹치는 순서가 보장되지 않는다.
        int first = Math.max(2, Math.ceilDiv(baseline - 4, 10));
        int top = first * 10 + 2;
        List<String> desc = wrap(s.description(), width - ICON_SPACE - SIDE_SPACE);
        int height = PANEL_HEIGHTS[PANEL_HEIGHTS.length - 1];
        for (int h : PANEL_HEIGHTS) if (h >= 21 + (desc.size() - 1) * ROW + 5) { height = h; break; }
        for (int w = width, x = 0, bit = 128; bit > 0; bit >>= 1)
            while (w >= bit) {
                image(first - 1, x, "panel_" + bit + "_" + height);
                x += bit;
                w -= bit;
            }
        image(first, 3, icon);
        text(first, ICON_SPACE * 2, "tip_mid_5", 0.7, s.name(), SKILL_NAME);
        for (int i = 0; i < desc.size(); i++) half(ICON_SPACE * 2, top + 21 + i * ROW, desc.get(i), NamedTextColor.WHITE);

        String key = "key_" + s.key().name().toLowerCase();
        image(first, width - 3 - IMAGES.get(key).width, key);
        double cd = s.cooldownSeconds();
        String sec = (cd == Math.rint(cd) ? String.valueOf((long) cd) : String.valueOf(cd)) + ")";
        int x = width - 3 - (dots(sec) + 1) / 2;
        half(x * 2, top + 25, sec, NamedTextColor.WHITE);
        image(first, x - 8, "cooldown");
        half((x - 8) * 2 - dots("("), top + 25, "(", NamedTextColor.WHITE);
        baseline = top + height + 5;
        if (baseline % 2 == 0) baseline++;
        return this;
    }

    /** 첫 줄은 아이템 이름, 나머지는 설명. */
    List<Component> build() {
        line((baseline - ROW - 2) / 10); // 아래 여백
        return lines.stream().map(l -> (Component) l.out.build()).toList();
    }

    private static List<String> wrap(String s, int width) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : s.split(" ")) {
            if (!cur.isEmpty() && dots(cur + " " + word) > width * 2) {
                out.add(cur.toString());
                cur.setLength(0);
            }
            if (!cur.isEmpty()) cur.append(' ');
            cur.append(word);
        }
        out.add(cur.toString());
        return out;
    }

    /** 메뉴 버튼처럼 배치가 필요 없는 글: 이름 0.7배, 설명 0.5배. */
    static Component plain(Component c, boolean title) {
        return Component.text().font(font(title ? "tip_mid_1" : "tip_half_0")).decoration(TextDecoration.ITALIC, false)
                .shadowColor(ShadowColor.none()).append(c).build();
    }
}
