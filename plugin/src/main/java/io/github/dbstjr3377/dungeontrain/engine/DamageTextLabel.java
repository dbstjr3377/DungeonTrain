package io.github.dbstjr3377.dungeontrain.engine;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import net.kyori.adventure.text.Component;

/** 한 사람에게만 보이는 글자 하나. 좌표와 이동은 그 사람 화면 기준(오른쪽 x, 위 y)이다. */
final class DamageTextLabel {
    /** TextDisplay에서 글자 단위 1의 크기(블록). */
    private static final double UNIT = 0.025;

    final Player viewer;
    final TextDisplay display;
    /** 외곽선 폰트로 그리는지. false면 기본 글꼴. */
    private final boolean outlined;

    DamageTextLabel(Plugin plugin, Player viewer, Location at, Component text, boolean outlined) {
        this.viewer = viewer;
        this.outlined = outlined;
        at.setYaw(0);
        at.setPitch(0);
        display = at.getWorld().spawn(at, TextDisplay.class, t -> {
            t.setVisibleByDefault(false);
            t.setPersistent(false);
            t.setBillboard(Display.Billboard.CENTER);
            t.setBrightness(new Display.Brightness(15, 15));
            t.setSeeThrough(true); // 몹과 블록을 모두 그린 뒤에 그려진다
            t.setShadowed(!outlined);
            t.setBackgroundColor(Color.fromARGB(0));
            t.setLineWidth(10000);
            t.text(text);
            t.setTransformation(pose(0, 0, 0));
        });
        viewer.showEntity(plugin, display);
    }

    boolean alive() {
        return display.isValid() && viewer.isOnline() && viewer.getWorld() == display.getWorld();
    }

    void remove() { display.remove(); }

    /** 멀어도 읽히도록 거리에 따라 키우는 배율. */
    double distanceScale() {
        double dist = viewer.getEyeLocation().distance(display.getLocation());
        return Math.clamp(0.5 + dist / 8, 0.7, 2.5);
    }

    /** ticks 동안 이 모습으로 부드럽게 바뀐다. height는 숫자 높이(블록), opacity는 128~255. */
    void animate(double x, double y, double height, int opacity, int ticks) {
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(ticks);
        display.setTransformation(pose(x, y, height));
        display.setTextOpacity((byte) opacity);
    }

    private Transformation pose(double x, double y, double height) {
        // 숫자 높이는 외곽선 폰트 9, 기본 글꼴 7. 숫자의 가운데가 원점에 오게 옮긴다.
        double scale = height / UNIT / (outlined ? 9 : 7);
        double dx = (outlined ? 1.25 : 0.5) * UNIT * scale;
        double dy = (outlined ? 0.75 : 5.5) * UNIT * scale;
        float s = (float) scale;
        return new Transformation(new Vector3f((float) (x - dx), (float) (y - dy), 0), new Quaternionf(),
                new Vector3f(s, s, s), new Quaternionf());
    }
}
