package io.github.dbstjr3377.dungeontrain.ui;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.function.Consumer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/** 상자 화면 메뉴. */
public final class Menus {
    /** 클릭하면 onPick이 불린다. 메뉴는 먼저 닫힌다. id는 판 기록에 남길 이름이고, null이면 아이콘 이름을 쓴다. */
    public record Choice(ItemStack icon, Runnable onPick, String id) {
        public Choice(ItemStack icon, Runnable onPick) { this(icon, onPick, null); }

        Choice id(String id) { return new Choice(icon, onPick, id); }

        String label() {
            if (id != null) return id;
            Key model = icon.getData(DataComponentTypes.ITEM_MODEL);
            return model != null && model.namespace().equals("dungeontrain") ? model.value() : PlainTextComponentSerializer.plainText().serialize(icon.effectiveName());
        }
    }

    /** 고르기 화면과 바닥에 떨어진 아이템을 지켜본다. 판 기록이 쓴다. */
    public interface Watch {
        /** 화면이 떴다. 돌려준 것에 고른 이름을 넣는다. 안 고르고 닫으면 불리지 않는다. */
        Consumer<String> shown(UUID player, String title, List<String> options, List<String> footer);

        void dropped(UUID player, String item);

        void picked(UUID player, String item);
    }

    /** 게임이 없으면 null. */
    public static Watch watch;

    /** 전투 중에 갑자기 뜬 메뉴를 실수로 누르지 않게 하는 시간(틱). */
    private static final int CLICK_GUARD_TICKS = 8;

    /** 우리 메뉴의 공통 부분. 상자 화면의 주인으로도 쓴다. */
    abstract static class Menu implements InventoryHolder {
        final UUID owner;
        final boolean mandatory;
        Inventory inv;
        long openedAt = -1;
        /** 이미 골랐고 1틱 뒤에 처리될 일. */
        Runnable picked;

        Menu(UUID owner, boolean mandatory) {
            this.owner = owner;
            this.mandatory = mandatory;
        }

        abstract void render();

        abstract void click(Player p, int slot, ClickType type);

        /** 접속이 끊겼을 때 대신 고를 것. 없으면 null. */
        Runnable autoPick() { return null; }

        @Override public Inventory getInventory() { return inv; }
    }

    /** 한 플레이어의 메뉴 상태. */
    private static final class Session {
        final UUID id;
        Menu current;
        final ArrayDeque<Menu> queue = new ArrayDeque<>();
        /** onPick 안에서 새로 부른 메뉴. 기다리던 것보다 먼저 보여준다. */
        List<Menu> nested;
        boolean draining;

        Session(UUID id) { this.id = id; }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static JavaPlugin plugin;

    private Menus() {}

    public static void start(JavaPlugin plugin) {
        Menus.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(new Events(), plugin);
        Features.init(plugin);
        Drops.start(plugin);
    }

    static JavaPlugin plugin() { return plugin; }

    static void later(int ticks, Runnable r) {
        if (plugin != null && plugin.isEnabled()) Bukkit.getScheduler().runTaskLater(plugin, r, ticks);
    }

    /** 하나를 고르는 메뉴. mandatory면 고르기 전에 닫아도 다시 열린다. */
    public static void choose(Player p, String title, List<Choice> choices, boolean mandatory) {
        choose(p, title, choices, List.of(), mandatory);
    }

    /** footer는 맨 아래 줄에 따로 놓는다(건너뛰기, 새로고침 등). 접속이 끊기면 choices의 첫 번째를 고른다. */
    static void choose(Player p, String title, List<Choice> choices, List<Choice> footer, boolean mandatory) {
        if (choices.isEmpty() && footer.isEmpty()) return;
        if (p == null) {
            // 이미 나간 플레이어. 뒤 진행이 멈추지 않게 바로 고른다.
            if (mandatory) (choices.isEmpty() ? footer : choices).getFirst().onPick().run();
            return;
        }
        add(p.getUniqueId(), new ChoiceMenu(p.getUniqueId(), title, choices, footer, mandatory));
    }

    /** 열려 있거나 기다리는 메뉴를 고르지 않고 없앤다. */
    public static void cancel(Player p) {
        if (p == null) return;
        Session s = SESSIONS.get(p.getUniqueId());
        if (s == null) return;
        s.current = null;
        s.queue.clear();
        if (s.nested != null) s.nested.clear();
        // 클릭 이벤트 안에서 불릴 수 있어 화면은 다음 틱에 닫는다
        later(1, () -> pump(s));
    }

    /** 장비 관리(장착, 교체, 판매, 증강 보기). */
    public static void openGear(Player p) {
        Fighter f = Combat.fighter(p);
        if (f == null) return;
        Session s = SESSIONS.get(p.getUniqueId());
        if (s != null && s.current != null && s.nested == null) return;
        add(p.getUniqueId(), new GearMenu(f));
    }

    private static void add(UUID id, Menu m) {
        Session s = SESSIONS.computeIfAbsent(id, Session::new);
        if (s.draining) {
            if (m.mandatory && m.autoPick() != null) m.autoPick().run();
            return;
        }
        if (s.nested != null) {
            s.nested.add(m);
            return;
        }
        s.queue.add(m);
        later(1, () -> pump(s));
    }

    /** 떠 있는 메뉴가 없으면 다음 것을 연다. 인벤토리 이벤트 안에서 직접 부르지 않는다. */
    private static void pump(Session s) {
        if (s.current != null || SESSIONS.get(s.id) != s) return;
        Player p = Bukkit.getPlayer(s.id);
        if (p == null) {
            drain(s);
            return;
        }
        s.current = s.queue.poll();
        if (s.current == null) {
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu) p.closeInventory();
            return;
        }
        open(s, p, s.current);
    }

    private static void open(Session s, Player p, Menu m) {
        if (m.openedAt < 0) m.render();
        if (!p.isDead() && p.openInventory(m.inv) != null) {
            if (m.openedAt < 0) m.openedAt = Combat.now();
            return;
        }
        // 지금은 열 수 없다. 꼭 골라야 하는 것만 나중에 다시 연다.
        if (m.mandatory) {
            later(20, () -> reopen(s, m));
        } else if (s.current == m) {
            s.current = null;
            later(1, () -> pump(s));
        }
    }

    private static void reopen(Session s, Menu m) {
        Player p = Bukkit.getPlayer(s.id);
        if (p == null || s.current != m || m.picked != null) return;
        if (p.getOpenInventory().getTopInventory().getHolder(false) != m) open(s, p, m);
    }

    static boolean isCurrent(Menu m) {
        Session s = SESSIONS.get(m.owner);
        return s != null && s.current == m && m.picked == null;
    }

    /** 고른 것을 다음 틱에 처리한다. */
    static void pick(Menu m, Runnable onPick) {
        if (m.picked != null) return;
        m.picked = onPick;
        later(1, () -> finish(m));
    }

    private static void finish(Menu m) {
        Session s = SESSIONS.get(m.owner);
        if (s == null || s.current != m) return; // 취소됐거나 접속이 끊겨 이미 처리됨
        s.current = null;
        List<Menu> outer = s.nested;
        List<Menu> mine = s.nested = new ArrayList<>();
        try {
            m.picked.run();
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.SEVERE, "메뉴 처리 중 오류", ex);
        } finally {
            s.nested = outer;
        }
        for (Menu n : mine.reversed()) s.queue.addFirst(n);
        if (SESSIONS.get(s.id) == s) pump(s);
        else drain(s); // 처리하는 사이에 나갔다
    }

    /** 접속이 끊긴 플레이어의 메뉴를 모두 정리한다. 꼭 골라야 하는 것은 첫 번째를 고른 것으로 한다. */
    private static void drain(Session s) {
        s.draining = true;
        List<Menu> all = new ArrayList<>();
        if (s.current != null) all.add(s.current);
        all.addAll(s.queue);
        s.current = null;
        s.queue.clear();
        for (Menu m : all) {
            Runnable r = m.picked != null ? m.picked : m.mandatory ? m.autoPick() : null;
            if (r == null) continue;
            try {
                r.run();
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.SEVERE, "메뉴 자동 선택 중 오류", ex);
            }
        }
        SESSIONS.remove(s.id, s);
    }

    /** 선택지 메뉴. 가운데 정렬하고, 많으면 여러 페이지로 나눈다. */
    private static final class ChoiceMenu extends Menu {
        private static final int PER_PAGE = 45;

        private final String title;
        private final List<Choice> choices;
        private final List<Choice> footer;
        private final Map<Integer, Choice> slots = new HashMap<>();
        private int page;
        private Consumer<String> watched;

        ChoiceMenu(UUID owner, String title, List<Choice> choices, List<Choice> footer, boolean mandatory) {
            super(owner, mandatory);
            this.title = title;
            this.choices = List.copyOf(choices);
            this.footer = List.copyOf(footer.subList(0, Math.min(7, footer.size())));
        }

        private int pages() { return Math.max(1, (choices.size() + PER_PAGE - 1) / PER_PAGE); }

        @Override void render() {
            if (watched == null) watched = watch == null ? x -> {} : watch.shown(owner, title, choices.stream().map(Choice::label).toList(), footer.stream().map(Choice::label).toList());
            int n = choices.size();
            boolean small = n <= 9;
            int mainRows = small ? 1 : Math.min(5, (n + 8) / 9);
            boolean bottom = !footer.isEmpty() || pages() > 1;
            int rows = small ? (bottom ? 4 : 3) : mainRows + (bottom ? 1 : 0);
            if (inv == null) inv = Bukkit.createInventory(this, rows * 9, Icons.text(title));
            inv.clear();
            slots.clear();
            List<Choice> shown = choices.subList(page * PER_PAGE, Math.min(n, (page + 1) * PER_PAGE));
            for (int i = 0; i < shown.size(); i += 9)
                put(shown.subList(i, Math.min(shown.size(), i + 9)), small ? 1 : i / 9);
            put(footer, rows - 1);
            if (page > 0) inv.setItem(prevSlot(), Icons.of(Material.ARROW, "이전 페이지"));
            if (page < pages() - 1) inv.setItem(nextSlot(), Icons.of(Material.ARROW, "다음 페이지"));
        }

        private int prevSlot() { return inv.getSize() - 9; }

        private int nextSlot() { return inv.getSize() - 1; }

        private void put(List<Choice> row, int rowIndex) {
            int[] cols = centered(row.size());
            for (int i = 0; i < row.size(); i++) {
                int slot = rowIndex * 9 + cols[i];
                inv.setItem(slot, row.get(i).icon());
                slots.put(slot, row.get(i));
            }
        }

        @Override void click(Player p, int slot, ClickType type) {
            if (page > 0 && slot == prevSlot()) { page--; render(); return; }
            if (page < pages() - 1 && slot == nextSlot()) { page++; render(); return; }
            Choice c = slots.get(slot);
            if (c == null || picked != null) return;
            if (mandatory && Combat.now() < openedAt + CLICK_GUARD_TICKS) return;
            p.playSound(p, Sound.UI_BUTTON_CLICK, 0.4f, 1.2f);
            watched.accept(c.label());
            pick(this, c.onPick());
        }

        @Override Runnable autoPick() { return (choices.isEmpty() ? footer : choices).getFirst().onPick(); }
    }

    /** 9칸 줄에서 n개를 가운데로 모은 칸 번호. */
    static int[] centered(int n) {
        int[] c = new int[n];
        for (int i = 0; i < n; i++) {
            if (n <= 5) c[i] = 4 - (n - 1) + i * 2;
            else if (n % 2 == 0) c[i] = 4 - n / 2 + i + (i >= n / 2 ? 1 : 0);
            else c[i] = 4 - n / 2 + i;
        }
        return c;
    }

    private static final class Events implements Listener {
        // 관전 중이면 처음부터 취소된 채로 오므로 ignoreCancelled를 쓰지 않는다
        @EventHandler(priority = EventPriority.HIGHEST)
        public void onClick(InventoryClickEvent e) {
            Inventory top = e.getView().getTopInventory();
            if (!(top.getHolder(false) instanceof Menu m)) return;
            e.setCancelled(true);
            if (e.getRawSlot() < 0 || e.getRawSlot() >= top.getSize()) return;
            Session s = SESSIONS.get(m.owner);
            if (s == null || s.current != m || !(e.getWhoClicked() instanceof Player p)) return;
            m.click(p, e.getRawSlot(), e.getClick());
        }

        @EventHandler(priority = EventPriority.HIGHEST)
        public void onDrag(InventoryDragEvent e) {
            if (e.getView().getTopInventory().getHolder(false) instanceof Menu) e.setCancelled(true);
        }

        @EventHandler
        public void onClose(InventoryCloseEvent e) {
            if (!(e.getInventory().getHolder(false) instanceof Menu m)) return;
            Session s = SESSIONS.get(m.owner);
            if (s == null || s.current != m || m.picked != null) return;
            if (m.mandatory) {
                later(1, () -> reopen(s, m));
            } else {
                s.current = null;
                later(1, () -> pump(s));
            }
        }

        // 게임 쪽이 먼저 cancel로 거둬 갈 수 있게 늦게 처리한다. 남아 있는 것만 자동으로 고른다.
        @EventHandler(priority = EventPriority.HIGHEST)
        public void onQuit(PlayerQuitEvent e) {
            Session s = SESSIONS.get(e.getPlayer().getUniqueId());
            if (s != null) drain(s);
        }
    }
}
