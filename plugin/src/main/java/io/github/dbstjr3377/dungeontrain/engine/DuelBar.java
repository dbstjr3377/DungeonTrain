package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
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

    private static final class View {
        final List<? extends Combatant> foes;
        final BossBar bar = BossBar.bossBar(Component.empty(), 0, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
        Player shownTo;
        Combatant target;
        final Trail lost = new Trail();
        double combo;
        long comboAt = -COMBO_SHOWN;
        /** 결투가 끝난 뒤 사라질 틱과 그때 남은 체력. 아직이면 0. */
        long endAt;
        double endHp;

        View(List<? extends Combatant> foes) { this.foes = foes; }

        void aim(Combatant f) {
            if (target == f) return;
            target = f;
            lost.reset(f.hp());
            combo = 0;
        }
    }

    private static final Map<UUID, View> VIEWS = new HashMap<>();

    private DuelBar() {}

    /** 결투나 보스전이 시작될 때 부른다. 상대가 여럿이면 마지막으로 때린 상대를 보여준다. */
    public static void show(Fighter viewer, List<? extends Combatant> foes) {
        forget(viewer.uuid);
        View v = new View(foes);
        v.aim(foes.getFirst());
        VIEWS.put(viewer.uuid, v);
    }

    /** 싸움이 끝났을 때, 쓰러진 사람을 일으키기 전에 부른다. 그 순간의 체력으로 멈췄다가 사라진다. */
    public static void finish(Fighter viewer, int ticks) {
        View v = VIEWS.get(viewer.uuid);
        if (v == null) return;
        v.endHp = health(v.target);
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
            Combatant foe = d.target;
            View v = VIEWS.get(self.uuid);
            if (v == null || v.endAt != 0 || !v.foes.contains(foe)) return;
            long now = Combat.now();
            if (d.kind != DamageInfo.Kind.DOT) v.aim(foe);
            if (v.target != foe) return;
            if (now - v.comboAt > COMBO_TICKS) {
                v.combo = 0;
                v.comboAt = now;
            }
            v.combo += d.amount;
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
        if (v.target.dead && v.endAt == 0 && now - v.comboAt > COMBO_SHOWN)
            v.foes.stream().filter(x -> !x.dead).findFirst().ifPresent(v::aim);
        if (v.shownTo != p) {
            p.showBossBar(v.bar);
            v.shownTo = p;
        }

        double max = v.target.maxHp(), hp = v.endAt != 0 ? v.endHp : health(v.target);
        long time = p.getWorld().getGameTime();
        v.lost.update(hp, time);

        if (!p.hasResourcePack()) {
            v.bar.name(Component.text((v.target instanceof Fighter x ? x.name + "  " : "보스  ") + Math.round(hp) + " / " + Math.round(max)));
            return;
        }
        HudOverlay.Painter t = new HudOverlay.Painter();
        t.image(FONT, "duel_frame", LEFT, false);
        if (!(v.target instanceof Fighter foe)) t.image(FONT, "boss_skull", LEFT + 2, false);
        else if (foe.player() != null) t.head(foe.player(), LEFT + 2);
        if (v.lost.active(time)) t.live(FONT, "duel_fill", FILL, v.lost.code(max));
        if (hp > 0) t.draw(FONT, "duel_fill", FILL, false, HudOverlay.HP, HudOverlay.share(hp, max));
        if (v.combo >= 0.5 && now - v.comboAt <= COMBO_SHOWN)
            t.number(FONT, "dealt_", String.valueOf(Math.max(1, Math.round(v.combo))), FILL + WIDTH, 2, false);
        t.move(0);
        v.bar.name(t.out.build());
    }
}
