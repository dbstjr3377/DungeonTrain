package io.github.dbstjr3377.dungeontrain.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.entity.Entity;
import org.bukkit.util.Vector;

/** 전투 계산의 중심. 모든 피해는 {@link #deal}을 거친다. 서버 메인 스레드에서만 쓴다. */
public final class Combat {
    public interface Listener {
        /** 피해가 들어간 뒤. d.amount는 실제 피해. */
        default void onDamage(DamageInfo d) {}

        default void onDeath(Combatant victim, DamageInfo last) {}

        default void onDodge(DamageInfo d) {}

        /** 상태이상이 걸린 뒤. */
        default void onInflict(Combatant source, Combatant target, Status status, int stacks) {}

        /** amount는 실제로 찬 체력. */
        default void onHeal(Combatant who, double amount) {}
    }

    private static final Map<UUID, Combatant> UNITS = new LinkedHashMap<>();
    private static final List<Listener> LISTENERS = new ArrayList<>();
    private static int depth;

    private Combat() {}

    public static long now() { return Bukkit.getCurrentTick(); }

    static void inflicted(Combatant source, Combatant target, Status s, int stacks) { LISTENERS.forEach(l -> l.onInflict(source, target, s, stacks)); }

    static void healed(Combatant who, double amount) { LISTENERS.forEach(l -> l.onHeal(who, amount)); }

    public static void addListener(Listener l) { LISTENERS.add(l); }

    public static void removeListener(Listener l) { LISTENERS.remove(l); }

    public static void register(Combatant c, UUID entityId) { UNITS.put(entityId, c); }

    public static void unregister(UUID entityId) { UNITS.remove(entityId); }

    public static Combatant of(Entity e) { return e == null ? null : UNITS.get(e.getUniqueId()); }

    public static Fighter fighter(Entity e) { return of(e) instanceof Fighter f ? f : null; }

    public static Collection<Combatant> units() { return List.copyOf(UNITS.values()); }

    public static List<Fighter> fighters() {
        return UNITS.values().stream().filter(Fighter.class::isInstance).map(Fighter.class::cast).toList();
    }

    private static boolean usable(Combatant c) {
        return !c.dead && c.entity() != null && c.entity().isValid();
    }

    /** 매 틱 엔진이 부른다. */
    public static void tick() {
        long t = now();
        for (Combatant c : units()) {
            if (!usable(c)) continue;
            c.statuses.values().removeIf(s -> s.until <= t);
            if (t % 10 == 0) c.tickDots();
            if (c instanceof Fighter f) {
                f.tickStance();
                if (t % 2 == 0) f.recalc();
                if (t % 5 == 0 && !f.dead) f.fire(e -> e.onTick(f));
                if (t % 20 == 0 && f.stat(Stat.HP_REGEN) > 0) f.heal(f.stat(Stat.HP_REGEN));
            }
        }
    }

    // ---- 피해 ----

    /** 플레이어가 플레이어에게 주는 모든 피해에 마지막으로 곱하는 배율(config.yml의 combat.duel-damage). */
    public static double duelDamage = 1;

    /** 롤 방어력. 받는 피해 = 피해 × 100 / (100 + 방어력). 1마다 버티는 양이 늘 1%씩 늘어난다. 음수면 1마다 받는 피해가 1% 늘어난다. */
    public static double defenseReduction(double def) { return def <= 0 ? def / 100 : def / (100 + def); }

    /** 피해를 준다. 실제로 줄어든 체력(보호막 포함)을 돌려준다. */
    public static double deal(DamageInfo d) {
        Combatant t = d.target;
        if (t == null || !usable(t) || t.invulnerable || depth > 6) return 0;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        depth++;
        try {
            Fighter src = d.source instanceof Fighter f ? f : null;
            Fighter tgt = t instanceof Fighter f ? f : null;
            double fixed = 0;
            if (src != null) {
                src.fire(e -> e.onDealing(src, d));
                if (!d.flat) d.amount *= src.powerMult(d.powerScale);
                if (d.kind == DamageInfo.Kind.SKILL) d.amount *= 1 + src.stat(Stat.SKILL_POWER) / 100;
                if (d.canCrit && r.nextDouble(100) < src.stat(Stat.CRIT_CHANCE) + d.bonusCritChance) d.crit = true;
                if (d.crit) {
                    d.megaCrit = r.nextDouble(100) < src.stat(Stat.MEGA_CRIT_CHANCE);
                    double cd = src.stat(Stat.CRIT_DAMAGE) + d.bonusCritDamage + (d.megaCrit ? Math.max(0, src.stat(Stat.MEGA_CRIT_DAMAGE) - Stat.CRIT_DAMAGE.base) : 0);
                    d.amount *= Math.max(100, cd) / 100;
                }
                if (d.kind == DamageInfo.Kind.ATTACK) fixed = src.stat(Stat.FIXED_DAMAGE);
            }
            else if (d.source != null && !d.flat && d.source.has(Status.BURN)) d.amount *= 1 - Status.BURN_POWER / 100; // 몬스터는 위력이 0이다
            if (d.source != null) d.amount *= d.source.markMult(Status.WEAK);
            if (tgt != null) {
                if (d.isDirect() && r.nextDouble(100) < Math.min(60, tgt.stat(Stat.DODGE))) {
                    tgt.fire(e -> e.onDodge(tgt, d));
                    LISTENERS.forEach(l -> l.onDodge(d));
                    return 0;
                }
                tgt.fire(e -> e.onTaking(tgt, d));
                d.amount *= 1 - Math.min(60, tgt.stat(Stat.DAMAGE_REDUCTION)) / 100;
            }
            if (d.cancelled) return 0;
            d.amount *= t.markMult(Status.VULNERABLE);
            // 방어력을 무시하는 상태이상은 감전뿐이다. 대상의 방어력은 그대로다.
            if (d.kind == DamageInfo.Kind.EFFECT && d.element == Status.SHOCK) d.ignoreDefense = true;
            if (!d.ignoreDefense) d.amount *= 1 - defenseReduction(t.defense());
            if (src != null && tgt != null) {
                d.amount *= duelDamage;
                fixed *= duelDamage;
            }
            d.amount += fixed;
            if (d.kind != DamageInfo.Kind.DOT) d.amount = Math.max(1, d.amount); // 지속 피해는 잘게 나뉘어 들어가서 최소 1을 두지 않는다
            // 속성 없이 방어력을 무시하는 추가 피해는 전부 고정 피해로 본다.
            d.fixed = d.kind == DamageInfo.Kind.EFFECT && d.ignoreDefense && d.element == null ? d.amount : fixed;

            double left = d.amount;
            double sh = t.shield();
            if (sh > 0) {
                double absorbed = Math.min(sh, left);
                t.shield = sh - absorbed;
                left -= absorbed;
            }
            t.hp -= left;
            LISTENERS.forEach(l -> l.onDamage(d));
            if (src != null && d.isDirect()) {
                double ls = src.stat(Stat.LIFESTEAL);
                if (ls > 0) src.heal(d.amount * ls / 100);
                src.fire(e -> e.onHit(src, d));
            }
            if (tgt != null && !tgt.dead) tgt.fire(e -> e.onHurt(tgt, d));
            if (d.isDirect() && !t.dead && t.hp > 0) t.thaw(d.source);
            if (t.hp <= 0 && !t.dead) {
                if (tgt != null) {
                    boolean[] saved = {false};
                    tgt.fire(e -> { if (!saved[0]) saved[0] = e.onLethal(tgt, d); });
                    if (saved[0]) {
                        if (t.hp < 1) t.hp = 1;
                        return d.amount;
                    }
                }
                t.hp = 0;
                t.dead = true;
                t.die(d);
                LISTENERS.forEach(l -> l.onDeath(t, d));
                if (src != null) src.fire(e -> e.onKill(src, t));
            }
            return d.amount;
        } finally {
            depth--;
        }
    }

    /** 효과로 주는 추가 피해. 위력은 적용되고, 치명타와 onHit 발동은 없다. */
    public static double effect(Combatant source, Combatant target, double amount) {
        return deal(new DamageInfo(source, target, DamageInfo.Kind.EFFECT, amount));
    }

    /** 속성이 있는 추가 피해. 피해 숫자 색만 바뀐다. */
    public static double effect(Combatant source, Combatant target, double amount, Status element) {
        return deal(new DamageInfo(source, target, DamageInfo.Kind.EFFECT, amount).element(element));
    }

    /** 스킬 피해. mult는 스킬을 쓰는 무기 기본 피해에 대한 배율. */
    public static double skill(Fighter self, Combatant target, double mult) {
        ItemInstance w = self.skillWeapon();
        return skill(self, target, mult, w == null ? null : ((WeaponDef) w.def).element);
    }

    /** 속성 피해를 주는 스킬. */
    public static double skill(Fighter self, Combatant target, double mult, Status element) {
        return deal(new DamageInfo(self, target, DamageInfo.Kind.SKILL, self.baseDamage() * mult).element(element));
    }

    /** 플레이어를 순간이동한다. 머리 위 체력바가 타고 있으면 이동이 막히므로 먼저 내린다(다음 틱에 다시 탄다). */
    public static boolean teleport(org.bukkit.entity.Entity e, Location to) {
        if (e instanceof Player) List.copyOf(e.getPassengers()).forEach(e::removePassenger);
        return e.teleport(to);
    }

    // ---- 범위 ----

    public static boolean isEnemy(Combatant a, Combatant b) { return a.side() != b.side(); }

    /** 원 안의 적. 거리는 대상 몸 크기만큼 넉넉하게 잰다. */
    public static List<Combatant> circle(Combatant self, Location at, double radius) {
        List<Combatant> l = new ArrayList<>();
        for (Combatant c : units()) {
            if (!usable(c) || !isEnemy(self, c) || c.entity().getWorld() != at.getWorld()) continue;
            Location p = c.location();
            double dx = p.getX() - at.getX(), dz = p.getZ() - at.getZ();
            double reach = radius + c.entity().getWidth() / 2;
            if (dx * dx + dz * dz <= reach * reach && Math.abs(p.getY() - at.getY()) < 4) l.add(c);
        }
        return l;
    }

    /** 보는 방향(수평)의 부채꼴 안의 적. */
    public static List<Combatant> sector(Combatant self, double range, double angleDeg) {
        Location o = self.location();
        Vector dir = flat(o);
        List<Combatant> l = circle(self, o, range);
        l.removeIf(c -> {
            Vector v = c.location().toVector().subtract(o.toVector()).setY(0);
            double dist = v.length();
            if (dist < 0.8) return false;
            double slack = Math.toDegrees(Math.atan2(c.entity().getWidth() / 2, dist));
            return Math.toDegrees(v.angle(dir)) > angleDeg / 2 + slack;
        });
        return l;
    }

    /** 보는 방향(수평)의 직선 안의 적. width는 전체 폭. */
    public static List<Combatant> line(Combatant self, double length, double width) { return line(self, self.location(), length, width); }

    /** o에서 o가 보는 방향으로 뻗은 직선 안의 적. */
    public static List<Combatant> line(Combatant self, Location o, double length, double width) {
        Vector dir = flat(o);
        List<Combatant> l = circle(self, o, length);
        l.removeIf(c -> {
            Vector v = c.location().toVector().subtract(o.toVector()).setY(0);
            double along = v.dot(dir);
            double off = v.clone().subtract(dir.clone().multiply(along)).length();
            return along < -0.5 || off > width / 2 + c.entity().getWidth() / 2;
        });
        return l;
    }

    /** 가장 가까운 적. 없으면 null. */
    public static Combatant nearest(Combatant self, Location at, double radius, Combatant except) {
        Combatant best = null;
        double bd = Double.MAX_VALUE;
        for (Combatant c : circle(self, at, radius)) {
            double dd = c.location().distanceSquared(at);
            if (c != except && dd < bd) { bd = dd; best = c; }
        }
        return best;
    }

    /** 수평 시선 방향(길이 1). */
    public static Vector flat(Location o) {
        double yaw = Math.toRadians(o.getYaw());
        return new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    /** 확률(%) 판정. */
    public static boolean chance(double percent) { return ThreadLocalRandom.current().nextDouble(100) < percent; }
}
