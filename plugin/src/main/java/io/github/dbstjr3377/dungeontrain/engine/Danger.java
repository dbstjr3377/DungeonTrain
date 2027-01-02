package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 큰 공격이 맞을 자리를 미리 알려주는 붉은 반투명 상자와 느낌표(tools/gen_danger.py). 나타났다가 타격이 나갈 때까지 점점 투명해진다.
 * 공격하는 사람과 그 팀에게는 보이지 않는다.
 */
public final class Danger {
    /** gen_danger.py의 LEVELS. */
    private static final int LEVELS = 12;
    /** 모델 한 칸이 0.25블록이 되는 크기. */
    private static final float SCALE = 4;
    /** 느낌표 글자의 배율. 높이가 1.6블록쯤 된다. */
    private static final float MARK = 4.4f;
    private static final Key MARK_FONT = Key.key("dungeontrain", "danger");
    private static final double MARK_AWAY = 2;
    /** 이보다 작으면 클라이언트가 글자를 그리지 않거나 불투명하게 그린다. */
    private static final int MIN_ALPHA = 27;

    private static final List<Danger> ACTIVE = new ArrayList<>();
    /** 서버 없이 도는 결투 시험(src/sim)에서는 null이고, 그때는 아무것도 보여주지 않는다. */
    private static JavaPlugin plugin;

    private final ItemDisplay area;
    /** 보는 사람마다 하나. */
    private final List<TextDisplay> marks = new ArrayList<>();
    private final BooleanSupplier going;
    private final int ticks;
    /** 움직이며 쓰는 공격이면 지금의 자리와 방향. 가만히 있는 공격이면 null. */
    private final Supplier<Location> follow;
    private final Fighter self;
    private final List<Player> viewers = new ArrayList<>();
    private final Vector3f size;
    private int age;

    private Danger(Fighter self, String model, Vector3f size, Location center, int ticks, BooleanSupplier going, Supplier<Location> follow) {
        this.self = self;
        this.ticks = ticks;
        this.going = going;
        this.follow = follow;
        this.size = size;
        area = spawnArea(center, model, pose(center));
        for (Player p : center.getWorld().getPlayers()) {
            Combatant c = Combat.of(p);
            if (c != null && !Combat.isEnemy(self, c)) continue;
            p.showEntity(plugin, area);
            TextDisplay mark = spawnMark(markFor(p.getLocation(), center, self.location()));
            p.showEntity(plugin, mark);
            marks.add(mark);
            viewers.add(p);
        }
        ACTIVE.add(this);
    }

    private Transformation pose(Location center) {
        Quaternionf turn = new Quaternionf().rotateY((float) Math.toRadians(-center.getYaw()));
        return new Transformation(new Vector3f(0, size.y / 2 + 0.02f, 0), turn, size, new Quaternionf());
    }

    /** 공격하는 사람을 따라 상자와 느낌표를 옮긴다. */
    private void move() {
        Location center = follow.get();
        area.teleport(unturned(center));
        area.setInterpolationDelay(0);
        area.setTransformation(pose(center));
        for (int i = 0; i < marks.size(); i++)
            if (viewers.get(i).isValid() && viewers.get(i).getWorld() == center.getWorld())
                marks.get(i).teleport(unturned(markFor(viewers.get(i).getLocation(), center, self.location())));
    }

    /** 느낌표 자리는 한가운데다. 거기 선 사람은 느낌표 속에 들어가 못 보므로 공격하는 쪽으로 MARK_AWAY만큼 떼어 놓는다. */
    private static Location markFor(Location viewer, Location center, Location attacker) {
        viewer.setY(center.getY());
        if (viewer.distance(center) >= MARK_AWAY) return center;
        Vector to = attacker.toVector().subtract(viewer.toVector()).setY(0);
        if (to.lengthSquared() < 0.01) to = Combat.flat(viewer);
        return viewer.add(to.normalize().multiply(MARK_AWAY));
    }

    private static ItemDisplay spawnArea(Location center, String model, Transformation pose) {
        return center.getWorld().spawn(unturned(center), ItemDisplay.class, e -> {
            common(e);
            e.setItemStack(item(model, LEVELS - 1));
            e.setTransformation(pose);
        });
    }

    /** 느낌표는 글자다. 모델로 만들면 면마다 어두워져 색이 탁해진다. */
    private static TextDisplay spawnMark(Location at) {
        return at.getWorld().spawn(unturned(at), TextDisplay.class, e -> {
            common(e);
            e.setBillboard(Display.Billboard.VERTICAL);
            e.text(Component.text("!").font(MARK_FONT));
            e.setBackgroundColor(Color.fromARGB(0));
            e.setTransformation(new Transformation(new Vector3f(0, 0.1f, 0), new Quaternionf(), new Vector3f(MARK), new Quaternionf()));
        });
    }

    private static Location unturned(Location at) {
        Location l = at.clone();
        l.setYaw(0);
        l.setPitch(0);
        return l;
    }

    private static void common(Display e) {
        e.setPersistent(false);
        e.setVisibleByDefault(false);
        e.setViewRange(2);
        e.setTeleportDuration(1); // 따라 움직일 때 끊기지 않게
        e.setInterpolationDuration(1);
        e.setBrightness(new Display.Brightness(15, 15));
    }

    private static ItemStack item(String model, int level) {
        ItemStack s = Puppet.model(model, null);
        s.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData().addFloat(level));
        return s;
    }

    private static void show(ItemDisplay d, int level) {
        ItemStack s = d.getItemStack();
        s.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData().addFloat(level));
        d.setItemStack(s);
    }

    /** 끝났으면 false. */
    private boolean tick() {
        age++;
        if (age < ticks && going.getAsBoolean() && area.isValid()) {
            if (follow != null) move();
            double t = (double) age / ticks;
            int level = (int) Math.round((1 - t * t) * (LEVELS - 1)); // 처음에는 또렷하고 갈수록 빨리 사라진다
            show(area, level);
            byte alpha = (byte) Math.max(MIN_ALPHA, Math.round((1 - t * t) * 255));
            marks.forEach(m -> m.setTextOpacity(alpha));
            return true;
        }
        remove();
        return false;
    }

    private void remove() {
        area.remove();
        marks.forEach(TextDisplay::remove);
    }

    /** center를 가운데로 반지름 4블록의 원을 ticks 동안 보여준다. going이 false가 되면 바로 지운다. */
    public static void circle(Fighter self, Location center, int ticks, BooleanSupplier going) {
        if (plugin != null) new Danger(self, "danger_disc", new Vector3f(SCALE), center, ticks, going, null);
    }

    /** from에서 from이 보는 쪽으로 뻗은 길이 5.5, 폭 2.5블록의 상자를 보여준다. */
    public static void box(Fighter self, Location from, int ticks, BooleanSupplier going) {
        if (plugin != null) new Danger(self, "danger_box", new Vector3f(SCALE), from.clone().add(Combat.flat(from).multiply(2.75)), ticks, going, null);
    }

    /**
     * 타도의 종베기. 길이 5.2, 폭 1.8블록의 상자가 벨 때까지 칼을 든 사람을 따라다닌다.
     * 베기 직전에 내딛어서 타격 순간에는 몸이 lunge블록 앞에 있으므로 그만큼 앞에 보여준다.
     */
    public static void cut(Fighter self, int ticks, double lunge, BooleanSupplier going) {
        if (plugin == null) return;
        Supplier<Location> at = () -> {
            Location o = self.location();
            return o.add(Combat.flat(o).multiply(2.6 + lunge));
        };
        new Danger(self, "danger_cut", new Vector3f(SCALE * 1.8f / 1.75f, SCALE, SCALE * 5.2f / 5.25f), at.get(), ticks, going, at);
    }

    public static void start(JavaPlugin plugin) {
        Danger.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> ACTIVE.removeIf(d -> !d.tick()), 1, 1);
        Bukkit.getPluginManager().registerEvents(new Listener() {
            @EventHandler void onDisable(PluginDisableEvent e) {
                if (e.getPlugin() != plugin) return;
                ACTIVE.forEach(Danger::remove);
                ACTIVE.clear();
            }
        }, plugin);
    }
}
