package io.github.dbstjr3377.dungeontrain.engine;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.ShadowColor;

/** 몬스터와 플레이어 머리 위 체력바(테두리까지 36x6). 빨강은 체력, 주황은 방금 잃은 체력, 검정은 빈 칸. */
public final class MobBar {
    private static final Key FONT = Key.key("dungeontrain", "mob_bar"), SPACE = Key.key("dungeontrain", "hud_space");
    private static final int WIDTH = 34;
    /** 맞고 나서 주황이 줄기 시작할 때까지와, 한 번 줄일 때마다의 간격(틱). */
    private static final int WAIT = 6, STEP = 2;

    private int hp = -1, lost;
    private long moveAt;

    /** 체력 비율을 알려준다. 새로 그려야 하면 true. */
    public boolean update(double ratio, long now) {
        int want = Math.clamp((int) Math.ceil(WIDTH * ratio), 0, WIDTH);
        boolean changed = want != hp;
        if (hp < 0 || want > lost) lost = want;
        if (want < hp) moveAt = now + WAIT;
        hp = want;
        if (lost > hp && now >= moveAt) {
            lost -= Math.max(1, (lost - hp + 1) / 2);
            moveAt = now + STEP;
            changed = true;
        }
        return changed;
    }

    public Component text() {
        TextComponent.Builder b = Component.text().shadowColor(ShadowColor.none());
        piece(b, "mob_cap");
        run(b, "mob_hp_", hp);
        run(b, "mob_lost_", lost - hp);
        run(b, "mob_empty_", WIDTH - lost);
        piece(b, "mob_cap");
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
