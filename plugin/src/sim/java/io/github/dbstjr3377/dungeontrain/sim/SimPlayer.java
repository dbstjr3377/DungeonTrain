package io.github.dbstjr3377.dungeontrain.sim;

import java.util.List;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** 위치와 속도가 있는 가짜 플레이어. 바닐라의 중력과 마찰을 따른다. */
public abstract class SimPlayer implements Player {
    final UUID id = UUID.randomUUID();
    double x, y, z, vx, vy, vz;
    /** 걷는 속도(블록/틱). 조종하는 쪽이 정한다. */
    double walkX, walkZ;
    float yaw;
    boolean sneaking;
    final SimScale scale = SimWorld.make(SimScale.class);

    void step() {
        boolean ground = isOnGround();
        x += vx + walkX;
        z += vz + walkZ;
        double lim = SimWorld.HALF - 0.3;
        x = Math.clamp(x, -lim, lim);
        z = Math.clamp(z, -lim, lim);
        y += vy;
        vy = (vy - 0.08) * 0.98;
        if (y <= 0) { y = 0; vy = 0; }
        double drag = ground && y <= 0 ? 0.546 : 0.91;
        vx *= drag;
        vz *= drag;
    }

    @Override public void swingMainHand() {}

    void jump() { if (isOnGround()) { vy = 0.42; y = 1e-3; } }

    @Override public UUID getUniqueId() { return id; }
    @Override public String getName() { return "sim"; }
    @Override public Location getLocation() { return new Location(SimWorld.world, x, y, z, yaw, 0); }
    @Override public Location getEyeLocation() { return getLocation().add(0, 1.62 * scale.value, 0); }
    @Override public BoundingBox getBoundingBox() { return BoundingBox.of(new Vector(x, y + getHeight() / 2, z), getWidth() / 2, getHeight() / 2, getWidth() / 2); }
    @Override public World getWorld() { return SimWorld.world; }
    @Override public double getWidth() { return 0.6 * scale.value; }
    @Override public double getHeight() { return 1.8 * scale.value; }
    @Override public boolean isValid() { return true; }
    @Override public boolean isOnline() { return true; }
    @Override public boolean isDead() { return false; }
    @Override public boolean isOnGround() { return y <= 0; }
    @Override public boolean isSneaking() { return sneaking; }
    @Override public GameMode getGameMode() { return GameMode.ADVENTURE; }
    @Override public void setVelocity(Vector v) { vx = v.getX(); vy = v.getY(); vz = v.getZ(); if (vy > 0 && y <= 0) y = 1e-3; }
    @Override public Vector getVelocity() { return new Vector(vx, vy, vz); }
    @Override public List<Entity> getPassengers() { return List.of(); }
    @Override public boolean teleport(Location l) { x = l.getX(); y = Math.max(0, l.getY()); z = l.getZ(); yaw = l.getYaw(); return true; }
    @Override public boolean collidesAt(Location l) { return !SimWorld.inside(l.getX(), l.getZ()); }
    @Override public boolean hasLineOfSight(Entity e) { return true; }
    @Override public AttributeInstance getAttribute(Attribute a) { return scale; }
    @Override public void playSound(Location l, Sound s, float v, float p) {}
}
