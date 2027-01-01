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
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 모션이 있는 무기로 자세를 잡거나 동작({@link Fighter.Act})을 하는 동안, 몸을 숨기고 아이템 디스플레이로 만든 몸이 대신 움직인다.
 * 몸의 각 부분은 플레이어 스킨의 색을 그대로 쓴다. 1인칭인 본인에게는 보이지 않는다.
 */
final class Puppet {
    /** 바닐라가 플레이어를 그리는 크기. */
    private static final float SCALE = 0.9375f;
    private static final double WALKING = 0.02;

    private static final Map<UUID, Puppet> ACTIVE = new HashMap<>();

    private final Player player;
    private final Motion motion;
    private final String weapon;
    private final ItemDisplay[] parts;
    /** 맞아서 깜빡이는 색. 아니면 -1. */
    private int flash = -1;
    private BodySkin worn;
    private Location last;
    private double step;

    private Puppet(Plugin plugin, Player p, Motion motion, String weapon) {
        player = p;
        this.motion = motion;
        this.weapon = weapon;
        last = p.getLocation();
        Location at = p.getLocation().add(0, p.getHeight(), 0); // 올라타기 전 한 틱에도 같은 자리에 있게 한다
        at.setYaw(0);
        at.setPitch(0);
        parts = new ItemDisplay[motion.bones.size()];
        for (int i = 0; i < parts.length; i++) {
            parts[i] = p.getWorld().spawn(at, ItemDisplay.class, d -> {
                d.setPersistent(false);
                d.setInterpolationDuration(1);
                d.setViewRange(2);
            });
            p.hideEntity(plugin, parts[i]);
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
        if (u != null && (m != u.motion || u.player != p || !u.parts[0].isValid() || u.parts[0].getWorld() != p.getWorld())) {
            forget(f.uuid);
            u = null;
        }
        if (m == null) return;
        if (u == null) ACTIVE.put(f.uuid, u = new Puppet(plugin, p, m, weaponOf(f).def.id));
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
        if (a != null) frame = motion.frame(a.clip(), (int) (now - a.start()), false);
        else {
            int t = (int) (now - f.stanceStart()), draw = motion.length("enter");
            if (t < draw) frame = motion.frame("enter", t, false);
            else if (moved < WALKING) frame = motion.frame("stance", 0, false);
            else frame = motion.frame("stance_walk", (int) (step += Math.min(2, moved / 0.0907)), true); // 0.0907: 그 걸음이 한 틱에 가는 거리
        }
        BodySkin skin = BodySkin.of(player);
        if (skin != worn) paint(flash); // 스킨을 늦게 받았으면 그때 갈아입는다
        Quaternionf turn = new Quaternionf().rotateY((float) Math.toRadians(180 - at.getYaw()));
        for (int i = 0; i < parts.length; i++) {
            int o = i * 7;
            Vector3f pos = turn.transform(new Vector3f(frame[o], frame[o + 1], frame[o + 2])).sub(0, (float) player.getHeight(), 0);
            // 아이템 디스플레이는 아이템을 180도 돌려서 그린다
            Quaternionf rot = new Quaternionf(turn).mul(new Quaternionf(frame[o + 3], frame[o + 4], frame[o + 5], frame[o + 6])).rotateY((float) Math.PI);
            float s = i >= motion.bones.size() - 1 ? SCALE * motion.bladeScale : SCALE;
            ItemDisplay d = parts[i];
            d.setInterpolationDelay(0);
            d.setTransformation(new Transformation(pos, rot, new Vector3f(s), new Quaternionf()));
            if (d.getVehicle() != player) player.addPassenger(d);
        }
    }

    private void paint(int rgb) {
        flash = rgb;
        worn = BodySkin.of(player);
        for (int i = 0; i < parts.length; i++) {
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
