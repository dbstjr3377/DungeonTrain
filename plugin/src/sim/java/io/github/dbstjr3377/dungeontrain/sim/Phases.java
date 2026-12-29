package io.github.dbstjr3377.dungeontrain.sim;

import io.github.dbstjr3377.dungeontrain.core.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.ToDoubleFunction;

/** 단계별 실험. 더미 때리기(pure, mixed, damage, value)와 결투(duel)는 따로 돈다. 결과는 탭으로 나눈 줄. 앞 단계의 결과를 다음 단계가 읽는다. */
public final class Phases {
    record Named(String name, String kind, Build b, Pilot.Style style) {}

    private static final int RANDOM_BUILDS = 120;
    private static int shard, shards;

    private Phases() {}

    public static List<String> run(String phase, Path dir, int s, int n) throws Exception {
        Content.load();
        Themes.load();
        Defense.load();
        shard = s;
        shards = n;
        return switch (phase) {
            case "check" -> check();
            case "info" -> info();
            // 더미
            case "pure" -> search(false);
            case "mixed" -> search(true);
            case "damage" -> damage(dir);
            case "value" -> value(dir);
            // 결투
            case "duel" -> duel(dir);
            case "armor" -> armor(dir);
            case "rounds" -> Rounds.run(shard);
            case "defense" -> Defense.run(shard);
            default -> throw new IllegalArgumentException(phase);
        };
    }

    private static boolean mine(int i) { return i % shards == shard; }

    private static List<Named> read(Path dir, String... files) throws IOException {
        List<Named> l = new ArrayList<>();
        for (String f : files) for (String line : Files.readAllLines(dir.resolve(f + ".tsv"))) {
            String[] c = line.split("\t");
            l.add(new Named(c[0], c[1], Build.parse(c[2]), Pilot.Style.ALL[Integer.parseInt(c[3])]));
        }
        l.sort(Comparator.comparing((Named x) -> x.kind).thenComparing(x -> x.name));
        return l;
    }

    // ---- 확인용 ----

    /** 규칙대로 나오는지: 상태이상 하나씩만 걸고 잰다. */
    private static List<String> check() {
        List<String> out = new ArrayList<>();
        if (shard > 0) return out;
        Build none = Build.parse("old_sword");
        for (Status s : Status.values()) {
            double[] v = Fight.status(none, s);
            out.add(s.label + "\t첫 1초 " + Math.round(v[0]) + "\t3초 " + Math.round(v[1]));
        }
        Fighter f = none.fighter(SimWorld.make(SimPlayer.class), 0);
        f.recalc();
        f.recalc();
        WeaponDef w = (WeaponDef) f.weapon().def;
        out.add("낡은 검: 기본 피해 " + f.baseDamage() + ", 공격 간격 " + f.attackCooldownTicks(w) + "틱, 최대 체력 " + f.maxHp() + ", 방어력 " + f.defense());
        double[] m = mean(none, Pilot.Style.ALL[1], 400, null);
        out.add("낡은 검 12초 " + m[1]);
        double sum = 0;
        Build big = Build.parse("nothung,eye_whip,powder_bomb,glacier_heart,rupture_fang,winter_queen_crown,chrono_ring,boiling_blood_heart,,,,,,double_cast");
        for (int i = 0; i < 50; i++) {
            Fight.Hit h = Fight.dummy(big, Pilot.Style.DEFAULT);
            sum = Math.max(sum, Math.abs(h.at12() - h.by().values().stream().mapToDouble(Double::doubleValue).sum()));
        }
        out.add("출처 합계와 전체 피해의 가장 큰 차이 " + sum);
        out.add("쿨타임 감소(든 무기, 안 든 무기, 보조무기): " + cooldowns(x -> x.reduceSkillCooldown(2)) + " / 절반: " + cooldowns(x -> x.scaleSkillCooldown(0.5)));
        Fighter t = Fight.alone(none);
        t.inflict(t, Status.FREEZE, 2, 1);
        SimWorld.tick++;
        double hp = t.hp(), rate = 1 - Combat.defenseReduction(t.defense());
        t.thaw(t);
        out.add("빙결 해제(플레이어): 방어력을 빼기 전 " + Math.round((hp - t.hp()) / rate));
        return out;
    }

    /** 스킬 셋을 모두 쓴 다음 change를 했을 때 남은 쿨타임(틱)이 어떻게 바뀌는지. 안 든 무기는 그대로여야 한다. */
    private static String cooldowns(java.util.function.Consumer<Fighter> change) {
        Fighter f = Fight.alone(Build.parse("nothung,frost_katana,throwing_knife"));
        f.activeWeapon = 1;
        f.castSkill();
        f.activeWeapon = 0;
        f.castSkill();
        f.castOffhand();
        ToDoubleFunction<ItemInstance> left = w -> f.skillCooldownLeft(w, w.def instanceof WeaponDef d ? d.skill(Skill.Key.RMB) : ((OffhandDef) w.def).skill);
        List<ItemInstance> l = List.of(f.weapons[0], f.weapons[1], f.offhand[0]);
        double[] before = l.stream().mapToDouble(left).toArray();
        change.accept(f);
        List<String> r = new ArrayList<>();
        for (int i = 0; i < 3; i++) r.add((long) before[i] + "→" + (long) left.applyAsDouble(l.get(i)));
        return String.join(", ", r);
    }

    /** 보고서에 쓸 이름, 등급, 태그, 설명. */
    private static List<String> info() {
        List<String> out = new ArrayList<>();
        if (shard > 0) return out;
        for (ItemDef d : Registry.items())
            out.add(String.join("\t", d.id, d.name, d instanceof WeaponDef ? "무기" : d instanceof OffhandDef ? "보조무기" : "장신구", d.rarity.label,
                    String.join(" ", d.tags.stream().map(t -> "#" + t.label).toList()), describe(d.stats, d.description), skills(d)));
        for (AugmentDef a : Registry.augments())
            out.add(String.join("\t", a.id, a.name, "증강", a.tier.label, String.join(" ", a.tags.stream().map(t -> "#" + t.label).toList()),
                    describe(a.stats, a.description), ""));
        return out;
    }

    private static String skills(ItemDef d) {
        List<Skill> l = d instanceof WeaponDef w ? w.skills : d instanceof OffhandDef o ? List.of(o.skill) : List.of();
        return String.join(",", l.stream().map(Skill::name).toList());
    }

    private static String describe(Map<Stat, Double> stats, List<String> text) {
        List<String> l = new ArrayList<>();
        stats.forEach((s, v) -> l.add(s.format(v)));
        if (!text.isEmpty()) l.add(String.join(" ", text));
        return String.join(", ", l);
    }

    // ---- 빌드 찾기 ----

    /** 칸을 하나씩 바꿔 보며 점수가 오르면 남긴다. free가 아니면 그 빌드의 장신구와 증강만 쓴다. */
    private static Build climb(Build b, Themes.Theme t, boolean free, ToDoubleFunction<Build> score, Random r) {
        double best = score.applyAsDouble(b);
        for (int pass = 0; pass < 2; pass++) {
            List<Integer> slots = new ArrayList<>();
            for (int i = 1; i < Build.SIZE; i++) slots.add(i);
            Collections.shuffle(slots, r);
            boolean changed = false;
            for (int slot : slots) {
                for (String x : options(slot, t, free)) {
                    if (x.equals(b.id[slot])) continue;
                    Build c = b.with(slot, x);
                    if (!c.legal() || free && theme(c, t) < 4) continue;
                    double v = score.applyAsDouble(c);
                    if (v > best * 1.015) { best = v; b = c; changed = true; }
                }
            }
            if (!changed) break;
        }
        return b;
    }

    private static int theme(Build b, Themes.Theme t) {
        int n = 0;
        for (int i = 3; i < 3 + Build.ACC; i++) if (t.pool().contains(b.id[i])) n++;
        return n;
    }

    private static List<String> options(int slot, Themes.Theme t, boolean free) {
        if (slot < 2) return Content.WEAPONS;
        if (slot == 2) return Content.OFFHANDS;
        if (slot < 3 + Build.ACC) return free ? Content.ACCESSORIES : List.copyOf(t.pool());
        List<String> tier = Content.AUGMENTS.get(AugmentDef.Tier.values()[slot - 3 - Build.ACC]);
        List<String> own = tier.stream().filter(t.augments()::contains).toList();
        return free || own.isEmpty() ? tier : own;
    }

    private static Build start(Themes.Theme t, String weapon, Random r) {
        while (true) {
            String[] a = new String[Build.SIZE];
            for (int i = 0; i < Build.SIZE; i++) a[i] = Themes.pick(options(i, t, false), r);
            a[0] = weapon;
            Build b = new Build(a);
            if (b.legal()) return b;
        }
    }

    /** 3초와 12초 초당 피해의 평균. 싸우는 방식은 좋은 쪽. */
    private static double burst(Build b, int runs) {
        double best = 0;
        for (int s = 0; s < 3; s++) {
            double v = 0;
            for (int i = 0; i < runs; i++) { Fight.Hit h = Fight.dummy(b, Pilot.Style.ALL[s]); v += h.at3() / 3 + h.at12() / 12; }
            best = Math.max(best, v / runs / 2);
        }
        return best;
    }

    private static int bestStyle(Build b, ToDoubleFunction<Pilot.Style> f) {
        int best = 0;
        double top = -1;
        for (int i = 0; i < Pilot.Style.ALL.length; i++) {
            double v = f.applyAsDouble(Pilot.Style.ALL[i]);
            if (v > top) { top = v; best = i; }
        }
        return best;
    }

    private static String line(String name, String kind, Build b, int style) { return name + "\t" + kind + "\t" + b + "\t" + style; }

    /** 빌드마다 피해가 가장 큰 구성을 찾는다. mixed면 그 빌드 장신구를 4개 이상 두고 나머지는 자유. */
    private static List<String> search(boolean mixed) {
        List<String> out = new ArrayList<>();
        int n = 0;
        for (Themes.Theme t : Themes.ALL) for (String w : t.weapons()) {
            if (!mine(n++)) continue;
            Random r = new Random(n);
            Build b = climb(start(t, w, r), t, mixed, x -> burst(x, 4), r);
            int s = bestStyle(b, x -> mean(b, x, 20, null)[1]);
            out.add(line(t.name() + "/" + Content.name(w), mixed ? "혼합" : "순수", b, s));
        }
        return out;
    }

    // ---- 재기 ----

    private static double[] mean(Build b, Pilot.Style s, int runs, Map<String, Double> by) {
        double[] v = new double[2];
        for (int i = 0; i < runs; i++) {
            Fight.Hit h = Fight.dummy(b, s);
            v[0] += h.at3() / runs;
            v[1] += h.at12() / runs;
            if (by != null) h.by().forEach((k, x) -> by.merge(k, x / runs, Double::sum));
        }
        return v;
    }

    /** 빌드마다 3초, 12초 피해와 출처, 그리고 아이템을 하나씩 뺐을 때의 피해. */
    private static List<String> damage(Path dir) throws IOException {
        List<String> out = new ArrayList<>();
        List<Named> all = read(dir, "pure", "mixed");
        for (int i = 0; i < all.size(); i++) {
            if (!mine(i)) continue;
            Named x = all.get(i);
            int s3 = bestStyle(x.b, s -> mean(x.b, s, 40, null)[0]), s12 = bestStyle(x.b, s -> mean(x.b, s, 40, null)[1]);
            Pilot.Style s = Pilot.Style.ALL[s12];
            Map<String, Double> by = new TreeMap<>();
            double[] v = mean(x.b, s, 200, by), top = new double[2];
            for (int k = 0; k < 200; k++) {
                top[0] = Math.max(top[0], Fight.dummy(x.b, Pilot.Style.ALL[s3]).at3());
                top[1] = Math.max(top[1], Fight.dummy(x.b, s).at12());
            }
            Fighter f = x.b.fighter(SimWorld.make(SimPlayer.class), 0);
            f.recalc();
            f.recalc();
            out.add(String.join("\t", "B", x.name, x.kind, "" + x.b, "" + mean(x.b, Pilot.Style.ALL[s3], 200, null)[0], "" + v[1],
                    "" + f.maxHp(), "" + f.defense(), "" + s, "" + top[0], "" + top[1]));
            by.forEach((k, d) -> out.add(String.join("\t", "S", x.name, x.kind, k, "" + d)));
            for (int slot = 0; slot < Build.SIZE; slot++) {
                if (slot == 0 || x.b.id[slot] == null) continue;
                double[] w = mean(x.b.with(slot, null), s, 120, null);
                out.add(String.join("\t", "R", x.name, x.kind, x.b.id[slot], "" + (1 - w[0] / v[0]), "" + (1 - w[1] / v[1])));
            }
        }
        return out;
    }

    /** 아이템마다 여러 빌드의 빈칸에 넣어 보고 피해가 얼마나 오르는지 잰다. */
    /** 값어치를 이것만 잰다(비면 전부). -Ponly=id,id */
    private static final List<String> ONLY = Arrays.stream(System.getProperty("sim.only", "").split(",")).filter(x -> !x.isEmpty()).toList();

    private static List<String> value(Path dir) throws IOException {
        Random r = new Random(7);
        List<Named> in = new ArrayList<>(read(dir, "pure"));
        for (int i = 0; i < RANDOM_BUILDS; i++) in.add(new Named("무작위" + i, "무작위", Themes.random(r), Pilot.Style.DEFAULT));
        int[] cut = new int[in.size()];
        for (int i = 0; i < cut.length; i++) cut[i] = 3 + r.nextInt(Build.ACC);
        List<String> out = new ArrayList<>();
        for (int c = 0; c < in.size(); c++) {
            if (!mine(c)) continue;
            Named x = in.get(c);
            for (int slot : List.of(0, 2, cut[c], 11, 12, 13)) {
                List<String> cand = new ArrayList<>(options(slot, Themes.ALL.getFirst(), true));
                if (!ONLY.isEmpty()) cand.retainAll(ONLY);
                if (cand.isEmpty()) continue;
                if (slot == cut[c]) for (String ban : Content.BANNED) if (Registry.item(ban) != null) cand.add(ban); // 빌드에는 안 넣어도 값어치는 잰다
                Build empty = x.b.with(slot, slot == 0 ? "old_sword" : null); // 기준은 그 칸이 빈 상태
                double[] base = mean(empty, x.style, 60, null);
                for (String id : cand) {
                    Build e = empty;
                    double[] b0 = base;
                    for (int i = 1; i < Build.SIZE; i++) if (id.equals(e.id[i]) && i != slot) { // 이미 가졌으면 빼고 잰다
                        e = e.with(i, null);
                        b0 = mean(e, x.style, 60, null);
                    }
                    double[] v = mean(e.with(slot, id), x.style, 24, null);
                    out.add(String.join("\t", id, x.name, x.kind, "" + slot, "" + (v[0] / b0[0] - 1), "" + (v[1] / b0[1] - 1), "" + v[0], "" + v[1]));
                }
            }
        }
        return out;
    }

    /** 모든 빌드끼리 10번씩. */
    private static List<String> duel(Path dir) throws IOException {
        List<Named> all = read(dir, "pure", "mixed");
        List<String> out = new ArrayList<>();
        int n = 0;
        for (int i = 0; i < all.size(); i++) for (int j = i + 1; j < all.size(); j++) {
            if (!mine(n++)) continue;
            Named a = all.get(i), b = all.get(j);
            int w = 0, l = 0;
            double sec = 0;
            for (int k = 0; k < 10; k++) {
                Fight.Duel d = Fight.duel(a.b, a.style, b.b, b.style);
                if (d.winner() == 0) w++;
                if (d.winner() == 1) l++;
                sec += d.seconds() / 10;
            }
            out.add(String.join("\t", a.name, a.kind, b.name, b.kind, "" + w, "" + l, "" + sec));
        }
        return out;
    }

    /** 갑옷 장신구만. */
    private static List<ItemDef> armors() {
        List<ItemDef> l = new ArrayList<>();
        boolean on = false;
        for (ItemDef d : Registry.items()) {
            if (d.id.equals("leather_armor")) on = true;
            if (on) l.add(d);
            if (d.id.equals("saint_robe")) break;
        }
        return l;
    }

    /** 장신구 n칸을 같은 등급의 갑옷으로 바꾼다. */
    private static Build armored(Build b, int n, Random r) {
        List<Integer> slots = new ArrayList<>();
        for (int i = 3; i < 3 + Build.ACC; i++) if (b.id[i] != null) slots.add(i);
        Collections.shuffle(slots, r);
        for (int i : slots.subList(0, Math.min(n, slots.size()))) {
            Rarity grade = Registry.item(b.id[i]).rarity;
            Build at = b;
            List<ItemDef> l = armors().stream().filter(d -> d.rarity == grade && !at.has(d.id)).toList();
            if (!l.isEmpty()) b = b.with(i, l.get(r.nextInt(l.size())).id);
        }
        return b;
    }

    /** 갑옷이 결투 길이와 승률에 주는 영향. 빌드는 갑옷이 생기기 전 자료(pure, mixed)를 쓴다. */
    private static List<String> armor(Path dir) throws IOException {
        List<Named> all = read(dir, "pure", "mixed");
        List<String> out = new ArrayList<>();
        Random r = new Random(7 + shard);
        // 둘 다 n개씩, 또는 한쪽만 n개
        for (boolean both : new boolean[] {true, false}) for (int n = 0; n <= 8; n++) {
            int games = 700, win = 0, draw = 0;
            double sec = 0;
            for (int k = 0; k < games; k++) {
                Named a = all.get(r.nextInt(all.size())), b = all.get(r.nextInt(all.size()));
                Fight.Duel d = Fight.duel(armored(a.b, n, r), a.style, both ? armored(b.b, n, r) : b.b, b.style);
                if (d.winner() == 0) win++;
                if (d.winner() == -1) draw++;
                sec += d.seconds();
            }
            out.add(String.join("\t", both ? "둘다" : "한쪽", "" + n, "" + games, "" + win, "" + draw, "" + sec / games));
        }
        // 갑옷 하나씩: 같은 등급 장신구 하나와 바꿔 끼고 싸운 결과. "-"는 바꾸지 않은 것
        List<String> ids = new ArrayList<>(List.of("-"));
        for (ItemDef d : armors()) ids.add(d.id);
        for (int j = 0; j < ids.size(); j++) {
            if (!mine(j)) continue;
            String id = ids.get(j);
            int games = 0, win = 0, draw = 0;
            double sec = 0;
            while (games < 1500) {
                Named a = all.get(r.nextInt(all.size())), b = all.get(r.nextInt(all.size()));
                Build x = a.b;
                if (!id.equals("-")) {
                    List<Integer> slots = new ArrayList<>();
                    for (int i = 3; i < 3 + Build.ACC; i++) if (x.id[i] != null && Registry.item(x.id[i]).rarity == Registry.item(id).rarity) slots.add(i);
                    if (slots.isEmpty()) continue;
                    x = x.with(slots.get(r.nextInt(slots.size())), id);
                }
                Fight.Duel d = Fight.duel(x, a.style, b.b, b.style);
                games++;
                if (d.winner() == 0) win++;
                if (d.winner() == -1) draw++;
                sec += d.seconds();
            }
            out.add(String.join("\t", "하나", id, "" + games, "" + win, "" + draw, "" + sec / games));
        }
        return out;
    }
}
