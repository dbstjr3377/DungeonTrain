package io.github.dbstjr3377.dungeontrain.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * motions/무기id.json. 한 틱에 한 장면이고, 장면마다 부위별로 위치(블록, 발 기준) 3개와 회전(쿼터니언) 4개가 있다.
 * 앞은 -z, 오른손은 +x. 마지막 부위는 무기다.
 */
final class Motion {
    /** 바닐라가 플레이어를 그리는 크기. */
    private static final float SCALE = 0.9375f;
    /** 웅크리면 골반이 뒤로, 아래로 간다. */
    private static final float SNEAK_BACK = 0.25f * SCALE, SNEAK_DOWN = 0.125f;

    private static final Map<String, Motion> ALL = new HashMap<>();

    final List<String> bones = new ArrayList<>();
    final float bladeScale;
    private final Map<String, float[][]> clips = new HashMap<>();

    private Motion(JsonObject o) {
        o.getAsJsonArray("bones").forEach(b -> bones.add(b.getAsString()));
        bladeScale = o.get("blade_scale").getAsFloat();
        o.getAsJsonObject("clips").entrySet().forEach(e -> {
            JsonArray frames = e.getValue().getAsJsonArray();
            float[][] v = new float[frames.size()][bones.size() * 7];
            for (int i = 0; i < v.length; i++) for (int k = 0; k < v[i].length; k++) v[i][k] = frames.get(i).getAsJsonArray().get(k).getAsFloat();
            clips.put(e.getKey(), v);
        });
    }

    /** 모션이 없는 무기면 null. */
    static Motion of(String weapon) {
        return ALL.computeIfAbsent(weapon, id -> {
            try (InputStream in = Motion.class.getResourceAsStream("/motions/" + id + ".json")) {
                return in == null ? null : new Motion(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        });
    }

    int length(String clip) { return clips.get(clip).length; }

    /** loop가 아니면 끝난 뒤에는 마지막 장면에 머문다. */
    float[] frame(String clip, int tick, boolean loop) {
        float[][] c = clips.get(clip);
        return c[loop ? Math.floorMod(tick, c.length) : Math.clamp(tick, 0, c.length - 1)];
    }

    /** 부위에 붙인 장신구가 이 장면에서 오게 하는 변환. */
    Transformation pose(float[] frame, Worn.Piece piece, Player p, float yaw) {
        int o = bones.indexOf(piece.bone()) * 7;
        Quaternionf turn = new Quaternionf().rotateY((float) Math.toRadians(180 - yaw));
        Quaternionf bone = new Quaternionf(frame[o + 3], frame[o + 4], frame[o + 5], frame[o + 6]);
        Vector3f pos = bone.transform(new Vector3f(piece.at())).mul(SCALE).add(frame[o], frame[o + 1], frame[o + 2]);
        turn.transform(pos).sub(0, (float) p.getHeight(), 0);
        return new Transformation(pos, turn.mul(bone).mul(piece.turn()).rotateY((float) Math.PI), new Vector3f(piece.size()).mul(SCALE), new Quaternionf());
    }

    /** 플레이어에 올라탄 아이템 디스플레이가 이 장면의 부위 자리에 오게 하는 변환. */
    Transformation pose(float[] frame, int bone, Player p, float yaw, boolean sneaking) {
        int o = bone * 7;
        Quaternionf turn = new Quaternionf().rotateY((float) Math.toRadians(180 - yaw));
        Vector3f pos = turn.transform(new Vector3f(frame[o], frame[o + 1] - (sneaking ? SNEAK_DOWN : 0), frame[o + 2] + (sneaking ? SNEAK_BACK : 0))).sub(0, (float) p.getHeight(), 0);
        // 아이템 디스플레이는 아이템을 180도 돌려서 그린다
        Quaternionf rot = turn.mul(new Quaternionf(frame[o + 3], frame[o + 4], frame[o + 5], frame[o + 6])).rotateY((float) Math.PI);
        return new Transformation(pos, rot, new Vector3f(bone == bones.size() - 1 ? SCALE * bladeScale : SCALE), new Quaternionf());
    }
}
