package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.Fighter;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.ShadowColor;
import org.bukkit.Color;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 플레이어 머리 위의 이름과 체력바. 무언가를 태운 플레이어는 바닐라 이름표가 사라져서 이름도 여기서 그린다.
 * 눈금은 롤처럼 최대 체력 100마다 하나다. 최대 체력이 1000을 넘으면 칸이 뭉개지지 않게 200마다 하나로 줄인다.
 */
final class HeadBar {
    private static final Key FONT = Key.key("dungeontrain", "head_bar"), SPACE = Key.key("dungeontrain", "hud_space");
    private static final int WIDTH = 40;

    private record Shown(TextDisplay display, int filled, int max) {}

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
        int max = (int) Math.round(f.maxHp());
        int filled = Math.clamp((int) Math.ceil(WIDTH * f.hp() / f.maxHp()), 0, WIDTH);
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
                t.setTransformation(new Transformation(new Vector3f(0, 0.25f, 0), new Quaternionf(), new Vector3f(1, 1, 1), new Quaternionf()));
            });
            p.hideEntity(plugin, d); // 자기 것은 위를 볼 때 거슬린다
            s = new Shown(d, -1, 0);
        }
        if (s.filled != filled || s.max != max) {
            s.display.text(text(p.getName(), filled, max));
            s = new Shown(s.display, filled, max);
            SHOWN.put(f.uuid, s);
        }
        if (s.display.getVehicle() != p) p.addPassenger(s.display);
    }

    private static Component text(String name, int filled, int max) {
        int unit = max > 1000 ? 200 : 100;
        boolean[] tick = new boolean[WIDTH];
        for (int hp = unit; hp < max; hp += unit) tick[Math.min(WIDTH - 1, WIDTH * hp / max)] = true;
        TextComponent.Builder b = Component.text().shadowColor(ShadowColor.none());
        piece(b, "head_cap");
        for (int i = 0; i < WIDTH; ) {
            String kind = i < filled ? "head_full_" : "head_empty_";
            if (tick[i]) {
                piece(b, kind + "tick");
                i++;
                continue;
            }
            int end = i;
            while (end < WIDTH && !tick[end] && end < filled == i < filled) end++;
            for (int w = 32; w > 0; w >>= 1) if ((end - i & w) != 0) piece(b, kind + w);
            i = end;
        }
        piece(b, "head_cap");
        return Component.text().append(b.build()).appendNewline().append(Component.text(name)).build();
    }

    /** 조각 뒤에 붙는 한 칸을 되돌려 틈 없이 잇는다. */
    private static void piece(TextComponent.Builder b, String name) {
        b.append(Component.text(HudOverlay.glyph(name)).font(FONT)).append(Component.text("\uF810").font(SPACE));
    }
}
