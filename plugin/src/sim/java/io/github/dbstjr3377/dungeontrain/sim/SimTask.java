package io.github.dbstjr3377.dungeontrain.sim;

import org.bukkit.scheduler.BukkitTask;

/** 예약 작업 하나. */
public abstract class SimTask implements BukkitTask {
    int id;
    long next, period;
    Runnable run;
    String src;
    boolean cancelled;
    @Override public int getTaskId() { return id; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void cancel() { cancelled = true; }
}
