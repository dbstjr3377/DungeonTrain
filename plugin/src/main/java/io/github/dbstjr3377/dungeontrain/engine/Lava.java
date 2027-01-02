package io.github.dbstjr3377.dungeontrain.engine;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 바닥에 깔리는 용암 장판과 솟구치는 용암 기둥(tools/gen_lava.py). 보여주기만 하고 피해는 스킬이 준다. */
public final class Lava {
    /** 모델에서 용암 원의 반지름(칸). 재와 돌은 그 바깥에 있다. */
    private static final float POOL_RADIUS = 20;
    private static final int SPREAD = 5, SINK = 8, RISE = 3, FALL = 7;

    private static final List<Lava> ACTIVE = new ArrayList<>();
    /** 서버 없이 도는 결투 시험(src/sim)에서는 false이고, 그때는 아무것도 보여주지 않는다. */
    private static boolean started;

    private final ItemDisplay display;
    private final Quaternionf turn;
    private final Vector3f full, flat;
    private final int grow, hold, shrink;
    private int age;

    private Lava(Location at, String model, float yaw, Vector3f from, Vector3f full, Vector3f flat, int delay, int grow, int hold, int shrink) {
        turn = new Quaternionf().rotateY((float) Math.toRadians(-yaw));
        this.full = full;
        this.flat = flat;
        this.grow = grow;
        this.hold = hold;
        this.shrink = shrink;
        age = -delay - 1; // 처음 크기를 클라이언트가 받은 뒤에 커지기 시작한다
        Location l = at.clone();
        l.setYaw(0);
        l.setPitch(0);
        display = l.getWorld().spawn(l, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setViewRange(2);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setItemStack(Puppet.model(model, null));
            d.setTransformation(pose(from));
        });
        ACTIVE.add(this);
    }

    /** 모델의 바닥이 늘 땅에 닿게 한다. */
    private Transformation pose(Vector3f size) {
        return new Transformation(new Vector3f(0, size.y / 2 + 0.01f, 0), turn, size, new Quaternionf());
    }

    private void to(Vector3f size, int ticks) {
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(ticks);
        display.setTransformation(pose(size));
    }

    /** 끝났으면 false. */
    private boolean tick() {
        age++;
        if (age == 0) to(full, grow);
        if (age == grow + hold) to(flat, shrink);
        if (age < grow + hold + shrink && display.isValid()) return true;
        display.remove();
        return false;
    }

    /** at을 가운데로 반지름 radius블록의 장판을 ticks 동안 깐다. */
    public static void pool(Location at, double radius, int ticks) {
        float s = (float) radius * 16 / POOL_RADIUS;
        if (started) new Lava(at, "lava_pool", at.getYaw(), new Vector3f(s * 0.25f, s * 0.5f, s * 0.25f), new Vector3f(s), new Vector3f(s * 0.3f, s * 0.05f, s * 0.3f),
                0, SPREAD, ticks - SPREAD, SINK);
    }

    /** delay틱 뒤에 at에서 용암 기둥이 솟았다가 꺼진다. size 1이면 높이 1.8블록. */
    public static void spout(Location at, double size, int delay) {
        float s = (float) size;
        if (started) new Lava(at, "lava_spout", (float) (Math.random() * 360), new Vector3f(s * 0.7f, 0.02f, s * 0.7f), new Vector3f(s), new Vector3f(s * 0.35f, 0.02f, s * 0.35f),
                delay, RISE, 2, FALL);
    }

    public static void start(JavaPlugin plugin) {
        started = true;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> ACTIVE.removeIf(l -> !l.tick()), 1, 1);
        Bukkit.getPluginManager().registerEvents(new Listener() {
            @EventHandler void onDisable(PluginDisableEvent e) {
                if (e.getPlugin() != plugin) return;
                ACTIVE.forEach(l -> l.display.remove());
                ACTIVE.clear();
            }
        }, plugin);
    }
}
