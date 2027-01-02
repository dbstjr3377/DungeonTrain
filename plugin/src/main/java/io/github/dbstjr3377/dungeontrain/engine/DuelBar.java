package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/**
 * 결투 상대나 보스의 체력을 화면 위에 보여준다. 둘은 왼쪽 초상화(상대 얼굴, 뿔 달린 해골)만 다르다.
 * 흰 보스바의 막대는 리소스팩에서 투명하게 하고 제목 글자로 그린다.
 * 깎인 만큼 노란 막대가 남았다가 따라 줄고, 0.5초 안에 넣은 피해의 합이 오른쪽 위에 뜬다.
 */
public final class DuelBar {
    private static final Key FONT = Key.key("dungeontrain", "hud_duel");
    /** 첫 피해부터 이 틱 안에 넣은 피해를 합친다. 그 뒤의 피해는 새로 센다. */
    private static final int COMBO_TICKS = 10;
    /** 더 때리지 않으면 피해 합이 사라질 때까지의 틱(첫 피해부터). */
    private static final int COMBO_SHOWN = 24;
    /** 그림 왼쪽 끝의 가로 위치(가운데 기준). 막대는 머리 테두리 20칸 뒤에서 시작한다. */
    private static final int LEFT = -124, FILL = LEFT + 20, WIDTH = 220;

    /** 상대가 여럿이면 위아래로 쌓는다. 줄 간격은 gen_hud.py와 같다. FRAME은 그림의 폭. */
    private static final int PITCH = 23, FRAME = 249;

    /** 상대 한 명의 막대. */
    private static final class Gauge {
        final Combatant foe;
        final Trail lost = new Trail();
        double combo;
        long comboAt = -COMBO_SHOWN;
        /** 결투가 끝난 순간에 남은 체력. */
        double endHp;

        Gauge(Combatant foe) { this.foe = foe; }
    }

    private static final class View {
        final List<Gauge> gauges;
        final BossBar bar = BossBar.bossBar(Component.empty(), 0, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
        Player shownTo;
        /** 결투가 끝난 뒤 사라질 틱. 아직이면 0. */
        long endAt;

        View(List<? extends Combatant> foes) { gauges = foes.stream().map(Gauge::new).toList(); }
    }

    private static final Map<UUID, View> VIEWS = new HashMap<>();

    private DuelBar() {}

    /** 결투나 보스전이 시작될 때 부른다. 상대가 여럿이면 준 순서대로 위부터 놓는다. */
    public static void show(Fighter viewer, List<? extends Combatant> foes) {
        forget(viewer.uuid);
        VIEWS.put(viewer.uuid, new View(foes));
    }

    /** 싸움이 끝났을 때, 쓰러진 사람을 일으키기 전에 부른다. 그 순간의 체력으로 멈췄다가 사라진다. */
    public static void finish(Fighter viewer, int ticks) {
        View v = VIEWS.get(viewer.uuid);
        if (v == null) return;
        for (Gauge g : v.gauges) g.endHp = health(g.foe);
        v.endAt = Combat.now() + ticks;
    }

    /** 바로 치운다. */
    public static void forget(UUID uuid) {
        View v = VIEWS.remove(uuid);
        if (v != null && v.shownTo != null) v.shownTo.hideBossBar(v.bar);
    }

    static final class Hits implements Combat.Listener {
        @Override public void onDamage(DamageInfo d) {
            if (!(d.source instanceof Fighter self)) return;
            View v = VIEWS.get(self.uuid);
            if (v == null || v.endAt != 0) return;
            long now = Combat.now();
            for (Gauge g : v.gauges) {
                if (g.foe != d.target) continue;
                if (now - g.comboAt > COMBO_TICKS) {
                    g.combo = 0;
                    g.comboAt = now;
                }
                g.combo += d.amount;
            }
        }
    }

    private static double health(Combatant f) { return f.dead ? 0 : Math.max(0, f.hp()); }

    static void tick(Fighter f, Player p) {
        View v = VIEWS.get(f.uuid);
        if (v == null) return;
        long now = Combat.now();
        if (v.endAt != 0 && now >= v.endAt) {
            forget(f.uuid);
            return;
        }
        if (v.shownTo != p) {
            p.showBossBar(v.bar);
            v.shownTo = p;
        }

        long time = p.getWorld().getGameTime();
        boolean plain = !p.hasResourcePack();
        StringJoiner words = new StringJoiner("   |   ");
        HudOverlay.Painter t = new HudOverlay.Painter();
        int row = v.gauges.size() > 1 ? 0 : -1;
        for (Gauge g : v.gauges) {
            double max = g.foe.maxHp(), hp = v.endAt != 0 ? g.endHp : health(g.foe);
            g.lost.update(hp, max, time);
            if (plain) words.add((g.foe instanceof Fighter x ? x.name + "  " : "보스  ") + Math.round(hp) + " / " + Math.round(max));
            else draw(t, g, row, hp / max, time, now - g.comboAt <= COMBO_SHOWN);
            row++;
        }
        if (plain) {
            v.bar.name(Component.text(words.toString()));
            return;
        }
        t.move(0);
        v.bar.name(t.out.build());
    }

    /** row는 위에서부터의 줄 번호. 상대가 한 명뿐이면 -1이고, 피해 합을 막대 위에 띄운다. */
    private static void draw(HudOverlay.Painter t, Gauge g, int row, double ratio, long time, boolean combo) {
        String at = row < 0 ? "" : "row" + row + "_";
        t.image(FONT, at + "duel_frame", LEFT, false);
        if (!(g.foe instanceof Fighter foe)) t.image(FONT, "boss_skull", LEFT + 2, false);
        else if (foe.player() != null) t.head(foe.player(), LEFT + 2, Math.max(0, row) * PITCH);
        if (g.lost.active(time)) t.live(FONT, at + "duel_fill", FILL, g.lost.code());
        if (ratio > 0) t.draw(FONT, at + "duel_fill", FILL, false, HudOverlay.HP, HudOverlay.share(ratio, 1));
        if (combo && g.combo >= 0.5)
            t.number(FONT, at + "dealt_", String.valueOf(Math.max(1, Math.round(g.combo))), row < 0 ? FILL + WIDTH : LEFT + FRAME + 2, row < 0 ? 2 : 0, false);
    }
}
