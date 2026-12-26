package io.github.dbstjr3377.dungeontrain.arena;

import java.util.List;
import java.util.Random;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;

/** 아무것도 만들지 않는 생성기. 지형, 장식, 구조물은 부모 기본값이 전부 꺼짐. */
final class VoidGenerator extends ChunkGenerator {
    private final int x, y, z;

    VoidGenerator(int spawnX, int spawnY, int spawnZ) {
        x = spawnX;
        y = spawnY;
        z = spawnZ;
    }

    @Override
    public BiomeProvider getDefaultBiomeProvider(WorldInfo info) {
        return new BiomeProvider() {
            @Override
            public Biome getBiome(WorldInfo info, int x, int y, int z) {
                return Biome.THE_VOID;
            }

            @Override
            public List<Biome> getBiomes(WorldInfo info) {
                return List.of(Biome.THE_VOID);
            }
        };
    }

    /** 없으면 서버가 땅을 찾으려고 청크를 뒤진다. */
    @Override
    public Location getFixedSpawnLocation(World world, Random random) {
        return new Location(world, x, y, z);
    }
}
