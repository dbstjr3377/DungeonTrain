package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.AugmentDef;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.ItemDef;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import io.github.dbstjr3377.dungeontrain.core.OffhandDef;
import io.github.dbstjr3377.dungeontrain.core.Skill;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.Tag;
import io.github.dbstjr3377.dungeontrain.core.WeaponDef;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.AttackRange;
import io.papermc.paper.datacomponent.item.CustomModelData;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.PiercingWeapon;
import io.papermc.paper.datacomponent.item.SwingAnimation;
import io.papermc.paper.datacomponent.item.UseCooldown;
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
    private static final TextColor EFFECT = TextColor.color(0xBFE6F2);

    private ItemRenderer() {}

    /** 기술을 담을 때의 번쩍임. 틱마다 바뀌는 그림은 tools/gen_tooth.py가 만든다(BLINK). */
    static final int BLINK_TICKS = 10;

    static Key blinkGroup(WeaponDef w) { return Key.key("dungeontrain", "blink_" + w.id); }

    /** 손에 드는 무기. 공격 쿨타임과 사거리 컴포넌트가 들어간다. hidden이면 3인칭 손에서만 안 보이고(모션이 무기를 따로 그린다), hand가 있으면 1인칭 손이 그 동작을 한다. */
    public static ItemStack weapon(Fighter f, ItemInstance item, boolean stance, boolean hidden, Puppet.Hand hand) {
        WeaponDef w = (WeaponDef) item.def;
        // 클라이언트는 손에 든 아이템의 종류가 바뀌어야 공격 쿨타임을 처음부터 다시 센다.
        // 그래서 옆 칸 무기끼리는 바탕 재료를 다르게 한다. 겉모습은 ITEM_MODEL이라 같다.
        boolean odd = java.util.Arrays.asList(f.weapons).indexOf(item) % 2 == 1;
        ItemStack s = icon(odd ? Material.FLINT : Material.PAPER, item.def, item.stats(), item.level);
        if (stance || hidden)
            s.setData(DataComponentTypes.ITEM_MODEL, Key.key("dungeontrain", (hidden ? "hidden/" : "") + w.id + (stance ? "_stance" : "")));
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
        if (w.blink) s.setData(DataComponentTypes.USE_COOLDOWN, UseCooldown.useCooldown(1).cooldownGroup(blinkGroup(w)));
        if (hand != null) {
            BodySkin skin = BodySkin.of(f.player());
            s.setData(DataComponentTypes.ITEM_MODEL, Key.key("dungeontrain", "hand/" + w.id + "_" + skin.shape()));
            s.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData().addString(hand.clip()).addColors(skin.hands()));
            s.setData(DataComponentTypes.USE_COOLDOWN, UseCooldown.useCooldown(1).cooldownGroup(hand.group()));
            s.setData(DataComponentTypes.ATTACK_ANIMATION, SwingAnimation.swingAnimation().type(SwingAnimation.Animation.NONE));
        }
        return s;
    }

    /** 메뉴에 보여줄 아이콘(이름, 등급, 태그, 스탯, 설명). */
    public static ItemStack icon(ItemInstance item) { return icon(Material.PAPER, item.def, item.stats(), item.level); }

    public static ItemStack icon(ItemDef def) { return icon(Material.PAPER, def, def.stats, 0); }

    public static ItemStack icon(AugmentDef def) {
        Tooltip t = new Tooltip(def.name, def.tier.color, "증강").row(def.tier.label + " 증강", NamedTextColor.GRAY);
        options(t, def.stats, def.tags, def.description);
        return finish(ItemStack.of(def.icon), t);
    }

    /** 스탯(옵션)과 태그는 회색, 특수효과는 그 아래. */
    private static void options(Tooltip t, Map<Stat, Double> stats, Set<Tag> tags, List<String> effect) {
        stats.forEach((s, v) -> t.row(s.format(Math.round(v * 100) / 100.0), NamedTextColor.GRAY));
        if (!tags.isEmpty()) t.row(tags.stream().map(x -> "#" + x.label).collect(Collectors.joining(" ")), NamedTextColor.GRAY);
        if (effect.isEmpty()) return;
        t.gap();
        for (String e : effect) t.row(e, EFFECT);
    }

    private static ItemStack finish(ItemStack s, Tooltip t) {
        List<Component> l = t.build();
        s.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        s.setData(DataComponentTypes.CUSTOM_NAME, l.getFirst());
        s.setData(DataComponentTypes.LORE, ItemLore.lore().addLines(l.subList(1, l.size())));
        s.setData(DataComponentTypes.TOOLTIP_STYLE, Tooltip.STYLE);
        return s;
    }

    /** 다른 곳에서 만드는 메뉴 아이템의 이름과 설명에 같은 글꼴과 배경을 쓴다. */
    public static Component menuTitle(Component c) { return Tooltip.plain(c, true); }

    public static Component menuText(Component c) { return Tooltip.plain(c, false); }

    public static void menuStyle(ItemStack s) { s.setData(DataComponentTypes.TOOLTIP_STYLE, Tooltip.STYLE); }

    /** 이름과 설명만 있는 메뉴용 아이템. */
    static void named(ItemStack s, String name, TextColor color, List<Component> lore) {
        s.setData(DataComponentTypes.CUSTOM_NAME, menuTitle(line(name, color)));
        s.setData(DataComponentTypes.LORE, ItemLore.lore().addLines(lore.stream().map(ItemRenderer::menuText).toList()));
        menuStyle(s);
    }

    static Component line(String text, TextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    /** stats는 강화가 반영된 값. */
    private static ItemStack icon(Material base, ItemDef def, Map<Stat, Double> stats, int level) {
        Tooltip t = new Tooltip(def.name + (level > 0 ? " +" + level : ""), def.rarity.color, def instanceof WeaponDef w ? w.shape == WeaponDef.Shape.LINE && w.range >= 8 ? "원거리 무기" : "근접 무기" : def instanceof OffhandDef ? "보조무기" : "장신구");
        if (def instanceof WeaponDef w)
            t.pair("초당 공격력", String.format("%.1f", w.dps() * (1 + 0.2 * level)), NamedTextColor.YELLOW);
        t.row(def.rarity.label + " 아이템", NamedTextColor.GRAY);
        options(t, stats, def.tags, def.description);
        if (def instanceof WeaponDef w) for (Skill k : w.skills)
            t.skill("skill_" + def.id + (k.key() == Skill.Key.RMB ? "" : "_2"), k);
        if (def instanceof OffhandDef o) t.skill("skill_" + def.id, o.skill);
        ItemStack s = ItemStack.of(base);
        s.setData(DataComponentTypes.ITEM_MODEL, Key.key("dungeontrain", def.id));
        return finish(s, t);
    }
}
