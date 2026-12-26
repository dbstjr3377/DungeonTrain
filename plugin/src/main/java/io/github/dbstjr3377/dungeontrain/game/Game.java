package io.github.dbstjr3377.dungeontrain.game;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** 게임의 시작과 끝. 한 번에 한 판만 한다. */
public final class Game {
    private static JavaPlugin plugin;
    /** 진행 중인 판. 없으면 null. */
    private static GameManager current;

    private Game() {}

    public static void start(JavaPlugin plugin) {
        Game.plugin = plugin;
        plugin.getCommand("dt").setExecutor(new Commands());
        Bukkit.getPluginManager().registerEvents(new GameListener(plugin), plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> { if (current != null) current.tick(); }, 1, 1);
        Combat.addListener(new Combat.Listener() {
            @Override public void onDamage(DamageInfo d) { if (current != null) current.onDamage(d); }
        });
    }

    static GameManager current() { return current; }

    /** 접속한 모두를 나눠 새 판을 시작한다. teamSize가 0이면 설정값. */
    static void begin(int teamSize, int firstStage) {
        plugin.reloadConfig();
        Combat.pvpMultiplier = plugin.getConfig().getDouble("combat.pvp-damage-multiplier");
        current = new GameManager(plugin, new Rules(plugin.getConfig(), teamSize), List.<Player>copyOf(Bukkit.getOnlinePlayers()));
        current.start(firstStage);
    }

    static void stop() {
        GameManager g = current;
        current = null;
        if (g != null) g.close();
    }
}
