package io.github.dbstjr3377.dungeontrain.game;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

/** 한 사람의 오른쪽 점수판. 바뀐 줄만 보낸다. */
final class Sidebar {
    private Scoreboard board;
    private Objective objective;
    private final List<Component> shown = new ArrayList<>();

    void show(Player p, List<Component> lines) {
        if (board == null) {
            board = Bukkit.getScoreboardManager().getNewScoreboard();
            objective = board.registerNewObjective("dungeontrain", Criteria.DUMMY, Text.of("던전트레인", Text.MAIN));
            objective.numberFormat(NumberFormat.blank());
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        }
        if (p.getScoreboard() != board) p.setScoreboard(board);
        for (int i = lines.size(); i < shown.size(); i++) board.resetScores("line" + i);
        while (shown.size() > lines.size()) shown.removeLast();
        for (int i = 0; i < lines.size(); i++) {
            Component c = lines.get(i);
            if (i < shown.size() && shown.get(i).equals(c)) continue;
            Score s = objective.getScore("line" + i);
            s.setScore(-i);
            s.customName(c);
            if (i < shown.size()) shown.set(i, c);
            else shown.add(c);
        }
    }

    static void hide(Player p) { p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard()); }
}
