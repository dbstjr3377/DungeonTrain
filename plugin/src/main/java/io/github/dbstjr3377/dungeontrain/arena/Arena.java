package io.github.dbstjr3377.dungeontrain.arena;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** 게임 월드와 방. 팀마다 줄(lane) 하나, 줄마다 방 1~12이 +X 방향으로 이어진다. */
public final class Arena {
    private static final String WORLD = "dungeontrain";
    private static final int LANES = 12, LANE_GAP = 48;
    private static final int DUELS = 6, DUEL_GAP = 64, DUEL_Z = -256;
    private static final int LOBBY_X = -256, LOBBY_Z = 0;
    /** 바닥 블록의 높이. 발 높이는 +1. */
    private static final int FLOOR = 100;
    /** 하늘은 밤으로 고정. 좀비 같은 몬스터가 결투장이나 로비에서 타지 않는다. */
    private static final long TIME = 18000;

    /** 방 가운데에서 {x, z}. 앞에서부터 써도 고르게 흩어진다. */
    private static final double[][] SPAWNS = {
        {5, 0}, {1, -6}, {1, 6}, {7, -5}, {7, 5}, {-3, -5}, {-3, 5}, {3, -3}, {3, 3}, {8, -2}, {8, 2}, {0, 0}
    };

    private static World world;
    private static Builder builder;
    private static BlockData doorData;
    private static final Blueprint[] lanePlans = new Blueprint[Theme.ALL.length];

    private Arena() {}

    /** 빈 월드를 만들고 로비를 짓는다. */
    public static void start(JavaPlugin plugin) {
        world = new WorldCreator(WORLD)
                .generator(new VoidGenerator(LOBBY_X, FLOOR + 1, LOBBY_Z))
                .generateStructures(false)
                .createWorld();
        if (world == null) throw new IllegalStateException("게임 월드를 만들지 못했습니다");
        setRules();
        doorData = Bukkit.createBlockData(Plans.DOOR);

        builder = new Builder(plugin, world);
        builder.buildNow(Plans.lobby(), LOBBY_X, FLOOR, LOBBY_Z);
        Blueprint duel = Plans.duel();
        for (int i = 0; i < DUELS; i++) builder.submit(duel, i * DUEL_GAP, FLOOR, DUEL_Z, () -> {});
        for (int lane = 0; lane < LANES; lane++)
            builder.preload(-Plans.WALL, lane * LANE_GAP - Plans.WALL,
                    (Plans.ROOMS - 1) * Plans.PITCH + Plans.WALL, lane * LANE_GAP + Plans.WALL);
        Bukkit.getScheduler().runTaskTimer(plugin, builder, 1, 1);
        Bukkit.getPluginManager().registerEvents(new Protection(), plugin);
    }

    private static void setRules() {
        world.setAutoSave(false);
        world.setDifficulty(Difficulty.NORMAL);
        world.setSpawnLocation(lobby());

        world.setGameRule(GameRules.ADVANCE_TIME, false);
        world.setGameRule(GameRules.ADVANCE_WEATHER, false);
        world.setTime(TIME);
        world.setStorm(false);
        world.setThundering(false);

        // SPAWN_MONSTERS는 켜 둔다. 자연 소환은 SPAWN_MOBS로 충분히 막힌다.
        world.setGameRule(GameRules.SPAWN_MOBS, false);
        world.setGameRule(GameRules.SPAWN_PATROLS, false);
        world.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        world.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        world.setGameRule(GameRules.SPAWN_WARDENS, false);
        world.setGameRule(GameRules.RAIDS, false);

        world.setGameRule(GameRules.MOB_GRIEFING, false);
        world.setGameRule(GameRules.PROJECTILES_CAN_BREAK_BLOCKS, false);
        world.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        world.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        world.setGameRule(GameRules.MAX_ENTITY_CRAMMING, 0);

        world.setGameRule(GameRules.MOB_DROPS, false);
        world.setGameRule(GameRules.BLOCK_DROPS, false);
        world.setGameRule(GameRules.ENTITY_DROPS, false);
        world.setGameRule(GameRules.KEEP_INVENTORY, true);
        world.setGameRule(GameRules.IMMEDIATE_RESPAWN, true);
        world.setGameRule(GameRules.RESPAWN_RADIUS, 0);
        world.setGameRule(GameRules.NATURAL_HEALTH_REGENERATION, false);
        world.setGameRule(GameRules.FALL_DAMAGE, false);

        world.setGameRule(GameRules.SHOW_DEATH_MESSAGES, false);
        world.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        world.setGameRule(GameRules.LOCATOR_BAR, false);
        world.setGameRule(GameRules.SPECTATORS_GENERATE_CHUNKS, false);
    }

    public static World world() {
        return world;
    }

    public static Location lobby() {
        return new Location(world, LOBBY_X, FLOOR + 1, LOBBY_Z, -90, 0);
    }

    /** 이 줄의 방 1~12을 스테이지 테마로 짓거나 다시 꾸민다. 문은 모두 닫힌다. 여러 틱에 나눠 짓고 끝나면 done. */
    public static void prepareLane(int lane, int stage, Runnable done) {
        int theme = Theme.index(stage);
        if (lanePlans[theme] == null) lanePlans[theme] = Plans.lane(Theme.ALL[theme]);
        builder.submit(lanePlans[theme], 0, FLOOR, lane * LANE_GAP, done);
    }

    /** 방 1~10, 11(보상 방), 12(추가 몬스터 방). */
    public static RoomArea room(int lane, int room) {
        Location center = new Location(world, (room - 1) * Plans.PITCH + 0.5, FLOOR + 1, lane * LANE_GAP + 0.5);
        Location entrance = center.clone().add(-7, 0, 0);
        entrance.setYaw(-90);
        List<Location> spawns = new ArrayList<>(SPAWNS.length);
        for (double[] s : SPAWNS) spawns.add(facingWest(center.clone().add(s[0], 0, s[1])));
        double half = Plans.WALL - 0.5;
        return new RoomArea(center, entrance, half, half, spawns);
    }

    private static Location facingWest(Location l) {
        l.setYaw(90);
        return l;
    }

    /** room과 room+1 사이의 문. */
    public static void openDoor(int lane, int room) {
        setDoor(lane, room, true);
    }

    public static void closeDoor(int lane, int room) {
        setDoor(lane, room, false);
    }

    private static void setDoor(int lane, int room, boolean open) {
        if (room < 1 || room >= Plans.ROOMS) return;
        int x = (room - 1) * Plans.PITCH + Plans.WALL, z = lane * LANE_GAP;
        BlockData data = open ? Material.AIR.createBlockData() : doorData;
        boolean changed = false;
        for (int gap = 0; gap <= Plans.DOOR_GAP; gap += Plans.DOOR_GAP)
            for (int dz = -Plans.DOOR_HALF; dz <= Plans.DOOR_HALF; dz++)
                for (int y = 1; y <= Plans.DOOR_HEIGHT; y++) {
                    Block block = world.getBlockAt(x + gap, FLOOR + y, z + dz);
                    if (block.getType() == data.getMaterial()) continue;
                    block.setBlockData(data, false);
                    changed = true;
                }
        if (!changed) return;
        for (int gap = 0; gap <= Plans.DOOR_GAP; gap += Plans.DOOR_GAP)
            world.spawnParticle(Particle.BLOCK, x + gap + 0.5, FLOOR + 3, z + 0.5, 40, 0.1, 1, 1.2, doorData);
        Location middle = new Location(world, x + Plans.DOOR_GAP / 2.0 + 0.5, FLOOR + 2, z + 0.5);
        world.playSound(middle, open ? Sound.BLOCK_IRON_DOOR_OPEN : Sound.BLOCK_IRON_DOOR_CLOSE, 1.5f, 0.7f);
        world.playSound(middle, open ? Sound.BLOCK_PISTON_EXTEND : Sound.BLOCK_PISTON_CONTRACT, 0.8f, 0.6f);
    }

    /** 결투장 i(0부터). side 0과 1의 시작 자리는 서로 마주 본다. */
    public static RoomArea duel(int i) {
        Location center = duelCenter(i);
        List<Location> spawns = new ArrayList<>(12);
        for (int n = 0; n < 12; n++) {
            double angle = Math.PI * 2 * n / 12;
            spawns.add(center.clone().add(Math.cos(angle) * 8, 0, Math.sin(angle) * 8));
        }
        double half = Plans.DUEL_HALF + 0.5;
        return new RoomArea(center, duelStart(i, 0, 0), half, half, spawns);
    }

    public static Location duelStart(int i, int side, int member) {
        int dz = switch (member) {
            case 1 -> 2;
            case 2 -> -2;
            default -> 0;
        };
        Location l = duelCenter(i).add(side == 0 ? -9 : 9, 0, dz);
        l.setYaw(side == 0 ? -90 : 90);
        return l;
    }

    private static Location duelCenter(int i) {
        return new Location(world, i * DUEL_GAP + 0.5, FLOOR + 1, DUEL_Z + 0.5);
    }

    /** 방의 블록을 부수거나 놓지 못한다. 크리에이티브는 예외. */
    private static final class Protection implements Listener {
        @EventHandler
        public void onBreak(BlockBreakEvent e) {
            if (e.getBlock().getWorld() == world && e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
        }

        @EventHandler
        public void onPlace(BlockPlaceEvent e) {
            if (e.getBlock().getWorld() == world && e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
        }
    }
}
