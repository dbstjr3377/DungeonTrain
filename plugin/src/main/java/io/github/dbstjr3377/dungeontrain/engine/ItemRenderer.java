package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.AugmentDef;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.ItemDef;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import io.github.dbstjr3377.dungeontrain.core.Skill;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.Tag;
import io.github.dbstjr3377.dungeontrain.core.WeaponDef;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.AttackRange;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.PiercingWeapon;
import io.papermc.paper.datacomponent.item.SwingAnimation;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/** 아이템과 증강을 ItemStack으로 바꾼다. */
public final class ItemRenderer {
    private static final int WRAP = 25;

    private ItemRenderer() {}

    /** 손에 드는 무기. 공격 쿨타임과 사거리 컴포넌트가 들어간다. */
    public static ItemStack weapon(Fighter f, ItemInstance item) {
        WeaponDef w = (WeaponDef) item.def;
        // 클라이언트는 손에 든 아이템의 종류가 바뀌어야 공격 쿨타임을 처음부터 다시 센다.
        // 그래서 옆 칸 무기끼리는 바탕 재료를 다르게 한다. 겉모습은 ITEM_MODEL이라 같다.
        boolean odd = java.util.Arrays.asList(f.weapons).indexOf(item) % 2 == 1;
        ItemStack s = icon(odd ? Material.FLINT : Material.PAPER, item.def, item.stats(), item.level);
        // 손에 들 때 핫바 위에 뜨는 이름은 HUD와 겹치므로 이름을 비우고 설명 첫 줄로 옮긴다.
        List<Component> lore = new ArrayList<>();
        lore.add(s.effectiveName().decoration(TextDecoration.ITALIC, false));
        if (s.lore() != null) lore.addAll(s.lore());
        s.setData(DataComponentTypes.CUSTOM_NAME, Component.empty());
        s.lore(lore);
        // 쿨타임이 다 차기 전에는 클라이언트가 왼클릭을 무시한다(팔도 안 움직인다).
        // 쿨타임 길이는 플레이어의 공격 속도 속성으로 정한다(Engine).
        s.setData(DataComponentTypes.MINIMUM_ATTACK_CHARGE, 1.0f);
        s.setData(DataComponentTypes.PIERCING_WEAPON, PiercingWeapon.piercingWeapon().dealsKnockback(false).dismounts(false));
        float reach = (float) Math.min(64, w.range);
        s.setData(DataComponentTypes.ATTACK_RANGE, AttackRange.attackRange()
                .minReach(0).maxReach(reach).minCreativeReach(0).maxCreativeReach(reach));
        int cd = Math.max(3, (int) Math.round(w.cooldownSeconds * 20));
        s.setData(DataComponentTypes.ATTACK_ANIMATION, w.shape == WeaponDef.Shape.LINE
                ? SwingAnimation.swingAnimation().type(SwingAnimation.Animation.STAB).duration(Math.min(13, cd))
                : SwingAnimation.swingAnimation().type(SwingAnimation.Animation.WHACK).duration(Math.clamp(cd / 2, 6, 10)));
        return s;
    }

    /** 메뉴에 보여줄 아이콘(이름, 등급, 태그, 스탯, 설명). */
    public static ItemStack icon(ItemInstance item) { return icon(Material.PAPER, item.def, item.stats(), item.level); }

    public static ItemStack icon(ItemDef def) { return icon(Material.PAPER, def, def.stats, 0); }

    public static ItemStack icon(AugmentDef def) {
        List<Component> lore = new ArrayList<>();
        lore.add(line(def.tier.label + " · 증강", def.tier.color));
        addTags(lore, def.tags);
        addStats(lore, def.stats);
        addText(lore, def.description);
        ItemStack s = ItemStack.of(def.icon);
        s.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        named(s, def.name, def.tier.color, lore);
        return s;
    }

    /** 이름과 설명만 있는 메뉴용 아이템. */
    static void named(ItemStack s, String name, TextColor color, List<Component> lore) {
        s.setData(DataComponentTypes.CUSTOM_NAME, line(name, color));
        s.setData(DataComponentTypes.LORE, ItemLore.lore().addLines(lore));
    }

    static Component line(String text, TextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    /** stats는 강화가 반영된 값. */
    private static ItemStack icon(Material base, ItemDef def, Map<Stat, Double> stats, int level) {
        List<Component> lore = new ArrayList<>();
        lore.add(line(def.rarity.label + " · " + (def.isWeapon() ? "무기" : "장신구"), def.rarity.color));
        addTags(lore, def.tags);
        if (def instanceof WeaponDef w) {
            lore.add(Component.empty());
            lore.add(line("피해 " + num(w.damage * (1 + 0.2 * level)) + (w.element == null ? "" : " (" + w.element.label + ")"), NamedTextColor.WHITE));
            lore.add(line("쿨타임 " + num(w.cooldownSeconds) + "초", NamedTextColor.WHITE));
            String shape = switch (w.shape) {
                case ARC -> "부채꼴 " + num(w.size) + "°";
                case LINE -> "직선 (폭 " + num(w.size) + ")";
                case CIRCLE -> "주변 원";
            };
            lore.add(line("범위 " + shape + " · 사거리 " + num(w.range), NamedTextColor.WHITE));
        }
        addStats(lore, stats);
        addText(lore, def.description);
        if (def instanceof WeaponDef w) for (Skill k : w.skills) {
            lore.add(Component.empty());
            lore.add(line("[" + k.key().label + "] " + k.name() + " · 쿨타임 " + num(k.cooldownSeconds()) + "초", NamedTextColor.AQUA));
            for (String t : wrap(k.description())) lore.add(line(t, NamedTextColor.GRAY));
        }
        if (level > 0) {
            lore.add(Component.empty());
            lore.add(line("강화 +" + level, NamedTextColor.LIGHT_PURPLE));
        }
        ItemStack s = ItemStack.of(base);
        s.setData(DataComponentTypes.ITEM_MODEL, Key.key("dungeontrain", def.id));
        s.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        named(s, def.name + (level > 0 ? " +" + level : ""), def.rarity.color, lore);
        return s;
    }

    private static void addTags(List<Component> lore, Set<Tag> tags) {
        if (!tags.isEmpty())
            lore.add(line(tags.stream().map(t -> "#" + t.label).collect(Collectors.joining(" ")), NamedTextColor.DARK_AQUA));
    }

    private static void addStats(List<Component> lore, Map<Stat, Double> stats) {
        if (stats.isEmpty()) return;
        lore.add(Component.empty());
        stats.forEach((s, v) -> {
            double x = Math.round(v * 100) / 100.0;
            lore.add(line(s.format(x), x < 0 ? NamedTextColor.RED : NamedTextColor.GREEN));
        });
    }

    private static void addText(List<Component> lore, List<String> text) {
        if (text.isEmpty()) return;
        lore.add(Component.empty());
        for (String t : text) lore.add(line(t, NamedTextColor.YELLOW));
    }

    /** 스킬 설명은 한 줄로 적혀 있어서 띄어쓰기에서 나눈다. */
    private static List<String> wrap(String text) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.split(" ")) {
            if (!cur.isEmpty() && cur.length() + 1 + word.length() > WRAP) {
                out.add(cur.toString());
                cur.setLength(0);
            }
            if (!cur.isEmpty()) cur.append(' ');
            cur.append(word);
        }
        out.add(cur.toString());
        return out;
    }

    /** 소수점은 필요할 때만 한두 자리. */
    private static String num(double v) {
        double x = Math.round(v * 100) / 100.0;
        return x == Math.rint(x) ? String.valueOf((long) x) : String.valueOf(x);
    }
}
