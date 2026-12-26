package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * 피해 숫자 표시. 때린 사람과 맞은 사람에게 각자 자기 것만 보인다.
 * 맞을 때마다 튀어나오는 숫자(Popup)와, 지속 피해를 모아 다리 쪽에 유지하는 합계(DotTotal)가 있다.
 */
public final class DamageText implements Combat.Listener, Listener {
    /** 표시 엔티티 상한. 넘으면 오래된 숫자부터 지운다. */
    private static final int MAX_LABELS = 200;
    /** 이만큼 차면 지속 피해와 추가 효과의 작은 숫자는 띄우지 않는다. */
    private static final int MAX_MINOR = 140;
    private static final double MAX_DISTANCE_SQ = 48 * 48;
    /** 추가 피해가 이만큼(틱) 없으면 합계가 사라진다. */
    private static final int TOTAL_IDLE = 30;
    /** 대상이 죽은 뒤 합계가 남는 시간(틱). */
    private static final int TOTAL_AFTER_DEATH = 14;
    private static final int TOTAL_FADE = 8;
    /** 튀어나온 숫자가 투명해지기 시작하는 때(수명의 비율). 크기는 줄지 않는다. */
    private static final double FADE_FROM = 0.6;
    private static final int COUNT_UP = 6;

    private static DamageText instance;

    private final JavaPlugin plugin;
    /** 리소스팩을 서버가 보내지 않고 직접 넣어 쓰는 경우 true로 둔다. */
    private final boolean assumePack;
    private final List<Popup> popups = new ArrayList<>();
    private final List<DotTotal> totals = new ArrayList<>();
    private int side = 1;

    private DamageText(JavaPlugin plugin) {
        this.plugin = plugin;
        this.assumePack = plugin.getConfig().getBoolean("damage-text.assume-pack", false);
    }

    public static void start(JavaPlugin plugin) {
        instance = new DamageText(plugin);
        Combat.addListener(instance);
        Bukkit.getPluginManager().registerEvents(instance, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, instance::tick, 1, 1);
    }

    /** 표시 중인 숫자를 모두 없앤다. 플러그인이 꺼질 때는 알아서 불린다. */
    public static void clear() {
        if (instance != null) instance.removeAll(null);
    }

    private void removeAll(World world) {
        popups.removeIf(p -> removeIn(p.label, world));
        totals.removeIf(t -> removeIn(t.label, world));
    }

    private static boolean removeIn(DamageTextLabel l, World world) {
        if (world != null && l.display.getWorld() != world) return false;
        l.remove();
        return true;
    }

    @EventHandler
    void onDisable(PluginDisableEvent e) {
        if (e.getPlugin() == plugin) removeAll(null);
    }

    @EventHandler(ignoreCancelled = true)
    void onWorldUnload(WorldUnloadEvent e) { removeAll(e.getWorld()); }

    // ---- 전투 이벤트 ----

    @Override
    public void onDamage(DamageInfo d) {
        for (Player viewer : viewers(d)) show(viewer, d);
    }

    @Override
    public void onDodge(DamageInfo d) {
        for (Player viewer : viewers(d))
            popup(viewer, d, Component.text("회피", DamageTextStyle.DODGE), false, 0.11, 0, 0);
    }

    /** 때린 사람과 맞은 사람. 같은 월드의 가까운 플레이어만. */
    private static List<Player> viewers(DamageInfo d) {
        List<Player> l = new ArrayList<>(2);
        LivingEntity target = d.target.entity();
        if (target == null) return l;
        for (Combatant c : new Combatant[] {d.source, d.target}) {
            Player p = c instanceof Fighter f ? f.player() : null;
            if (p != null && !l.contains(p) && p.getWorld() == target.getWorld()
                    && p.getLocation().distanceSquared(target.getLocation()) < MAX_DISTANCE_SQ) l.add(p);
        }
        return l;
    }

    private void show(Player viewer, DamageInfo d) {
        boolean pack = assumePack || viewer.hasResourcePack();
        int fixed = (int) Math.round(d.fixed);
        int main = (int) Math.round(d.amount) - fixed;
        if (d.kind == DamageInfo.Kind.DOT) addTotal(viewer, d, pack);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double x = r.nextDouble(-0.12, 0.12);
        double y = r.nextDouble(-0.1, 0.15);
        if (main > 0) {
            double size = DamageTextStyle.size(d, main);
            popup(viewer, d, DamageTextStyle.number(d, main, pack), pack, size, x, y);
            y -= size * 0.55;
        }
        if (fixed > 0) {
            // 고정 피해는 본 숫자 바로 아래에서 함께 움직인다.
            double size = DamageTextStyle.size(fixed, d.target.maxHp());
            if (main > 0) {
                side = -side; // 본 숫자와 같은 쪽으로
                y -= size * 0.7;
            }
            popup(viewer, d, DamageTextStyle.plain(fixed, DamageTextStyle.FIXED, pack), pack, size, x, y);
        }
    }

    /** 맞은 사람 자신의 화면에서는 몸이 보이지 않으므로 시선 앞 아래쪽에 띄운다. */
    private static Location inFront(Player p, double distance, double heightFromFeet) {
        Location l = p.getLocation();
        return l.add(Combat.flat(l).multiply(distance)).add(0, heightFromFeet, 0);
    }

    // ---- 튀어나오는 숫자 ----

    private void popup(Player viewer, DamageInfo d, Component text, boolean pack, double size, double x, double y) {
        int count = popups.size() + totals.size();
        if (!d.isDirect() && count >= MAX_MINOR) return;
        if (count >= MAX_LABELS) {
            if (popups.isEmpty()) return;
            popups.removeFirst().label.remove();
        }
        LivingEntity target = d.target.entity();
        boolean self = target == viewer;
        Location at = self ? inFront(viewer, 2.4, 0.95)
                : target.getLocation().add(0, Math.clamp(target.getHeight() * 0.75, 0.6, 2.4), 0);
        popups.add(new Popup(new DamageTextLabel(plugin, viewer, at, text, pack), d, self ? size * 0.85 : size, x, y));
    }

    private final class Popup {
        final DamageTextLabel label;
        final double size;
        final double x;
        final double y;
        final double reach;
        final double rise;
        final double punch;
        final int life;
        final long born = Combat.now();

        Popup(DamageTextLabel label, DamageInfo d, double size, double x, double y) {
            this.label = label;
            double k = label.distanceScale();
            boolean dot = d.kind == DamageInfo.Kind.DOT;
            side = -side;
            this.size = size * k;
            this.x = (side * 0.12 + x) * k;
            this.y = y * k;
            reach = side * (dot ? 0.2 : 0.55) * k;
            rise = (dot ? 0.3 : 0.42) * k;
            punch = d.megaCrit ? 2.2 : d.crit ? 1.9 : dot ? 1.2 : 1.55;
            life = d.megaCrit ? 34 : d.crit ? 27 : dot ? 17 : 22;
            pose(0, 0);
        }

        /** 끝났으면 false. */
        boolean tick(long now) {
            int age = (int) (now - born);
            if (age >= life || !label.alive()) return false;
            // 2틱마다 3틱 뒤 모습으로 보낸다. 조금 겹쳐야 끊기지 않는다. 사라질 때는 투명도가 매끄럽게 매 틱 보낸다.
            if (age >= life * FADE_FROM - 2) pose(Math.min(life, age + 2), 2);
            else if (age % 2 == 1) pose(Math.min(life, age + 3), 3);
            return true;
        }

        private void pose(int t, int duration) {
            double p = (double) t / life;
            double arc = 1 - Math.pow((p - 0.42) / 0.42, 2); // 42%에서 가장 높은 포물선
            double scale = 1 + (punch - 1) * Math.pow(1 - Math.min(1, t / 5.0), 2);
            label.fade(x + reach * easeOut(p), y + rise * arc, size * scale, 1 - Math.max(0, (p - FADE_FROM) / (1 - FADE_FROM)), duration);
        }
    }

    // ---- 지속 피해 합계 ----

    private void addTotal(Player viewer, DamageInfo d, boolean pack) {
        for (DotTotal t : totals) {
            if (t.label.viewer == viewer && t.target == d.target && !t.closing()) {
                t.add(d);
                return;
            }
        }
        if (popups.size() + totals.size() < MAX_LABELS) totals.add(new DotTotal(viewer, d, pack));
    }

    private final class DotTotal {
        final Combatant target;
        final DamageTextLabel label;
        final boolean self;
        final boolean pack;
        double total;
        /** 숫자가 올라가기 시작한 값과 지금 보이는 값. */
        double from;
        int shown;
        TextColor color;
        /** 마지막으로 커지기 시작한 틱과 그때의 배율. */
        long popAt;
        double popFrom = 0.4;
        /** 대상이 죽거나 사라진 틱과, 사라지기 시작한 틱. */
        long goneAt = Long.MAX_VALUE;
        long endAt = Long.MAX_VALUE;

        DotTotal(Player viewer, DamageInfo d, boolean pack) {
            this.target = d.target;
            this.pack = pack;
            this.self = d.target.entity() == viewer;
            total = from = d.amount;
            shown = Math.max(1, (int) Math.round(total));
            color = DamageTextStyle.element(d.element);
            popAt = Combat.now();
            label = new DamageTextLabel(plugin, viewer, anchor(viewer),
                    DamageTextStyle.plain(shown, color, pack), pack);
            label.display.setTeleportDuration(3);
            label.animate(0, 0, height() * popFrom, 255, 0);
        }

        boolean closing() { return Combat.now() >= endAt; }

        void add(DamageInfo d) {
            long now = Combat.now();
            from = value(now);
            popFrom = pop(now - popAt);
            popAt = now;
            total += d.amount;
            color = DamageTextStyle.element(d.element);
            label.display.text(DamageTextStyle.plain(shown, color, pack));
        }

        private double value(long now) {
            return from + (total - from) * easeOut(Math.min(1, (now - popAt) / (double) COUNT_UP));
        }

        /** 2틱 동안 확 커졌다가 5틱 동안 돌아온다. */
        private double pop(long age) {
            double peak = 1.45;
            if (age <= 0) return popFrom;
            if (age <= 2) return popFrom + (peak - popFrom) * easeOut(age / 2.0);
            return peak + (1 - peak) * easeInOut(Math.min(1, (age - 2) / 5.0));
        }

        private double height() {
            double s = Math.clamp(DamageTextStyle.size(total, target.maxHp()), 0.13 * DamageTextStyle.SCALE, 0.28 * DamageTextStyle.SCALE);
            return s * label.distanceScale();
        }

        private Location anchor(Player viewer) {
            if (self) return inFront(viewer, 2.6, 0.45);
            LivingEntity e = target.entity();
            return e.getLocation().add(0, Math.min(0.4, e.getHeight() * 0.25), 0);
        }

        boolean tick(long now) {
            if (!label.alive()) return false;
            if (now >= endAt) {
                label.fade(0, 0, height(), 1 - (now - endAt + 2) / (double) TOTAL_FADE, 2);
                return now < endAt + TOTAL_FADE;
            }

            LivingEntity e = target.entity();
            boolean gone = target.dead || e == null || !e.isValid() || e.getWorld() != label.display.getWorld();
            if (!gone) {
                goneAt = Long.MAX_VALUE;
                follow(anchor(label.viewer));
            } else if (goneAt > now) {
                goneAt = now;
            }

            long age = now - popAt;
            int v = Math.max(1, (int) Math.round(value(now)));
            if (v != shown) {
                shown = v;
                label.display.text(DamageTextStyle.plain(shown, color, pack));
            }
            if (age >= TOTAL_IDLE || now - goneAt >= TOTAL_AFTER_DEATH) {
                endAt = now + 1;
            } else if (age > 0 && age <= 8) {
                label.animate(0, 0, height() * pop(age + 1), 255, 1);
            }
            return true;
        }

        private void follow(Location to) {
            to.setYaw(0);
            to.setPitch(0);
            if (to.distanceSquared(label.display.getLocation()) > 1e-4) label.display.teleport(to);
        }
    }

    // ---- 매 틱 ----

    private void tick() {
        long now = Combat.now();
        popups.removeIf(p -> {
            if (p.tick(now)) return false;
            p.label.remove();
            return true;
        });
        totals.removeIf(t -> {
            if (t.tick(now)) return false;
            t.label.remove();
            return true;
        });
    }

    private static double easeOut(double t) { return 1 - (1 - t) * (1 - t); }

    private static double easeInOut(double t) { return t < 0.5 ? 2 * t * t : 1 - 2 * (1 - t) * (1 - t); }
}
