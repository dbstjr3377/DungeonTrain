package io.github.dbstjr3377.dungeontrain.ui;

import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.ItemDef;
import io.github.dbstjr3377.dungeontrain.engine.ItemRenderer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

/** 메뉴 아이콘과 안내 문구를 만드는 도구. */
final class Icons {
    private Icons() {}

    static Component text(String s) { return Component.text(s).decoration(TextDecoration.ITALIC, false); }

    static Component text(String s, TextColor c) { return text(s).color(c); }

    static ItemStack of(Material m, String name, String... lore) {
        return of(m, text(name, NamedTextColor.YELLOW), Arrays.stream(lore).map(l -> text(l, NamedTextColor.GRAY)).toList());
    }

    static ItemStack of(Material m, Component name, List<Component> lore) {
        ItemStack i = new ItemStack(m);
        i.editMeta(meta -> {
            meta.displayName(ItemRenderer.menuTitle(name));
            meta.lore(lore.stream().map(ItemRenderer::menuText).toList());
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        });
        ItemRenderer.menuStyle(i);
        return i;
    }

    /** 아이콘 설명 맨 아래에 한 줄 띄우고 덧붙인다. */
    static ItemStack with(ItemStack icon, Component... lines) {
        ItemStack i = icon.clone();
        List<Component> lore = new ArrayList<>(i.lore() == null ? List.of() : i.lore());
        if (!lore.isEmpty()) lore.add(Component.empty());
        for (Component c : lines) lore.add(ItemRenderer.menuText(c));
        i.lore(lore);
        return i;
    }

    static ItemStack with(ItemStack icon, String line) { return with(icon, text(line, NamedTextColor.YELLOW)); }

    /** 채팅용 아이템 이름. 마우스를 올리면 설명이 보인다. */
    static Component name(ItemDef d) {
        return Component.text("[" + d.name + "]", d.rarity.color).hoverEvent(ItemRenderer.icon(d).asHoverEvent());
    }

    static void msg(Fighter f, Component c) {
        Player p = f.player();
        if (p != null) p.sendMessage(c);
    }

    static void msg(Fighter f, String s) { msg(f, Component.text(s, NamedTextColor.GRAY)); }

    static void good(Fighter f, String s) {
        msg(f, Component.text(s, NamedTextColor.GREEN));
        sound(f, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1);
    }

    static void deny(Fighter f, String s) {
        msg(f, Component.text(s, NamedTextColor.RED));
        sound(f, Sound.ENTITY_VILLAGER_NO, 1);
    }

    static void sound(Fighter f, Sound s, float pitch) {
        Player p = f.player();
        if (p != null) p.playSound(p, s, 0.6f, pitch);
    }

    static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format("%.1f", v);
    }
}
