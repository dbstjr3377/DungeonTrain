package io.github.dbstjr3377.dungeontrain.ui;

import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/** 상자 화면 메뉴. */
public final class Menus {
    /** 클릭하면 onPick이 불린다. 메뉴는 먼저 닫힌다. */
    public record Choice(ItemStack icon, Runnable onPick) {}

    private Menus() {}

    public static void start(JavaPlugin plugin) {}

    /** 하나를 고르는 메뉴. mandatory면 고르기 전에 닫아도 다시 열린다. */
    public static void choose(Player p, String title, List<Choice> choices, boolean mandatory) {}

    /** 열려 있거나 기다리는 메뉴를 고르지 않고 없앤다. */
    public static void cancel(Player p) {}

    /** 장비 관리(장착, 교체, 판매, 증강 보기). */
    public static void openGear(Player p) {}
}
