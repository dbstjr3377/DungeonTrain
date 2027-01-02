package io.github.dbstjr3377.dungeontrain.sim;

import io.github.dbstjr3377.dungeontrain.core.*;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** 피해가 어디서 나왔는지 잰다. 효과와 스킬을 감싸 실행 중인 것의 이름을 남긴다. */
final class Source {
    /** 지금 실행 중인 아이템, 증강, 스킬. null이면 평타. */
    static String now;

    private Source() {}

    static void with(String src, Runnable r) {
        String before = now;
        now = src;
        try { r.run(); } finally { now = before; }
    }

    static Supplier<Effect> wrap(String id, Supplier<Effect> e) { return e == null ? null : () -> new Tracked(id, e.get()); }

    static Skill wrap(Skill s) {
        Consumer<Fighter> in = s.cast();
        // 메아리 주문처럼 다른 효과가 스킬을 다시 쓰면 그 효과의 피해로 센다
        return new Skill(s.name(), s.cooldownSeconds(), s.description(),
                f -> with(now != null ? now : "스킬:" + s.name(), () -> in.accept(f)), s.key(), s.usable());
    }

    /** 한 사람이 준 피해의 출처별 합계. 지속 피해는 그 상태이상을 건 횟수대로 나눈다. */
    static final class Tally implements Combat.Listener {
        final Fighter self;
        final Map<String, Double> direct = new HashMap<>();
        final Map<Status, Map<String, Double>> applied = new EnumMap<>(Status.class);
        final Map<Status, Double> dot = new EnumMap<>(Status.class);
        double total;

        Tally(Fighter self) { this.self = self; }

        @Override public void onDamage(DamageInfo d) {
            if (d.source != self || d.target == self) return;
            double v = d.amount - Math.max(0, -d.target.hp()); // 남은 체력을 넘은 피해는 세지 않는다
            if (v <= 0) return;
            total += v;
            if (d.kind == DamageInfo.Kind.DOT || d.flat && d.element != null) {
                dot.merge(d.element, v, Double::sum);
                return;
            }
            double fixed = d.kind == DamageInfo.Kind.ATTACK ? Math.min(v, d.fixed) : 0;
            if (fixed > 0) direct.merge("고정 피해 스탯", fixed, Double::sum);
            direct.merge(now == null ? "평타" : now, v - fixed, Double::sum);
        }

        Map<String, Double> result() {
            Map<String, Double> m = new HashMap<>(direct);
            dot.forEach((s, v) -> {
                Map<String, Double> by = applied.getOrDefault(s, Map.of("?", 1.0));
                double sum = by.values().stream().mapToDouble(Double::doubleValue).sum();
                by.forEach((k, n) -> m.merge(k + "+" + s.label, v * n / sum, Double::sum));
            });
            return m;
        }

        /** 상태이상을 건 쪽을 센다. */
        AugmentDef recorder() {
            AugmentDef a = new AugmentDef("sim_recorder", "", AugmentDef.Tier.SILVER, null);
            a.effect = () -> new Effect() {
                @Override public void onInflict(Fighter f, Combatant t, Status s, int stacks) {
                    applied.computeIfAbsent(s, k -> new HashMap<>()).merge(now == null ? "평타" : now, s.isMark() ? 1.0 : stacks, Double::sum);
                }
            };
            return a;
        }
    }

    private record Tracked(String id, Effect in) implements Effect {
        @Override public void stats(Fighter f, StatSheet s) { in.stats(f, s); }
        @Override public void onEquip(Fighter f) { with(id, () -> in.onEquip(f)); }
        @Override public void onUnequip(Fighter f) { with(id, () -> in.onUnequip(f)); }
        @Override public void onSwing(Fighter f, Swing s) { with(id, () -> in.onSwing(f, s)); }
        @Override public void onSwingEnd(Fighter f, Swing s) { with(id, () -> in.onSwingEnd(f, s)); }
        @Override public void onDealing(Fighter f, DamageInfo d) { with(id, () -> in.onDealing(f, d)); }
        @Override public void onHit(Fighter f, DamageInfo d) { with(id, () -> in.onHit(f, d)); }
        @Override public void onTaking(Fighter f, DamageInfo d) { with(id, () -> in.onTaking(f, d)); }
        @Override public void onHurt(Fighter f, DamageInfo d) { with(id, () -> in.onHurt(f, d)); }
        @Override public boolean onLethal(Fighter f, DamageInfo d) {
            boolean[] r = new boolean[1];
            with(id, () -> r[0] = in.onLethal(f, d));
            return r[0];
        }
        @Override public void onKill(Fighter f, Combatant v) { with(id, () -> in.onKill(f, v)); }
        @Override public void onDodge(Fighter f, DamageInfo d) { with(id, () -> in.onDodge(f, d)); }
        @Override public void onSkill(Fighter f) { with(id, () -> in.onSkill(f)); }
        @Override public void onHeal(Fighter f, double v) { with(id, () -> in.onHeal(f, v)); }
        @Override public void onInflict(Fighter f, Combatant t, Status s, int n) { with(id, () -> in.onInflict(f, t, s, n)); }
        @Override public void onTick(Fighter f) { with(id, () -> in.onTick(f)); }
        @Override public void onBattleStart(Fighter f) { with(id, () -> in.onBattleStart(f)); }
        @Override public void onBattleEnd(Fighter f) { with(id, () -> in.onBattleEnd(f)); }
    }
}
