package io.github.dbstjr3377.dungeontrain.sim;

import io.github.dbstjr3377.dungeontrain.augments.*;
import io.github.dbstjr3377.dungeontrain.core.*;
import io.github.dbstjr3377.dungeontrain.items.*;
import io.github.dbstjr3377.dungeontrain.ui.Foods;
import java.lang.reflect.Field;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 게임의 아이템과 증강을 등록하고 출처를 재도록 감싼다. */
final class Content {
    /** 모두에게 똑같이 주는 식사 8번(4스테이지 × 2번)의 평균. */
    static final int MEAL_COUNT = 8;
    static final Map<Stat, Double> MEALS = new EnumMap<>(Stat.class);
    static final List<String> WEAPONS = new ArrayList<>(), OFFHANDS = new ArrayList<>(), ACCESSORIES = new ArrayList<>();
    static final Map<AugmentDef.Tier, List<String>> AUGMENTS = new EnumMap<>(AugmentDef.Tier.class);
    /** 빌드에 넣지 않을 것. -Dsim.ban=id,id */
    static final List<String> BANNED = List.of(System.getProperty("sim.ban", "giant_fork").split(","));
    /** 스킬이 닿는 거리. 여기에 없으면 4. */
    static final Map<String, Double> RANGE = new HashMap<>();

    private Content() {}

    static void load() throws ReflectiveOperationException {
        Weapons.register();
        Offhands.register();
        AccessoriesA.register();
        AccessoriesB.register();
        AccessoriesRequested.register();
        Armors.register();
        WeaponsArt.register();
        AccessoriesArt.register();
        AugmentsA.register();
        AugmentsB.register();
        Field off = OffhandDef.class.getDeclaredField("skill");
        off.setAccessible(true);
        for (ItemDef d : Registry.items()) {
            d.effect = Source.wrap(d.id, d.effect);
            if (d instanceof WeaponDef w) {
                w.skills.replaceAll(Source::wrap);
                w.skill = w.skill(Skill.Key.RMB);
                if (!BANNED.contains(d.id)) WEAPONS.add(d.id);
            } else if (d instanceof OffhandDef o) {
                off.set(o, Source.wrap(o.skill));
                if (!BANNED.contains(d.id)) OFFHANDS.add(d.id);
            } else if (!BANNED.contains(d.id)) ACCESSORIES.add(d.id);
        }
        for (AugmentDef a : Registry.augments()) {
            a.effect = Source.wrap(a.id, a.effect);
            if (!BANNED.contains(a.id)) AUGMENTS.computeIfAbsent(a.tier, k -> new ArrayList<>()).add(a.id);
        }
        double stage = 1 + Foods.STAT_PER_STAGE * 1.5; // 1~4스테이지 평균
        for (Foods.Food f : Foods.ALL)
            if (!f.special()) f.stats().forEach((s, v) -> MEALS.merge(s, v * stage, Double::sum));
        double n = Foods.ALL.stream().filter(f -> !f.special()).count();
        MEALS.replaceAll((s, v) -> v * MEAL_COUNT / n);
        Object[] r = {"강하게 베기", 3.4, "찌르고 빠지기", 3.4, "내려찍기", 3.4, "창 내지르기", 6, "휘감아 당기기", 7, "잿불 창격", 6,
            "발도", 4, "서리 발도", 4.5, "독안개", 3, "낙뢰", 7, "금빛 연격", 4.4, "핏빛 수확", 4, "사신 강림", 4, "응시", 9,
            "눈길 도약", 10, "뇌절", 5, "일섬", 10, "참수", 4, "목 치기", 4, "빙하 강타", 6, "빙산 낙하", 4, "용살검", 9, "검기 해방", 8.5,
            "피의 향연", 5, "피의 갑주", 5, "월영난무", 6, "월광 낙하", 5, "낙일", 8.5, "흑점 폭발", 4, "단검 투척", 9, "폭탄 투척", 7,
            "거합", 4.6, "막기", 5, "수호의 빛", 9};
        for (int i = 0; i < r.length; i += 2) RANGE.put((String) r[i], ((Number) r[i + 1]).doubleValue());
    }

    private static final Pattern BLOCKS = Pattern.compile("([0-9.]+)블록");

    /** 이 거리 안이면 스킬을 쓴다. 따로 정하지 않은 스킬은 설명에 적힌 거리의 0.9배. */
    static double range(Skill s) {
        return RANGE.computeIfAbsent(s.name(), n -> {
            Matcher m = BLOCKS.matcher(s.description());
            return m.find() ? Math.min(9, Double.parseDouble(m.group(1)) * 0.9) : 4;
        });
    }

    static String name(String id) {
        ItemDef d = Registry.item(id);
        AugmentDef a = Registry.augment(id);
        return d != null ? d.name : a != null ? a.name : id;
    }
}
