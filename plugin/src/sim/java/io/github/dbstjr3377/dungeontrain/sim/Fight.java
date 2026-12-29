package io.github.dbstjr3377.dungeontrain.sim;

import io.github.dbstjr3377.dungeontrain.core.*;
import java.util.Map;

/** 싸움 한 번. */
final class Fight {
    /** 허수아비: 식사 8번을 한 보통 플레이어. 죽을 만큼 맞으면 체력이 다시 찬다. */
    static final double DUMMY_HP = 1000, DUMMY_DEFENSE = 30;
    static final int DUEL_TICKS = 45 * 20;
    private static Source.Tally[] tallies = new Source.Tally[0];

    static {
        Combat.addListener(new Combat.Listener() {
            @Override public void onDamage(DamageInfo d) { for (Source.Tally t : tallies) t.onDamage(d); }
        });
    }

    record Hit(double at3, double at12, Map<String, Double> by) {}
    /** winner: 0, 1 또는 무승부 -1. hp는 남은 체력 비율. */
    record Duel(int winner, double seconds, double hp0, double hp1, Map<String, Double> by0) {}

    private Fight() {}

    private static SimPlayer player(int side, double x) {
        SimPlayer p = SimWorld.make(SimPlayer.class);
        p.x = x;
        SimWorld.players[side] = p;
        return p;
    }

    private static void enter(Fighter f, SimPlayer p) {
        Combat.register(f, p.id);
        f.refresh();
        f.recalc();
        f.clearTemporary();
        f.recalc();
        f.revive(1);
        f.fire(e -> e.onBattleStart(f));
    }

    private static void begin() {
        for (Combatant c : Combat.units()) Combat.unregister(((Fighter) c).uuid);
        SimWorld.scheduler.clear();
        SimWorld.tick += 1000;
        Source.now = null;
    }

    /** 빈 결투장에 혼자 세운다. */
    static Fighter alone(Build b) {
        begin();
        SimPlayer p = player(0, 0);
        Fighter f = b.fighter(p, 0);
        enter(f, p);
        return f;
    }

    private static void tick(Pilot... pilots) {
        SimWorld.tick++;
        Combat.tick();
        for (Pilot p : pilots) p.sync();
        SimWorld.scheduler.tick();
    }

    static Hit dummy(Build b, Pilot.Style style) {
        begin();
        SimPlayer me = player(0, -2.5), it = player(1, 0);
        Fighter f = b.fighter(me, 0), d = new Fighter(it, 1, 1, 1);
        d.permanent.put(Stat.MAX_HP, DUMMY_HP - Stat.MAX_HP.base);
        d.permanent.put(Stat.DEFENSE, DUMMY_DEFENSE);
        AugmentDef refill = new AugmentDef("sim_refill", "", AugmentDef.Tier.SILVER, null);
        refill.effect = () -> new Effect() {
            @Override public boolean onLethal(Fighter self, DamageInfo x) { self.setHp(self.maxHp()); return true; }
        };
        d.augments.add(refill);
        Source.Tally t = new Source.Tally(f);
        f.augments.add(t.recorder());
        tallies = new Source.Tally[] {t};
        enter(f, me);
        enter(d, it);
        Pilot p = new Pilot(f, me, style, b.has("thorn_fortress"));
        double at3 = 0;
        for (int i = 0; i < 240; i++) {
            tick(p);
            p.act(it, d);
            me.step();
            it.vx = it.vz = it.vy = 0; // 허수아비는 밀리지 않는다
            if (i == 59) at3 = t.total;
        }
        return new Hit(at3, t.total, t.result());
    }

    /** 상태이상 하나를 가득 걸었을 때의 피해. 평타는 치지 않는다. */
    static double[] status(Build b, Status s) {
        begin();
        SimPlayer me = player(0, -2.5), it = player(1, 0);
        Fighter f = b.fighter(me, 0), d = new Fighter(it, 1, 1, 1);
        f.permanent.clear();
        Source.Tally t = new Source.Tally(f);
        tallies = new Source.Tally[] {t};
        enter(f, me);
        enter(d, it);
        double hp = d.hp(), first = 0;
        d.inflict(f, s, 10, 1);
        for (int i = 0; i < (s == Status.POISON ? 19 : s == Status.CHILL || s == Status.BLEED ? 5 : 4); i++) d.inflict(f, s, 10, 1);
        for (int i = 0; i < 60; i++) {
            tick();
            if (i == 19) first = t.total;
        }
        return new double[] {first, t.total, hp};
    }

    static Duel duel(Build a, Pilot.Style sa, Build b, Pilot.Style sb) {
        return duel(p -> a.fighter(p, 0), sa, p -> b.fighter(p, 1), sb);
    }

    /** 파밍한 그대로 싸운다. 싸울 때만 새 몸으로 옮겨 원래 것은 바뀌지 않는다. */
    static Duel duel(Fighter a, Pilot.Style sa, Fighter b, Pilot.Style sb) {
        return duel(p -> copy(a, p, 0), sa, p -> copy(b, p, 1), sb);
    }

    private static Fighter copy(Fighter o, SimPlayer p, int team) {
        Fighter f = new Fighter(p, team, 2, Build.ACC);
        f.money = o.money;
        System.arraycopy(o.weapons, 0, f.weapons, 0, 2);
        f.offhand[0] = o.offhand[0];
        System.arraycopy(o.accessories, 0, f.accessories, 0, Build.ACC);
        f.augments.addAll(o.augments);
        f.permanent.putAll(o.permanent);
        return f;
    }

    private static Duel duel(java.util.function.Function<SimPlayer, Fighter> a, Pilot.Style sa, java.util.function.Function<SimPlayer, Fighter> b, Pilot.Style sb) {
        begin();
        SimPlayer[] ps = {player(0, -9), player(1, 9)};
        Fighter[] f = {a.apply(ps[0]), b.apply(ps[1])};
        Source.Tally t = new Source.Tally(f[0]);
        f[0].augments.add(t.recorder());
        tallies = new Source.Tally[] {t};
        for (int i = 0; i < 2; i++) enter(f[i], ps[i]);
        Pilot[] p = {new Pilot(f[0], ps[0], sa, thorn(f[0])), new Pilot(f[1], ps[1], sb, thorn(f[1]))};
        int i = 0;
        for (; i < DUEL_TICKS && !f[0].dead && !f[1].dead; i++) {
            tick(p);
            int first = i & 1; // 먼저 움직이는 쪽을 번갈아 바꾼다
            p[first].act(ps[1 - first], f[1 - first]);
            p[1 - first].act(ps[first], f[first]);
            ps[0].step();
            ps[1].step();
        }
        double h0 = f[0].dead ? 0 : f[0].hpRatio(), h1 = f[1].dead ? 0 : f[1].hpRatio();
        return new Duel(h0 == h1 ? -1 : h0 > h1 ? 0 : 1, i / 20.0, h0, h1, t.result());
    }

    private static boolean thorn(Fighter f) { return f.augments.stream().anyMatch(x -> x.id.equals("thorn_fortress")); }
}
