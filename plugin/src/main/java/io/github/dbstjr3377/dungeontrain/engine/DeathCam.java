package io.github.dbstjr3377.dungeontrain.engine;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/** 결투에서 쓰러진 사람의 화면. 눈에서 뒤로 빠져나와 몸 둘레를 돌며 올라가 터지는 자기 몸을 내려다본다. */
public final class DeathCam {
    /** 움직이는 시간(틱)과 시선을 몸으로 돌리는 시간. */
    private static final int TICKS = 60, AIM = 10;
    /** 다 움직였을 때 몸에서 떨어진 거리와 높이(블록), 도는 각도. */
    private static final double DISTANCE = 4.6, RISE = 3.6, ORBIT = 240;
    private static final double EYE = 1.62, CENTER = 0.95, WALL_GAP = 0.3;

    private static final Map<UUID, DeathCam> ACTIVE = new HashMap<>();
    private static JavaPlugin plugin;

    private final Player player;
    /** 쓰러진 자리와 그때의 시선. */
    private final Location body;
    private final BooleanSupplier stay;
    private final ItemDisplay camera;
    private int age;

    private DeathCam(Player player, BooleanSupplier stay) {
        this.player = player;
        this.stay = stay;
        body = player.getLocation();
        camera = body.getWorld().spawn(at(0), ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setVisibleByDefault(false);
            d.setTeleportDuration(2);
        });
        player.showEntity(plugin, camera);
    }

    /** 다 움직인 뒤에는 stay가 true인 동안 그 자리에 머물고, 아니면 몸으로 돌아간다. */
    public static void play(Player p, BooleanSupplier stay) {
        if (p.getGameMode() != GameMode.ADVENTURE) return;
        stop(p);
        ACTIVE.put(p.getUniqueId(), new DeathCam(p, stay));
    }

    public static boolean watching(Player p) { return ACTIVE.containsKey(p.getUniqueId()); }

    /** 쓰러진 자리로 돌려놓는다. */
    public static void stop(Player p) {
        DeathCam c = ACTIVE.remove(p.getUniqueId());
        if (c != null) c.restore();
    }

    private void restore() {
        if (player.getGameMode() == GameMode.SPECTATOR) {
            player.setSpectatorTarget(null);
            player.teleport(body);
            player.setGameMode(GameMode.ADVENTURE);
        }
        camera.remove();
    }

    private void tick() {
        age++;
        if (age > TICKS) {
            if (!stay.getAsBoolean()) {
                stop(player);
                return;
            }
        } else {
            camera.teleport(at((double) age / TICKS));
        }
        if (age < 2) return; // 클라이언트가 카메라를 받은 다음에 옮겨 탄다
        if (player.getGameMode() != GameMode.SPECTATOR) player.setGameMode(GameMode.SPECTATOR);
        if (player.getSpectatorTarget() != camera) player.setSpectatorTarget(camera); // 웅크려서 빠져나와도 되돌린다
    }

    /** 움직임의 t(0~1)에서 카메라의 자리와 방향. */
    private Location at(double t) {
        double out = 1 - Math.pow(1 - t, 5), turn = (1 - Math.cos(Math.PI * t)) / 2;
        double angle = Math.toRadians(body.getYaw() + 180 + ORBIT * turn), r = DISTANCE * out;
        Location center = body.clone().add(0, CENTER, 0);
        Vector to = new Vector(-Math.sin(angle) * r, EYE - CENTER + RISE * turn, Math.cos(angle) * r);
        double length = to.length();
        RayTraceResult wall = body.getWorld().rayTraceBlocks(center, to, length + WALL_GAP, FluidCollisionMode.NEVER, true);
        if (wall != null) to.multiply(Math.max(0.1, wall.getHitPosition().distance(center.toVector()) - WALL_GAP) / length);
        Location eye = center.clone().add(to), look = eye.clone().setDirection(to.multiply(-1));
        double aim = Math.min(1, age / (double) AIM);
        aim = 1 - Math.pow(1 - aim, 3);
        eye.setYaw((float) (body.getYaw() + wrap(look.getYaw() - body.getYaw()) * aim));
        eye.setPitch((float) (body.getPitch() + (look.getPitch() - body.getPitch()) * aim));
        return eye;
    }

    private static double wrap(double degrees) { return degrees - 360 * Math.floor((degrees + 180) / 360); }

    public static void start(JavaPlugin plugin) {
        DeathCam.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> List.copyOf(ACTIVE.values()).forEach(DeathCam::tick), 1, 1);
        Bukkit.getPluginManager().registerEvents(new Listener() {
            @EventHandler void onQuit(PlayerQuitEvent e) { stop(e.getPlayer()); }

            @EventHandler void onDisable(PluginDisableEvent e) {
                if (e.getPlugin() == plugin) List.copyOf(ACTIVE.values()).forEach(c -> stop(c.player));
            }
        }, plugin);
    }
}
