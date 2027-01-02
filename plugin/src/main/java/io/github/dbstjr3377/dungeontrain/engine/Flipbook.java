package io.github.dbstjr3377.dungeontrain.engine;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 항상 보는 사람을 향하는 2D 도트 애니메이션. 글자 하나가 한 장면이고 한 틱에 한 장씩 넘어간다. 한 도트는 1/16블록이다. */
final class Flipbook {
    /** TextDisplay에서 글자 단위 1의 크기(블록)와, 한 도트를 1/16블록으로 만드는 배율. */
    private static final float UNIT = 0.025f, DOT = 1 / 16f / UNIT;

    private static final List<Flipbook> PLAYING = new ArrayList<>();

    private final TextDisplay display;
    private final Key font;
    private final int last;
    private int frame;

    private Flipbook(TextDisplay display, Key font, int first, int last) {
        this.display = display;
        this.font = font;
        this.frame = first;
        this.last = last;
    }

    /** at에 그림의 가운데를 맞춘다. 몸에 가려지지 않게 보는 사람 쪽으로 toward블록 뺀다. size는 그림 한 변의 도트 수. */
    static void play(Location at, Key font, int size, int first, int frames, float scale, float toward) {
        at = at.clone();
        at.setYaw(0);
        at.setPitch(0);
        float s = DOT * scale, half = size / 2f * UNIT * s;
        PLAYING.add(new Flipbook(at.getWorld().spawn(at, TextDisplay.class, t -> {
            t.setPersistent(false);
            t.setBillboard(Display.Billboard.CENTER);
            t.setBrightness(new Display.Brightness(15, 15));
            t.setBackgroundColor(Color.fromARGB(0));
            t.setLineWidth(10000);
            t.setViewRange(1);
            t.text(text(font, first));
            t.setTransformation(new Transformation(new Vector3f(0, -half, toward), new Quaternionf(), new Vector3f(s, s, s), new Quaternionf()));
        }), font, first, first + frames - 1));
    }

    private static Component text(Key font, int frame) { return Component.text(String.valueOf((char) (0xE000 + frame))).font(font); }

    static void tick() {
        PLAYING.removeIf(f -> {
            if (f.frame < f.last && f.display.isValid()) {
                f.display.text(text(f.font, ++f.frame));
                return false;
            }
            f.display.remove();
            return true;
        });
    }

    static void clear() {
        PLAYING.forEach(f -> f.display.remove());
        PLAYING.clear();
    }
}
