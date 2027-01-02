package io.github.dbstjr3377.dungeontrain.core;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.util.Vector;

/** 단순한 파티클과 소리. */
public final class Fx {
    private Fx() {}

    private static void dot(Location l, Color c, float size) {
        l.getWorld().spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, new Particle.DustOptions(c, size));
    }

    /** 부채꼴 궤적. o는 발 위치, 높이는 허리쯤. */
    public static void arc(Location o, double range, double angleDeg, Color c) {
        double yaw = Math.toRadians(o.getYaw());
        // 화면을 가리지 않게 끝선만 작게 그린다.
        for (double a = -angleDeg / 2; a <= angleDeg / 2; a += 5) {
            double t = yaw + Math.toRadians(a);
            dot(o.clone().add(-Math.sin(t) * range, 0.8, Math.cos(t) * range), c, 0.55f);
        }
    }

    public static void line(Location o, double length, Color c) {
        Vector d = Combat.flat(o);
        for (double r = 0.8; r <= length; r += 0.35) dot(o.clone().add(d.clone().multiply(r)).add(0, 0.8, 0), c, 0.55f);
    }

    /** 머리 위에서 앞 바닥으로 내려찍는 궤적. */
    public static void chop(Location o, double range, Color c) {
        Vector d = Combat.flat(o);
        for (int a = 100; a >= -10; a -= 5) {
            double t = Math.toRadians(a);
            dot(o.clone().add(d.clone().multiply(Math.max(0.6, Math.cos(t) * range))).add(0, 0.5 + Math.sin(t) * 2, 0), c, 0.55f);
        }
    }

    /** 바닥 원 테두리. */
    public static void ring(Location o, double radius, Color c) {
        int n = (int) Math.max(12, radius * 10);
        for (int i = 0; i < n; i++) {
            double t = 2 * Math.PI * i / n;
            dot(o.clone().add(Math.cos(t) * radius, 0.15, Math.sin(t) * radius), c, 0.8f);
        }
    }

    /** 두 점을 잇는 선. 번개 등. */
    public static void beam(Location a, Location b, Color c) {
        Vector v = b.toVector().subtract(a.toVector());
        double len = v.length();
        if (len < 0.01) return;
        v.normalize();
        for (double r = 0; r <= len; r += 0.3) dot(a.clone().add(v.clone().multiply(r)), c, 0.9f);
    }

    public static void burst(Location o, Particle p, int count, double spread) {
        o.getWorld().spawnParticle(p, o, count, spread, spread, spread, 0.05);
    }

    public static void sound(Location o, Sound s, double volume, double pitch) {
        o.getWorld().playSound(o, s, (float) volume, (float) pitch);
    }
}
