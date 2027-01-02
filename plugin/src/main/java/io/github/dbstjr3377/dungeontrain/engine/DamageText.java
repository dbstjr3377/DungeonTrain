package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.Status;
import io.github.dbstjr3377.dungeontrain.core.WeaponDef;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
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
 * 맞을 때 튀어나오는 숫자(Popup)와, 지속 피해를 모아 다리 쪽에 유지하는 합계(DotTotal)가 있다.
 * 합계는 지속 피해가 끝나면 맞은 숫자처럼 튀어 오르며 사라진다. 내가 받는 지속 피해는 나에게 보여주지 않는다.
 */
public final class DamageText implements Combat.Listener, Listener {
    /** 표시 엔티티 상한. 넘으면 오래된 숫자부터 지운다. */
    private static final int MAX_LABELS = 200;
    /** 이만큼 차면 지속 피해와 추가 효과의 작은 숫자는 띄우지 않는다. */
    private static final int MAX_MINOR = 140;
    private static final double MAX_DISTANCE_SQ = 48 * 48;
    /** 추가 피해가 이만큼(틱) 없으면 합계가 날아간다. */
    private static final int TOTAL_IDLE = 30;
    /** 대상이 죽은 뒤 합계가 남는 시간(틱). */
    private static final int TOTAL_AFTER_DEATH = 14;
    /** 같은 대상이 이 시간(0.1초) 안에 또 맞으면 새 숫자를 띄우지 않고 떠 있는 숫자에 더한다. */
    private static final int MERGE = 2;
    /** 한 숫자로 합치는 피해 유형 수. 넘으면 속성 피해를 따로 띄운다. */
    private static final int MAX_TYPES = 3;
    /** 튀어나온 숫자가 떠 있는 시간(0.8초)과 튀어 오르는 높이, 옆으로 가는 거리(블록). */
    private static final int LIFE = 16;
    private static final double RISE = 1.0, REACH = 0.8;
    /** 가장 높이 올라가는 때와 투명해지기 시작하는 때(수명의 비율). 크기는 줄지 않는다. */
    private static final double TOP = 0.55, FADE_FROM = 0.35;
    private static final int COUNT_UP = 6;

    private static DamageText instance;

    private final JavaPlugin plugin;
    /** 리소스팩을 서버가 보내지 않고 직접 넣어 쓰는 경우 true로 둔다. */
    private final boolean assumePack;
    private final List<Popup> popups = new ArrayList<>();
    private final List<Batch> batches = new ArrayList<>();
    private final List<DotTotal> totals = new ArrayList<>();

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
        batches.clear();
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
        for (Player viewer : viewers(d))
            if (d.target.entity() != viewer) show(viewer, d); // 자기가 입는 피해는 띄우지 않는다
    }

    @Override
    public void onDodge(DamageInfo d) {
        for (Player viewer : viewers(d)) {
            int side = randomSide();
            boolean moving = assumePack || viewer.hasResourcePack();
            TextColor color = moving ? DamageTextStyle.moving(DamageTextStyle.DODGE, side, viewer.getWorld().getGameTime()) : DamageTextStyle.DODGE;
            popup(viewer, d.target, true, Component.text("회피", color), false, moving, 0.11, 1.55, jitter(), 0, side);
        }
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
        if (d.kind == DamageInfo.Kind.DOT) addTotal(viewer, d, pack);
        long now = Combat.now();
        batches.removeIf(b -> now - b.born > MERGE);
        for (Batch b : batches) {
            if (b.viewer == viewer && b.target == d.target) {
                b.add(d);
                return;
            }
        }
        Batch b = new Batch(viewer, d.target, pack);
        batches.add(b);
        b.add(d);
    }

    /**
     * 0.1초 안에 들어온 피해를 모은 것. 유형(고정, 속성마다 하나, 일반)이 3개까지면 숫자 하나로 합치고, 넘으면 속성 피해만 따로 띄운다.
     * 합친 숫자의 색은 고정, 속성, 일반 순으로 앞선 유형을 따른다. 첫 피해는 기다리지 않고 바로 띄우고 숫자를 고쳐 나간다.
     */
    private final class Batch {
        final Player viewer;
        final Combatant target;
        final boolean pack;
        final long born = Combat.now();
        final long time;
        final int side = randomSide();
        /** 나눠 띄운 숫자들이 가운데로 정렬되게 같은 값을 쓴다. */
        final double x = jitter();
        DamageTextStyle.Sum fixed, normal;
        final Map<Status, DamageTextStyle.Sum> elements = new EnumMap<>(Status.class);
        /** 떠 있는 숫자. 둘째 칸은 따로 띄운 속성 피해. */
        final Popup[] shown = new Popup[2];
        /** 속성으로 바뀐 몫이 있는 피해가 들어와서 속성 피해를 늘 따로 띄운다. */
        boolean apart;

        Batch(Player viewer, Combatant target, boolean pack) {
            this.viewer = viewer;
            this.target = target;
            this.pack = pack;
            time = viewer.getWorld().getGameTime();
        }

        void add(DamageInfo d) {
            double main = d.amount - d.fixed;
            if (d.fixed > 0) fixed = DamageTextStyle.Sum.of(d.fixed, DamageTextStyle.FIXED, main > 0 ? null : d).plus(fixed);
            if (main > 0) {
                if (d.converted > 0) {
                    apart = true;
                    elements.merge(d.convertedTo, DamageTextStyle.Sum.of(main * d.converted, DamageTextStyle.element(d.convertedTo), d).ownColor(), (a, b) -> a.plus(b));
                }
                DamageTextStyle.Sum hit = DamageTextStyle.Sum.of(main * (1 - d.converted), DamageTextStyle.element(d.element), d);
                if (keepsColor(d)) hit = hit.ownColor();
                if (d.element == null) normal = hit.plus(normal);
                else elements.merge(d.element, hit, (a, b) -> a.plus(b));
            }
            DamageTextStyle.Sum element = elements.values().stream().sorted(Comparator.comparingDouble((DamageTextStyle.Sum x) -> -x.amount()))
                    .reduce(DamageTextStyle.Sum::plus).orElse(null); // 속성끼리는 가장 큰 것의 색
            int types = (fixed == null ? 0 : 1) + (normal == null ? 0 : 1) + elements.size();
            boolean split = (apart || types > MAX_TYPES) && (fixed != null || normal != null); // 속성뿐이면 나눌 것이 없다
            DamageTextStyle.Sum all = null;
            for (DamageTextStyle.Sum x : new DamageTextStyle.Sum[] {fixed, split ? null : element, normal})
                if (x != null) all = all == null ? x : all.plus(x);
            // 위에서부터 고정, 속성, 일반 순. 고정 피해가 없으면 속성 피해가 위로 간다
            double gap = split && shown[1] == null ? all.size(target.maxHp()) * 0.6 : 0;
            // 둘로 나뉘면 치명타 글자는 위에 뜨는 숫자에만 붙인다
            boolean two = split && Math.round(element.amount()) >= 1 && Math.round(all.amount()) >= 1, elementUp = fixed == null;
            if (two && elementUp && all.crit() && !element.crit()) two = false; // 위에 붙일 글자가 없으면 아래에 붙인다
            if (two && !elementUp && element.crit() && !all.crit()) two = false;
            update(0, all, !two || !elementUp, split && elementUp ? -gap : gap);
            if (split) update(1, element, !two || elementUp, elementUp ? gap : -gap);
        }

        /** 공격 피해의 일부를 속성으로 바꾸는 무기(토룡의 비늘검)의 그 속성 피해인지. 치명타가 나도 속성 색으로 보여준다. */
        private static boolean keepsColor(DamageInfo d) {
            return d.element != null && d.isDirect() && d.source instanceof Fighter f && f.skillWeapon() != null
                    && ((WeaponDef) f.skillWeapon().def).convertedTo == d.element;
        }

        private void update(int i, DamageTextStyle.Sum sum, boolean label, double y) {
            if (Math.round(sum.amount()) < 1) return;
            Component text = DamageTextStyle.number(sum, label, pack, pack ? c -> DamageTextStyle.moving(c, side, time) : c -> c);
            double size = sum.size(target.maxHp());
            if (shown[i] == null) shown[i] = popup(viewer, target, sum.weight() >= 1, text, pack, pack, size, sum.punch(), x, y, side);
            else shown[i].change(text, size, sum.punch(), y);
        }
    }

    /** 연달아 뜨는 숫자가 똑같은 자리에 겹치지 않게 하는 옆 자리(블록). */
    private static double jitter() { return ThreadLocalRandom.current().nextDouble(-0.1, 0.1); }

    private static int randomSide() { return ThreadLocalRandom.current().nextBoolean() ? 1 : -1; }

    /** 맞은 사람 자신의 화면에서는 몸이 보이지 않으므로 시선 앞 아래쪽에 띄운다. */
    private static Location inFront(Player p, double distance, double heightFromFeet) {
        Location l = p.getLocation();
        return l.add(Combat.flat(l).multiply(distance)).add(0, heightFromFeet, 0);
    }

    // ---- 튀어나오는 숫자 ----

    /** 자리가 없어서 띄우지 않았으면 null. */
    private Popup popup(Player viewer, Combatant hit, boolean major, Component text, boolean outlined, boolean moving, double size, double punch, double x, double y, int side) {
        int count = popups.size() + totals.size();
        if (!major && count >= MAX_MINOR) return null;
        if (count >= MAX_LABELS) {
            if (popups.isEmpty()) return null;
            popups.removeFirst().label.remove();
        }
        LivingEntity target = hit.entity();
        boolean self = target == viewer;
        Location at = self ? inFront(viewer, 2.4, 0.95)
                : target.getLocation().add(0, Math.clamp(target.getHeight() * 0.75, 0.6, 2.4), 0);
        Popup p = new Popup(new DamageTextLabel(plugin, viewer, at, text, outlined, !outlined && !moving), moving, self ? 0.85 : 1, size, punch, x, y, side);
        popups.add(p);
        return p;
    }

    /**
     * 튀어 오르는 숫자. 리소스팩이 있으면 서버는 색에 시작 시각과 방향만 담아 한 번 보내고, 움직임과 투명도는 core/text.vsh가
     * 매 프레임 계산한다. 그래서 서버나 회선이 느려도 끊기지 않는다. 리소스팩이 없는 사람에게만 서버가 자리를 계속 보낸다.
     */
    private final class Popup {
        /** 나타날 때 커진 크기가 원래대로 돌아오는 시간(틱). */
        static final int SETTLE = 4;
        final DamageTextLabel label;
        final double k;
        final double x;
        final int side;
        final boolean moving;
        final long born = Combat.now();
        double size;
        double punch;
        double y;

        Popup(DamageTextLabel label, boolean moving, double shrink, double size, double punch, double x, double y, int side) {
            this.label = label;
            this.side = side;
            this.moving = moving;
            k = label.distanceScale() * shrink;
            this.x = x * k;
            set(size, punch, y);
            start();
        }

        private void start() {
            if (moving) label.animate(x, y, size * punch, 255, 0);
            else pose(0, 0);
        }

        private void set(double size, double punch, double y) {
            this.size = size * k;
            this.punch = punch;
            this.y += y * k;
        }

        /** 피해가 더해졌다. 바뀐 크기는 다음 움직임부터 보인다. */
        void change(Component text, double size, double punch, double y) {
            if (!label.alive()) return;
            label.display.text(text);
            set(size, punch, y);
            int age = (int) (Combat.now() - born);
            if (age == 0) start();
            else if (moving) label.animate(x, this.y, this.size, 255, Math.max(1, SETTLE - age));
        }

        /** 끝났으면 false. */
        boolean tick(long now) {
            int age = (int) (now - born);
            if (moving) {
                if (age == 1) label.animate(x, y, size, 255, SETTLE - 1);
                return age < LIFE + 4 && label.alive(); // 늦게 도착한 만큼 여유를 둔다. 0.8초가 지나면 셰이더가 그리지 않는다
            }
            if (age >= LIFE || !label.alive()) return false;
            // 2틱마다 3틱 뒤 모습으로 보낸다. 조금 겹쳐야 끊기지 않는다. 사라질 때는 투명도가 매끄럽게 매 틱 보낸다.
            if (age >= LIFE * FADE_FROM - 2) pose(Math.min(LIFE, age + 2), 2);
            else if (age % 2 == 1) pose(Math.min(LIFE, age + 3), 3);
            return true;
        }

        private void pose(int t, int duration) {
            double p = (double) t / LIFE;
            double arc = 1 - Math.pow((p - TOP) / TOP, 2);
            double scale = 1 + (punch - 1) * Math.pow(1 - Math.min(1, t / 5.0), 2);
            label.fade(x + side * REACH * p, y + RISE * arc, size * scale, 1 - Math.max(0, (p - FADE_FROM) / (1 - FADE_FROM)), duration);
        }
    }

    // ---- 지속 피해 합계 ----

    private void addTotal(Player viewer, DamageInfo d, boolean pack) {
        for (DotTotal t : totals) {
            if (t.label.viewer == viewer && t.target == d.target) {
                t.add(d);
                return;
            }
        }
        if (popups.size() + totals.size() < MAX_LABELS) totals.add(new DotTotal(viewer, d, pack));
    }

    private final class DotTotal {
        final Combatant target;
        final DamageTextLabel label;
        final boolean pack;
        double total;
        /** 숫자가 올라가기 시작한 값과 지금 보이는 값. */
        double from;
        int shown;
        TextColor color;
        /** 마지막으로 커지기 시작한 틱과 그때의 배율. */
        long popAt;
        double popFrom = 0.4;
        /** 대상이 죽거나 사라진 틱. */
        long goneAt = Long.MAX_VALUE;

        DotTotal(Player viewer, DamageInfo d, boolean pack) {
            this.target = d.target;
            this.pack = pack;
            total = from = d.amount;
            shown = Math.max(1, (int) Math.round(total));
            color = DamageTextStyle.element(d.element);
            popAt = Combat.now();
            label = new DamageTextLabel(plugin, viewer, anchor(),
                    DamageTextStyle.plain(shown, color, pack), pack, !pack);
            label.display.setTeleportDuration(3);
            label.animate(0, 0, height() * popFrom, 255, 0);
        }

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
            double s = Math.clamp(DamageTextStyle.size(total, target.maxHp()), 0.13 * DamageTextStyle.SCALE, 0.32 * DamageTextStyle.SCALE);
            return s * label.distanceScale();
        }

        private Location anchor() {
            LivingEntity e = target.entity();
            return e.getLocation().add(0, Math.min(0.4, e.getHeight() * 0.25), 0);
        }

        /** 끝났으면 false. 날아간 글자는 popups가 이어서 맡는다. */
        boolean tick(long now) {
            if (!label.alive()) {
                label.remove();
                return false;
            }

            LivingEntity e = target.entity();
            boolean gone = target.dead || e == null || !e.isValid() || e.getWorld() != label.display.getWorld();
            if (!gone) {
                goneAt = Long.MAX_VALUE;
                follow(anchor());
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
                fly();
                return false;
            }
            if (age > 0 && age <= 8) {
                label.animate(0, 0, height() * pop(age + 1), 255, 1);
            }
            return true;
        }

        /** 떠 있던 합계가 그 자리에서 맞은 숫자처럼 튀어 오른다. */
        private void fly() {
            int side = randomSide();
            double size = height() / label.distanceScale();
            TextColor c = pack ? DamageTextStyle.moving(color, side, label.viewer.getWorld().getGameTime()) : color;
            label.display.text(DamageTextStyle.plain(Math.max(1, (int) Math.round(total)), c, pack));
            popups.add(new Popup(label, pack, 1, size, 1.3, 0, 0, side));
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
        totals.removeIf(t -> !t.tick(now));
    }

    private static double easeOut(double t) { return 1 - (1 - t) * (1 - t); }

    private static double easeInOut(double t) { return t < 0.5 ? 2 * t * t : 1 - 2 * (1 - t) * (1 - t); }
}
