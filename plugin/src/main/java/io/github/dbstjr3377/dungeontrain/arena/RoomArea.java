package io.github.dbstjr3377.dungeontrain.arena;

import java.util.List;
import org.bukkit.Location;

/** 방 하나. entrance는 들어온 자리(안쪽을 본다), spawns는 몬스터 소환 자리. */
public record RoomArea(Location center, Location entrance, double halfX, double halfZ, List<Location> spawns) {
    /** 문턱을 넘어 방 안쪽에 있는지. margin만큼 벽에서 떨어져야 한다. */
    public boolean contains(Location l, double margin) {
        return l.getWorld() == center.getWorld()
                && Math.abs(l.getX() - center.getX()) <= halfX - margin
                && Math.abs(l.getZ() - center.getZ()) <= halfZ - margin
                && Math.abs(l.getY() - center.getY()) < 8;
    }
}
