package io.github.dbstjr3377.dungeontrain.ui;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import io.github.dbstjr3377.dungeontrain.core.OffhandDef;
import io.github.dbstjr3377.dungeontrain.core.Skill;
import io.github.dbstjr3377.dungeontrain.core.Status;
import io.github.dbstjr3377.dungeontrain.core.Tag;
import io.github.dbstjr3377.dungeontrain.core.WeaponDef;
import io.github.dbstjr3377.dungeontrain.engine.ItemRenderer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 바닥에 떨어진 아이템. 주인에게만 보이고 주인만 줍는다. 쳐다보면 하얀 외곽선과 설명이 뜨고, 보조무기 키(F)로 착용한다.
 * 아이템은 언제나 장비 칸, 예비칸, 이 목록 중 한 곳에만 있다. 옮기는 일은 한 번에 끝내서 복제되거나 사라지지 않는다.
 */
public final class Drops {
    private static final double REACH = 5, AIM = 0.55;
    /** 이보다 멀어지면 순간이동한 것으로 본다. 방금 옆에 있던 새 아이템은 따라오고, 나머지는 치운다. */
    private static final double FAR = 40, NEAR = 20;
    /** 떨어진 지 이만큼(틱) 안 된 것만 순간이동을 따라온다. */
    private static final int FOLLOW_TICKS = 600;
    /** 다음 스테이지나 결투로 넘어가기 전에 주울 시간을 주는 틱. */
    private static final int FRESH_TICKS = 200, OFFER_TICKS = 600;
    /** 떨어질 자리를 찾는 방향(도). 보고 있던 상자나 메뉴 물체와 겹치지 않게 옆부터 본다. */
    private static final int[] ANGLES = {40, -40, 75, -75, 110, -110, 0, 145, -145, 180};

    private static final class Drop {
        final ItemInstance item;
        Location at;
        long born;
        /** 아직 자리를 정하지 못했다(이동 중, 결투 중, 접속 끊김). */
        boolean pending;
        /** 골라서 얻은 아이템이라 변경창이 떠 있는 중. 창이 닫힐 때까지 바닥에 놓지 않는다. */
        boolean offered;
        ItemDisplay display;

        Drop(ItemInstance item, Location at) {
            this.item = item;
            this.at = at;
            born = Combat.now();
            pending = at == null;
        }

        void hide() {
            if (display != null) display.remove();
            display = null;
        }
    }

    private static final class Floor {
        final List<Drop> drops = new ArrayList<>();
        Drop looked;
        TextDisplay label;
        Location last;
        /** 결투 중. 모두 숨겨 두었다가 끝나면 옆에 다시 놓는다. */
        boolean held;

        void look(Drop d) {
            if (looked == d) return;
            if (looked != null && looked.display != null) looked.display.setGlowing(false);
            if (label != null) label.remove();
            label = null;
            looked = d;
        }
    }

    private static final Map<Fighter, Floor> FLOORS = new HashMap<>();
    private static JavaPlugin plugin;

    private Drops() {}

    static void start(JavaPlugin plugin) {
        Drops.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, Drops::tick, 1, 1);
    }

    // ---- 게임 쪽에서 부르는 것 ----

    /** 주인 옆 바닥에 떨어뜨린다. 지금 놓을 수 없으면 놓을 수 있을 때 놓는다. */
    public static void add(Fighter f, ItemInstance item) {
        if (Menus.watch != null) Menus.watch.dropped(f.uuid, item.def.id);
        floor(f).drops.add(new Drop(item, null));
    }

    /** 골라서 얻었는데 칸이 다 찬 아이템. 바로 변경창을 띄우고, 바꾸지 않고 닫으면 바닥에 떨어뜨린다. */
    static void offer(Fighter f, ItemInstance item) {
        Floor o = floor(f);
        Drop d = new Drop(item, null);
        d.offered = true;
        o.drops.add(d);
        pick(f, o, d);
    }

    /** 결투하는 동안 바닥 아이템을 숨긴다. 끝나면 옆에 다시 놓는다. */
    public static void hold(Fighter f, boolean on) {
        floor(f).held = on;
        if (on) Menus.cancel(f.player());
    }

    /** 방금 떨어져서 주울 시간을 줘야 하는 아이템이 있는지. */
    public static boolean fresh(Fighter f) {
        Floor o = FLOORS.get(f);
        return o != null && !o.held && f.online()
                && o.drops.stream().anyMatch(d -> Combat.now() - d.born < (d.offered ? OFFER_TICKS : FRESH_TICKS) || d.pending && !d.offered);
    }

    public static void clear(Fighter f) {
        Floor o = FLOORS.remove(f);
        if (o == null) return;
        o.look(null);
        o.drops.forEach(Drop::hide);
    }

    /** 보고 있는 바닥 아이템을 줍는다. 보고 있는 것이 없으면 false. */
    public static boolean pickLooked(Fighter f) {
        Floor o = FLOORS.get(f);
        if (o == null || o.looked == null || !canPick(f)) return false;
        pick(f, o, o.looked);
        return true;
    }

    private static Floor floor(Fighter f) { return FLOORS.computeIfAbsent(f, k -> new Floor()); }

    /** 싸우는 중에는 줍지 않는다. 그동안 F는 보조무기 스킬이다. */
    private static boolean canPick(Fighter f) { return !f.dead && f.invulnerable && !f.has(Status.STUN); }

    // ---- 매 틱 ----

    private static void tick() {
        for (Map.Entry<Fighter, Floor> e : FLOORS.entrySet()) {
            Fighter f = e.getKey();
            Floor o = e.getValue();
            Player p = f.player();
            if (p == null) { // 나가 있는 동안 치워 두고, 돌아오면 다시 놓는다
                o.look(null);
                for (Drop d : o.drops) {
                    d.pending = true;
                    d.offered = false;
                }
                o.drops.forEach(Drop::hide);
                o.last = null;
                continue;
            }
            Location now = p.getLocation();
            o.drops.removeIf(d -> {
                if (o.held) d.pending = true;
                if (d.offered && Combat.now() - d.born > 5 && !menuOpen(p)) d.offered = false;
                if (!d.pending && far(d.at, now, FAR)) {
                    if (o.last != null && !far(d.at, o.last, NEAR) && Combat.now() - d.born < FOLLOW_TICKS) d.pending = true;
                    else if (far(d.at, now, FAR * 1.5)) {
                        d.hide();
                        return true;
                    }
                }
                if (d.pending) d.hide();
                return false;
            });
            o.last = now;
            if (!o.held && canPick(f)) for (Drop d : o.drops) if (d.pending && !d.offered) place(f, o, d, spot(o, p));
            for (Drop d : o.drops) if (!d.pending && (d.display == null || !d.display.isValid())) spawn(p, d);
            o.look(canPick(f) && !menuOpen(p) ? aimed(o, p) : null);
            if (o.looked != null && o.label == null) describe(f, p, o);
        }
    }

    private static boolean menuOpen(Player p) { return p.getOpenInventory().getTopInventory().getHolder(false) instanceof Menus.Menu; }

    private static boolean far(Location a, Location b, double dist) {
        return a.getWorld() != b.getWorld() || a.distanceSquared(b) > dist * dist;
    }

    private static Drop aimed(Floor o, Player p) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        Drop best = null;
        double off = AIM;
        for (Drop d : o.drops) {
            if (d.pending || d.at.getWorld() != eye.getWorld()) continue;
            Vector v = d.at.toVector().add(new Vector(0, 0.45, 0)).subtract(eye.toVector());
            double along = v.dot(dir);
            if (along <= 0 || along > REACH) continue;
            double side = v.subtract(dir.clone().multiply(along)).length();
            if (side < off) {
                off = side;
                best = d;
            }
        }
        return best;
    }

    // ---- 놓기와 보이기 ----

    private static void place(Fighter f, Floor o, Drop d, Location at) {
        d.at = at;
        d.pending = false;
        d.born = Combat.now();
        Icons.sound(f, Sound.ENTITY_ITEM_PICKUP, 0.6f);
    }

    private static Location spot(Floor o, Player p) {
        Location base = p.getLocation();
        for (double r : new double[] {1.8, 2.7, 3.6})
            for (int a : ANGLES) {
                double yaw = Math.toRadians(base.getYaw() + a);
                Location l = ground(base.clone().add(-Math.sin(yaw) * r, 0, Math.cos(yaw) * r));
                if (l != null && o.drops.stream().noneMatch(d -> !d.pending && !far(d.at, l, 0.9))) return l;
            }
        Location l = ground(base.clone());
        return l == null ? base : l;
    }

    /** 이 자리에 놓을 수 있으면 바닥 높이의 위치, 벽 속이거나 바닥이 없으면 null. */
    private static Location ground(Location l) {
        l.setY(Math.floor(l.getY() + 0.01));
        if (!l.getBlock().isPassable() || !l.clone().add(0, 1, 0).getBlock().isPassable()) return null;
        for (int i = 0; i < 4; i++, l.subtract(0, 1, 0))
            if (!l.clone().subtract(0, 1, 0).getBlock().isPassable()) {
                l.setYaw(0);
                l.setPitch(0);
                return l;
            }
        return null;
    }

    private static void spawn(Player p, Drop d) {
        d.display = d.at.getWorld().spawn(d.at.clone().add(0, 0.45, 0), ItemDisplay.class, i -> {
            i.setVisibleByDefault(false);
            i.setPersistent(false);
            i.setItemStack(ItemRenderer.icon(d.item));
            i.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GUI);
            i.setBillboard(Display.Billboard.VERTICAL);
            i.setBrightness(new Display.Brightness(15, 15));
            i.setGlowColorOverride(Color.WHITE);
            i.setTransformation(scale(0.7f));
        });
        p.showEntity(plugin, d.display);
    }

    private static Transformation scale(float s) {
        return new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(s, s, s), new Quaternionf());
    }

    private static void describe(Fighter f, Player p, Floor o) {
        Drop d = o.looked;
        if (d.display != null) d.display.setGlowing(true);
        o.label = d.at.getWorld().spawn(d.at.clone().add(0, 1.0, 0), TextDisplay.class, t -> {
            t.setVisibleByDefault(false);
            t.setPersistent(false);
            t.setBillboard(Display.Billboard.CENTER);
            t.setBrightness(new Display.Brightness(15, 15));
            t.setBackgroundColor(Color.fromARGB(190, 20, 22, 36));
            t.setSeeThrough(true);
            t.setLineWidth(240);
            t.setTransformation(scale(0.45f));
            t.text(text(d.item));
        });
        p.showEntity(plugin, o.label);
    }

    private static Component text(ItemInstance i) {
        TextComponent.Builder b = Component.text();
        b.append(Component.text(i.def.name + (i.level > 0 ? " +" + i.level : ""), i.def.rarity.color));
        b.appendNewline().append(Component.text(i.def.rarity.label + " " + kind(i), NamedTextColor.GRAY));
        if (i.def instanceof WeaponDef w)
            b.appendNewline().append(Component.text(String.format("초당 공격력 %.1f", w.damage * i.levelMult() / w.cooldownSeconds), NamedTextColor.YELLOW));
        i.stats().forEach((s, v) -> b.appendNewline().append(Component.text(s.format(Math.round(v * 10) / 10.0), NamedTextColor.GREEN)));
        if (!i.def.tags.isEmpty())
            b.appendNewline().append(Component.text(i.def.tags.stream().map((Tag t) -> "#" + t.label).collect(Collectors.joining(" ")), NamedTextColor.GRAY));
        for (String line : i.def.description) b.appendNewline().append(Component.text(line, NamedTextColor.WHITE));
        for (Skill s : skills(i))
            b.appendNewline().append(Component.text(s.name() + ": " + s.description(), NamedTextColor.AQUA));
        return b.appendNewline().append(Component.text("[", NamedTextColor.WHITE))
                .append(Component.keybind("key.swapOffhand", NamedTextColor.WHITE)).append(Component.text("] 착용", NamedTextColor.WHITE)).build();
    }

    private static String kind(ItemInstance i) { return i.def.isWeapon() ? "무기" : i.def instanceof OffhandDef ? "보조무기" : "장신구"; }

    private static List<Skill> skills(ItemInstance i) {
        return i.def instanceof WeaponDef w ? w.skills : i.def instanceof OffhandDef o ? List.of(o.skill) : List.of();
    }

    // ---- 줍기 ----

    private static void pick(Fighter f, Floor o, Drop d) {
        if (Menus.watch != null) Menus.watch.picked(f.uuid, d.item.def.id);
        Fighter.Got got = f.take(d.item);
        if (got != Fighter.Got.NO_ROOM) {
            remove(o, d);
            Icons.msg(f, Component.text(got == Fighter.Got.EQUIPPED ? "착용: " : "예비칸에 넣음: ", NamedTextColor.GRAY).append(Icons.name(d.item.def)));
            Icons.sound(f, Sound.ITEM_ARMOR_EQUIP_GENERIC, 1);
            return;
        }
        if (f.storage == Fighter.Storage.RESERVE) {
            Icons.deny(f, "예비칸이 가득 찼다. 장비 화면에서 자리를 비워야 한다.");
            return;
        }
        ItemInstance[] slots = f.slotsFor(d.item.def);
        if (slots.length == 1) { // 보조무기는 칸이 하나라 고를 것이 없다. 원래 것은 그 자리에 떨어진다
            swap(f, o, d, slots[0]);
            return;
        }
        List<ItemInstance> worn = new ArrayList<>(List.of(slots));
        if (d.item.def.isWeapon()) worn.addAll(f.bag);
        List<Menus.Choice> choices = new ArrayList<>();
        for (ItemInstance old : worn) {
            String where = f.bag.contains(old) ? "예비 무기. " : "";
            choices.add(new Menus.Choice(Icons.with(ItemRenderer.icon(old), where + "클릭: 내려놓고 " + d.item.def.name + " 착용"), () -> swap(f, o, d, old)));
        }
        Menus.choose(f.player(), "변경할 " + kind(d.item) + "를 고르세요", choices,
                List.of(new Menus.Choice(Icons.with(ItemRenderer.icon(d.item), "새 아이템. 클릭: 그대로 둔다"), () -> {})), false);
    }

    /** old를 바닥에 내려놓고 그 칸에 d를 끼운다. 고르는 사이에 어느 쪽이든 없어졌으면 아무 일도 하지 않는다. */
    private static void swap(Fighter f, Floor o, Drop d, ItemInstance old) {
        if (FLOORS.get(f) != o || !o.drops.contains(d) || !f.swap(old, d.item)) return;
        remove(o, d);
        Drop left = new Drop(old, d.at);
        left.pending = d.pending;
        o.drops.add(left);
        Icons.msg(f, Component.text("교체: ", NamedTextColor.GRAY).append(Icons.name(old.def)).append(Component.text(" → ", NamedTextColor.GRAY)).append(Icons.name(d.item.def)));
        Icons.sound(f, Sound.ITEM_ARMOR_EQUIP_GENERIC, 1);
    }

    private static void remove(Floor o, Drop d) {
        if (o.looked == d) o.look(null);
        d.hide();
        o.drops.remove(d);
    }
}
