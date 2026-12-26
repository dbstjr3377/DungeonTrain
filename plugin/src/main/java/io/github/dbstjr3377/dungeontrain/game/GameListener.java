package io.github.dbstjr3377.dungeontrain.game;

import io.github.dbstjr3377.dungeontrain.arena.Arena;
import io.github.dbstjr3377.dungeontrain.core.Combat;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** 접속, 퇴장, 움직임 막기, 떨어진 사람 되돌리기. */
final class GameListener implements Listener {
    private final JavaPlugin plugin;

    GameListener(JavaPlugin plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, GameListener::rescueFallen, 20, 20);
    }

    /** 게임에 참가 중이 아니면 null. */
    private static Member member(Player p) {
        GameManager g = Game.current();
        return g == null ? null : g.member(p);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            Member m = member(p);
            if (m != null) Game.current().onJoin(m);
            else toLobby(p);
        });
    }

    /** 크리에이티브는 맵을 만드는 중일 수 있으니 건드리지 않는다. */
    private static void toLobby(Player p) {
        if (p.getGameMode() == GameMode.CREATIVE) return;
        p.setGameMode(GameMode.ADVENTURE);
        p.getInventory().clear();
        Combat.teleport(p, Arena.lobby());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Member m = member(e.getPlayer());
        if (m != null) Game.current().onQuit(m);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Location from = e.getFrom(), to = e.getTo();
        if (from.getX() == to.getX() && from.getZ() == to.getZ()) return;
        Member m = member(e.getPlayer());
        if (m == null || !m.frozen) return;
        Location stay = to.clone();
        stay.setX(from.getX());
        stay.setZ(from.getZ());
        e.setTo(stay);
    }

    /** 플러그인의 onDisable보다 먼저 불린다. */
    @EventHandler
    public void onDisable(PluginDisableEvent e) {
        if (e.getPlugin() == plugin) Game.stop();
    }

    private static void rescueFallen() {
        Location lobby = Arena.lobby();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getWorld() != lobby.getWorld() || p.getLocation().getY() > lobby.getY() - 20
                    || p.getGameMode() != GameMode.ADVENTURE) continue;
            Member m = member(p);
            if (m != null) {
                Game.current().returnToPlace(m);
            } else {
                p.setFallDistance(0);
                Combat.teleport(p, lobby);
            }
        }
    }
}
