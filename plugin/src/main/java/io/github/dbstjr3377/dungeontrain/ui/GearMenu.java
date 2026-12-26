package io.github.dbstjr3377.dungeontrain.ui;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.Tag;
import io.github.dbstjr3377.dungeontrain.engine.ItemRenderer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

/** 장비 화면. 첫 줄은 무기와 요약, 다음은 장신구, 증강, 나머지는 예비칸. */
final class GearMenu extends Menus.Menu {
    private static final int SIZE = 54;
    private static final int TAG_SLOT = 7;
    private static final int STAT_SLOT = 8;
    /** 값이 기본값이어도 항상 보여주는 스탯. */
    private static final Set<Stat> MAIN_STATS = EnumSet.of(Stat.POWER, Stat.CRIT_CHANCE, Stat.CRIT_DAMAGE,
            Stat.ATTACK_SPEED, Stat.HASTE, Stat.MOVE_SPEED);

    private final Fighter f;
    private final Map<Integer, Consumer<ClickType>> actions = new HashMap<>();
    private int page;

    GearMenu(Fighter f) {
        super(f.uuid, false);
        this.f = f;
    }

    // ---- 그리기 ----

    @Override void render() {
        if (inv == null) inv = Bukkit.createInventory(this, SIZE, Icons.text("장비"));
        inv.clear();
        actions.clear();

        for (int i = 0; i < Math.min(f.weapons.length, TAG_SLOT - 2); i++) equippedIcon(i, f.weapons[i], "빈 무기 칸");
        equippedIcon(TAG_SLOT - 2, f.offhand[0], "빈 보조무기 칸");
        inv.setItem(TAG_SLOT, tagIcon());
        inv.setItem(STAT_SLOT, statIcon());

        int accRows = Math.max(1, (f.accessories.length + 8) / 9);
        for (int i = 0; i < f.accessories.length; i++) equippedIcon(9 + i, f.accessories[i], "빈 장신구 칸");

        int augRow = 9 * (1 + accRows);
        for (int i = 0; i < 7; i++)
            inv.setItem(augRow + i, i < f.augments.size() ? ItemRenderer.icon(f.augments.get(i))
                    : Icons.of(Material.PURPLE_STAINED_GLASS_PANE, "증강 자리"));

        int bagStart = augRow + 9;
        int perPage = SIZE - bagStart;
        int pages = Math.max(1, (f.bag.size() + perPage - 1) / perPage);
        page = Math.min(page, pages - 1);
        if (page > 0) button(augRow + 7, Icons.of(Material.ARROW, "예비칸 이전 페이지"), t -> page--);
        if (page < pages - 1) button(augRow + 8, Icons.of(Material.ARROW, "예비칸 다음 페이지"), t -> page++);
        else if (page == 0) inv.setItem(augRow + 8, dropMode()
                ? Icons.of(Material.BUNDLE, "아래는 예비 무기 (" + f.bag.size() + "/1)", "예비 무기는 효과가 없다.", "좌클릭하면 든 무기와 바꾼다.")
                : Icons.of(Material.BUNDLE, "아래는 예비칸 (" + f.bag.size() + "/" + f.reserveSlots + ")", "예비칸의 아이템은 효과가 없다.", "좌클릭하면 장착한다."));
        for (int i = page * perPage; i < Math.min(f.bag.size(), (page + 1) * perPage); i++) {
            ItemInstance item = f.bag.get(i);
            button(bagStart + i - page * perPage, Icons.with(ItemRenderer.icon(item),
                    Icons.text("좌클릭: 장착", NamedTextColor.YELLOW), sellLine(item)), t -> {
                if (t == ClickType.SHIFT_RIGHT) sell(item);
                else if (t.isLeftClick()) equip(item);
            });
        }
    }

    private void button(int slot, ItemStack icon, Consumer<ClickType> action) {
        inv.setItem(slot, icon);
        actions.put(slot, action);
    }

    private void equippedIcon(int slot, ItemInstance item, String emptyName) {
        if (item == null) {
            inv.setItem(slot, Icons.of(Material.LIGHT_GRAY_STAINED_GLASS_PANE, emptyName, dropMode() ? "바닥의 아이템을 보고 주우면 채워진다." : "예비칸에서 좌클릭하면 채워진다."));
            return;
        }
        button(slot, Icons.with(ItemRenderer.icon(item),
                Icons.text("장착 중 - 클릭: " + (f.canStore(item.def) ? "예비칸으로 빼기" : "바닥에 내려놓기"), NamedTextColor.YELLOW), sellLine(item)), t -> {
            if (t == ClickType.SHIFT_RIGHT) sell(item);
            else if (t.isLeftClick() || t == ClickType.RIGHT) unequip(item);
        });
    }

    private static Component sellLine(ItemInstance item) {
        return Icons.text("Shift+우클릭: 판매 (" + item.sellPrice() + "원)", NamedTextColor.GOLD);
    }

    private ItemStack statIcon() {
        List<Component> lore = new ArrayList<>();
        lore.add(line("돈", f.money + "원", true));
        lore.add(line("체력", Icons.num(Math.ceil(f.hp())) + " / " + Icons.num(Math.round(f.maxHp())), true));
        double def = f.stat(Stat.DEFENSE);
        lore.add(line("방어력", Icons.num(def) + " (받는 피해 "
                + Icons.num(Math.round(-1000 * Combat.defenseReduction(def)) / 10.0) + "%)", def != 0));
        for (Stat s : Stat.values()) {
            if (s == Stat.MAX_HP || s == Stat.MAX_HP_PCT || s == Stat.DEFENSE) continue;
            double v = f.stat(s);
            boolean changed = Math.abs(v - s.base) > 0.01;
            if (changed || MAIN_STATS.contains(s)) lore.add(line(s.label, Icons.num(v) + (s.percent ? "%" : ""), changed));
        }
        return Icons.of(Material.WRITABLE_BOOK, Icons.text("스탯", NamedTextColor.YELLOW), lore);
    }

    private static Component line(String label, String value, boolean strong) {
        return Icons.text(label + " ", NamedTextColor.GRAY)
                .append(Icons.text(value, strong ? NamedTextColor.WHITE : NamedTextColor.DARK_GRAY));
    }

    private ItemStack tagIcon() {
        List<Component> lore = new ArrayList<>();
        Arrays.stream(Tag.values()).filter(t -> f.countTag(t) > 0)
                .sorted(Comparator.comparingInt((Tag t) -> -f.countTag(t)))
                .forEach(t -> lore.add(line("#" + t.label, f.countTag(t) + "개", true)));
        if (lore.isEmpty()) lore.add(Icons.text("아직 없음", NamedTextColor.GRAY));
        return Icons.of(Material.NAME_TAG, Icons.text("모은 태그", NamedTextColor.YELLOW), lore);
    }

    private boolean dropMode() { return f.storage == Fighter.Storage.DROP; }

    // ---- 조작 ----

    @Override void click(Player p, int slot, ClickType type) {
        Consumer<ClickType> a = actions.get(slot);
        if (a == null) return;
        // 플레이어 인벤토리도 다시 그려지므로 클릭 이벤트가 끝난 뒤에 한다
        Menus.later(1, () -> {
            if (!Menus.isCurrent(this)) return;
            if (Combat.fighter(p) != f) {
                Menus.pick(this, () -> {});
                return;
            }
            a.accept(type);
            render();
        });
    }

    private ItemInstance[] slotsFor(ItemInstance item) { return f.slotsFor(item.def); }

    private void equip(ItemInstance item) {
        if (!f.bag.contains(item)) return;
        ItemInstance[] slots = slotsFor(item);
        int free = Arrays.asList(slots).indexOf(null);
        if (free < 0 && slots.length > 1) {
            Menus.pick(this, () -> chooseSlot(item));
            return;
        }
        f.equipFromBag(item, Math.max(0, free));
        Icons.sound(f, Sound.ITEM_ARMOR_EQUIP_GENERIC, 1);
    }

    private void chooseSlot(ItemInstance item) {
        ItemInstance[] slots = slotsFor(item);
        List<Menus.Choice> choices = new ArrayList<>();
        for (int i = 0; i < slots.length; i++) {
            int slot = i;
            ItemStack icon = slots[i] == null ? Icons.of(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "빈 칸")
                    : ItemRenderer.icon(slots[i]);
            choices.add(new Menus.Choice(Icons.with(icon, "클릭: 이 칸에 " + item.def.name + " 장착"), () -> {
                f.equipFromBag(item, slot);
                Icons.sound(f, Sound.ITEM_ARMOR_EQUIP_GENERIC, 1);
                reopen();
            }));
        }
        Menus.choose(f.player(), "어느 칸과 바꿀까?", choices,
                List.of(new Menus.Choice(Icons.of(Material.ARROW, "돌아가기"), this::reopen)), false);
    }

    private void reopen() {
        Player p = f.player();
        if (p != null) Menus.openGear(p);
    }

    private boolean isLastWeapon(ItemInstance item) {
        return Arrays.asList(f.weapons).contains(item)
                && Arrays.stream(f.weapons).filter(Objects::nonNull).count() <= 1;
    }

    private void unequip(ItemInstance item) {
        if (isLastWeapon(item)) {
            Icons.deny(f, "마지막 무기는 뺄 수 없다.");
            return;
        }
        boolean store = f.canStore(item.def);
        if (!takeOff(item)) return;
        if (store) f.bag.add(item);
        else f.onDrop.accept(item);
        f.refresh();
        Icons.sound(f, Sound.ITEM_ARMOR_EQUIP_GENERIC, 0.8f);
    }

    private void sell(ItemInstance item) {
        if (isLastWeapon(item)) {
            Icons.deny(f, "마지막 무기는 팔 수 없다.");
            return;
        }
        if (!f.bag.remove(item) && !takeOff(item)) return;
        f.money += item.sellPrice();
        f.refresh();
        Icons.good(f, item.def.name + " 판매 +" + item.sellPrice() + "원");
    }

    /** 장착 칸에서 뺀다. 들고 있던 무기를 빼면 다른 무기를 그 자리로 옮겨 맨손이 되지 않게 한다. */
    private boolean takeOff(ItemInstance item) {
        ItemInstance[] slots = slotsFor(item);
        int at = Arrays.asList(slots).indexOf(item);
        if (at < 0) return false;
        slots[at] = null;
        if (f.weapon() == null) {
            int hand = Math.min(f.activeWeapon, f.weapons.length - 1);
            for (int i = 0; i < f.weapons.length; i++) {
                if (f.weapons[i] == null) continue;
                f.weapons[hand] = f.weapons[i];
                f.weapons[i] = null;
                break;
            }
        }
        return true;
    }
}
