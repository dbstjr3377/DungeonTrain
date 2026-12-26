package io.github.dbstjr3377.dungeontrain.game;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.plugin.java.JavaPlugin;

/** 한 판의 자동 기록. 끝날 때 logs/시각.json 으로 남긴다. */
final class GameLog {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final LocalDateTime startedAt = LocalDateTime.now();
    private final List<Object> stages = new ArrayList<>();
    private final List<Object> duels = new ArrayList<>();
    private final List<Object> items = new ArrayList<>();
    /** 플레이어마다 가진 아이템(uid -> id). 바뀐 것을 찾아 얻음/잃음을 기록한다. */
    private final Map<UUID, Map<UUID, String>> owned = new HashMap<>();
    private final Map<UUID, Integer> slotsFullStage = new HashMap<>();

    private static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private static double round(double v) { return Math.round(v * 100) / 100.0; }

    /** 장비가 바뀔 때마다 부른다. */
    void trackItems(Member m, int stage, int room) {
        Map<UUID, String> before = owned.getOrDefault(m.fighter.uuid, Map.of());
        Map<UUID, String> now = new HashMap<>();
        for (ItemInstance i : m.fighter.allItems()) now.put(i.uid, i.def.id);
        if (Arrays.stream(m.fighter.accessories).allMatch(Objects::nonNull))
            slotsFullStage.putIfAbsent(m.fighter.uuid, stage);
        if (now.keySet().equals(before.keySet())) return;
        now.forEach((uid, id) -> { if (!before.containsKey(uid)) item(m, "얻음", id, stage, room); });
        before.forEach((uid, id) -> { if (!now.containsKey(uid)) item(m, "잃음", id, stage, room); });
        owned.put(m.fighter.uuid, now);
    }

    private void item(Member m, String action, String id, int stage, int room) {
        items.add(map("stage", stage, "room", room, "player", m.fighter.name, "action", action, "item", id));
    }

    void stage(TeamRun r) {
        Map<String, Object> rooms = new LinkedHashMap<>();
        r.roomSeconds.forEach((room, s) -> rooms.put(String.valueOf(room), round(s)));
        stages.add(map("stage", r.stage, "team", r.team.index, "finished", r.finished, "seconds", r.finishSeconds,
                "lastRoom", r.room, "roomSeconds", rooms, "hits", r.hits, "kills", r.kills,
                "noHitChance", r.noHitChance, "noHitChest", r.noHitChest));
    }

    /** b가 null이면 부전승, winner가 null이면 무승부. */
    void duel(int stage, Team a, Team b, Team winner, double seconds, double healthA, double healthB) {
        duels.add(map("stage", stage, "teamA", a.index, "teamB", b == null ? null : b.index,
                "winner", winner == null ? null : winner.index, "seconds", round(seconds),
                "healthA", round(healthA), "healthB", round(healthB)));
    }

    void write(JavaPlugin plugin, Rules rules, List<Team> ranking, boolean finished) {
        List<Object> teams = new ArrayList<>();
        for (Team t : ranking) {
            List<Object> players = new ArrayList<>();
            for (Member m : t.members) {
                players.add(map("name", m.fighter.name, "deaths", m.deaths, "money", m.fighter.money,
                        "weapons", ids(Arrays.asList(m.fighter.weapons)),
                        "offhand", ids(Arrays.asList(m.fighter.offhand)), "accessories", ids(Arrays.asList(m.fighter.accessories)), "spare", ids(m.fighter.bag),
                        "augments", m.fighter.augments.stream().map(a -> a.id).toList(),
                        "permanent", m.fighter.permanent,
                        "accessorySlotsFullStage", slotsFullStage.get(m.fighter.uuid)));
            }
            teams.add(map("rank", ranking.indexOf(t) + 1, "team", t.index, "wins", t.wins, "kills", t.kills,
                    "players", players));
        }
        Object root = map("startedAt", startedAt.toString(), "endedAt", LocalDateTime.now().toString(),
                "finished", finished,
                "config", map("teamSize", rules.teamSize, "weaponSlots", rules.weaponSlots,
                        "accessorySlots", rules.accessorySlots, "storage", rules.storage.name(), "maxAugments", rules.maxAugments,
                        "stages", rules.stages, "duelStages", rules.duelStages, "augmentStages", rules.augmentStages),
                "teams", teams, "stages", stages, "duels", duels, "items", items);
        File dir = new File(plugin.getDataFolder(), "logs");
        String name = startedAt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) + ".json";
        try {
            Files.createDirectories(dir.toPath());
            Files.writeString(dir.toPath().resolve(name), GSON.toJson(root));
        } catch (IOException e) {
            plugin.getLogger().warning("판 기록을 저장하지 못했습니다: " + e);
        }
    }

    private static List<String> ids(List<ItemInstance> l) {
        return l.stream().filter(Objects::nonNull).map(i -> i.def.id + (i.level > 0 ? "+" + i.level : "")).toList();
    }
}
