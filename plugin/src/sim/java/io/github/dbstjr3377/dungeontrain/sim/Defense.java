package io.github.dbstjr3377.dungeontrain.sim;

import io.github.dbstjr3377.dungeontrain.core.*;
import java.util.*;

/**
 * 방어력이 필수품인지 재는 실험. 스테이지마다 그때 나올 만한 빌드를 무작위로 짜서 서로 싸운다.
 * 갑옷 n개: 딜 빌드의 장신구 n칸을 같은 등급의 갑옷으로 바꾼 것. 탱커: 방어 태그와 증강까지 맞춘 빌드.
 */
final class Defense {
    static final String[] KINDS = {"갑옷 0", "갑옷 1", "갑옷 2", "갑옷 3", "갑옷 4", "갑옷 6", "갑옷 8", "탱커"};
    private static final int[] ARMORS = {0, 1, 2, 3, 4, 6, 8};
    private static final Set<String> SOFT = Set.of("방어력", "딜탱", "체력", "피흡");
    static final Set<String> ARMOR = new LinkedHashSet<>();

    private Defense() {}

    static void load() {
        boolean on = false;
        for (ItemDef d : Registry.items()) {
            if (d.id.equals("leather_armor")) on = true;
            if (on) ARMOR.add(d.id);
            if (d.id.equals("saint_robe")) break;
        }
        // 수치를 바꿔 가며 재 볼 때: 갑옷 방어력, 갑옷 체력, 음식 방어력의 배율
        double def = Double.parseDouble(System.getProperty("sim.armorDef", "1")), hp = Double.parseDouble(System.getProperty("sim.armorHp", "1"));
        for (String id : ARMOR) {
            Registry.item(id).stats.computeIfPresent(Stat.DEFENSE, (k, v) -> v * def);
            Registry.item(id).stats.computeIfPresent(Stat.MAX_HP, (k, v) -> v * hp);
        }
        Content.MEALS.computeIfPresent(Stat.DEFENSE, (k, v) -> v * Double.parseDouble(System.getProperty("sim.mealDef", "1")));
    }

    private static boolean sturdy(Set<Tag> t) { return t.contains(Tag.TANK) || t.contains(Tag.VITALITY); }

    private static String take(List<String> from, Rarity want, Collection<String> used, Random r) {
        List<String> l = new ArrayList<>();
        // 원하는 등급이 없으면 낮은 등급부터 찾는다
        for (int g = want.ordinal(); g >= 0 && l.isEmpty(); g--)
            for (String s : from) if (Registry.item(s).rarity.ordinal() == g && !used.contains(s)) l.add(s);
        return l.isEmpty() ? null : l.get(r.nextInt(l.size()));
    }

    /** kind: KINDS의 번호. */
    static Build build(int kind, int stage, Random r) {
        boolean tank = kind == ARMORS.length;
        List<Themes.Theme> themes = Themes.ALL.stream().filter(t -> tank ? t.name().equals("방어력") || t.name().equals("딜탱") : !SOFT.contains(t.name())).toList();
        Themes.Theme t = themes.get(r.nextInt(themes.size()));
        String[] a = new String[Build.SIZE];
        Set<String> used = new HashSet<>();
        for (int i = 0; i < 2; i++) used.add(a[i] = take(i == 0 && r.nextBoolean() ? t.weapons() : Content.WEAPONS, Rarity.roll(stage, 0), used, r));
        if (a[0] == null) a[0] = "old_sword";
        a[2] = Content.OFFHANDS.get(r.nextInt(Content.OFFHANDS.size()));
        List<String> pool = new ArrayList<>(), any = new ArrayList<>(), armor = new ArrayList<>(ARMOR);
        for (String s : t.pool()) if (tank || !ARMOR.contains(s) && !sturdy(Registry.item(s).tags)) pool.add(s);
        for (String s : Content.ACCESSORIES) if (!ARMOR.contains(s) && !sturdy(Registry.item(s).tags)) any.add(s);
        int slots = stage <= 2 ? 6 : 8;
        double share = slots / 8.0;
        int n = tank ? 0 : (int) Math.round(ARMORS[kind] * share);
        for (int i = 0; i < slots; i++) {
            Rarity g = Rarity.roll(stage, 0);
            // 원하는 것만 나오지는 않는다: 넷 중 셋은 빌드에 맞는 것
            List<String> from = i < n ? armor : r.nextInt(4) > 0 ? pool : any;
            String s = take(from, g, used, r);
            if (s == null) s = take(any, g, used, r);
            if (s != null) used.add(a[3 + i] = s);
        }
        List<Integer> tiers = new ArrayList<>(List.of(0, 1, 2));
        Collections.shuffle(tiers, r);
        for (int k : tiers.subList(0, (stage + 1) / 2)) {
            List<String> l = new ArrayList<>();
            for (String s : Content.AUGMENTS.get(AugmentDef.Tier.values()[k])) if (t.augments().contains(s) && (tank || !sturdy(Registry.augment(s).tags))) l.add(s);
            if (l.isEmpty()) l = Content.AUGMENTS.get(AugmentDef.Tier.values()[k]).stream().filter(s -> tank || !sturdy(Registry.augment(s).tags)).toList();
            a[3 + Build.ACC + k] = l.get(r.nextInt(l.size()));
        }
        return new Build(a);
    }

    static List<String> run(int shard) {
        List<String> out = new ArrayList<>();
        Random r = new Random(100 + shard);
        int games = Integer.getInteger("sim.games", 60);
        for (int stage : new int[] {2, 4, 6}) {
            Build.meals = stage / 4.0; // 스테이지마다 식사 2번, 기준은 8번
            for (int i = 0; i < KINDS.length; i++) for (int j = i; j < KINDS.length; j++) {
                double w = 0, sec = 0, def = 0, hp = 0;
                int slow = 0;
                for (int k = 0; k < games; k++) {
                    Build a = build(i, stage, r), b = build(j, stage, r);
                    Fight.Duel d = Fight.duel(a, Pilot.Style.ALL[r.nextInt(4)], b, Pilot.Style.ALL[r.nextInt(4)]);
                    w += d.winner() == 0 ? 1 : d.winner() < 0 ? 0.5 : 0;
                    sec += d.seconds();
                    if (d.seconds() >= 44.9) slow++;
                    if (k < 20) { Fighter f = Fight.alone(a); def += f.defense() / 20; hp += f.maxHp() / 20; }
                }
                out.add(String.join("\t", "" + stage, KINDS[i], KINDS[j], "" + games, "" + w, "" + sec, "" + slow, "" + def, "" + hp));
            }
        }
        // 탱커가 딜 빌드(갑옷 0~3개)와 싸울 때 낀 아이템별 승률
        Build.meals = 1.5;
        Map<String, double[]> by = new TreeMap<>();
        for (int k = 0; k < games * 25; k++) {
            Build a = build(KINDS.length - 1, 6, r), b = build(r.nextInt(4), 6, r);
            Fight.Duel d = Fight.duel(a, Pilot.Style.ALL[r.nextInt(4)], b, Pilot.Style.ALL[r.nextInt(4)]);
            for (String id : a.id) if (id != null) { double[] v = by.computeIfAbsent(id, x -> new double[3]); v[0]++; v[1] += d.winner() == 0 ? 1 : 0; v[2] += d.seconds(); }
        }
        by.forEach((id, v) -> out.add(String.join("\t", "탱커 아이템", id, "" + v[0], "" + v[1], "" + v[2])));
        Build.meals = 1;
        return out;
    }
}
