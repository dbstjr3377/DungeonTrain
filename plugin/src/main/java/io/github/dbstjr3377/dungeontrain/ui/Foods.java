package io.github.dbstjr3377.dungeontrain.ui;

import io.github.dbstjr3377.dungeontrain.core.Stat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Material;

/**
 * 식당 음식. 던그리드처럼 스테이지마다 몇 가지만 진열되고, 뒤로 갈수록 비싸지는 대신 수치도 커진다.
 * 이름과 스탯 종류는 던그리드를 참고했고(통감자 구이, 호박 파이, 양갈비는 새로 만든 것), 수치와 가격은 전부 임시값이다.
 */
public final class Foods {
    /** 식당 한 곳에서 먹을 수 있는 개수. */
    static final int MAX_MEALS = 2;
    private static final int COUNT = 4;
    /** 그중 하나가 특별 음식일 확률(%). */
    private static final int SPECIAL_CHANCE = 35;
    /** 스테이지가 하나 오를 때마다 1스테이지 가격과 수치에 더해지는 비율. */
    public static final double PRICE_PER_STAGE = 0.7, STAT_PER_STAGE = 0.2;

    /** heal은 최대 체력의 %. */
    public record Food(String id, String name, boolean special, Material icon, int price, int heal, Map<Stat, Double> stats) {}

    /** 이번 식당에 나온 음식. 수치와 가격이 정해져 있다. */
    record Dish(Food food, int price, Map<Stat, Double> stats) {}

    public static final List<Food> ALL = List.of(
            food("bread", "빵", Material.BREAD, 105, 12, Stat.POWER, 4, Stat.DEFENSE, 7),
            food("fried_egg", "계란 프라이", Material.EGG, 105, 12, Stat.POWER, 4, Stat.MAX_HP, 90),
            food("tomato_soup", "토마토 수프", Material.BEETROOT_SOUP, 115, 15, Stat.POWER, 4, Stat.CRIT_CHANCE, 4),
            food("onion_soup", "양파 수프", Material.SUSPICIOUS_STEW, 115, 15, Stat.POWER, 4, Stat.MAX_HP_PCT, 12),
            food("pea_soup", "완두콩 수프", Material.RABBIT_STEW, 115, 15, Stat.POWER, 4, Stat.DODGE, 3, Stat.MAX_HP, 50),
            food("roasted_mushroom", "구운 버섯", Material.BROWN_MUSHROOM, 125, 10, Stat.POWER, 3, Stat.CRIT_CHANCE, 3, Stat.CRIT_DAMAGE, 8),
            food("salsa_soup", "채소 살사 수프", Material.MUSHROOM_STEW, 110, 20, Stat.MAX_HP, 60, Stat.DEFENSE, 5, Stat.HP_REGEN, 1),
            food("vegetables", "야채 한 접시", Material.CARROT, 65, 8, Stat.POWER, 2, Stat.MAX_HP, 50),
            food("deluxe_burger", "디럭스 버거", Material.COOKED_PORKCHOP, 180, 30, Stat.POWER, 5, Stat.MAX_HP, 100, Stat.DEFENSE, 7),
            food("raspberry_cookie", "라즈베리 쿠키", Material.COOKIE, 100, 5, Stat.ATTACK_SPEED, 5, Stat.CRIT_CHANCE, 2),
            food("seasoned_chicken", "양념 치킨", Material.COOKED_CHICKEN, 160, 25, Stat.POWER, 5, Stat.CRIT_CHANCE, 4, Stat.STATUS_POWER, 12),
            food("smoked_salmon", "훈제 연어", Material.COOKED_SALMON, 130, 20, Stat.MAX_HP, 75, Stat.DEFENSE, 5, Stat.HEAL_POWER, 5),
            food("baked_potato", "통감자 구이", Material.BAKED_POTATO, 110, 15, Stat.DEFENSE, 10, Stat.TENACITY, 5),
            food("pumpkin_pie", "호박 파이", Material.PUMPKIN_PIE, 125, 15, Stat.MAX_HP, 100, Stat.SKILL_POWER, 6),
            food("lamb_chop", "양갈비", Material.COOKED_MUTTON, 155, 25, Stat.MAX_HP, 75, Stat.DEFENSE, 5, Stat.LIFESTEAL, 1),
            food("lemonade", "레모네이드", Material.HONEY_BOTTLE, 90, 5, Stat.HASTE, 6, Stat.CRIT_CHANCE, 2),
            food("sparkling_water", "탄산수", Material.GLASS_BOTTLE, 80, 5, Stat.MOVE_SPEED, 4, Stat.MAX_HP, 40),
            special("minotaur_steak", "미노타우르스 스테이크", Material.COOKED_BEEF, 340, 50, Stat.POWER, 8, Stat.MAX_HP_PCT, 20, Stat.DEFENSE, 12),
            special("strawberry_pie", "딸기 파이", Material.SWEET_BERRIES, 310, 20, Stat.POWER, 6, Stat.CRIT_CHANCE, 5, Stat.FIXED_DAMAGE, 1.8),
            special("supreme_pizza", "슈프림 피자", Material.CAKE, 325, 30, Stat.MAX_HP, 100, Stat.CRIT_CHANCE, 5, Stat.CRIT_DAMAGE, 25),
            special("fried_shrimp", "새우 튀김", Material.TROPICAL_FISH, 390, 25, Stat.POWER, 6, Stat.MAX_HP, 100, Stat.DEFENSE, 7,
                    Stat.CRIT_CHANCE, 4, Stat.ATTACK_SPEED, 4));

    private Foods() {}

    private static Food food(String id, String name, Material icon, int price, int heal, Object... stats) {
        return new Food(id, name, false, icon, price, heal, stats(stats));
    }

    private static Food special(String id, String name, Material icon, int price, int heal, Object... stats) {
        return new Food(id, name, true, icon, price, heal, stats(stats));
    }

    private static Map<Stat, Double> stats(Object... pairs) {
        Map<Stat, Double> m = new EnumMap<>(Stat.class);
        for (int i = 0; i < pairs.length; i += 2) m.put((Stat) pairs[i], ((Number) pairs[i + 1]).doubleValue());
        return m;
    }

    /** 이번 식당의 음식들. 특별 음식은 있으면 맨 뒤에 온다. */
    static List<Dish> menu(int stage) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        int special = r.nextInt(100) < SPECIAL_CHANCE ? 1 : 0;
        List<Dish> out = new ArrayList<>();
        for (Food f : pick(false, COUNT - special)) out.add(cook(f, stage));
        for (Food f : pick(true, special)) out.add(cook(f, stage));
        return out;
    }

    private static List<Food> pick(boolean special, int n) {
        List<Food> l = new ArrayList<>(ALL.stream().filter(f -> f.special == special).toList());
        Collections.shuffle(l, ThreadLocalRandom.current());
        return l.subList(0, n);
    }

    /** 스테이지에 맞춰 가격과 수치를 올리고 조금씩 흩는다. */
    private static Dish cook(Food f, int stage) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        int up = Math.max(0, stage - 1);
        Map<Stat, Double> stats = new EnumMap<>(Stat.class);
        f.stats.forEach((s, v) -> {
            double x = v * (1 + STAT_PER_STAGE * up) * r.nextDouble(0.85, 1.15);
            stats.put(s, x >= 10 ? Math.rint(x) : Math.max(0.1, Math.rint(x * 10) / 10));
        });
        double price = f.price * (1 + PRICE_PER_STAGE * up) * r.nextDouble(0.9, 1.1);
        return new Dish(f, (int) Math.round(price / 5) * 5, stats);
    }
}
