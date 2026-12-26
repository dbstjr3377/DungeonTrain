package io.github.dbstjr3377.dungeontrain.game;

import io.github.dbstjr3377.dungeontrain.core.AugmentDef;
import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.ItemDef;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import io.github.dbstjr3377.dungeontrain.core.Registry;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.ui.Menus;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/** /dt 명령어. gear와 info는 모두, 나머지는 관리자만. */
final class Commands implements TabExecutor {
    private static final List<String> PUBLIC = List.of("gear", "info");
    private static final List<String> ADMIN = List.of("start", "stop", "skip", "stage", "give", "augment", "money");

    private static boolean admin(CommandSender s) { return s.hasPermission("dungeontrain.admin"); }

    private static void fail(CommandSender s, String msg) { s.sendMessage(Text.of(msg, Text.BAD)); }

    private static void ok(CommandSender s, String msg) { s.sendMessage(Text.of(msg, Text.GOOD)); }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            help(sender);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        String arg = args.length > 1 ? args[1] : "";
        if (!PUBLIC.contains(sub) && !ADMIN.contains(sub)) {
            fail(sender, "없는 명령어입니다: " + sub);
            return true;
        }
        if (ADMIN.contains(sub) && !admin(sender)) {
            fail(sender, "관리자만 쓸 수 있습니다.");
            return true;
        }
        GameManager game = Game.current();
        Member me = game != null && sender instanceof Player p ? game.member(p) : null;
        switch (sub) {
            case "start" -> start(sender, arg);
            case "stage" -> stage(sender, arg);
            case "stop" -> {
                if (game == null) {
                    fail(sender, "진행 중인 게임이 없습니다.");
                } else {
                    Game.stop();
                    Bukkit.broadcast(Text.of("게임을 중단했습니다.", Text.BAD));
                }
            }
            case "skip" -> {
                if (game == null) fail(sender, "진행 중인 게임이 없습니다.");
                else game.skip(me == null ? null : me.team);
            }
            default -> {
                if (me == null) fail(sender, "게임에 참가 중일 때만 쓸 수 있습니다.");
                else own(me, sub, arg);
            }
        }
        return true;
    }

    private static void help(CommandSender s) {
        s.sendMessage(Text.of("/dt gear: 장비 메뉴\n/dt info: 내 스탯", Text.INFO));
        if (!admin(s)) return;
        s.sendMessage(Text.of("""
                /dt start [팀 인원]: 접속한 모두와 시작
                /dt stop: 중단
                /dt stage <번호>: 그 스테이지부터
                /dt skip: 지금 방의 몬스터를 모두 죽임. 싸우는 중이 아니면 다음 방으로
                /dt give <아이템>, /dt augment <증강>, /dt money <돈>""", Text.INFO));
    }

    private static void start(CommandSender s, String arg) {
        int size = number(arg);
        if (Game.current() != null) fail(s, "이미 게임이 진행 중입니다. /dt stop 후에 시작하세요.");
        else if (!arg.isEmpty() && (size < 1 || size > 3)) fail(s, "팀 인원은 1~3입니다.");
        else if (Bukkit.getOnlinePlayers().isEmpty()) fail(s, "접속한 플레이어가 없습니다.");
        else Game.begin(size, 1);
    }

    private static void stage(CommandSender s, String arg) {
        int n = number(arg);
        if (n < 1) fail(s, "사용법: /dt stage <번호>");
        else if (Game.current() != null) Game.current().jump(n);
        else if (Bukkit.getOnlinePlayers().isEmpty()) fail(s, "접속한 플레이어가 없습니다.");
        else Game.begin(0, n);
    }

    /** 자기 자신에게 쓰는 명령어. */
    private static void own(Member m, String sub, String arg) {
        Player p = m.player();
        Fighter f = m.fighter;
        switch (sub) {
            case "gear" -> Menus.openGear(p);
            case "info" -> info(p, f);
            case "give" -> {
                ItemDef d = Registry.item(arg);
                if (d == null) fail(p, "없는 아이템입니다: " + arg);
                else ok(p, d.name + switch (f.obtain(new ItemInstance(d))) { case EQUIPPED -> " 착용"; case STORED -> " 예비칸에 넣음"; default -> " 바닥에 떨어짐"; });
            }
            case "augment" -> {
                AugmentDef a = Registry.augment(arg);
                if (a == null) {
                    fail(p, "없는 증강입니다: " + arg);
                } else {
                    f.addAugment(a);
                    ok(p, a.name + " 증강 획득");
                }
            }
            case "money" -> {
                f.money = Math.max(0, f.money + number(arg));
                f.onChanged.run();
                ok(p, "돈 " + f.money);
            }
            default -> throw new IllegalStateException(sub);
        }
    }

    private static void info(Player p, Fighter f) {
        p.sendMessage(Text.of("체력 " + Math.round(f.hp()) + "/" + Math.round(f.maxHp())
                + " · 방어로 줄어드는 피해 " + Math.round(Combat.defenseReduction(f.defense()) * 100) + "%", Text.MAIN));
        List<String> l = new ArrayList<>();
        for (Stat s : Stat.values()) {
            if (s == Stat.MAX_HP || s == Stat.MAX_HP_PCT) continue;
            double v = Math.round(f.stat(s) * 10) / 10.0;
            l.add(s.label + " " + (v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v)) + (s.percent ? "%" : ""));
        }
        p.sendMessage(Text.of(String.join(" · ", l), Text.INFO));
    }

    /** 숫자가 아니면 0. */
    private static int number(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> all = new ArrayList<>();
        if (args.length == 1) {
            all.addAll(PUBLIC);
            if (admin(sender)) all.addAll(ADMIN);
        } else if (args.length == 2 && admin(sender)) {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "start" -> all.addAll(List.of("1", "2", "3"));
                case "stage" -> all.addAll(List.of("1", "2", "3", "4", "5", "6", "7", "8", "9"));
                case "give" -> Registry.items().forEach(i -> all.add(i.id));
                case "augment" -> Registry.augments().forEach(a -> all.add(a.id));
                case "money" -> all.addAll(List.of("100", "1000"));
                default -> {}
            }
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        all.removeIf(s -> !s.startsWith(typed));
        return all;
    }
}
