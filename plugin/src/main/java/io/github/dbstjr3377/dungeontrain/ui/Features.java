package io.github.dbstjr3377.dungeontrain.ui;

import io.github.dbstjr3377.dungeontrain.arena.RoomArea;
import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.Fx;
import io.github.dbstjr3377.dungeontrain.core.ItemDef;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import io.github.dbstjr3377.dungeontrain.core.Rarity;
import io.github.dbstjr3377.dungeontrain.core.Registry;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.engine.ItemRenderer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 몬스터가 없는 방의 파밍 요소. 방 가운데에 물체를 세우고 우클릭하면 메뉴가 열린다. */
public final class Features {
    public enum Kind {
        DINER("식당"), REST("휴식"), SHOP("상점"), MYSTERY("물음표방"), CHEST("상자"), STATUE("석상"),
        CURSED_CHEST("저주상자"), DEVIL("악마방"), ANGEL("천사방"), SLOT("슬롯방"), SACRIFICE("희생방");

        public final String label;

        Kind(String label) { this.label = label; }
    }

    /** 방에 세운 요소. 몬스터를 부르는 선택지는 spawnFight에 맡긴다. */
    public interface Host {
        int stage();

        List<Fighter> fighters();

        /** 상자에서 나오는 돈과 아이템 개수. 열 때마다 부른다. */
        int chestMoney();

        int chestItems();

        /** 문을 닫고 이 방에서 몬스터 count마리와 싸우게 한다. 이기면 onWin. */
        void fight(int count, Runnable onWin);
    }

    // ---- 수치 (기획에서 정해지지 않아 임시로 정한 값) ----

    /** 7번방에 나올 가중치. 식당은 4번방에 고정이라 뺀다. */
    private static final Map<Kind, Integer> WEIGHTS = Map.of(
            Kind.SHOP, 16, Kind.MYSTERY, 16, Kind.CHEST, 14, Kind.STATUE, 12, Kind.CURSED_CHEST, 10,
            Kind.SLOT, 10, Kind.DEVIL, 8, Kind.SACRIFICE, 7, Kind.REST, 6, Kind.ANGEL, 4);

    private record StatOffer(Stat stat, double amount, int price, Material icon) {}

    private static final double REST_HEAL = 0.5;

    private static final int SHOP_ITEMS = 3;
    /** 상점과 식당의 리롤. 돌릴 때마다 비싸지고, MAX번 돌리면 사라진다. */
    private static final int REROLL_PRICE = 20, REROLL_STEP = 10, REROLL_MAX = 5;

    private static final int STATUE_TICKS = 80;
    private static final double STATUE_RADIUS = 3;
    private static final List<StatOffer> STATUE_POOL = List.of(
            new StatOffer(Stat.POWER, 10, 0, Material.BLAZE_POWDER),
            new StatOffer(Stat.MAX_HP, 70, 0, Material.APPLE),
            new StatOffer(Stat.DEFENSE, 5, 0, Material.IRON_INGOT),
            new StatOffer(Stat.CRIT_CHANCE, 7, 0, Material.FLINT),
            new StatOffer(Stat.CRIT_DAMAGE, 16, 0, Material.REDSTONE),
            new StatOffer(Stat.ATTACK_SPEED, 10, 0, Material.SUGAR),
            new StatOffer(Stat.HASTE, 12, 0, Material.CLOCK),
            new StatOffer(Stat.LIFESTEAL, 1.5, 0, Material.GHAST_TEAR),
            new StatOffer(Stat.MOVE_SPEED, 7, 0, Material.FEATHER),
            new StatOffer(Stat.DODGE, 5, 0, Material.RABBIT_FOOT),
            new StatOffer(Stat.SKILL_POWER, 16, 0, Material.ENDER_PEARL),
            new StatOffer(Stat.STATUS_POWER, 16, 0, Material.FERMENTED_SPIDER_EYE));

    /** 최대 체력을 내는 거래는 이 아래로 내려가면 할 수 없다. */
    private static final double MIN_MAX_HP = 100;
    private static final int CURSE_MAX_HP = 40;
    private static final int CURSE_VULNERABLE = 25;
    private static final int CURSE_KILLS = 12;
    private static final int FIGHT_COUNT = 6;

    private static final int DEVIL_MAX_HP = 80;

    private static final int SLOT_SWAP_PRICE = 60;
    private static final int SLOT_SPIN_PRICE = 50;
    private static final int SLOT_MAX_HP = 40;
    private static final double SLOT_HEAL = 0.4;
    /** 최대 체력, 회복, 아이템 확률(%). 나머지는 꽝. */
    private static final int[] SLOT_ODDS = {25, 25, 20};

    private static final double SACRIFICE_HP = 0.4;
    private static final int SACRIFICE_MONEY = 60;

    private static final int TRADE_MAX_HP = 30;
    private static final int TRADE_MONEY = 150;
    /** 물음표방 아이템 변화에서 한 등급 오를 확률(%). */
    private static final double MUTATE_UPGRADE = 30;

    private static final int TICK = 5;

    // ---- 상태 ----

    private enum Curse { MAX_HP, VULNERABLE, FIGHT }

    private enum Encounter { FIGHT, SHOP, TRADE, MUTATE, UPGRADE }

    /** 한 사람이 이 요소에서 한 일. */
    private static final class Visit {
        boolean used;
        List<ItemDef> stock;
        int refreshes;
        List<Foods.Dish> dishes;
        int meals;
        int standTicks;
        List<StatOffer> gifts;
        Curse curse;
        Encounter encounter;
    }

    private static final class Station {
        final Kind kind;
        final Host host;
        final Location at;
        final List<Entity> entities = new ArrayList<>();
        final Map<UUID, Visit> visits = new HashMap<>();
        boolean cleared;
        boolean fighting;

        Station(Kind kind, Location at, Host host) {
            this.kind = kind;
            this.at = at;
            this.host = host;
        }

        Visit visit(Fighter f) { return visits.computeIfAbsent(f.uuid, k -> new Visit()); }
    }

    /** 방 가운데 블록 좌표로 구분한다. */
    private static final Map<String, Station> STATIONS = new HashMap<>();
    /** 저주(취약)가 풀릴 때까지 남은 처치 수. */
    private static final Map<Fighter, Integer> CURSED = new WeakHashMap<>();
    private static final Map<UUID, Long> LAST_USE = new HashMap<>();

    private Features() {}

    static void init(JavaPlugin plugin) {
        Bukkit.getPluginManager().registerEvents(new Events(), plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, Features::tick, TICK, TICK);
        Combat.addListener(new Combat.Listener() {
            @Override public void onDeath(Combatant victim, DamageInfo last) {
                if (victim.side() == Combatant.MOB_SIDE && last.source instanceof Fighter f) curseKill(f);
            }
        });
    }

    /** 7번방에 나올 요소를 고른다. */
    public static Kind randomKind(int stage) {
        int r = ThreadLocalRandom.current().nextInt(WEIGHTS.values().stream().mapToInt(i -> i).sum());
        for (Kind k : Kind.values()) if ((r -= WEIGHTS.getOrDefault(k, 0)) < 0) return k;
        return Kind.SHOP;
    }

    public static void place(Kind kind, RoomArea area, Host host) {
        if (area == null || area.center().getWorld() == null) return;
        clear(area);
        Location at = area.center().clone();
        at.setYaw(0);
        at.setPitch(0);
        Station s = new Station(kind, at, host);
        STATIONS.put(key(area), s);
        refreshModel(s);
    }

    /** 이 방에 세운 것을 치운다. */
    public static void clear(RoomArea area) {
        if (area == null) return;
        Station s = STATIONS.remove(key(area));
        if (s == null) return;
        s.cleared = true;
        s.entities.forEach(Entity::remove);
        s.entities.clear();
    }

    private static String key(RoomArea a) {
        Location c = a.center();
        return c.getWorld().getName() + ":" + c.getBlockX() + "," + c.getBlockY() + "," + c.getBlockZ();
    }

    private static void tick() {
        boolean slow = Combat.now() % 20 < TICK;
        for (Station s : List.copyOf(STATIONS.values())) {
            if (slow) refreshModel(s);
            if (s.kind == Kind.STATUE) tickStatue(s);
        }
    }

    // ---- 모형 ----

    private record Part(Material block, double w, double h, double y, double dx) {}

    private static List<Part> model(Kind k) {
        return switch (k) {
            case DINER -> List.of(new Part(Material.SMOKER, 1.2, 1.2, 0, 0), new Part(Material.HAY_BLOCK, 0.6, 0.4, 1.2, 0));
            case REST -> List.of(new Part(Material.CAMPFIRE, 1.4, 1.4, 0, -0.5), new Part(Material.ANVIL, 0.9, 0.9, 0, 0.9));
            case SHOP -> List.of(new Part(Material.BARREL, 1.3, 1.1, 0, 0), new Part(Material.EMERALD_BLOCK, 0.5, 0.5, 1.1, 0));
            case MYSTERY -> List.of(new Part(Material.AMETHYST_BLOCK, 1.2, 1.2, 0, 0), new Part(Material.SEA_LANTERN, 0.5, 0.5, 1.4, 0));
            case CHEST -> List.of(new Part(Material.OAK_PLANKS, 1.3, 0.9, 0, 0), new Part(Material.GOLD_BLOCK, 0.4, 0.3, 0.9, 0));
            case STATUE -> List.of(new Part(Material.SMOOTH_STONE, 1.5, 0.5, 0, 0), new Part(Material.STONE_BRICKS, 0.7, 1.2, 0.5, 0),
                    new Part(Material.CHISELED_STONE_BRICKS, 0.9, 0.7, 1.7, 0));
            case CURSED_CHEST -> List.of(new Part(Material.CRYING_OBSIDIAN, 1.3, 0.9, 0, 0), new Part(Material.REDSTONE_BLOCK, 0.4, 0.3, 0.9, 0));
            case DEVIL -> List.of(new Part(Material.NETHER_BRICKS, 1.4, 0.6, 0, 0), new Part(Material.MAGMA_BLOCK, 0.9, 0.9, 0.6, 0));
            case ANGEL -> List.of(new Part(Material.QUARTZ_BLOCK, 1.4, 0.6, 0, 0), new Part(Material.SEA_LANTERN, 0.9, 0.9, 0.6, 0));
            case SLOT -> List.of(new Part(Material.IRON_BLOCK, 1.1, 1.7, 0, 0), new Part(Material.GOLD_BLOCK, 0.3, 0.6, 0.8, 0.7));
            case SACRIFICE -> List.of(new Part(Material.POLISHED_BLACKSTONE, 1.6, 0.7, 0, 0), new Part(Material.REDSTONE_BLOCK, 0.7, 0.15, 0.7, 0));
        };
    }

    private static String hint(Kind k) {
        return switch (k) {
            case DINER -> "음식 구매";
            case REST -> "체력 회복 또는 아이템 강화";
            case SHOP -> "아이템 구매";
            case MYSTERY -> "무슨 일이 생길지 모른다";
            case CHEST -> "랜덤 아이템과 돈";
            case STATUE -> "4초 동안 옆에 서서 점령";
            case CURSED_CHEST -> "대가를 치르고 좋은 아이템";
            case DEVIL -> "최대 체력을 내고 원하는 아이템";
            case ANGEL -> "대가 없는 좋은 아이템";
            case SLOT -> "아이템 바꾸기, 돈 넣고 뽑기";
            case SACRIFICE -> "체력을 바치고 보상";
        };
    }

    private static TextColor color(Kind k) {
        return switch (k) {
            case CURSED_CHEST, DEVIL, SACRIFICE -> NamedTextColor.RED;
            case ANGEL -> NamedTextColor.WHITE;
            case MYSTERY, SLOT -> NamedTextColor.LIGHT_PURPLE;
            case DINER, REST -> NamedTextColor.GREEN;
            default -> NamedTextColor.GOLD;
        };
    }

    /** 모형이 없으면 세운다. 저장하지 않는 엔티티라 청크가 내려가면 사라지므로 다시 올라왔을 때 세운다. */
    private static void refreshModel(Station s) {
        World w = s.at.getWorld();
        if (!w.isChunkLoaded(s.at.getBlockX() >> 4, s.at.getBlockZ() >> 4)) return;
        if (!s.entities.isEmpty() && s.entities.stream().allMatch(Entity::isValid)) return;
        s.entities.forEach(Entity::remove);
        s.entities.clear();
        double top = 0;
        for (Part p : model(s.kind)) {
            top = Math.max(top, p.y + p.h);
            s.entities.add(w.spawn(s.at, BlockDisplay.class, d -> {
                d.setPersistent(false);
                d.setBlock(p.block.createBlockData());
                d.setBrightness(new Display.Brightness(15, 15));
                d.setTransformation(new Transformation(
                        new Vector3f((float) (p.dx - p.w / 2), (float) p.y, (float) (-p.w / 2)), new Quaternionf(),
                        new Vector3f((float) p.w, (float) p.h, (float) p.w), new Quaternionf()));
            }));
        }
        s.entities.add(w.spawn(s.at.clone().add(0, top + 0.4, 0), TextDisplay.class, d -> {
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.CENTER);
            d.setBrightness(new Display.Brightness(15, 15));
            d.text(Component.text(s.kind.label, color(s.kind), TextDecoration.BOLD).append(Component.newline())
                    .append(Component.text(hint(s.kind), NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))
                    .append(Component.newline())
                    .append(Component.text("우클릭", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, false)));
        }));
        s.entities.add(w.spawn(s.at, Interaction.class, i -> {
            i.setPersistent(false);
            i.setInteractionWidth(2);
            i.setInteractionHeight(2.4f);
            i.setResponsive(true);
        }));
    }

    // ---- 사용 ----

    private static final class Events implements Listener {
        @EventHandler
        public void onUse(PlayerInteractEntityEvent e) {
            if (e.getHand() != EquipmentSlot.HAND || !(e.getRightClicked() instanceof Interaction i)) return;
            for (Station s : STATIONS.values()) {
                if (!s.entities.contains(i)) continue;
                e.setCancelled(true);
                // 한 번 눌러도 이벤트가 두 번 올 수 있다
                long now = Combat.now();
                Long last = LAST_USE.put(e.getPlayer().getUniqueId(), now);
                if (last == null || now - last > 4) use(e.getPlayer(), s);
                return;
            }
        }
    }

    private static void use(Player p, Station s) {
        Fighter f = Combat.fighter(p);
        if (f == null || f.dead || !s.host.fighters().contains(f)) return;
        if (s.fighting) {
            Icons.deny(f, "싸움이 끝난 뒤에 쓸 수 있다.");
            return;
        }
        Visit v = s.visit(f);
        if (v.used) {
            Icons.deny(f, "이미 이용했다.");
            return;
        }
        switch (s.kind) {
            case DINER -> diner(s, f);
            case REST -> rest(s, f);
            case SHOP -> shop(s, f);
            case MYSTERY -> mystery(s, f);
            case CHEST -> chest(s, f);
            case STATUE -> statue(s, f);
            case CURSED_CHEST -> cursed(s, f);
            case DEVIL -> devil(s, f);
            case ANGEL -> angel(s, f);
            case SLOT -> slot(s, f);
            case SACRIFICE -> sacrifice(s, f);
        }
    }

    /** 고르는 동안 방이 치워졌거나 싸움이 시작됐거나 이미 쓴 경우를 거르는 선택지. */
    private static Menus.Choice act(Station s, Fighter f, ItemStack icon, Runnable r) {
        return new Menus.Choice(icon, () -> {
            if (s.cleared || s.fighting || f.dead || s.visit(f).used) Icons.deny(f, "지금은 할 수 없다.");
            else r.run();
        });
    }

    private static Menus.Choice leave(String name) {
        return new Menus.Choice(Icons.of(Material.BARRIER, name), () -> {});
    }

    private static String withMoney(Station s, Fighter f) { return s.kind.label + " - 내 돈 " + f.money + "원"; }

    private static boolean pay(Fighter f, int price) {
        if (f.spend(price)) return true;
        Icons.deny(f, "돈이 부족하다. (" + price + "원 필요, 지금 " + f.money + "원)");
        return false;
    }

    private static boolean payMaxHp(Fighter f, int amount) {
        if (f.maxHp() - amount < MIN_MAX_HP) {
            Icons.deny(f, "최대 체력이 너무 낮다.");
            return false;
        }
        f.addPermanent(Stat.MAX_HP, -amount);
        Icons.msg(f, Component.text("최대 체력 -" + amount, NamedTextColor.RED));
        return true;
    }

    private static int percent(double ratio) { return (int) Math.round(ratio * 100); }

    /** 회복했으면 true. */
    private static boolean heal(Fighter f, double ratio) {
        double healed = f.heal(f.maxHp() * ratio);
        if (healed < 1) {
            Icons.deny(f, "체력이 이미 가득하다.");
            return false;
        }
        Icons.good(f, "체력 +" + Math.round(healed));
        return true;
    }

    private static void fight(Station s, Runnable onWin) {
        s.fighting = true;
        s.host.fight(FIGHT_COUNT, () -> {
            s.fighting = false;
            onWin.run();
        });
    }

    private static void upgrade(Fighter f, ItemInstance item) {
        item.level++;
        f.refresh();
        Icons.msg(f, Component.text("강화: ", NamedTextColor.GRAY).append(Icons.name(item.def))
                .append(Component.text(" +" + item.level, NamedTextColor.GREEN)));
        Icons.sound(f, Sound.BLOCK_ANVIL_USE, 1.2f);
    }

    private static List<ItemInstance> upgradable(Fighter f) {
        return f.allItems().stream().filter(i -> i.level < ItemInstance.MAX_LEVEL).toList();
    }

    /** 가진 아이템을 있던 칸에서 다른 아이템으로 바꾼다. 강화 단계는 이어진다. */
    private static void replace(Fighter f, ItemInstance old, ItemDef now) {
        ItemInstance item = new ItemInstance(now);
        item.level = old.level;
        ItemInstance[] slots = f.slotsFor(old.def);
        int slot = Arrays.asList(slots).indexOf(old);
        if (slot >= 0) slots[slot] = item;
        else if (!f.bag.remove(old)) return;
        else f.bag.add(item);
        f.refresh();
        Icons.msg(f, Component.text("변화: ", NamedTextColor.GRAY).append(Icons.name(old.def))
                .append(Component.text(" → ")).append(Icons.name(now)));
        Icons.sound(f, Sound.BLOCK_NOTE_BLOCK_CHIME, 1.2f);
    }

    /** 가진 아이템 하나를 고르는 메뉴. 고르지 않고 닫아도 된다. */
    private static void pickItem(Station s, Fighter f, String title, List<ItemInstance> items, String action, Consumer<ItemInstance> onPick) {
        if (items.isEmpty()) {
            Icons.deny(f, "고를 수 있는 아이템이 없다.");
            return;
        }
        List<Menus.Choice> choices = new ArrayList<>();
        for (ItemInstance i : items)
            choices.add(act(s, f, Icons.with(ItemRenderer.icon(i), action), () -> {
                if (f.allItems().contains(i)) onPick.accept(i);
            }));
        Menus.choose(f.player(), title, choices, List.of(leave("그만두기")), false);
    }

    // ---- 식당, 휴식, 상점 ----

    /** 음식은 한 번씩만 살 수 있고, 두 개를 먹으면 배가 불러 더 먹지 못한다. */
    private static void diner(Station s, Fighter f) {
        Visit v = s.visit(f);
        if (v.dishes == null) v.dishes = Foods.menu(s.host.stage());
        List<Menus.Choice> choices = new ArrayList<>();
        for (Foods.Dish d : v.dishes) choices.add(act(s, f, dish(f, d, v.meals >= Foods.MAX_MEALS), () -> {
            if (v.meals >= Foods.MAX_MEALS) Icons.deny(f, "배가 불러서 먹을 수 없다.");
            else if (pay(f, d.price())) {
                v.dishes.remove(d);
                v.meals++;
                eat(f, d);
            }
            diner(s, f);
        }));
        Menus.choose(f.player(), "식당 - " + f.money + "원, 먹은 음식 " + v.meals + "/" + Foods.MAX_MEALS, choices,
                withReroll(s, f, v, () -> v.dishes = Foods.menu(s.host.stage()), () -> diner(s, f)), false);
    }

    /** 리롤이 남아 있으면 리롤과 나가기, 다 썼으면 나가기만. */
    private static List<Menus.Choice> withReroll(Station s, Fighter f, Visit v, Runnable restock, Runnable reopen) {
        if (v.refreshes >= REROLL_MAX) return List.of(leave("나가기"));
        int price = REROLL_PRICE + REROLL_STEP * v.refreshes;
        ItemStack icon = Icons.of(Material.ENDER_EYE, "새로고침", price + "원", "전부 새로 진열한다. 돌릴 때마다 비싸진다.", "남은 횟수 " + (REROLL_MAX - v.refreshes));
        return List.of(act(s, f, icon, () -> {
            if (v.refreshes < REROLL_MAX && pay(f, price)) {
                v.refreshes++;
                restock.run();
            }
            reopen.run();
        }), leave("나가기"));
    }

    private static void eat(Fighter f, Foods.Dish d) {
        d.stats().forEach(f::addPermanent);
        f.heal(f.maxHp() * d.food().heal() / 100);
        String got = String.join(", ", d.stats().entrySet().stream().map(e -> e.getKey().format(e.getValue())).toList());
        Icons.good(f, d.food().name() + (got.isEmpty() ? "" : ": " + got));
        Icons.sound(f, Sound.ENTITY_GENERIC_EAT, 1);
    }

    private static ItemStack dish(Fighter f, Foods.Dish d, boolean full) {
        Foods.Food o = d.food();
        List<Component> lore = new ArrayList<>();
        lore.add(Icons.text(o.special() ? "특별 음식" : "음식", NamedTextColor.GRAY));
        d.stats().forEach((s, x) -> lore.add(Icons.text(s.format(x), NamedTextColor.GREEN)));
        if (o.heal() > 0) lore.add(Icons.text("체력 " + o.heal() + "% 회복", NamedTextColor.GREEN));
        lore.add(Component.empty());
        if (full) lore.add(Icons.text("배부름", NamedTextColor.RED));
        lore.add(Icons.text("가격 " + d.price() + "원", f.money >= d.price() ? NamedTextColor.GOLD : NamedTextColor.RED));
        return Icons.of(o.icon(), Icons.text(o.name(), o.special() ? NamedTextColor.RED : NamedTextColor.YELLOW), lore);
    }

    private static void rest(Station s, Fighter f) {
        Visit v = s.visit(f);
        Menus.choose(f.player(), "휴식 - 하나만 고른다", List.of(
                act(s, f, Icons.of(Material.CAMPFIRE, "쉬기", "체력을 " + percent(REST_HEAL) + "% 회복한다."), () -> {
                    if (heal(f, REST_HEAL)) v.used = true;
                }),
                act(s, f, Icons.of(Material.ANVIL, "아이템 강화", "아이템 하나를 +1 강화한다.", "강화 1마다 스탯과 무기 피해 +20%"), () ->
                        pickItem(s, f, "강화할 아이템", upgradable(f), "클릭: +1 강화", i -> {
                            v.used = true;
                            upgrade(f, i);
                        }))), List.of(leave("나가기")), false);
    }

    private static void shop(Station s, Fighter f) {
        Visit v = s.visit(f);
        if (v.stock == null) v.stock = Rewards.random(f, s.host.stage(), SHOP_ITEMS);
        Rewards.Scorer scorer = new Rewards.Scorer(f);
        List<Menus.Choice> choices = new ArrayList<>();
        for (ItemDef d : v.stock) {
            boolean enough = f.money >= d.rarity.price;
            choices.add(act(s, f, Icons.with(scorer.icon(d), Icons.text("가격 " + d.rarity.price + "원",
                    enough ? NamedTextColor.GOLD : NamedTextColor.RED)), () -> {
                if (pay(f, d.rarity.price)) {
                    v.stock.remove(d);
                    Rewards.give(f, d);
                }
                shop(s, f);
            }));
        }
        Menus.choose(f.player(), "상점 - 내 돈 " + f.money + "원", choices,
                withReroll(s, f, v, () -> v.stock = Rewards.random(f, s.host.stage(), SHOP_ITEMS), () -> shop(s, f)), false);
    }

    // ---- 아이템 고르기 ----

    private static void chest(Station s, Fighter f) {
        s.visit(f).used = true;
        Icons.sound(f, Sound.BLOCK_CHEST_OPEN, 1);
        Rewards.giveMoney(f, s.host.chestMoney());
        Rewards.random(f, s.host.stage(), s.host.chestItems()).forEach(d -> Rewards.give(f, d));
    }

    private static void angel(Station s, Fighter f) {
        s.visit(f).used = true;
        Icons.sound(f, Sound.BLOCK_BEACON_ACTIVATE, 1.4f);
        Rewards.offer(f, "천사의 선물 - 하나를 고른다", Rewards.random(f, s.host.stage(), 3, 1), () -> {});
    }

    private static void sacrifice(Station s, Fighter f) {
        Menus.choose(f.player(), "희생방", List.of(
                act(s, f, Icons.of(Material.REDSTONE, "체력을 바친다", "지금 체력의 " + percent(SACRIFICE_HP) + "%를 잃는다.",
                        "추천 아이템 3개 중 1개와 돈 " + SACRIFICE_MONEY + "원을 받는다."), () -> {
                    s.visit(f).used = true;
                    f.setHp(Math.max(1, f.hp() * (1 - SACRIFICE_HP)));
                    Fx.burst(f.center(), org.bukkit.Particle.DAMAGE_INDICATOR, 12, 0.4);
                    Rewards.giveMoney(f, SACRIFICE_MONEY);
                    Rewards.offer(f, "희생의 보상 - 하나를 고른다", Rewards.recommended(f, s.host.stage()), () -> {});
                }), leave("그냥 지나간다")), false);
    }

    private static void devil(Station s, Fighter f) {
        Rewards.Scorer scorer = new Rewards.Scorer(f);
        List<ItemDef> items = Registry.items().stream()
                .filter(d -> d.rarity.compareTo(Rarity.RARE) <= 0 && !f.owns(d))
                .sorted(Comparator.comparing((ItemDef d) -> d.rarity).reversed()
                        .thenComparing(ItemDef::isWeapon).thenComparingInt(d -> -scorer.score(d))).toList();
        if (items.isEmpty()) {
            Icons.deny(f, "고를 수 있는 아이템이 없다.");
            return;
        }
        String cost = "최대 체력 -" + DEVIL_MAX_HP;
        List<Menus.Choice> choices = new ArrayList<>();
        for (ItemDef d : items) {
            ItemStack icon = Icons.with(scorer.icon(d), Icons.text("대가: " + cost, NamedTextColor.RED));
            choices.add(act(s, f, icon, () -> Menus.choose(f.player(), "계약할까? (" + cost + ")", List.of(
                    act(s, f, icon, () -> {
                        if (!payMaxHp(f, DEVIL_MAX_HP)) return;
                        s.visit(f).used = true;
                        Rewards.give(f, d);
                    }),
                    act(s, f, Icons.of(Material.ARROW, "다른 아이템 보기"), () -> devil(s, f))), false)));
        }
        Menus.choose(f.player(), "악마의 계약 - " + cost, choices, List.of(leave("그냥 지나간다")), false);
    }

    // ---- 저주상자 ----

    private static void cursed(Station s, Fighter f) {
        Visit v = s.visit(f);
        if (v.curse == null) v.curse = Curse.values()[ThreadLocalRandom.current().nextInt(Curse.values().length)];
        String cost = switch (v.curse) {
            case MAX_HP -> "최대 체력 -" + CURSE_MAX_HP;
            case VULNERABLE -> "몬스터 " + CURSE_KILLS + "마리를 처치할 때까지 받는 피해 +" + CURSE_VULNERABLE + "%";
            case FIGHT -> "몬스터 " + FIGHT_COUNT + "마리와 싸워 이겨야 열린다";
        };
        Menus.choose(f.player(), "저주상자", List.of(
                act(s, f, Icons.of(Material.CRYING_OBSIDIAN, Icons.text("저주를 받고 연다", NamedTextColor.YELLOW), List.of(
                        Icons.text("대가: " + cost, NamedTextColor.RED),
                        Icons.text("한 등급 높은 아이템 3개 중 1개를 받는다.", NamedTextColor.GRAY))), () -> {
                    if (v.curse == Curse.MAX_HP && !payMaxHp(f, CURSE_MAX_HP)) return;
                    v.used = true;
                    Icons.sound(f, Sound.ENTITY_WITHER_SPAWN, 1.6f);
                    Runnable open = () -> Rewards.offer(f, "저주상자 - 하나를 고른다",
                            Rewards.random(f, s.host.stage(), 3, 1), () -> {});
                    if (v.curse == Curse.VULNERABLE) curse(f);
                    if (v.curse == Curse.FIGHT) fight(s, open);
                    else open.run();
                }), leave("그냥 지나간다")), false);
    }

    private static void curse(Fighter f) {
        if (!CURSED.containsKey(f)) f.addPermanent(Stat.DAMAGE_REDUCTION, -CURSE_VULNERABLE);
        CURSED.merge(f, CURSE_KILLS, Integer::sum);
        Icons.msg(f, Component.text("저주에 걸렸다. " + CURSED.get(f) + "마리를 처치하면 풀린다.", NamedTextColor.RED));
    }

    private static void curseKill(Fighter f) {
        Integer left = CURSED.get(f);
        if (left == null) return;
        if (left > 1) {
            CURSED.put(f, left - 1);
            if ((left - 1) % 4 == 0) Icons.msg(f, "저주가 풀리기까지 " + (left - 1) + "마리");
            return;
        }
        CURSED.remove(f);
        f.addPermanent(Stat.DAMAGE_REDUCTION, CURSE_VULNERABLE);
        Icons.good(f, "저주가 풀렸다.");
    }

    // ---- 석상 ----

    private static void tickStatue(Station s) {
        for (Fighter f : s.host.fighters()) {
            Player p = f.player();
            Visit v = s.visit(f);
            if (p == null || f.dead || v.used || v.standTicks >= STATUE_TICKS) continue;
            Location l = p.getLocation();
            boolean near = l.getWorld() == s.at.getWorld() && Math.abs(l.getY() - s.at.getY()) < 3
                    && Math.hypot(l.getX() - s.at.getX(), l.getZ() - s.at.getZ()) <= STATUE_RADIUS;
            if (!near) {
                v.standTicks = 0;
                continue;
            }
            v.standTicks += TICK;
            if (v.standTicks >= STATUE_TICKS) {
                Icons.good(f, "석상을 점령했다.");
                statue(s, f);
                continue;
            }
            int filled = v.standTicks * 10 / STATUE_TICKS;
            p.showTitle(Title.title(Component.empty(), Component.text("석상 점령 중 ", NamedTextColor.GOLD)
                            .append(Component.text("■".repeat(filled), NamedTextColor.YELLOW))
                            .append(Component.text("■".repeat(10 - filled), NamedTextColor.DARK_GRAY)),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(400), Duration.ofMillis(100))));
        }
    }

    private static void statue(Station s, Fighter f) {
        Visit v = s.visit(f);
        if (v.standTicks < STATUE_TICKS) {
            Icons.deny(f, "석상 옆에 " + STATUE_TICKS / 20 + "초 동안 서 있어야 한다.");
            return;
        }
        if (v.gifts == null) {
            List<StatOffer> pool = new ArrayList<>(STATUE_POOL);
            Collections.shuffle(pool);
            v.gifts = pool.subList(0, 3);
        }
        List<Menus.Choice> choices = new ArrayList<>();
        for (StatOffer o : v.gifts)
            choices.add(act(s, f, Icons.of(o.icon, o.stat.format(o.amount), "이번 판 동안 유지된다."), () -> {
                v.used = true;
                f.addPermanent(o.stat, o.amount);
                Icons.good(f, "석상의 축복: " + o.stat.format(o.amount));
            }));
        Menus.choose(f.player(), "석상 - 하나를 고른다", choices, false);
    }

    // ---- 슬롯방 ----

    private static void slot(Station s, Fighter f) {
        BiFunction<Integer, String, String> odds = (percent, what) -> percent + "%: " + what;
        int nothing = 100 - Arrays.stream(SLOT_ODDS).sum();
        Menus.choose(f.player(), withMoney(s, f), List.of(
                act(s, f, Icons.of(Material.COMPARATOR, "아이템 바꾸기", SLOT_SWAP_PRICE + "원",
                        "아이템 하나를 같은 등급의", "다른 아이템으로 바꾼다."), () -> slotSwap(s, f)),
                act(s, f, Icons.of(Material.GOLD_INGOT, "돈 넣고 뽑기", SLOT_SPIN_PRICE + "원",
                        odds.apply(SLOT_ODDS[0], "최대 체력 +" + SLOT_MAX_HP),
                        odds.apply(SLOT_ODDS[1], "체력 " + percent(SLOT_HEAL) + "% 회복"),
                        odds.apply(SLOT_ODDS[2], "랜덤 아이템"), odds.apply(nothing, "꽝")), () -> {
                    if (pay(f, SLOT_SPIN_PRICE)) spin(s, f);
                    slot(s, f);
                })), List.of(leave("나가기")), false);
    }

    private static void slotSwap(Station s, Fighter f) {
        List<ItemInstance> items = f.allItems().stream().filter(i -> Rewards.replacement(f, i.def, i.def.rarity) != null).toList();
        pickItem(s, f, "바꿀 아이템 (" + SLOT_SWAP_PRICE + "원)", items, "클릭: " + SLOT_SWAP_PRICE + "원 내고 바꾸기", i -> {
            ItemDef now = Rewards.replacement(f, i.def, i.def.rarity);
            if (now != null && pay(f, SLOT_SWAP_PRICE)) replace(f, i, now);
            slot(s, f);
        });
    }

    private static void spin(Station s, Fighter f) {
        int r = ThreadLocalRandom.current().nextInt(100);
        if ((r -= SLOT_ODDS[0]) < 0) {
            f.addPermanent(Stat.MAX_HP, SLOT_MAX_HP);
            Icons.good(f, "당첨! 최대 체력 +" + SLOT_MAX_HP);
        } else if ((r -= SLOT_ODDS[1]) < 0) {
            Icons.good(f, "당첨! 체력 +" + Math.round(f.heal(f.maxHp() * SLOT_HEAL)));
        } else if (r - SLOT_ODDS[2] < 0) {
            Icons.good(f, "당첨! 아이템");
            Rewards.random(f, s.host.stage(), 1).forEach(d -> Rewards.give(f, d));
        } else {
            Icons.deny(f, "꽝!");
        }
    }

    // ---- 물음표방 ----

    private static void mystery(Station s, Fighter f) {
        Visit v = s.visit(f);
        if (v.encounter == null) {
            List<Encounter> l = new ArrayList<>(List.of(Encounter.values()));
            if (upgradable(f).isEmpty()) l.remove(Encounter.UPGRADE);
            if (f.allItems().isEmpty()) l.remove(Encounter.MUTATE);
            v.encounter = l.get(ThreadLocalRandom.current().nextInt(l.size()));
        }
        switch (v.encounter) {
            case SHOP -> {
                Icons.msg(f, "떠돌이 상인을 만났다.");
                shop(s, f);
            }
            case FIGHT -> encounter(s, f, "매복이다!", Icons.of(Material.IRON_SWORD, "싸운다",
                    "몬스터 " + FIGHT_COUNT + "마리와 싸운다.", "이기면 아이템 3개 중 1개를 받는다."), () -> {
                v.used = true;
                fight(s, () -> Rewards.offer(f, "전리품 - 하나를 고른다", Rewards.random(f, s.host.stage(), 3), () -> {}));
            });
            case TRADE -> encounter(s, f, "수상한 거래", Icons.of(Material.GOLD_INGOT, "거래한다",
                    "최대 체력 -" + TRADE_MAX_HP, "돈 +" + TRADE_MONEY + "원"), () -> {
                if (!payMaxHp(f, TRADE_MAX_HP)) return;
                v.used = true;
                Rewards.giveMoney(f, TRADE_MONEY);
            });
            case MUTATE -> encounter(s, f, "뒤틀린 제단", Icons.of(Material.AMETHYST_SHARD, "아이템을 올린다",
                    "아이템 하나가 무작위로 다른 아이템이 된다.", (int) MUTATE_UPGRADE + "% 확률로 한 등급 오른다."), () ->
                    pickItem(s, f, "변화시킬 아이템", f.allItems(), "클릭: 무작위로 변화", i -> {
                        ItemDef up = Combat.chance(MUTATE_UPGRADE) ? Rewards.replacement(f, i.def, Rewards.shift(i.def.rarity, 1)) : null;
                        ItemDef now = up != null ? up : Rewards.replacement(f, i.def, i.def.rarity);
                        if (now == null) {
                            Icons.deny(f, "이 아이템은 변하지 않는다.");
                            return;
                        }
                        v.used = true;
                        replace(f, i, now);
                    }));
            case UPGRADE -> encounter(s, f, "떠돌이 대장장이", Icons.of(Material.ANVIL, "맡긴다",
                    "아이템 하나를 공짜로 +1 강화한다."), () ->
                    pickItem(s, f, "강화할 아이템", upgradable(f), "클릭: +1 강화", i -> {
                        v.used = true;
                        upgrade(f, i);
                    }));
        }
    }

    private static void encounter(Station s, Fighter f, String title, ItemStack accept, Runnable onAccept) {
        Menus.choose(f.player(), title, List.of(act(s, f, accept, onAccept), leave("그냥 지나간다")), false);
    }
}
