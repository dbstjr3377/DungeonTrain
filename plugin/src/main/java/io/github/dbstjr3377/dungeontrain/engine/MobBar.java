package io.github.dbstjr3377.dungeontrain.engine;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.ShadowColor;

/** 머리 위 체력바. 테두리까지 몬스터는 36x6, 플레이어는 그 1.5배인 54x9. 빨강은 체력, 주황은 방금 잃은 체력, 검정은 빈 칸. */
public final class MobBar {
    private static final Key FONT = Key.key("dungeontrain", "mob_bar"), SPACE = Key.key("dungeontrain", "hud_space");
    private final String kind;
    private final int width;

    private final Trail trail = new Trail();
    private int hp = -1, lost;

    public MobBar() { this(false); }

    MobBar(boolean big) {
        kind = big ? "big_" : "mob_";
        width = big ? 52 : 34;
    }

    /** 체력 비율을 알려준다. 새로 그려야 하면 true. 주황은 화면 체력바와 같은 식으로 줄어든다. */
    public boolean update(double ratio, long now) {
        trail.update(ratio, 1, now);
        int want = Math.clamp((int) Math.ceil(width * ratio), 0, width), end = Math.clamp((int) Math.ceil(width * trail.at(now)), want, width);
        if (want == hp && end == lost) return false;
        hp = want;
        lost = end;
        return true;
    }

    public Component text() {
        TextComponent.Builder b = Component.text().shadowColor(ShadowColor.none());
        piece(b, kind + "cap");
        run(b, kind + "hp_", hp);
        run(b, kind + "lost_", lost - hp);
        run(b, kind + "empty_", width - lost);
        piece(b, kind + "cap");
        return b.build();
    }

    private static void run(TextComponent.Builder b, String kind, int n) {
        for (int w = 32; w > 0; w >>= 1) if ((n & w) != 0) piece(b, kind + w);
    }

    /** 조각 뒤에 붙는 한 칸을 되돌려 틈 없이 잇는다. */
    private static void piece(TextComponent.Builder b, String name) {
        b.append(Component.text(HudOverlay.glyph(name)).font(FONT)).append(Component.text("\uF810").font(SPACE));
    }
}
