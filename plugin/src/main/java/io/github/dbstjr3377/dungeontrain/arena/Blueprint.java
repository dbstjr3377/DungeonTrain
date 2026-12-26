package io.github.dbstjr3377.dungeontrain.arena;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.block.data.BlockData;

/** 직육면체 구역의 블록 설계도. 좌표는 기준점에서의 상대값이고, 적지 않은 칸은 공기. */
final class Blueprint {
    final int minX, minY, minZ, sizeX, sizeY, sizeZ;
    private final short[] cells;
    private final List<String> palette = new ArrayList<>(List.of("air"));
    private final Map<String, Short> ids = new HashMap<>(Map.of("air", (short) 0));
    private BlockData[] data;

    Blueprint(int x1, int y1, int z1, int x2, int y2, int z2) {
        minX = x1;
        minY = y1;
        minZ = z1;
        sizeX = x2 - x1 + 1;
        sizeY = y2 - y1 + 1;
        sizeZ = z2 - z1 + 1;
        cells = new short[sizeX * sizeY * sizeZ];
    }

    int size() {
        return cells.length;
    }

    private int index(int x, int y, int z) {
        return ((x - minX) * sizeZ + (z - minZ)) * sizeY + (y - minY);
    }

    void set(int x, int y, int z, String block) {
        Short id = ids.get(block);
        if (id == null) {
            id = (short) palette.size();
            palette.add(block);
            ids.put(block, id);
        }
        cells[index(x, y, z)] = id;
    }

    void fill(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++)
                for (int y = y1; y <= y2; y++) set(x, y, z, block);
    }

    String get(int x, int y, int z) {
        return palette.get(cells[index(x, y, z)]);
    }

    /** 빈 칸에만 빛 블록을 놓는다. */
    void light(int x, int y, int z, int level) {
        if (get(x, y, z).equals("air")) set(x, y, z, "light[level=" + level + "]");
    }

    BlockData data(int cell) {
        if (data == null) data = palette.stream().map(Bukkit::createBlockData).toArray(BlockData[]::new);
        return data[cells[cell]];
    }

    List<String> palette() {
        return palette;
    }
}
