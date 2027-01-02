package io.github.dbstjr3377.dungeontrain.core;

import org.bukkit.Sound;
import org.bukkit.Particle;
import java.util.List;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

/** 전투에 참여하는 대상. 체력은 바닐라와 따로 관리한다. */
public abstract class Combatant {
    public static final class StatusState {
        public int stacks;
        public long until; // Combat.now() 기준 틱
        public long total; // 마지막으로 걸렸을 때의 전체 시간
        public Combatant source;
        /** 걸린 틱. */
        long since;
        /** 화상은 중첩마다, 감전은 하나. 초당 피해. 큰 것부터. */
        final List<Double> damage = new ArrayList<>();
        /** 취약과 약화. 건 아이템마다 %와 끝나는 틱. */
        final List<Mark> marks = new ArrayList<>();
    }

    record Mark(String origin, int percent, long until) {
    }

    /** 편. 몬스터는 {@link #MOB_SIDE}, 플레이어는 팀 번호(0부터). */
    public static final int MOB_SIDE = -1;

    protected double hp;
    protected double shield;
    protected long shieldUntil;
    public boolean dead;
    /** true이면 피해도 상태이상도 받지 않는다. */
    public boolean invulnerable;
    public final Map<Status, StatusState> statuses = new EnumMap<>(Status.class);

    public abstract LivingEntity entity();

    public abstract int side();

    public abstract double maxHp();

    public abstract double defense();

    /** 지속 피해의 기준. 플레이어는 든 무기 기본 피해, 몬스터는 공격 피해. */
    public abstract double baseDamage();

    public double tenacity() { return 0; }

    /** 체력이 0이 되었을 때. */
    protected abstract void die(DamageInfo last);

    public double hp() { return hp; }

    public double hpRatio() { return Math.max(0, hp / maxHp()); }

    public double missingHpRatio() { return 1 - hpRatio(); }

    public void setHp(double v) { hp = Math.max(0, Math.min(maxHp(), v)); }

    public double shield() { return Combat.now() < shieldUntil ? shield : 0; }

    /** 보호막을 더한다. 시간은 새로 갱신된다. */
    public void addShield(double amount, double seconds) {
        shield = shield() + amount;
        shieldUntil = Math.max(shieldUntil, Combat.now() + (long) (seconds * 20));
    }

    public double heal(double amount) {
        if (dead || amount <= 0) return 0;
        double before = hp;
        setHp(hp + amount);
        if (hp > before) Combat.healed(this, hp - before);
        return hp - before;
    }

    public Location location() { return entity().getLocation(); }

    /** 몸통 가운데 위치. 파티클용. */
    public Location center() { return entity().getLocation().add(0, entity().getHeight() / 2, 0); }

    public double distance(Combatant o) {
        if (entity().getWorld() != o.entity().getWorld()) return Double.MAX_VALUE;
        return location().distance(o.location());
    }

    // ---- 상태이상 ----

    public int stacks(Status s) {
        StatusState st = statuses.get(s);
        return st != null && st.until > Combat.now() ? st.stacks : 0;
    }

    /** 기절을 물으면 빙결도 센다. 빙결은 기절의 한 종류다. */
    public boolean has(Status s) { return stacks(s) > 0 || s == Status.STUN && stacks(Status.FREEZE) > 0; }

    /** 취약이면 받는 피해, 약화면 주는 피해에 곱하는 값. 여러 개면 모두 곱한다(25%와 40%의 취약이면 1.25 × 1.4). */
    public double markMult(Status s) {
        StatusState st = statuses.get(s);
        double mult = 1;
        if (st != null) for (Mark m : st.marks)
            if (m.until > Combat.now()) mult *= 1 + (s == Status.WEAK ? -m.percent : m.percent) / 100.0;
        return mult;
    }

    /** 지금 적용되는 취약이나 약화를 합친 %. 화면 표시용. */
    public int percent(Status s) { return (int) Math.round(Math.abs(markMult(s) - 1) * 100); }

    /** 취약과 약화를 무엇으로 걸었는지. 같으면 겹치지 않고 시간만 늘어난다. */
    protected String markOrigin() { return ""; }

    /** 보스와 플레이어. 최대 체력에 비례한 피해를 덜 받는다. */
    protected boolean sturdy() { return false; }

    /** 상태이상을 건다. 시간은 강인함만큼 줄어들고, 이미 걸려 있으면 더 긴 쪽이 남는다. 취약과 약화는 stacks에 %를 적는다. */
    public void inflict(Combatant source, Status s, double seconds, int stacks) {
        if (dead || invulnerable || stacks <= 0) return;
        if (s == Status.CHILL && stacks(Status.FREEZE) > 0) return; // 얼어 있는 동안에는 쌓이지 않는다
        int total = stacks(s);
        if (total == 0) statuses.remove(s);
        StatusState st = statuses.computeIfAbsent(s, k -> new StatusState());
        double power = source instanceof Fighter f ? 1 + f.stat(Stat.STATUS_POWER) / 100 : 1;
        boolean full = false;
        int cap = s.maxStacks + (s == Status.BURN && source instanceof Fighter f ? (int) f.stat(Stat.BURN_STACKS) : 0);
        for (int i = 0; i < (s.isMark() ? 1 : stacks); i++) {
            if (s == Status.BURN) burn(st, Status.BURN_DAMAGE * power, total, cap);
            if (total < cap) total++;
            else if (s == Status.BLEED || s == Status.CHILL) { // 꽉 찬 데 또 들어왔다. 중첩은 0이 된다
                full = true;
                total = 0;
                if (s == Status.CHILL) break;
            }
        }
        if (s == Status.SHOCK) {
            double now = Status.SHOCK_DAMAGE * power;
            if (st.damage.isEmpty()) st.damage.add(now);
            else st.damage.set(0, Math.max(st.damage.getFirst(), now));
        }
        if (total == 0) statuses.remove(s);
        else {
            if (st.stacks == 0) st.since = Combat.now();
            st.stacks = total;
            long until = Combat.now() + Math.max(1, Math.round(seconds * 20 * (100 - tenacity()) / 100));
            if (s.isMark()) {
                String origin = source == null ? "" : source.markOrigin();
                long before = st.marks.stream().filter(m -> m.origin.equals(origin)).mapToLong(Mark::until).max().orElse(0);
                st.marks.removeIf(m -> m.until <= Combat.now() || m.origin.equals(origin));
                st.marks.add(new Mark(origin, stacks, Math.max(before, until)));
            }
            st.until = Math.max(st.until, until);
            st.total = Math.max(1, st.until - Combat.now());
            st.source = source;
        }
        Combat.inflicted(source, this, s, stacks);
        if (source instanceof Fighter f) f.fire(e -> e.onInflict(f, this, s, stacks));
        if (full && s == Status.BLEED) burst(source);
        if (full && s == Status.CHILL) {
            Fx.burst(center(), Particle.SNOWFLAKE, 30, 0.5);
            Fx.sound(location(), Sound.BLOCK_GLASS_PLACE, 1, 0.6);
            inflict(source, Status.FREEZE, this instanceof Fighter ? Status.FREEZE_SECONDS_PLAYER : Status.FREEZE_SECONDS, 1);
        }
    }

    /** 화상 중첩 하나를 넣는다. 꽉 찼으면 새것보다 약한 중첩을 밀어내고, 그런 중첩이 없으면 버린다. */
    private static void burn(StatusState st, double damage, int stacks, int cap) {
        while (st.damage.size() > stacks) st.damage.removeLast(); // 다른 효과가 중첩을 소모했다
        if (st.damage.size() >= cap) {
            if (st.damage.getLast() >= damage) return;
            st.damage.removeLast();
        }
        st.damage.add(damage);
        st.damage.sort(Comparator.reverseOrder());
    }

    /** 꽉 찬 출혈이 터진다. 연출은 engine/BloodBurst가 한다. */
    private void burst(Combatant source) {
        double amount = maxHp() * (sturdy() ? Status.BURST_RATIO_STURDY : Status.BURST_RATIO) + Status.BURST_FLAT;
        flat(source, this instanceof Fighter ? amount : Math.min(amount, Status.BURST_MAX_MOB), Status.BLEED);
    }

    /** 얼어 있을 때 직접 맞으면 풀린다. 얼린 공격과 같은 틱에 들어온 것은 세지 않는다. */
    public void thaw(Combatant source) {
        StatusState st = statuses.get(Status.FREEZE);
        if (st == null || stacks(Status.FREEZE) == 0 || st.since >= Combat.now()) return;
        statuses.remove(Status.FREEZE);
        Fx.burst(center(), Particle.SNOWFLAKE, 40, 0.7);
        Fx.sound(location(), Sound.BLOCK_GLASS_BREAK, 1, 0.8);
        flat(source, sturdy() ? Status.THAW_DAMAGE_STURDY : Status.THAW_DAMAGE, Status.CHILL);
    }

    private void flat(Combatant source, double amount, Status s) {
        DamageInfo d = new DamageInfo(source, this, DamageInfo.Kind.EFFECT, amount).element(s);
        d.flat = true;
        d.empowered = true;
        Combat.deal(d);
    }

    public void clear(Status s) { statuses.remove(s); }

    public void clearStatuses() { statuses.clear(); }

    /** 0.5초마다 지속 피해를 준다. */
    void tickDots() {
        for (Status s : new Status[] {Status.BURN, Status.POISON, Status.BLEED, Status.SHOCK}) {
            int n = stacks(s);
            if (n == 0 || dead) continue;
            StatusState st = statuses.get(s);
            Combatant src = st.source;
            double power = src instanceof Fighter f ? 1 + f.stat(Stat.STATUS_POWER) / 100 : 1;
            double perSecond = switch (s) {
                case BURN, SHOCK -> st.damage.stream().limit(n).mapToDouble(Double::doubleValue).sum();
                case BLEED -> Status.BLEED_DAMAGE * n * power;
                default -> Status.POISON_DAMAGE * n * power;
            };
            DamageInfo d = new DamageInfo(src, this, DamageInfo.Kind.DOT, perSecond * 0.5).element(s);
            d.flat = true;
            d.ignoreDefense = s == Status.SHOCK;
            Combat.deal(d);
        }
    }

    /** 이동 속도 배율(냉기, 기절). */
    public double statusSpeed() { return has(Status.STUN) ? 0 : 1 - 0.05 * stacks(Status.CHILL); }

    public void knockback(Location from, double strength) {
        if (strength <= 0 || entity().getWorld() != from.getWorld()) return;
        Vector v = entity().getLocation().toVector().subtract(from.toVector()).setY(0);
        if (v.lengthSquared() < 1e-4) return;
        entity().setVelocity(v.normalize().multiply(strength).setY(0.12));
    }
}
