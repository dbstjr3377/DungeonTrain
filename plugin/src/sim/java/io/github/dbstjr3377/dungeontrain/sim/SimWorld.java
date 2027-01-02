package io.github.dbstjr3377.dungeontrain.sim;

import java.util.UUID;
import java.util.function.Predicate;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/** 바닥이 y=0이고 벽이 네모난 결투장. */
public abstract class SimWorld implements World {
    /** 결투장 중심에서 벽까지(Plans.DUEL_HALF + 0.5). */
    static final double HALF = 12.5;
    public static int tick = 1000;
    static SimWorld world = make(SimWorld.class);
    public static SimScheduler scheduler = make(SimScheduler.class);
    static final SimPlayer[] players = new SimPlayer[2];
    private static final Block AIR = block(true), STONE = block(false);

    @SuppressWarnings("unchecked")
    static <T> T make(Class<T> c) {
        try {
            var k = c.getDeclaredConstructor();
            k.setAccessible(true);
            return (T) k.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Block block(boolean passable) {
        SimBlock b = make(SimBlock.class);
        b.passable = passable;
        return b;
    }

    public static SimPlayer player(UUID id) {
        for (SimPlayer p : players) if (p != null && p.id.equals(id)) return p;
        return null;
    }

    static boolean inside(double x, double z) { return Math.abs(x) < HALF - 0.3 && Math.abs(z) < HALF - 0.3; }

    @Override public boolean equals(Object o) { return this == o; }
    @Override public int hashCode() { return 1; }
    @Override public Block getBlockAt(int x, int y, int z) { return y < 0 || !inside(x + 0.5, z + 0.5) ? STONE : AIR; }
    @Override public Block getBlockAt(Location l) { return l.getY() < 0 || !inside(l.getX(), l.getZ()) ? STONE : AIR; }
    @Override public <T> void spawnParticle(Particle p, Location l, int n, double x, double y, double z, double e, T data) {}

    /** 아래로 쏘면 바닥, 옆으로 쏘면 벽에 맞는다. */
    @Override public RayTraceResult rayTraceBlocks(Location s, Vector d, double max, FluidCollisionMode m, boolean ignore) {
        Vector end = s.toVector().add(d.clone().normalize().multiply(max));
        boolean hit = d.getY() < 0 ? inside(s.getX(), s.getZ()) && end.getY() < 0 : !inside(end.getX(), end.getZ());
        return hit ? new RayTraceResult(end) : null;
    }

    /** 조종하는 쪽은 위아래를 보지 않으므로, 커서는 높이와 상관없이 몸에 맞은 것으로 본다. */
    @Override public RayTraceResult rayTrace(Location s, Vector d, double max, FluidCollisionMode m, boolean ignore, double size, Predicate<? super Entity> ok) {
        for (SimPlayer p : players) {
            if (p == null || !ok.test(p)) continue;
            RayTraceResult r = p.getBoundingBox().expand(size, 10, size).rayTrace(s.toVector(), d, max);
            if (r != null) return new RayTraceResult(r.getHitPosition(), p);
        }
        return null;
    }
}
