package io.github.dbstjr3377.dungeontrain.game;

import io.github.dbstjr3377.dungeontrain.arena.Arena;
import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.engine.DeathCam;
import io.github.dbstjr3377.dungeontrain.engine.DuelBar;
import io.github.dbstjr3377.dungeontrain.engine.Shatter;
import io.github.dbstjr3377.dungeontrain.engine.Versus;
import io.github.dbstjr3377.dungeontrain.ui.Drops;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/** 스테이지가 끝난 뒤의 결투. 모든 짝이 결투장에서 동시에 싸운다. */
final class DuelPhase {
    private enum State { CUTSCENE, COUNTDOWN, FIGHT, RESULT }

    private final class Match {
        final int arena;
        final Team[] teams;
        State state = State.CUTSCENE;
        /** 지금 상태가 끝나는 틱. */
        long until;
        long fightStartedAt;

        Match(int arena, Team a, Team b) {
            this.arena = arena;
            this.teams = new Team[] {a, b};
            until = Combat.now() + Versus.TICKS;
        }

        int side(Team t) { return teams[0] == t ? 0 : 1; }
    }

    private final GameManager game;
    private final Rules rules;
    private final int stage;
    private final List<Match> matches = new ArrayList<>();
    /** 시간이 다 되어 진 사람의 남은 체력 비율. 다음으로 넘어갈 때 그대로 돌려준다. */
    private final Map<Member, Double> left = new HashMap<>();

    DuelPhase(GameManager game, int stage) {
        this.game = game;
        this.rules = game.rules;
        this.stage = stage;
        List<Team> waiting = new ArrayList<>(game.teams.stream().filter(t -> !t.absent())
                .sorted(Team.BY_SCORE).toList());
        for (Team t : game.teams) if (t.absent()) Bukkit.broadcast(Text.of(t.name() + ": 접속하지 않아 부전패", Text.INFO));
        if (waiting.size() % 2 == 1) giveBye(waiting);
        while (waiting.size() > 1) {
            Team a = waiting.removeFirst();
            Team b = waiting.stream().filter(t -> !a.met.contains(t.index))
                    .min(Comparator.comparingInt(t -> Math.abs(t.wins - a.wins))).orElse(waiting.getFirst());
            waiting.remove(b);
            start(a, b);
        }
    }

    /** 부전승이 가장 적었던 팀 중 순위가 가장 낮은 팀. */
    private void giveBye(List<Team> waiting) {
        Team t = waiting.reversed().stream().min(Comparator.comparingInt(x -> x.byes)).orElseThrow();
        waiting.remove(t);
        t.byes++;
        t.wins++;
        game.log.duel(stage, t, null, t, 0, 0, 0);
        Bukkit.broadcast(Text.of(t.name() + ": 상대가 없어 부전승", Text.GOOD));
    }

    private void start(Team a, Team b) {
        a.met.add(b.index);
        b.met.add(a.index);
        Match match = new Match(matches.size(), a, b);
        matches.add(match);
        for (Team t : match.teams) {
            for (Member m : t.members) {
                if (m.player() != null) m.fighter.clearTemporary();
                m.fighter.revive(1);
                m.freeze(true);
                Drops.hold(m.fighter, true);
                m.teleport(home(match, m));
            }
        }
        for (int i = 0; i < 2; i++) {
            List<Fighter> foes = fighters(match.teams[1 - i]);
            match.teams[i].members.forEach(m -> DuelBar.show(m.fighter, foes));
        }
        for (int i = 0; i < 2; i++) {
            Team own = match.teams[i], foe = match.teams[1 - i];
            for (Member m : own.online()) Versus.play(m.player(), own.name(), fighters(own), foe.name(), fighters(foe));
        }
        for (int i = 0; i < 2; i++) match.teams[i].tell(Text.of("결투 상대: " + match.teams[1 - i].name(), Text.MAIN));
    }

    private static List<Fighter> fighters(Team t) { return t.members.stream().map(m -> m.fighter).toList(); }

    private Location home(Match match, Member m) {
        return Arena.duelStart(match.arena, match.side(m.team), m.team.members.indexOf(m));
    }

    private Match match(Team t) {
        for (Match m : matches) if (m.teams[0] == t || m.teams[1] == t) return m;
        return null;
    }

    boolean finished() { return matches.stream().allMatch(m -> m.state == State.RESULT && Combat.now() >= m.until); }

    void tick() {
        long now = Combat.now();
        for (Match m : matches) {
            long left = m.until - now;
            switch (m.state) {
                case CUTSCENE -> {
                    int age = (int) (Versus.TICKS - left);
                    for (Team t : m.teams) for (Member x : t.online()) Versus.sound(x.player(), age);
                    if (left <= 0) {
                        m.state = State.COUNTDOWN;
                        m.until = now + rules.duelCountdown * 20L + 1;
                    }
                }
                case COUNTDOWN -> {
                    if (left <= 0) fight(m);
                    else if (left % 20 == 0) announce(m, Text.of(String.valueOf(left / 20), Text.MAIN), Sound.BLOCK_NOTE_BLOCK_HAT);
                }
                case FIGHT -> {
                    if (left <= 0 || down(m.teams[0]) || down(m.teams[1])) end(m);
                    else if (now % 10 == 0) keepInside(m);
                }
                case RESULT -> {}
            }
        }
    }

    private void fight(Match m) {
        m.state = State.FIGHT;
        m.fightStartedAt = Combat.now();
        m.until = Combat.now() + rules.duelSeconds * 20L;
        for (Team t : m.teams) for (Member x : t.members) {
            x.freeze(false);
            x.startBattle();
            if (x.player() == null) x.fighter.dead = true;
        }
        announce(m, Text.of("시작!", Text.BAD), Sound.BLOCK_NOTE_BLOCK_PLING);
    }

    private static void announce(Match m, Component title, Sound sound) {
        for (Team t : m.teams) for (Member x : t.online()) {
            Text.title(x.player(), title, Component.empty(), 0.9);
            x.player().playSound(x.player(), sound, 1, 1);
        }
    }

    private static boolean down(Team t) { return t.members.stream().noneMatch(Member::active); }

    /** 남은 체력 비율의 합. */
    private static double health(Team t) {
        return t.members.stream().filter(Member::active).mapToDouble(m -> m.fighter.hpRatio()).sum();
    }

    /** 체력 비율 합이 높은 팀이 이긴다. 똑같으면 무승부로 아무도 이기지 않는다. */
    private void end(Match m) {
        m.state = State.RESULT;
        m.until = Combat.now() + rules.duelResultSeconds * 20L;
        double a = health(m.teams[0]), b = health(m.teams[1]);
        for (Team t : m.teams) for (Member x : t.members) DuelBar.finish(x.fighter, rules.duelResultSeconds * 20);
        Team winner = a == b ? null : a > b ? m.teams[0] : m.teams[1];
        game.log.duel(stage, m.teams[0], m.teams[1], winner, (Combat.now() - m.fightStartedAt) / 20.0, a, b);
        if (winner != null) winner.wins++;
        for (Team t : m.teams) {
            for (Member x : t.members) {
                if (winner != null && t != winner && x.active()) { // 시간이 다 되어 져도 터진다
                    left.put(x, x.fighter.hpRatio());
                    x.fighter.dead = true;
                    burst(x);
                }
                if (!x.fighter.dead) x.endBattle(rules.respawnHealth); // 체력은 남은 그대로 둔다
            }
            Component title = winner == null ? Text.of("무승부", Text.INFO)
                    : t == winner ? Text.of("승리!", Text.GOOD) : Text.of("패배", Text.BAD);
            Component wins = Text.of("이긴 횟수 " + t.wins, Text.INFO);
            for (Member x : t.online()) {
                if (x.fighter.dead) afterBurst(x, () -> Text.title(x.player(), title, wins, rules.duelResultSeconds - Shatter.BURST_TICKS / 20.0));
                else Text.title(x.player(), title, wins, rules.duelResultSeconds);
            }
        }
        String names = m.teams[0].name() + " 대 " + m.teams[1].name() + ": ";
        Bukkit.broadcast(Text.of("[결투] " + names, Text.INFO)
                .append(Text.of(winner == null ? "무승부" : winner.name() + " 승리", Text.MAIN)));
    }

    /** 결투가 모두 끝나 다음으로 넘어간다. 쓰러진 사람은 여기서 일으킨다. 그 전에 일으키면 터진 몸이 다시 서 있게 된다. */
    void close() {
        for (Match m : matches) for (Team t : m.teams) for (Member x : t.members) {
            x.endBattle(left.getOrDefault(x, rules.respawnHealth));
            game.ghost(x, false);
        }
    }

    /** 몸이 팔다리로 흩어지며 터지고, 다른 사람에게 보이지 않게 된다. */
    private void burst(Member m) {
        Location at = m.player().getLocation(), from = null;
        Match x = match(m.team);
        for (Team t : x.teams) if (t != m.team) for (Member o : t.online()) if (from == null || !o.fighter.dead) from = o.player().getLocation();
        Shatter.play(m.player(), from == null ? at.getDirection().multiply(-1) : at.toVector().subtract(from.toVector()));
        game.ghost(m, true);
        DeathCam.play(m.player(), () -> x.state == State.RESULT);
    }

    private void keepInside(Match m) {
        for (Team t : m.teams) for (Member x : t.online())
            if (!DeathCam.watching(x.player()) && !Arena.duel(m.arena).contains(x.player().getLocation(), -3)) x.teleport(home(m, x));
    }

    /** 결투에서는 부활하지 않는다. 끝날 때까지 다른 사람에게 보이지 않는 채로 구경한다. */
    void onDeath(Member m) {
        m.deaths++;
        Player p = m.player();
        if (p == null) return;
        burst(m);
        Match x = match(m.team);
        afterBurst(m, () -> {
            if (x.state == State.FIGHT) Text.title(p, Text.of("쓰러졌습니다", Text.BAD), Text.of("결투가 끝날 때까지 기다립니다", Text.INFO), 2);
        });
    }

    /** 몸이 다 터진 뒤에 한다. */
    private void afterBurst(Member m, Runnable action) {
        Bukkit.getScheduler().runTaskLater(game.plugin, () -> { if (m.player() != null) action.run(); }, Shatter.BURST_TICKS);
    }

    /** 결투 중에 나가면 쓰러진 것으로 친다. */
    void onQuit(Member m) {
        Match x = match(m.team);
        if (x != null && x.state == State.FIGHT) m.fighter.dead = true;
    }

    /** 돌아온 사람이 있어야 할 자리. 결투가 없으면 null. */
    Location home(Member m) {
        Match x = match(m.team);
        return x == null ? null : home(x, m);
    }

    /** 점수판에 보이는 상대 팀 이름과 남은 시간. */
    String status(Team t) {
        Match m = match(t);
        if (m == null) return "이번 결투는 쉽니다";
        String time = m.state == State.FIGHT ? " " + Text.time((m.until - Combat.now()) / 20) : "";
        return "상대: " + m.teams[1 - m.side(t)].name() + time;
    }

    /** 관리자용. 싸우는 중인 결투를 바로 판정한다. */
    void skip() {
        for (Match m : matches) if (m.state == State.FIGHT) m.until = Combat.now();
    }
}
