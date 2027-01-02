package io.github.dbstjr3377.dungeontrain.core;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;

/** 시뮬레이션용 대역. 파티클과 소리를 내지 않는다. */
public final class Fx {
    private Fx() {}
    public static void arc(Location o, double range, double angleDeg, Color c) {}
    public static void line(Location o, double length, Color c) {}
    public static void chop(Location o, double range, Color c) {}
    public static void ring(Location o, double radius, Color c) {}
    public static void beam(Location a, Location b, Color c) {}
    public static void burst(Location o, Particle p, int count, double spread) {}
    public static void sound(Location o, Sound s, double volume, double pitch) {}
}
