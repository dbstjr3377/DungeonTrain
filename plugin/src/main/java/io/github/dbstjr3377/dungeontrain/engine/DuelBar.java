package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/**
 * 결투 상대의 체력을 화면 위에 보스바처럼 보여준다. 흰 보스바의 막대는 리소스팩에서 투명하게 하고 제목 글자로 그린다.
 * 깎인 만큼 노란 막대가 남았다가 따라 줄고, 이어서 넣은 피해의 합이 오른쪽 위에 뜬다.
 */
public final class DuelBar {
    private static final Key FONT = Key.key("dungeontrain", "hud_duel");
    /** 마지막으로 때린 뒤 노란 막대가 줄기 시작할 때까지, 피해 합이 사라질 때까지의 틱. */
    private static final int TRAIL_HOLD = 12, COMBO_HOLD = 30;
    /** 쉬지 않고 때려도 이만큼 지나면 노란 막대가 줄기 시작하고 피해 합을 새로 센다. */
    private static final int COMBO_MAX = 60;
    /** 그림 왼쪽 끝의 가로 위치(가운데 기준). 막대는 머리 테두리 20칸 뒤에서 시작한다. */
    private static final int LEFT = -124, FILL = LEFT + 20, WIDTH = 220;

    private static final class View {
        final List<Fighter> foes;
        final BossBar bar = BossBar.bossBar(Component.empty(), 0, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
        Player shownTo;
        Fighter target;
        double lost, combo;
        long trailAt, comboAt, comboUntil;
        /** 결투가 끝난 뒤 사라질 틱과 그때 남은 체력. 아직이면 0. */
        long endAt;
        double endHp;

        View(List<Fighter> foes) { this.foes = foes; }

        void aim(Fighter f) {
            if (target == f) return;
            target = f;
            lost = f.hp();
            combo = 0;
        }
    }

    private static final Map<UUID, View> VIEWS = new HashMap<>();

    private DuelBar() {}

    /** 결투가 시작될 때 부른다. 상대가 여럿이면 마지막으로 때린 상대를 보여준다. */
    public static void show(Fighter viewer, List<Fighter> foes) {
        forget(viewer.uuid);
        View v = new View(foes);
        v.aim(foes.getFirst());
        VIEWS.put(viewer.uuid, v);
    }

    /** 결투가 끝났을 때, 쓰러진 사람을 일으키기 전에 부른다. 그 순간의 체력으로 멈췄다가 사라진다. */
    public static void finish(Fighter viewer, int ticks) {
        View v = VIEWS.get(viewer.uuid);
        if (v == null) return;
        v.endHp = health(v.target);
        v.endAt = Combat.now() + ticks;
    }

    static void forget(UUID uuid) {
        View v = VIEWS.remove(uuid);
        if (v != null && v.shownTo != null) v.shownTo.hideBossBar(v.bar);
    }

    static final class Hits implements Combat.Listener {
        @Override public void onDamage(DamageInfo d) {
            if (!(d.source instanceof Fighter self) || !(d.target instanceof Fighter foe)) return;
            View v = VIEWS.get(self.uuid);
            if (v == null || v.endAt != 0 || !v.foes.contains(foe)) return;
            long now = Combat.now();
            boolean dot = d.kind == DamageInfo.Kind.DOT;
            if (!dot) v.aim(foe);
            if (v.target != foe) return;
            if (now > v.comboUntil || !dot && now - v.comboAt > COMBO_MAX) {
                v.combo = 0;
                v.comboAt = now;
                v.lost = Math.min(v.lost, foe.hp() + d.amount);
            }
            v.combo += d.amount;
            // 지속 피해는 합에만 더하고, 시간은 직접 넣은 피해만 늘린다
            if (dot && now <= v.comboUntil) return;
            v.comboUntil = now + COMBO_HOLD;
            v.trailAt = now + TRAIL_HOLD;
        }
    }

    private static double health(Fighter f) { return f.dead ? 0 : Math.max(0, f.hp()); }

    static void tick(Fighter f, Player p) {
        View v = VIEWS.get(f.uuid);
        if (v == null) return;
        long now = Combat.now();
        if (v.endAt != 0 && now >= v.endAt) {
            forget(f.uuid);
            return;
        }
        if (v.target.dead && v.endAt == 0 && now > v.comboUntil)
            v.foes.stream().filter(x -> !x.dead).findFirst().ifPresent(v::aim);
        if (v.shownTo != p) {
            p.showBossBar(v.bar);
            v.shownTo = p;
        }

        double max = v.target.maxHp(), hp = v.endAt != 0 ? v.endHp : health(v.target);
        if (v.lost < hp) v.lost = hp;
        if (now > v.trailAt) v.lost = Math.max(hp, v.lost - Math.max(max * 0.01, (v.lost - hp) * 0.18));

        if (!p.hasResourcePack()) {
            v.bar.name(Component.text(v.target.name + "  " + Math.round(hp) + " / " + Math.round(max)));
            return;
        }
        HudOverlay.Painter t = new HudOverlay.Painter();
        t.image(FONT, "duel_frame", LEFT, false);
        Player foe = v.target.player();
        if (foe != null) t.head(foe, LEFT + 2);
        if (v.lost > hp) t.draw(FONT, "duel_fill", FILL, false, HudOverlay.HP_LOST, HudOverlay.share(v.lost, max));
        if (hp > 0) t.draw(FONT, "duel_fill", FILL, false, HudOverlay.HP, HudOverlay.share(hp, max));
        if (v.combo >= 0.5 && now <= v.comboUntil)
            t.number(FONT, "dealt_", String.valueOf(Math.max(1, Math.round(v.combo))), FILL + WIDTH, 2, false);
        t.move(0);
        v.bar.name(t.out.build());
    }
}
