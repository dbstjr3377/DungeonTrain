package io.github.dbstjr3377.dungeontrain.arena;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import java.util.logging.Level;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * 모든 건축을 큐 하나로 여러 틱에 나눠 처리한다. 이미 맞는 블록은 건드리지 않고,
 * 바뀌는 칸은 곧바로 새 블록으로 덮으므로 바닥이 비는 순간이 없다.
 */
final class Builder implements Runnable {
    private static final int MAX_CHANGES_PER_TICK = 2000;
    private static final long MAX_NANOS_PER_TICK = 8_000_000;

    private static final class Job {
        final Blueprint plan;
        final int x, y, z;
        final Runnable done;
        int cursor;
        int waitingChunks;

        Job(Blueprint plan, int x, int y, int z, Runnable done) {
            this.plan = plan;
            this.x = x;
            this.y = y;
            this.z = z;
            this.done = done;
        }
    }

    private final JavaPlugin plugin;
    private final World world;
    private final Deque<Job> queue = new ArrayDeque<>();
    private final Set<Long> held = new HashSet<>();

    Builder(JavaPlugin plugin, World world) {
        this.plugin = plugin;
        this.world = world;
    }

    void submit(Blueprint plan, int x, int y, int z, Runnable done) {
        Job job = new Job(plan, x, y, z, done);
        queue.add(job);
        for (int cx = (x + plan.minX) >> 4; cx <= (x + plan.minX + plan.sizeX - 1) >> 4; cx++)
            for (int cz = (z + plan.minZ) >> 4; cz <= (z + plan.minZ + plan.sizeZ - 1) >> 4; cz++) {
                if (held.contains(Chunk.getChunkKey(cx, cz))) continue;
                job.waitingChunks++;
                world.getChunkAtAsync(cx, cz, true, chunk -> {
                    hold(chunk);
                    job.waitingChunks--;
                });
            }
    }

    /** 곧바로 전부 짓는다. 서버를 켤 때의 작은 건물 전용. */
    void buildNow(Blueprint plan, int x, int y, int z) {
        for (int cx = (x + plan.minX) >> 4; cx <= (x + plan.minX + plan.sizeX - 1) >> 4; cx++)
            for (int cz = (z + plan.minZ) >> 4; cz <= (z + plan.minZ + plan.sizeZ - 1) >> 4; cz++)
                hold(world.getChunkAt(cx, cz));
        work(new Job(plan, x, y, z, () -> {}), Integer.MAX_VALUE, Long.MAX_VALUE);
    }

    /** 구역의 청크를 미리 비동기로 읽어 둔다. */
    void preload(int minX, int minZ, int maxX, int maxZ) {
        for (int cx = minX >> 4; cx <= maxX >> 4; cx++)
            for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++)
                world.getChunkAtAsync(cx, cz, true, this::hold);
    }

    /** 플러그인이 꺼질 때까지 언로드되지 않게 한다. 처음 읽을 때 지난번에 남은 엔티티를 치운다. */
    private void hold(Chunk chunk) {
        if (!plugin.isEnabled() || !held.add(chunk.getChunkKey())) return;
        chunk.addPluginChunkTicket(plugin);
        for (Entity e : chunk.getEntities()) if (!(e instanceof Player)) e.remove();
    }

    @Override
    public void run() {
        if (queue.isEmpty()) return;
        long start = System.nanoTime();
        int changes = 0;
        while (true) {
            Job job = null;
            for (Job j : queue)
                if (j.waitingChunks == 0) {
                    job = j;
                    break;
                }
            if (job == null) return;
            changes += work(job, MAX_CHANGES_PER_TICK - changes, MAX_NANOS_PER_TICK - (System.nanoTime() - start));
            if (job.cursor < job.plan.size()) return;
            queue.remove(job);
            try {
                job.done.run();
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "방을 지은 뒤 처리에서 오류", e);
            }
        }
    }

    /** 바꾼 블록 수를 돌려준다. 어디까지 했는지는 job.cursor. */
    private int work(Job job, int maxChanges, long maxNanos) {
        Blueprint p = job.plan;
        int baseX = job.x + p.minX, baseY = job.y + p.minY, baseZ = job.z + p.minZ;
        long start = System.nanoTime();
        int changes = 0, i = job.cursor;
        for (; i < p.size() && changes < maxChanges; i++) {
            if ((i & 63) == 0 && System.nanoTime() - start > maxNanos) break;
            int column = i / p.sizeY;
            int x = baseX + column / p.sizeZ, y = baseY + i % p.sizeY, z = baseZ + column % p.sizeZ;
            BlockData want = p.data(i);
            if (world.getBlockData(x, y, z).equals(want)) continue;
            world.getBlockAt(x, y, z).setBlockData(want, false);
            changes++;
        }
        job.cursor = i;
        return changes;
    }
}
