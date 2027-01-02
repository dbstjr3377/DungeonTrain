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

/** 이빨검의 참격(tools/gen_tooth.py). 보여주기만 하고 피해는 평타와 스킬이 준다. */
public final class Gash {
    /** 모델의 길이(블록). */
    private static final float LENGTH = 3;
    private static final int DARK = 2, SPLASH = 3, LIFE = 15;
    private static final float LIFT = (float) Math.toRadians(26);
    /** 톱니 참격이 틱마다 보여주는 그림. */
    private static final int[] BITE = {0, 1, 2, 2, 3, 4};

    private static final List<Gash> ACTIVE = new ArrayList<>();
    /** 서버 없이 도는 결투 시험(src/sim)에서는 false이고, 그때는 아무것도 보여주지 않는다. */
    private static boolean started;

    private final ItemDisplay display;
    private final Quaternionf turn;
    /** 붉은 참격의 길이 배율. 톱니 참격이면 0. */
    private final float length, width;
    private int age;

    private Gash(Location at, String model, Quaternionf turn, Vector3f size, float length, float width) {
        this.turn = turn;
        this.length = length;
        this.width = width;
        Location l = at.clone();
        l.setYaw(0);
        l.setPitch(0);
        display = l.getWorld().spawn(l, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setViewRange(2);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setItemStack(Puppet.model(model, null));
            d.setTransformation(new Transformation(new Vector3f(), turn, size, new Quaternionf()));
        });
        ACTIVE.add(this);
    }

    private static Quaternionf facing(Location at) { return new Quaternionf().rotateY((float) Math.toRadians(-at.getYaw())); }

    /** 끝났으면 false. */
    private boolean tick() {
        age++;
        if (!display.isValid() || age >= (length > 0 ? LIFE : BITE.length)) {
            display.remove();
            return false;
        }
        if (length == 0) {
            if (BITE[age] != BITE[age - 1]) display.setItemStack(Puppet.model("bite_" + BITE[age], null));
            return true;
        }
        if (age == DARK) display.setItemStack(Puppet.model("gash_splash", null));
        if (age == DARK + SPLASH) display.setItemStack(Puppet.model("gash_red", null));
        // 검게 번쩍인 뒤 단번에 굵어졌다가 점점 빠르게 가늘어진다
        double p = (age - DARK) / (double) (LIFE - 1 - DARK);
        float t = width * (float) (age < DARK ? 0.35 : 1 - p * p);
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(1);
        display.setTransformation(new Transformation(new Vector3f(), turn, new Vector3f(length, t, t), new Quaternionf()));
        return true;
    }

    /** 붉은 참격 하나. at을 가운데로 길이 blocks, 보는 방향에서 roll도 기울고 앞뒤로 yaw도 비튼다. wide는 굵기 배율. */
    public static void cut(Location at, double blocks, double roll, double yaw, double wide) {
        float s = (float) blocks / LENGTH, w = s * (float) wide;
        if (started) new Gash(at, "gash_dark", facing(at).rotateY((float) Math.toRadians(yaw)).rotateZ((float) Math.toRadians(roll)),
                new Vector3f(s, w * 0.3f, w * 0.3f), s, w);
    }

    /** 평타의 톱니 참격. feet에 선 사람의 앞을 반지름 range블록으로 훑는다. 눈높이에서 가시가 보이게 먼 쪽을 들어 올리고, 위에서 본 길이는 그대로 둔다. flip이면 반대쪽에서 온다. */
    static void bite(Location feet, double range, boolean flip) {
        float s = (float) range * 2;
        if (started) new Gash(feet.clone().add(0, 0.25, 0), "bite_0", facing(feet).rotateZ((float) Math.toRadians(flip ? 12 : -12))
                .rotateX((float) Math.PI / 2 - LIFT).rotateY(flip ? (float) Math.PI : 0), new Vector3f(s, s / (float) Math.cos(LIFT), 1), 0, 0);
    }

    public static void start(JavaPlugin plugin) {
        started = true;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> ACTIVE.removeIf(g -> !g.tick()), 1, 1);
        Bukkit.getPluginManager().registerEvents(new Listener() {
            @EventHandler void onDisable(PluginDisableEvent e) {
                if (e.getPlugin() != plugin) return;
                ACTIVE.forEach(g -> g.display.remove());
                ACTIVE.clear();
            }
        }, plugin);
    }
}
