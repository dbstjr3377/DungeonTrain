package org.bukkit;

import io.github.dbstjr3377.dungeontrain.sim.SimWorld;
import java.util.UUID;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitScheduler;

/** 시뮬레이션용 대역. 전투 코드가 쓰는 것만 있다. 진짜 Bukkit 대신 먼저 읽힌다. */
public final class Bukkit {
    private Bukkit() {}
    public static int getCurrentTick() { return SimWorld.tick; }
    public static Player getPlayer(UUID id) { return SimWorld.player(id); }
    public static BukkitScheduler getScheduler() { return SimWorld.scheduler; }
    public static BlockData createBlockData(Material m) { return null; }
}
