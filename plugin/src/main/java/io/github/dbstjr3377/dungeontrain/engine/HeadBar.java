package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 플레이어 머리 위의 이름과 체력바. 체력바는 몬스터 것({@link MobBar})의 1.5배이다.
 * 무언가를 태운 플레이어는 바닐라 이름표가 사라져서 이름도 여기서 그린다.
 */
final class HeadBar {
    /** 탄 자리에서 체력바 아랫변까지의 높이와, 보는 사람 쪽으로 당기는 거리(블록). 높은 왕관도 체력바를 가리지 못하게 앞에 그린다. */
    private static final float UP = 0.7f, FRONT = 0.5f;

    private record Shown(TextDisplay display, MobBar bar) {}

    private static final Map<UUID, Shown> SHOWN = new HashMap<>();

    private HeadBar() {}

    static void forget(UUID uuid) {
        Shown s = SHOWN.remove(uuid);
        if (s != null) s.display.remove();
    }

    static void tick(Plugin plugin, Fighter f, Player p) {
        if (f.dead) { // 쓰러진 사람은 다른 사람에게 보이지 않는다
            forget(f.uuid);
            return;
        }
        Shown s = SHOWN.get(f.uuid);
        if (s != null && (!s.display.isValid() || s.display.getWorld() != p.getWorld())) {
            forget(f.uuid);
            s = null;
        }
        if (s == null) {
            TextDisplay d = p.getWorld().spawn(p.getLocation(), TextDisplay.class, t -> {
                t.setPersistent(false);
                t.setBillboard(Display.Billboard.CENTER);
                t.setBrightness(new Display.Brightness(15, 15));
                t.setBackgroundColor(Color.fromARGB(0));
                t.setLineWidth(1000);
                t.setTransformation(new Transformation(new Vector3f(0, UP, FRONT), new Quaternionf(), new Vector3f(1, 1, 1), new Quaternionf()));
            });
            p.hideEntity(plugin, d); // 자기 것은 위를 볼 때 거슬린다
            SHOWN.put(f.uuid, s = new Shown(d, new MobBar(true)));
        }
        if (s.bar.update(f.hpRatio(), Combat.now())) s.display.text(Component.text(p.getName()).appendNewline().append(s.bar.text()));
        if (s.display.getVehicle() != p) p.addPassenger(s.display);
    }
}
