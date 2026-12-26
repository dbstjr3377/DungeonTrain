package io.github.dbstjr3377.dungeontrain.mob;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.Fx;
import io.github.dbstjr3377.dungeontrain.core.Status;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.util.Vector;

/**
 * 몬스터 공격 하나. 시간은 틱.
 * range: 길이나 반지름, size: 모양마다 다름(부채꼴 각도, 직선과 돌진의 폭, 도넛의 안전한 안쪽 반지름).
 * start: 대상이 이 거리 안이면 시작한다. count: BLAST의 원 개수. repeat: 이어서 더 치는 횟수.
 */
public record Attack(Shape shape, double range, double size, double start, double mult, int windup, int cooldown,
                     Status status, int stacks, double seconds, int count, int repeat, double push) {
    public enum Shape { SECTOR, LINE, CROSS, SLAM, DONUT, BLAST, DASH }

    private static Attack of(Shape s, double range, double size, double start, double mult, int windup, int cooldown) {
        return new Attack(s, range, size, start, mult, windup, cooldown, null, 0, 0, 1, 0, 0);
    }

    /** 앞 부채꼴 베기. */
    static Attack sector(double range, double angle, double mult, int windup, int cooldown) {
        return of(Shape.SECTOR, range, angle, range * 0.8, mult, windup, cooldown);
    }

    /** 직선 찌르기나 사격. */
    static Attack line(double length, double width, double mult, int windup, int cooldown) {
        return of(Shape.LINE, length, width, length * 0.85, mult, windup, cooldown);
    }

    /** 십자로 네 방향 직선. */
    static Attack cross(double length, double width, double mult, int windup, int cooldown) {
        return of(Shape.CROSS, length, width, length * 0.7, mult, windup, cooldown);
    }

    /** 자기 주변 내려찍기. */
    static Attack slam(double radius, double mult, int windup, int cooldown) {
        return of(Shape.SLAM, radius, 0, radius * 0.75, mult, windup, cooldown);
    }

    /** 바깥 고리. 안쪽 inner 안은 안전하다. */
    static Attack donut(double inner, double outer, double mult, int windup, int cooldown) {
        return of(Shape.DONUT, outer, inner, outer * 0.9, mult, windup, cooldown);
    }

    /** 대상 발밑 원 폭발. */
    static Attack blast(double radius, double start, double mult, int windup, int cooldown) {
        return of(Shape.BLAST, radius, 0, start, mult, windup, cooldown);
    }

    /** 돌진. */
    static Attack dash(double length, double width, double mult, int windup, int cooldown) {
        return of(Shape.DASH, length, width, length * 0.85, mult, windup, cooldown);
    }

    Attack inflict(Status s, int stacks, double seconds) {
        return new Attack(shape, range, size, start, mult, windup, cooldown, s, stacks, seconds, count, repeat, push);
    }

    Attack count(int n) {
        return new Attack(shape, range, size, start, mult, windup, cooldown, status, stacks, seconds, n, repeat, push);
    }

    Attack repeat(int n) {
        return new Attack(shape, range, size, start, mult, windup, cooldown, status, stacks, seconds, count, n, push);
    }

    Attack push(double p) {
        return new Attack(shape, range, size, start, mult, windup, cooldown, status, stacks, seconds, count, repeat, p);
    }

    /** 피해 숫자 색에 쓸 속성. 속성이 아닌 상태이상(출혈 등)은 null. */
    Status element() {
        return status == Status.BURN || status == Status.POISON || status == Status.CHILL || status == Status.SHOCK ? status : null;
    }

    // ---- 판정 ----

    /** 지금 범위 안에 있는 적. o의 yaw가 공격 방향이다. DASH는 움직이며 따로 판정한다. */
    Set<Combatant> targets(Combatant self, Location o, List<Location> spots) {
        Set<Combatant> out = new LinkedHashSet<>();
        if (shape == Shape.BLAST) {
            for (Location s : spots) out.addAll(Combat.circle(self, s, range));
            return out;
        }
        Vector dir = Combat.flat(o);
        for (Combatant c : Combat.circle(self, o, range)) {
            Vector v = c.location().toVector().subtract(o.toVector()).setY(0);
            double half = c.entity().getWidth() / 2, dist = v.length();
            boolean in = switch (shape) {
                case SECTOR -> dist < 0.8 || Math.toDegrees(v.angle(dir)) <= size / 2 + Math.toDegrees(Math.atan2(half, dist));
                case LINE -> onLine(v, dir, half);
                case CROSS -> onLine(v, dir, half) || onLine(v, dir.clone().multiply(-1), half)
                        || onLine(v, side(dir), half) || onLine(v, side(dir).multiply(-1), half);
                case DONUT -> dist >= size;
                default -> true;
            };
            if (in) out.add(c);
        }
        return out;
    }

    private boolean onLine(Vector v, Vector dir, double half) {
        return v.dot(dir) >= -0.3 && Math.abs(v.dot(side(dir))) <= size / 2 + half;
    }

    private static Vector side(Vector d) { return new Vector(-d.getZ(), 0, d.getX()); }

    // ---- 표시 ----

    /** 바닥에 범위 테두리. progress(0~1)가 차면 공격이 나온다. */
    void telegraph(Location o, List<Location> spots, double progress) {
        Particle.DustOptions dust = new Particle.DustOptions(
                progress < 0.5 ? Color.fromRGB(0xFFB52E) : Color.fromRGB(0xFF3030), 1.1f);
        Vector dir = Combat.flat(o);
        switch (shape) {
            case SECTOR -> {
                arc(o, range, dust);
                if (progress > 0.2) arc(o, range * progress, dust);
                for (int s = -1; s <= 1; s += 2) {
                    Vector e = dir.clone().rotateAroundY(Math.toRadians(size / 2 * s));
                    seg(o, e, new Vector(), range, dust);
                }
            }
            case LINE, DASH -> box(o, dir, dust);
            case CROSS -> {
                Vector d = dir;
                for (int i = 0; i < 4; i++) {
                    box(o, d, dust);
                    d = side(d);
                }
            }
            case SLAM -> {
                ring(o, range, dust);
                if (progress > 0.2) ring(o, range * progress, dust);
            }
            case DONUT -> {
                ring(o, range, dust);
                ring(o, size, dust);
            }
            case BLAST -> {
                for (Location s : spots) {
                    ring(s, range, dust);
                    dot(s, 0, 0, dust);
                }
            }
        }
    }

    /** 공격이 나가는 순간의 효과. */
    void impact(Location o, List<Location> spots) {
        Color c = color(status);
        Particle p = particle(status);
        switch (shape) {
            case SECTOR -> Fx.arc(o, range, size, c);
            case LINE -> Fx.line(o, range, c);
            case CROSS -> {
                Location l = o.clone();
                for (int i = 0; i < 4; i++) {
                    l.setYaw(o.getYaw() + 90 * i);
                    Fx.line(l, range, c);
                }
            }
            case SLAM, DONUT -> {
                Fx.ring(o, range, c);
                for (int i = 0; i < 12; i++) {
                    double t = Math.PI * i / 6, r = shape == Shape.SLAM ? range * 0.55 : (range + size) / 2;
                    Fx.burst(o.clone().add(Math.cos(t) * r, 0.3, Math.sin(t) * r), i % 2 == 0 ? Particle.CLOUD : p, 2, 0.25);
                }
            }
            case BLAST -> {
                for (Location s : spots) {
                    Fx.burst(s.clone().add(0, 0.6, 0), Particle.EXPLOSION, 1, 0);
                    Fx.burst(s.clone().add(0, 0.4, 0), p, 14, range * 0.4);
                }
            }
            case DASH -> Fx.burst(o.clone().add(0, 0.3, 0), Particle.CLOUD, 8, 0.4);
        }
    }

    private static void dot(Location o, double dx, double dz, Particle.DustOptions dust) {
        o.getWorld().spawnParticle(Particle.DUST, o.getX() + dx, o.getY() + 0.12, o.getZ() + dz, 1, 0, 0, 0, 0, dust);
    }

    private static void seg(Location o, Vector dir, Vector offset, double length, Particle.DustOptions dust) {
        for (double r = 0.4; r <= length; r += 0.5)
            dot(o, dir.getX() * r + offset.getX(), dir.getZ() * r + offset.getZ(), dust);
    }

    private void box(Location o, Vector dir, Particle.DustOptions dust) {
        Vector s = side(dir).multiply(size / 2);
        seg(o, dir, s, range, dust);
        seg(o, dir, s.clone().multiply(-1), range, dust);
        for (double t = -1; t <= 1; t += 0.5)
            dot(o, dir.getX() * range + s.getX() * t, dir.getZ() * range + s.getZ() * t, dust);
    }

    private void arc(Location o, double r, Particle.DustOptions dust) {
        int n = (int) Math.max(4, Math.toRadians(size) * r / 0.5);
        Vector dir = Combat.flat(o);
        for (int i = 0; i <= n; i++) {
            Vector v = dir.clone().rotateAroundY(Math.toRadians(-size / 2 + size * i / n)).multiply(r);
            dot(o, v.getX(), v.getZ(), dust);
        }
    }

    private static void ring(Location o, double r, Particle.DustOptions dust) {
        int n = (int) Math.max(8, 2 * Math.PI * r / 0.55);
        for (int i = 0; i < n; i++) {
            double t = 2 * Math.PI * i / n;
            dot(o, Math.cos(t) * r, Math.sin(t) * r, dust);
        }
    }

    static Color color(Status s) {
        if (s == null) return Color.fromRGB(0xE8E8E8);
        return Color.fromRGB(switch (s) {
            case BURN -> 0xFF7A1A;
            case POISON -> 0x5FBF3A;
            case BLEED -> 0xA01818;
            case SHOCK -> 0xF5E663;
            case CHILL -> 0x8FD8FF;
            case STUN -> 0xFFE98A;
            case FREEZE -> 0xD8F4FF;
            case VULNERABLE -> 0xA04AD0;
            case WEAK -> 0x808080;
        });
    }

    static Particle particle(Status s) {
        if (s == null) return Particle.CRIT;
        return switch (s) {
            case BURN -> Particle.FLAME;
            case POISON -> Particle.ITEM_SLIME;
            case BLEED -> Particle.DAMAGE_INDICATOR;
            case SHOCK -> Particle.ELECTRIC_SPARK;
            case CHILL -> Particle.SNOWFLAKE;
            case STUN -> Particle.CRIT;
            case FREEZE -> Particle.SNOWFLAKE;
            case VULNERABLE -> Particle.WITCH;
            case WEAK -> Particle.SMOKE;
        };
    }
}
