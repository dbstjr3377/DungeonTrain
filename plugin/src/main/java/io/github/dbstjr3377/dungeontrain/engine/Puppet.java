package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MainHand;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;

/**
 * 모션이 있는 무기로 자세를 잡거나 동작({@link Fighter.Act})을 하는 동안, 몸을 숨기고 아이템 디스플레이로 만든 몸이 대신 움직인다.
 * 몸의 각 부분은 플레이어 스킨의 색을 그대로 쓰고, 낀 장신구도 같은 자리에 단다. 1인칭인 본인에게는 보이지 않는다.
 */
final class Puppet {
    private static final double WALKING = 0.02;

    private static final Map<UUID, Puppet> ACTIVE = new HashMap<>();

    private final Player player;
    private final Motion motion;
    private final String weapon;
    private final List<Worn.Piece> gear;
    /** 몸의 부위들 뒤에 장신구가 이어진다. */
    private final ItemDisplay[] parts;
    private final Transformation[] poses;
    /** 맞아서 깜빡이는 색. 아니면 -1. */
    private int flash = -1;
    private BodySkin worn;
    private Location last;
    private double step;

    private Puppet(Plugin plugin, Player p, Motion motion, String weapon, List<Worn.Piece> gear) {
        player = p;
        this.gear = gear;
        this.motion = motion;
        this.weapon = weapon;
        last = p.getLocation();
        Location at = p.getLocation().add(0, p.getHeight(), 0); // 올라타기 전 한 틱에도 같은 자리에 있게 한다
        at.setYaw(0);
        at.setPitch(0);
        parts = new ItemDisplay[motion.bones.size() + gear.size()];
        poses = new Transformation[parts.length];
        for (int i = 0; i < parts.length; i++) {
            parts[i] = p.getWorld().spawn(at, ItemDisplay.class, d -> {
                d.setPersistent(false);
                d.setInterpolationDuration(1);
                d.setViewRange(2);
            });
            p.hideEntity(plugin, parts[i]);
            if (i >= motion.bones.size() && gear.get(i - motion.bones.size()).bone().equals("head")) parts[i].setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.HEAD);
        }
        HitFlash.takeOver(p, new HitFlash.Painter() {
            @Override public void on(int rgb) { paint(rgb); }

            @Override public void off() { paint(-1); }
        });
        p.setInvisible(true);
        paint(-1);
    }

    /** 이 무기를 든 손을 3인칭에서 숨겨야 하는지. */
    static boolean hides(Fighter f) { return motionOf(f) != null; }

    /** 1인칭 손이 보여줄 동작. 모션이 없거나, 거두는 동안 다른 무기로 바꿨거나, 왼손잡이면 null이고 바닐라처럼 들고만 있는다. */
    static Hand hand(Fighter f) {
        Player p = f.player();
        if (p == null || motionOf(f) == null || weaponOf(f) != f.weapon() || p.getMainHand() == MainHand.LEFT) return null;
        Fighter.Act a = f.act();
        return a != null ? new Hand(a.clip(), a.start(), (int) (a.end() - a.start())) : new Hand("enter", f.stanceStart(), Math.max(1, (int) Math.round(motionOf(f).length("enter") / f.stanceSpeed())));
    }

    /** 1인칭 동작 하나. 클라이언트는 이름이 같은 쿨다운이 남은 만큼을 보고 장면을 고른다(items/hand). */
    record Hand(String clip, long start, int length) {
        Key group() { return Key.key("dungeontrain", "hand_" + clip); }
    }

    private static ItemInstance weaponOf(Fighter f) {
        Fighter.Act a = f.act();
        return a != null ? a.weapon() : f.stanceWeapon();
    }

    private static Motion motionOf(Fighter f) {
        ItemInstance w = f.dead ? null : weaponOf(f);
        return w == null ? null : Motion.of(w.def.id);
    }

    static void tick(Plugin plugin, Fighter f, Player p) {
        Puppet u = ACTIVE.get(f.uuid);
        Motion m = motionOf(f);
        List<Worn.Piece> gear = m == null ? List.of() : Worn.pieces(f);
        if (u != null && (m != u.motion || !u.gear.equals(gear) || u.player != p || !u.parts[0].isValid() || u.parts[0].getWorld() != p.getWorld())) {
            forget(f.uuid);
            u = null;
        }
        if (m == null) return;
        if (u == null) ACTIVE.put(f.uuid, u = new Puppet(plugin, p, m, weaponOf(f).def.id, gear));
        u.update(f);
    }

    static void forget(UUID uuid) {
        Puppet u = ACTIVE.remove(uuid);
        if (u == null) return;
        u.player.setInvisible(false);
        HitFlash.release(u.player);
        for (ItemDisplay d : u.parts) d.remove();
    }

    private void update(Fighter f) {
        long now = Combat.now();
        Location at = player.getLocation();
        double dx = at.getX() - last.getX(), dz = at.getZ() - last.getZ(), moved = Math.sqrt(dx * dx + dz * dz);
        last = at;
        Fighter.Act a = f.act();
        float[] frame;
        if (a != null) frame = motion.frame(a.clip(), a.frame(), false);
        else {
            int t = (int) ((now - f.stanceStart()) * f.stanceSpeed()), draw = motion.length("enter");
            if (t < draw) frame = motion.frame("enter", t, false);
            else if (moved < WALKING) frame = motion.frame("stance", 0, false);
            else frame = motion.frame("stance_walk", (int) (step += Math.min(2, moved / 0.0907)), true); // 0.0907: 그 걸음이 한 틱에 가는 거리
        }
        BodySkin skin = BodySkin.of(player);
        if (skin != worn) paint(flash); // 스킨을 늦게 받았으면 그때 갈아입는다
        for (int i = 0; i < parts.length; i++) {
            ItemDisplay d = parts[i];
            int extra = i - motion.bones.size();
            Transformation pose = extra < 0 ? motion.pose(frame, i, player, at.getYaw(), false) : motion.pose(frame, gear.get(extra), player, at.getYaw());
            if (!pose.equals(poses[i])) { // 그대로인데 보간을 다시 시작시키면 직전 움직임이 되감겨 떨린다
                poses[i] = pose;
                d.setInterpolationDelay(0);
                d.setTransformation(pose);
            }
            if (d.getVehicle() != player) player.addPassenger(d);
        }
    }

    private void paint(int rgb) {
        flash = rgb;
        worn = BodySkin.of(player);
        for (int i = 0; i < gear.size(); i++)
            parts[motion.bones.size() + i].setItemStack(model(gear.get(i).model(), rgb < 0 ? null : List.of(Color.fromRGB(rgb))));
        for (int i = 0; i < motion.bones.size(); i++) {
            String bone = motion.bones.get(i);
            parts[i].setItemStack(switch (bone) {
                case "blade" -> model(weapon, null);
                case "sheath" -> model(weapon + "_sheath", null);
                default -> worn.item(bone, rgb);
            });
        }
    }

    static ItemStack model(String id, List<Color> tints) {
        ItemStack s = ItemStack.of(Material.PAPER);
        s.setData(DataComponentTypes.ITEM_MODEL, Key.key("dungeontrain", id));
        if (tints != null) s.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData().addColors(tints));
        return s;
    }
}
