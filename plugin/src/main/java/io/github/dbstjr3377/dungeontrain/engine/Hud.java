package io.github.dbstjr3377.dungeontrain.engine;

import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import io.github.dbstjr3377.dungeontrain.core.Status;
import io.github.dbstjr3377.dungeontrain.core.WeaponDef;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** 핫바(무기, 장비 메뉴 아이템)와 화면 표시. */
public final class Hud {
    /** 장비 메뉴를 여는 아이템이 있는 칸. */
    static final int GEAR_SLOT = 8;

    /** 칸에 넣은 아이템. 그대로면 다시 만들지도 넣지도 않는다(다시 넣으면 클라이언트 쿨타임이 흔들린다). */
    private record Slot(UUID uid, int level, boolean stance, boolean hidden, Puppet.Hand hand, ItemStack stack) {}

    private static final Map<UUID, Slot[]> SHOWN = new HashMap<>();
    private static ItemStack gear;

    private Hud() {}

    /** 핫바를 다시 그린다. 장비나 돈이 바뀌면 부른다. */
    public static void refresh(Fighter f) {
        Player p = f.player();
        if (p == null) return;
        int n = Math.min(f.weapons.length, GEAR_SLOT);
        // 무기 칸 바로 뒤에는 예비 무기를 보여준다. 고를 수는 없고 장비 메뉴에서 바꾼다.
        int spare = f.storage == Fighter.Storage.DROP && n < GEAR_SLOT ? 1 : 0;
        Slot[] shown = SHOWN.computeIfAbsent(f.uuid, k -> new Slot[n + spare]);
        for (int i = 0; i < shown.length; i++) {
            ItemInstance w = i < n ? f.weapons[i] : f.bag.isEmpty() ? null : f.bag.getFirst();
            Slot old = shown[i];
            if (w == null) {
                shown[i] = null;
                if (old != null) put(p, i, null);
                continue;
            }
            boolean stance = w == f.weapon() && ((WeaponDef) w.def).stanceModel && f.inStance();
            boolean hidden = w == f.weapon() && Puppet.hides(f);
            Puppet.Hand hand = hidden ? Puppet.hand(f) : null;
            if (old == null || !old.uid.equals(w.uid) || old.level != w.level || old.stance != stance || old.hidden != hidden || !Objects.equals(old.hand, hand))
                shown[i] = new Slot(w.uid, w.level, stance, hidden, hand, ItemRenderer.weapon(f, w, stance, hidden, hand));
            put(p, i, shown[i].stack);
        }
        put(p, GEAR_SLOT, gear());
    }

    private static void put(Player p, int slot, ItemStack s) {
        ItemStack now = p.getInventory().getItem(slot);
        if (s == null ? now != null : !s.equals(now)) p.getInventory().setItem(slot, s);
    }

    private static ItemStack gear() {
        if (gear == null) {
            gear = ItemStack.of(Material.CHEST);
            ItemRenderer.named(gear, "장비", NamedTextColor.GOLD,
                    List.of(ItemRenderer.line("고르면 장비 관리 화면이 열립니다.", NamedTextColor.GRAY)));
        }
        return gear;
    }

    /** 게임에서 빠진 플레이어의 핫바에서 우리가 넣은 것만 치운다. */
    static void clear(UUID uuid, Player p) {
        Slot[] shown = SHOWN.remove(uuid);
        if (p == null || shown == null) return;
        for (int i = 0; i < shown.length; i++)
            if (shown[i] != null && shown[i].stack.equals(p.getInventory().getItem(i))) p.getInventory().setItem(i, null);
        if (gear().equals(p.getInventory().getItem(GEAR_SLOT))) p.getInventory().setItem(GEAR_SLOT, null);
    }

    /** 액션바. 0.25초마다 엔진이 부른다. */
    static void actionBar(Fighter f, Player p) {
        Component bar = Component.text("|", NamedTextColor.DARK_GRAY);
        TextComponent.Builder b = Component.text();
        b.append(Component.text("체력 " + (long) Math.ceil(f.hp()) + "/" + Math.round(f.maxHp()),
                f.hpRatio() < 0.3 ? NamedTextColor.RED : NamedTextColor.GREEN));
        if (f.shield() >= 1) b.append(Component.text(" (+" + Math.round(f.shield()) + ")", NamedTextColor.YELLOW));
        ItemInstance w = f.weapon();
        if (w != null && ((WeaponDef) w.def).skill != null) {
            long left = f.skillCooldownLeft(w, ((WeaponDef) w.def).skill);
            b.appendSpace().append(bar).appendSpace().append(left == 0
                    ? Component.text("스킬 준비됨", NamedTextColor.AQUA)
                    : Component.text(String.format("스킬 %.1f초", left / 20.0), NamedTextColor.GRAY));
        }
        b.appendSpace().append(bar).appendSpace().append(Component.text("돈 " + f.money, NamedTextColor.GOLD));
        boolean first = true;
        for (Status s : Status.values()) {
            int n = f.stacks(s);
            if (n == 0) continue;
            b.appendSpace();
            if (first) b.append(bar).appendSpace();
            first = false;
            b.append(Component.text(s.maxStacks == 1 ? s.label : s.label + "x" + n, Engine.color(s)));
        }
        p.sendActionBar(b.build());
    }
}
