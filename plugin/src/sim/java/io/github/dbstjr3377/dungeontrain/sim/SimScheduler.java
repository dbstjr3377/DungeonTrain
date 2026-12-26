package io.github.dbstjr3377.dungeontrain.sim;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;

/** 예약 작업. 예약한 순간의 피해 출처를 기억했다가 실행할 때 되살린다. */
public abstract class SimScheduler implements BukkitScheduler {
    private final List<SimTask> tasks = new ArrayList<>();
    private int ids;

    private SimTask add(Runnable r, long delay, long period) {
        SimTask t = SimWorld.make(SimTask.class);
        t.id = ++ids;
        t.next = SimWorld.tick + Math.max(1, delay);
        t.period = period;
        t.run = r;
        t.src = Source.now;
        tasks.add(t);
        return t;
    }

    void tick() {
        for (int i = 0, n = tasks.size(); i < n; i++) {
            SimTask t = tasks.get(i);
            if (t.cancelled || t.next > SimWorld.tick) continue;
            if (t.period <= 0) t.cancelled = true;
            else t.next = SimWorld.tick + Math.max(1, t.period);
            Source.with(t.src, t.run);
        }
        tasks.removeIf(t -> t.cancelled);
    }

    void clear() { tasks.clear(); }

    @Override public BukkitTask runTaskLater(Plugin p, Runnable r, long delay) { return add(r, delay, 0); }
    @Override public BukkitTask runTaskTimer(Plugin p, Runnable r, long delay, long period) { return add(r, delay, period); }
    @Override public void runTaskTimer(Plugin p, Consumer<? super BukkitTask> c, long delay, long period) {
        SimTask[] t = new SimTask[1];
        t[0] = add(() -> c.accept(t[0]), delay, period);
    }
    @Override public void cancelTask(int id) { for (SimTask t : tasks) if (t.id == id) t.cancelled = true; }
}
