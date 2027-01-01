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

/**
 * motions/무기id.json. 한 틱에 한 장면이고, 장면마다 부위별로 위치(블록, 발 기준) 3개와 회전(쿼터니언) 4개가 있다.
 * 앞은 -z, 오른손은 +x. 마지막 부위는 무기다.
 */
final class Motion {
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
}
