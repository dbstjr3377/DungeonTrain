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
        for (double r = Math.max(1, range - 1); r <= range; r += 0.5)
            for (double a = -angleDeg / 2; a <= angleDeg / 2; a += 9) {
                double t = yaw + Math.toRadians(a);
                dot(o.clone().add(-Math.sin(t) * r, 1, Math.cos(t) * r), c, 1f);
            }
    }

    public static void line(Location o, double length, Color c) {
        Vector d = Combat.flat(o);
        for (double r = 0.8; r <= length; r += 0.35) dot(o.clone().add(d.clone().multiply(r)).add(0, 1, 0), c, 1.1f);
    }

    /** 바닥 원 테두리. */
    public static void ring(Location o, double radius, Color c) {
        int n = (int) Math.max(12, radius * 10);
        for (int i = 0; i < n; i++) {
            double t = 2 * Math.PI * i / n;
            dot(o.clone().add(Math.cos(t) * radius, 0.15, Math.sin(t) * radius), c, 1.2f);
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
