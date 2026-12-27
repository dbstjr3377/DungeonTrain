package io.github.dbstjr3377.dungeontrain.game;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.github.dbstjr3377.dungeontrain.core.AugmentDef;
import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.ItemDef;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import io.github.dbstjr3377.dungeontrain.core.OffhandDef;
import io.github.dbstjr3377.dungeontrain.core.Registry;
import io.github.dbstjr3377.dungeontrain.core.Skill;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.Status;
import io.github.dbstjr3377.dungeontrain.core.Trace;
import io.github.dbstjr3377.dungeontrain.core.WeaponDef;
import io.github.dbstjr3377.dungeontrain.mob.MobUnit;
import io.github.dbstjr3377.dungeontrain.ui.Menus;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * 한 판의 자동 기록. 게임 화면에는 아무것도 보이지 않고 서버의 logs/시각.json 으로만 남는다. 밖으로 보내지 않는다.
 * 플레이어는 이름 대신 되돌릴 수 없는 id로 적는다. 표는 plugin/tools/stats.py가 만든다.
 */
final class GameLog implements Combat.Listener, Menus.Watch {
    static final int FORMAT = 2;
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    /** 전투 한 번(스테이지나 결투) 동안 한 사람이 한 일. */
    private static final class Tally {
        final Map<String, Double> dealt = new TreeMap<>(), taken = new TreeMap<>(), healed = new TreeMap<>();
        final Map<Status, Double> dots = new EnumMap<>(Status.class);
        /** 상태이상을 무엇이 몇 번 걸었는지. 지속 피해와 폭발 피해를 이 비율로 나눈다. */
        final Map<Status, Map<String, Integer>> applied = new EnumMap<>(Status.class);
        final Map<String, Integer> kills = new TreeMap<>();
        final List<String> killedBy = new ArrayList<>();
        int crits, hits;

        Map<String, Object> result() {
            Map<String, Double> all = new TreeMap<>(dealt);
            dots.forEach((s, v) -> {
                Map<String, Integer> by = applied.getOrDefault(s, Map.of("?", 1));
                double sum = by.values().stream().mapToInt(Integer::intValue).sum();
                by.forEach((src, n) -> all.merge(src + "+" + s.name().toLowerCase(), v * n / sum, Double::sum));
            });
            return map("dealt", rounded(all), "taken", rounded(taken), "healed", rounded(healed), "kills", kills,
                    "killedBy", List.copyOf(killedBy), "hits", hits, "crits", crits);
        }
    }

    private final JavaPlugin plugin;
    private final GameManager game;
    private final Rules rules;
    private final boolean enabled;
    private final LocalDateTime startedAt = LocalDateTime.now();
    private final List<Object> stages = new ArrayList<>(), duels = new ArrayList<>(), items = new ArrayList<>(),
            choices = new ArrayList<>(), drops = new ArrayList<>();
    /** 플레이어마다 가진 아이템(uid -> id). 바뀐 것을 찾아 얻음/잃음을 기록한다. */
    private final Map<UUID, Map<UUID, String>> owned = new HashMap<>();
    private final Map<UUID, Integer> slotsFullStage = new HashMap<>();
    private final Map<Fighter, Tally> tallies = new HashMap<>();
    private final Map<UUID, String> ids = new HashMap<>();
    private String balance, salt;

    GameLog(JavaPlugin plugin, GameManager game, Rules rules) {
        this.plugin = plugin;
        this.game = game;
        this.rules = rules;
        enabled = plugin.getConfig().getBoolean("stats.enabled", true);
    }

    void open() {
        if (!enabled) return;
        Combat.addListener(this);
        Menus.watch = this;
    }

    private void close() {
        Combat.removeListener(this);
        if (Menus.watch == this) Menus.watch = null;
    }

    private static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private static double round(double v) { return Math.round(v * 100) / 100.0; }

    private static Map<String, Double> rounded(Map<String, Double> m) {
        Map<String, Double> r = new LinkedHashMap<>();
        m.forEach((k, v) -> r.put(k, Math.round(v * 10) / 10.0));
        return r;
    }

    // ---- 고르기 ----

    @Override public Consumer<String> shown(UUID player, String title, List<String> options, List<String> footer) {
        Map<String, Object> m = where(player);
        if (m == null) return x -> {};
        long at = Combat.now();
        m.put("title", title.split(" - |\\(")[0].strip());
        m.put("options", options);
        m.put("footer", footer);
        m.put("picked", null);
        choices.add(m);
        return x -> {
            m.put("picked", x);
            m.put("seconds", round((Combat.now() - at) / 20.0));
        };
    }

    @Override public void dropped(UUID player, String item) { drop(player, item, "나옴"); }

    @Override public void picked(UUID player, String item) { drop(player, item, "주움"); }

    private void drop(UUID player, String item, String action) {
        Map<String, Object> m = where(player);
        if (m == null) return;
        m.put("action", action);
        m.put("item", item);
        drops.add(m);
    }

    private Map<String, Object> where(UUID player) {
        Member m = game.member(player);
        return m == null ? null : map("stage", game.stage(), "room", game.room(m), "player", id(player), "money", m.fighter.money);
    }

    // ---- 전투 ----

    private Tally tally(Combatant c) { return c instanceof Fighter f && game.member(f.uuid) != null ? tallies.computeIfAbsent(f, k -> new Tally()) : null; }

    private static String name(Combatant c) { return c instanceof MobUnit m ? m.def.id() : c instanceof Fighter ? "player" : "?"; }

    @Override public void onDamage(DamageInfo d) {
        double v = d.amount - Math.max(0, -d.target.hp()); // 남은 체력을 넘은 피해는 세지 않는다
        if (v <= 0) return;
        Tally by = tally(d.source), to = tally(d.target);
        if (to != null && d.source != d.target) to.taken.merge(name(d.source) + (d.element != null && !d.isDirect() ? "+" + d.element.name().toLowerCase() : ""), v, Double::sum);
        if (by == null || d.source == d.target) return;
        if (d.isDirect()) {
            by.hits++;
            if (d.crit) by.crits++;
        }
        if (d.kind == DamageInfo.Kind.DOT || d.flat && d.element != null) {
            by.dots.merge(d.element, v, Double::sum);
            return;
        }
        String src = Trace.now();
        ItemInstance w = ((Fighter) d.source).skillWeapon();
        by.dealt.merge(src != null ? src : w == null ? "평타" : w.def.id + ":평타", v, Double::sum);
    }

    @Override public void onInflict(Combatant source, Combatant target, Status status, int stacks) {
        Tally t = tally(source);
        if (t == null || source == target) return;
        ItemInstance w = ((Fighter) source).skillWeapon();
        String src = Trace.now() != null ? Trace.now() : w == null ? "?" : w.def.id + ":평타";
        t.applied.computeIfAbsent(status == Status.FREEZE ? Status.CHILL : status, k -> new TreeMap<>()).merge(src, stacks, Integer::sum);
    }

    @Override public void onHeal(Combatant who, double amount) {
        Tally t = tally(who);
        if (t != null) t.healed.merge(Trace.now() == null ? "기타" : Trace.now(), amount, Double::sum);
    }

    @Override public void onDeath(Combatant victim, DamageInfo last) {
        Tally by = tally(last.source), to = tally(victim);
        if (by != null) by.kills.merge(name(victim), 1, Integer::sum);
        if (to != null) to.killedBy.add(name(last.source));
    }

    /** 지금 낀 장비와 능력치, 그리고 방금 전투에서 한 일. 한 일은 비운다. */
    private Map<String, Object> snapshot(Member m) {
        Fighter f = m.fighter;
        Map<String, Object> stats = new LinkedHashMap<>();
        for (Stat s : Stat.values()) if (f.stat(s) != s.base) stats.put(s.name(), round(f.stat(s)));
        Tally t = tallies.remove(f);
        Map<String, Object> r = map("player", id(f.uuid), "team", m.team.index, "hp", round(f.hpRatio()), "maxHp", Math.round(f.maxHp()), "money", f.money,
                "weapons", ids(Arrays.asList(f.weapons)), "offhand", ids(Arrays.asList(f.offhand)),
                "accessories", ids(Arrays.asList(f.accessories)), "augments", f.augments.stream().map(a -> a.id).toList(), "stats", stats);
        r.putAll((t == null ? new Tally() : t).result());
        return r;
    }

    // ---- 진행 ----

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
        items.add(map("stage", stage, "room", room, "player", id(m.fighter.uuid), "action", action, "item", id));
    }

    void stage(TeamRun r) {
        Map<String, Object> rooms = new LinkedHashMap<>();
        r.roomSeconds.forEach((room, s) -> rooms.put(String.valueOf(room), round(s)));
        stages.add(map("stage", r.stage, "team", r.team.index, "finished", r.finished, "seconds", r.finishSeconds,
                "lastRoom", r.room, "roomSeconds", rooms, "hits", r.hits, "kills", r.kills,
                "noHitChance", r.noHitChance, "noHitChest", r.noHitChest,
                "players", r.team.members.stream().map(this::snapshot).toList()));
    }

    /** b가 null이면 부전승, winner가 null이면 무승부. 장비가 바뀌기 전에 부른다. */
    void duel(int stage, Team a, Team b, Team winner, double seconds, double healthA, double healthB) {
        List<Object> players = new ArrayList<>();
        if (b != null) for (Team t : new Team[] {a, b}) for (Member m : t.members) players.add(snapshot(m));
        duels.add(map("stage", stage, "teamA", a.index, "teamB", b == null ? null : b.index,
                "winner", winner == null ? null : winner.index, "seconds", round(seconds),
                "healthA", round(healthA), "healthB", round(healthB), "players", players));
        save(game.ranking(), false); // 서버가 갑자기 꺼져도 여기까지는 남는다
    }

    void finish(List<Team> ranking, boolean finished) {
        save(ranking, finished);
        close();
    }

    private void save(List<Team> ranking, boolean finished) {
        if (!enabled) return;
        try {
            Path dir = plugin.getDataFolder().toPath().resolve("logs");
            Files.createDirectories(dir);
            if (balance == null) balance = catalog(dir);
            List<Object> teams = new ArrayList<>();
            for (Team t : ranking) {
                List<Object> players = new ArrayList<>();
                for (Member m : t.members) {
                    players.add(map("player", id(m.fighter.uuid), "deaths", m.deaths, "money", m.fighter.money,
                            "weapons", ids(Arrays.asList(m.fighter.weapons)),
                            "offhand", ids(Arrays.asList(m.fighter.offhand)), "accessories", ids(Arrays.asList(m.fighter.accessories)), "spare", ids(m.fighter.bag),
                            "augments", m.fighter.augments.stream().map(a -> a.id).toList(),
                            "permanent", m.fighter.permanent,
                            "accessorySlotsFullStage", slotsFullStage.get(m.fighter.uuid)));
                }
                teams.add(map("rank", ranking.indexOf(t) + 1, "team", t.index, "wins", t.wins, "kills", t.kills, "players", players));
            }
            Object root = map("format", FORMAT, "balance", balance, "build", build(), "source", plugin.getConfig().getString("stats.source", "human"),
                    "startedAt", startedAt.toString(), "endedAt", LocalDateTime.now().toString(), "finished", finished,
                    "config", map("teamSize", rules.teamSize, "weaponSlots", rules.weaponSlots,
                            "accessorySlots", rules.accessorySlots, "storage", rules.storage.name(), "maxAugments", rules.maxAugments,
                            "stages", rules.stages, "duelStages", rules.duelStages, "augmentStages", rules.augmentStages),
                    "teams", teams, "stages", stages, "duels", duels, "choices", choices, "drops", drops, "items", items);
            Files.writeString(dir.resolve(startedAt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) + ".json"), GSON.toJson(root));
        } catch (IOException e) {
            plugin.getLogger().warning("판 기록을 저장하지 못했습니다: " + e);
        }
    }

    // ---- 이름표 ----

    private static List<String> ids(List<ItemInstance> l) {
        return l.stream().filter(Objects::nonNull).map(i -> i.def.id + (i.level > 0 ? "+" + i.level : "")).toList();
    }

    /** 같은 사람은 늘 같지만 누구인지는 알 수 없는 id. 서버마다 다른 소금을 섞는다. */
    private String id(UUID player) {
        return ids.computeIfAbsent(player, k -> hash(salt() + k).substring(0, 10));
    }

    private String salt() {
        if (salt != null) return salt;
        Path p = plugin.getDataFolder().toPath().resolve("stats-salt.txt");
        try {
            if (!Files.exists(p)) {
                Files.createDirectories(p.getParent());
                Files.writeString(p, UUID.randomUUID().toString());
            }
            return salt = Files.readString(p).strip();
        } catch (IOException e) {
            return salt = UUID.randomUUID().toString(); // 이번 판에서만 같은 id
        }
    }

    private static String hash(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private String build() {
        try (InputStream in = plugin.getResource("build.txt")) {
            return in == null ? "?" : new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            return "?";
        }
    }

    /** 아이템과 증강 목록을 catalog-<밸런스>.json 으로 한 번 남긴다. 수치나 설명이 바뀌면 이름이 달라져 다른 판과 섞이지 않는다. */
    private static String catalog(Path dir) throws IOException {
        Map<String, Object> all = new TreeMap<>();
        for (ItemDef d : Registry.items()) {
            Map<String, Object> m = map("name", d.name, "kind", d instanceof WeaponDef ? "무기" : d instanceof OffhandDef ? "보조무기" : "장신구", "grade", d.rarity.label,
                    "tags", d.tags.stream().map(t -> t.label).toList(), "stats", d.stats.toString(), "text", d.description);
            if (d instanceof WeaponDef w) {
                m.put("damage", round(w.damage) + "/" + w.cooldownSeconds + "/" + w.range + "/" + w.size);
                m.put("skills", w.skills.stream().map(GameLog::skill).toList());
            }
            if (d instanceof OffhandDef o) m.put("skills", List.of(skill(o.skill)));
            all.put(d.id, m);
        }
        for (AugmentDef a : Registry.augments())
            all.put(a.id, map("name", a.name, "kind", "증강", "grade", a.tier.label, "tags", a.tags.stream().map(t -> t.label).toList(),
                    "stats", a.stats.toString(), "text", a.description));
        String json = GSON.toJson(all), id = hash(json).substring(0, 8);
        Path p = dir.resolve("catalog-" + id + ".json");
        if (!Files.exists(p)) Files.writeString(p, json);
        return id;
    }

    private static String skill(Skill s) { return s.name() + " " + s.cooldownSeconds() + "초: " + s.description(); }
}
