package io.github.dbstjr3377.dungeontrain.core;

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
    }

    /** 편. 몬스터는 {@link #MOB_SIDE}, 플레이어는 팀 번호(0부터). */
    public static final int MOB_SIDE = -1;

    /** 기절이 걸린 순간부터 이 시간 동안 다시 기절하지 않는다. 기절 반복을 막는 임시 규칙. */
    private static final int STUN_IMMUNITY_TICKS = 100;

    private long stunImmuneUntil;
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

    public boolean has(Status s) { return stacks(s) > 0; }

    /** 상태이상을 건다. 시간은 강인함만큼 줄어든다. */
    public void inflict(Combatant source, Status s, double seconds, int stacks) {
        if (dead || invulnerable || stacks <= 0) return;
        if (s == Status.STUN) {
            if (Combat.now() < stunImmuneUntil) return;
            stunImmuneUntil = Combat.now() + STUN_IMMUNITY_TICKS;
        }
        int now = stacks(s);
        int total = Math.min(s.maxStacks, now + stacks);
        long until = Combat.now() + Math.max(1, Math.round(seconds * 20 * (100 - tenacity()) / 100));
        StatusState st = statuses.computeIfAbsent(s, k -> new StatusState());
        st.stacks = total;
        st.until = now > 0 ? Math.max(st.until, until) : until;
        st.total = Math.max(1, st.until - Combat.now());
        st.source = source;
        if (s == Status.CHILL && total >= s.maxStacks) {
            statuses.remove(Status.CHILL);
            inflict(source, Status.STUN, 1.5, 1);
        }
        if (source instanceof Fighter f) f.fire(e -> e.onInflict(f, this, s, stacks));
    }

    public void clear(Status s) { statuses.remove(s); }

    public void clearStatuses() { statuses.clear(); }

    /** 0.5초마다 지속 피해를 준다. */
    void tickDots() {
        for (Status s : new Status[] {Status.BURN, Status.POISON, Status.BLEED}) {
            int n = stacks(s);
            if (n == 0 || dead) continue;
            Combatant src = statuses.get(s).source;
            double perSec = switch (s) { case BURN -> 0.08; case POISON -> 0.04; default -> 0.06; };
            double base = src == null ? 10 : src.baseDamage();
            double bonus = src instanceof Fighter f ? 1 + f.stat(Stat.STATUS_POWER) / 100 : 1;
            DamageInfo d = new DamageInfo(src, this, DamageInfo.Kind.DOT, base * perSec * n * bonus * 0.5);
            d.element = s;
            d.ignoreDefense = s != Status.BLEED; // 던그리드처럼 화상과 중독은 방어력으로 줄지 않는다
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
