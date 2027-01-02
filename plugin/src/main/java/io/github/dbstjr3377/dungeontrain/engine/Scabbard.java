package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 무기 칸에 모션이 있는 칼집 무기가 있으면 허리에 칼집을 찬다. 그 무기를 들고 있으면 빈 칼집이고, 다른 무기를 들고 있으면 칼이 꽂혀 있다.
 * 자리는 모션의 worn 장면에서 읽는다. 모션 중에는 {@link Puppet}이 칼집까지 그리므로 숨긴다.
 */
final class Scabbard {
    private static final Map<UUID, Scabbard> ACTIVE = new HashMap<>();

    private final Player player;
    private final String weapon;
    private final Motion motion;
    /** 칼집, 꽂힌 칼. */
    private final ItemDisplay[] parts = new ItemDisplay[2];
    private final Transformation[] poses = new Transformation[2];

    private Scabbard(Player p, String weapon, Motion motion) {
        player = p;
        this.weapon = weapon;
        this.motion = motion;
        Location at = p.getLocation().add(0, p.getHeight(), 0);
        at.setYaw(0);
        at.setPitch(0);
        for (int i = 0; i < parts.length; i++) {
            Transformation pose = pose(i);
            parts[i] = p.getWorld().spawn(at, ItemDisplay.class, d -> {
                d.setPersistent(false);
                d.setInterpolationDuration(1);
                d.setTransformation(pose);
            });
        }
        parts[0].setItemStack(Puppet.model(weapon + "_sheath", null));
    }

    static void tick(Fighter f, Player p) {
        ItemInstance w = f.dead || Puppet.hides(f) ? null : find(f);
        Scabbard s = ACTIVE.get(f.uuid);
        if (s != null && (w == null || !s.weapon.equals(w.def.id) || s.player != p || !s.parts[0].isValid() || s.parts[0].getWorld() != p.getWorld())) {
            forget(f.uuid);
            s = null;
        }
        if (w == null) return;
        if (s == null) ACTIVE.put(f.uuid, s = new Scabbard(p, w.def.id, Motion.of(w.def.id)));
        s.update(f.weapon() != w);
    }

    static void forget(UUID uuid) {
        Scabbard s = ACTIVE.remove(uuid);
        if (s != null) for (ItemDisplay d : s.parts) d.remove();
    }

    /** 칼집을 찰 무기. 들고 있는 것이 먼저다. */
    private static ItemInstance find(Fighter f) {
        if (has(f.weapon())) return f.weapon();
        for (ItemInstance w : f.weapons) if (has(w)) return w;
        return null;
    }

    private static boolean has(ItemInstance w) {
        Motion m = w == null ? null : Motion.of(w.def.id);
        return m != null && m.bones.contains("sheath");
    }

    private void update(boolean sheathed) {
        if (sheathed == parts[1].getItemStack().isEmpty()) parts[1].setItemStack(sheathed ? Puppet.model(weapon, null) : null);
        for (int i = 0; i < parts.length; i++) {
            Transformation pose = pose(i);
            if (!pose.equals(poses[i])) { // 그대로인데 보간을 다시 시작시키면 떨린다
                poses[i] = pose;
                parts[i].setInterpolationDelay(0);
                parts[i].setTransformation(pose);
            }
            if (parts[i].getVehicle() != player) player.addPassenger(parts[i]);
        }
    }

    private Transformation pose(int part) {
        return motion.pose(motion.frame("worn", 0, false), motion.bones.size() - 2 + part, player, player.getBodyYaw(), player.isSneaking());
    }
}
