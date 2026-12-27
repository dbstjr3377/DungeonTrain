package io.github.dbstjr3377.dungeontrain.ui;

import io.github.dbstjr3377.dungeontrain.core.AugmentDef;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.ItemDef;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import io.github.dbstjr3377.dungeontrain.core.Rarity;
import io.github.dbstjr3377.dungeontrain.core.Registry;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.Tag;
import io.github.dbstjr3377.dungeontrain.engine.ItemRenderer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.inventory.ItemStack;

/** 아이템과 증강을 고르게 한다. */
public final class Rewards {
    /** 추천 후보 3개 중 하나가 무기일 확률. 빈 무기 칸이 있으면 더 높다. 무기는 많아야 하나. */
    private static final double WEAPON_IN_OFFER = 0.5;
    private static final double WEAPON_IN_OFFER_EMPTY_SLOT = 0.9;
    /** 완전 랜덤으로 뽑을 때 하나하나가 무기일 확률. */
    private static final double WEAPON_IN_RANDOM = 0.25;
    /** 고르지 않고 받는 돈. 후보 중 가장 높은 등급(일반~전설) 기준. */
    private static final int[] SKIP_MONEY = {20, 30, 45, 60};
    private static final int AUGMENT_CHOICES = 3;

    private Rewards() {}

    // ---- 아이템 후보 ----

    /** 추천 방식 후보 3개: 태그 점수가 높은 2개 + 완전 랜덤 1개. 가진 아이템은 빼고 겹치지 않게. */
    public static List<ItemDef> recommended(Fighter f, int stage) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        boolean emptyWeapon = Arrays.asList(f.weapons).contains(null);
        int weaponAt = r.nextDouble() < (emptyWeapon ? WEAPON_IN_OFFER_EMPTY_SLOT : WEAPON_IN_OFFER) ? r.nextInt(3) : -1;
        Rarity top = Rarity.roll(stage, f.stat(Stat.LUCK));
        Scorer scorer = new Scorer(f);
        List<ItemDef> out = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Rarity rarity = i < 2 ? top : Rarity.roll(stage, f.stat(Stat.LUCK));
            List<ItemDef> pool = pool(f, rarity, i == weaponAt, out);
            if (!pool.isEmpty()) out.add(i < 2 ? scorer.best(pool) : pool.get(r.nextInt(pool.size())));
        }
        return out;
    }

    /** 등급 확률대로 뽑은 후보 n개. */
    public static List<ItemDef> random(Fighter f, int stage, int n) { return random(f, stage, n, 0); }

    /** boost만큼 등급을 올려서 뽑는다. */
    static List<ItemDef> random(Fighter f, int stage, int n, int boost) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        List<ItemDef> out = new ArrayList<>();
        int weaponsLeft = (n + 2) / 3;
        for (int i = 0; i < n; i++) {
            Rarity rarity = shift(Rarity.roll(stage, f.stat(Stat.LUCK)), boost);
            boolean weapon = weaponsLeft > 0 && r.nextDouble() < WEAPON_IN_RANDOM;
            List<ItemDef> pool = pool(f, rarity, weapon, out);
            if (pool.isEmpty()) break;
            ItemDef d = pool.get(r.nextInt(pool.size()));
            if (d.isWeapon()) weaponsLeft--;
            out.add(d);
        }
        return out;
    }

    static Rarity shift(Rarity r, int by) {
        return Rarity.values()[Math.clamp(r.ordinal() + by, 0, Rarity.values().length - 1)];
    }

    /** 원하는 등급과 종류의 아이템. 없으면 가까운 등급, 그래도 없으면 다른 종류까지 넓힌다. */
    private static List<ItemDef> pool(Fighter f, Rarity rarity, boolean weapon, Collection<ItemDef> exclude) {
        List<Rarity> order = new ArrayList<>(List.of(Rarity.values()));
        order.sort(Comparator.comparingInt((Rarity x) -> Math.abs(x.ordinal() - rarity.ordinal()))); // 같은 거리면 낮은 등급 먼저
        for (boolean w : new boolean[] {weapon, !weapon})
            for (Rarity x : order) {
                List<ItemDef> l = Registry.items().stream()
                        .filter(d -> d.rarity == x && d.isWeapon() == w && !exclude.contains(d) && !f.owns(d)).toList();
                if (!l.isEmpty()) return l;
            }
        return List.of();
    }

    /** 가진 아이템을 바꿀 때: 같은 종류이고 정확히 그 등급인 다른 아이템. 없으면 null. */
    static ItemDef replacement(Fighter f, ItemDef old, Rarity rarity) {
        List<ItemDef> l = Registry.items().stream()
                .filter(d -> d.rarity == rarity && d.getClass() == old.getClass() && !f.owns(d)).toList();
        return l.isEmpty() ? null : l.get(ThreadLocalRandom.current().nextInt(l.size()));
    }

    /** 장착한 아이템과 증강의 태그로 점수를 매긴다. */
    static final class Scorer {
        private final Map<Tag, Integer> owned = new EnumMap<>(Tag.class);
        private final boolean hasKatana;

        Scorer(Fighter f) {
            for (Tag t : Tag.values()) owned.put(t, f.countTag(t));
            hasKatana = Arrays.stream(f.weapons).anyMatch(w -> w != null && w.def.tags.contains(Tag.KATANA));
        }

        int count(Tag t) { return owned.get(t); }

        int score(ItemDef d) {
            int s = 0;
            for (Tag t : d.tags) {
                // 카타나를 이미 들고 있으면 카타나 무기는 더 추천하지 않고 장신구만 추천한다
                if (t == Tag.KATANA && d.isWeapon() && hasKatana) continue;
                s += count(t);
            }
            return s;
        }

        ItemDef best(List<ItemDef> pool) {
            Map<ItemDef, Double> scores = new HashMap<>();
            for (ItemDef d : pool) scores.put(d, score(d) + ThreadLocalRandom.current().nextDouble());
            return Collections.max(pool, Comparator.comparingDouble(scores::get));
        }

        /** "내 태그: 화상 3개" 같은 안내. 맞는 태그가 없으면 null. */
        Component hint(Collection<Tag> tags) {
            List<String> l = tags.stream().filter(t -> count(t) > 0).map(t -> "#" + t.label + " " + count(t) + "개").toList();
            return l.isEmpty() ? null : Icons.text("장착 중인 " + String.join(", ", l), NamedTextColor.AQUA);
        }

        ItemStack icon(ItemDef d) {
            Component hint = hint(d.tags);
            return hint == null ? ItemRenderer.icon(d) : Icons.with(ItemRenderer.icon(d), hint);
        }
    }

    // ---- 지급 ----

    /** 직접 고른 아이템을 준다. 빈 칸이 있으면 바로 착용하고, 없으면 바닥에 떨어뜨리지 않고 변경창을 띄운다. */
    static void giveChosen(Fighter f, ItemDef def) {
        ItemInstance item = new ItemInstance(def);
        Fighter.Got got = f.storage == Fighter.Storage.DROP ? f.take(item) : f.obtain(item);
        told(f, def, got);
        if (got == Fighter.Got.NO_ROOM) Drops.offer(f, item);
    }

    /** 랜덤으로 나온 아이템을 준다. */
    static void give(Fighter f, ItemDef def) { told(f, def, f.obtain(new ItemInstance(def))); }

    private static void told(Fighter f, ItemDef def, Fighter.Got got) {
        String where = switch (got) {
            case EQUIPPED -> " 착용했다";
            case STORED -> " 예비칸에 넣었다";
            case DROPPED -> " 바닥에 떨어졌다";
            case NO_ROOM -> "";
        };
        Icons.msg(f, Component.text("획득: ", NamedTextColor.GRAY).append(Icons.name(def)).append(Component.text(where, NamedTextColor.GRAY)));
        Icons.sound(f, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.2f);
    }

    /** 돈을 준다. 돈 획득 스탯이 적용된다. */
    static void giveMoney(Fighter f, int base) {
        int before = f.money;
        f.addMoney(base);
        Icons.good(f, "돈 +" + (f.money - before) + "원");
    }

    /** 후보 중 하나를 고르면 지급하고 done을 부른다. */
    public static void offer(Fighter f, String title, List<ItemDef> options, Runnable done) {
        if (options.isEmpty()) {
            done.run();
            return;
        }
        Scorer scorer = new Scorer(f);
        List<Menus.Choice> choices = new ArrayList<>();
        for (ItemDef d : options)
            choices.add(new Menus.Choice(scorer.icon(d), () -> {
                giveChosen(f, d);
                done.run();
            }, d.id));
        int skip = SKIP_MONEY[options.stream().mapToInt(d -> d.rarity.ordinal()).max().orElse(0)];
        Menus.Choice money = new Menus.Choice(
                Icons.of(Material.GOLD_NUGGET, "건너뛰고 돈 받기", "아이템 대신 " + skip + "원을 받는다."), () -> {
            giveMoney(f, skip);
            done.run();
        });
        Menus.choose(f.player(), title, choices, List.of(money), true);
    }

    // ---- 증강 ----

    /** 증강 3개 중 1개. 최대 개수에 찼으면 바로 done. */
    public static void offerAugment(Fighter f, int stage, Runnable done) {
        int max = Menus.plugin().getConfig().getInt("game.max-augments", 4);
        AugmentDef.Tier tier = f.augments.size() >= max ? null : usableTier(f, rollTier(stage));
        if (tier == null) {
            done.run();
            return;
        }
        offerAugment(f, tier, new HashSet<>(), true, done);
    }

    private static void offerAugment(Fighter f, AugmentDef.Tier tier, Set<AugmentDef> seen, boolean canReroll, Runnable done) {
        Scorer scorer = new Scorer(f);
        List<Menus.Choice> choices = new ArrayList<>();
        for (AugmentDef a : augmentOptions(f, tier, seen, scorer)) {
            seen.add(a);
            Component hint = scorer.hint(a.tags);
            ItemStack icon = ItemRenderer.icon(a);
            choices.add(new Menus.Choice(hint == null ? icon : Icons.with(icon, hint), () -> {
                f.addAugment(a);
                Icons.msg(f, Component.text("증강 획득: ", NamedTextColor.GRAY).append(Component.text(a.name, a.tier.color)));
                Icons.sound(f, Sound.ENTITY_PLAYER_LEVELUP, 1.2f);
                done.run();
            }, a.id));
        }
        List<Menus.Choice> footer = canReroll
                ? List.of(new Menus.Choice(Icons.of(Material.ENDER_EYE, "다시 뽑기 (1회)", "같은 등급에서 3개를 새로 뽑는다."),
                        () -> offerAugment(f, tier, seen, false, done)))
                : List.of();
        Menus.choose(f.player(), tier.label + " 증강 선택", choices, footer, true);
    }

    /** 스테이지가 오를수록 골드와 프리즘이 잘 나온다. */
    private static AugmentDef.Tier rollTier(int stage) {
        double silver = Math.max(5, 80 - stage * 14), gold = 20 + stage * 6, prism = Math.max(0, stage * 5 - 2);
        double r = ThreadLocalRandom.current().nextDouble(silver + gold + prism);
        return r < silver ? AugmentDef.Tier.SILVER : r < silver + gold ? AugmentDef.Tier.GOLD : AugmentDef.Tier.PRISM;
    }

    private static List<AugmentDef> available(Fighter f, AugmentDef.Tier tier) {
        return new ArrayList<>(Registry.augments().stream().filter(a -> a.tier == tier && !f.augments.contains(a)).toList());
    }

    /** 남은 증강이 3개보다 적은 등급이면 가장 많이 남은 등급으로 바꾼다. 하나도 없으면 null. */
    private static AugmentDef.Tier usableTier(Fighter f, AugmentDef.Tier want) {
        if (available(f, want).size() >= AUGMENT_CHOICES) return want;
        AugmentDef.Tier best = want;
        for (AugmentDef.Tier t : AugmentDef.Tier.values())
            if (available(f, t).size() > available(f, best).size()) best = t;
        return available(f, best).isEmpty() ? null : best;
    }

    private static List<AugmentDef> augmentOptions(Fighter f, AugmentDef.Tier tier, Set<AugmentDef> seen, Scorer scorer) {
        List<AugmentDef> pool = available(f, tier);
        Collections.shuffle(pool);
        pool.sort(Comparator.comparing(seen::contains)); // 이미 보여준 것은 뒤로
        List<AugmentDef> out = new ArrayList<>(pool.subList(0, Math.min(AUGMENT_CHOICES, pool.size())));
        if (out.stream().noneMatch(a -> scorer.hint(a.tags) != null))
            pool.stream().filter(a -> scorer.hint(a.tags) != null).findFirst().ifPresent(a -> out.set(0, a));
        return out;
    }
}
