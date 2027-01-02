package io.github.dbstjr3377.dungeontrain.game;

import io.github.dbstjr3377.dungeontrain.engine.DeathCam;
import io.github.dbstjr3377.dungeontrain.arena.Arena;
import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.ItemDef;
import io.github.dbstjr3377.dungeontrain.core.Rarity;
import io.github.dbstjr3377.dungeontrain.core.Registry;
import io.github.dbstjr3377.dungeontrain.engine.Versus;
import io.github.dbstjr3377.dungeontrain.engine.DamageText;
import io.github.dbstjr3377.dungeontrain.engine.Hud;
import io.github.dbstjr3377.dungeontrain.mob.MobUnit;
import io.github.dbstjr3377.dungeontrain.mob.Mobs;
import io.github.dbstjr3377.dungeontrain.ui.Drops;
import io.github.dbstjr3377.dungeontrain.ui.Features;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.kyori.adventure.text.Component;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * 한 판의 진행.
 * PREPARE(방 짓기, 시작 무기) -> STAGE -> CHOICE(남은 고르기, 증강) -> DUEL(있는 스테이지만) -> 다음 PREPARE ... -> END
 */
final class GameManager {
    private enum Phase { PREPARE, STAGE, CHOICE, DUEL, END }

    private static final int END_SECONDS = 10;
    /** 모두 나가고 이만큼 지나면 판을 끝낸다. */
    private static final int EMPTY_SECONDS = 120;

    final Rules rules;
    final GameLog log;
    final List<Team> teams = new ArrayList<>();
    private final List<Member> members = new ArrayList<>();
    final JavaPlugin plugin;

    private Phase phase = Phase.PREPARE;
    private int stage;
    /** STAGE, CHOICE, END가 끝나는 틱. */
    private long phaseEnds;
    /** 팀 번호 순서. */
    private List<TeamRun> runs = List.of();
    private DuelPhase duel;
    private int lanesLeft;
    private int buildId;
    private int emptyTicks;
    private boolean finished;

    GameManager(JavaPlugin plugin, Rules rules, List<Player> players) {
        this.plugin = plugin;
        this.rules = rules;
        log = new GameLog(plugin, this, rules);
        List<Player> order = new ArrayList<>(players);
        Collections.shuffle(order);
        int seats = Math.min(order.size(), rules.maxTeams * rules.teamSize);
        for (int i = 0; i < seats; i++) {
            if (i % rules.teamSize == 0) teams.add(new Team(teams.size()));
            Team t = teams.getLast();
            Member m = new Member(new Fighter(order.get(i), t.index, rules.weaponSlots, rules.accessorySlots), t);
            t.members.add(m);
            members.add(m);
        }
        for (Player p : order.subList(seats, order.size()))
            p.sendMessage(Text.of("자리가 없어 이번 판에 참가하지 못했습니다.", Text.BAD));
    }

    Member member(Player p) {
        for (Member m : members) if (m.fighter.uuid.equals(p.getUniqueId())) return m;
        return null;
    }

    private List<Member> online() { return members.stream().filter(m -> m.player() != null).toList(); }

    /** 스테이지를 진행 중일 때만 있다. */
    private TeamRun run(Team t) { return phase == Phase.STAGE ? runs.get(t.index) : null; }

    int stage() { return stage; }

    /** 팀이 있는 방 번호. 스테이지 중이 아니면 0. */
    int room(Member m) {
        TeamRun r = run(m.team);
        return r == null ? 0 : r.room;
    }

    Member member(UUID id) {
        for (Member m : members) if (m.fighter.uuid.equals(id)) return m;
        return null;
    }

    void start(int firstStage) {
        stage = firstStage;
        log.open();
        for (Member m : members) {
            Fighter f = m.fighter;
            Combat.register(f, f.uuid);
            f.onDeath = d -> onDeath(m);
            f.onChanged = () -> onChanged(m);
            f.storage = rules.storage;
            f.reserveSlots = rules.reserveSlots;
            f.onDrop = i -> Drops.add(f, i);
            resetPlayer(m.player());
            m.teleport(Arena.lobby());
            f.refresh();
            m.offers.item("시작 무기", GameManager::startWeapons);
        }
        Bukkit.broadcast(Text.of("게임 시작! " + teams.size() + "팀, 스테이지 " + rules.stages + "개", Text.MAIN));
        for (Team t : teams) if (t.members.size() > 1) t.tell(Text.of("우리 팀: " + t.name(), Text.GOOD));
        build(stage);
    }

    private static List<ItemDef> startWeapons() {
        List<ItemDef> l = new ArrayList<>(Registry.weapons());
        l.removeIf(w -> w.rarity != Rarity.COMMON);
        Collections.shuffle(l);
        return List.copyOf(l.subList(0, Math.min(3, l.size())));
    }

    private static void resetPlayer(Player p) {
        DeathCam.stop(p);
        p.setGameMode(GameMode.ADVENTURE);
        p.closeInventory();
        p.getInventory().clear();
    }

    /** 모든 줄을 짓는다. 방에 있으면 블록에 갇히므로 먼저 모두 로비로 보낸다. */
    private void build(int forStage) {
        toLobby();
        int id = ++buildId;
        lanesLeft = teams.size();
        for (Team t : teams) Arena.prepareLane(t.index, forStage, () -> { if (id == buildId) lanesLeft--; });
    }

    private void toLobby() { members.forEach(m -> m.teleport(Arena.lobby())); }

    // ---- 매 틱 ----

    void tick() {
        if (online().isEmpty()) {
            if (++emptyTicks > EMPTY_SECONDS * 20) Game.stop();
            return;
        }
        emptyTicks = 0;
        members.forEach(m -> m.tick(rules));
        long left = phaseEnds - Combat.now();
        switch (phase) {
            case PREPARE -> {
                if (lanesLeft <= 0 && !choosing()) beginStage();
            }
            case STAGE -> {
                runs.forEach(TeamRun::tick);
                if (left <= 0 || runs.stream().allMatch(TeamRun::done)) endStage();
                else if (left == 60 * 20 || left == 30 * 20 || left == 10 * 20) warnTime(left / 20);
            }
            case CHOICE -> {
                if (left <= 0) online().forEach(m -> m.offers.flush(rules));
                if (!choosing()) afterChoice();
            }
            case DUEL -> {
                duel.tick();
                if (duel.finished()) nextStage();
            }
            case END -> {
                if (left <= 0) {
                    Game.stop();
                    return;
                }
            }
        }
        if (Combat.now() % 10 == 0) online().forEach(m -> m.sidebar.show(m.player(), sidebar(m)));
    }

    /** 고르는 중이거나 방금 떨어진 아이템을 아직 줍지 않은 사람이 있다. */
    private boolean choosing() { return teams.stream().anyMatch(Team::choosing) || members.stream().anyMatch(m -> Drops.fresh(m.fighter)); }

    private void beginStage() {
        phase = Phase.STAGE;
        phaseEnds = Combat.now() + rules.stageSeconds * 20L;
        Features.Kind random = Features.randomKind(stage); // 공평하게 모든 팀이 같은 요소를 만난다
        runs = teams.stream().map(t -> new TeamRun(t, stage, rules, random)).toList();
        runs.forEach(TeamRun::begin);
        List<Fighter> all = members.stream().map(m -> m.fighter).toList();
        online().forEach(m -> Text.title(m.player(), Text.of("스테이지 " + stage, Text.MAIN), Versus.preload(m.player(), all), 2));
    }

    private void warnTime(long seconds) {
        for (TeamRun r : runs) {
            if (r.finished) continue;
            for (Member m : r.team.online()) {
                m.player().sendMessage(Text.of("남은 시간 " + seconds + "초. 시간이 지나면 다음 스테이지로 넘어갑니다.", Text.BAD));
                m.player().playSound(m.player(), Sound.BLOCK_NOTE_BLOCK_PLING, 1, 0.7f);
            }
        }
    }

    private void endStage() {
        runs.forEach(TeamRun::end);
        runs.forEach(log::stage);
        Mobs.removeAll();
        phase = Phase.CHOICE;
        phaseEnds = Combat.now() + (rules.choiceSeconds + rules.augmentChoiceSeconds) * 20L;
        Bukkit.broadcast(Text.of("스테이지 " + stage + " 종료", Text.MAIN));
        if (rules.augmentStages.contains(stage)) members.forEach(m -> m.offers.augment(stage));
        if (stage < rules.stages) build(stage + 1); // 고르고 결투하는 동안 미리 짓는다
        else toLobby();
    }

    private void afterChoice() {
        if (rules.duelStages.contains(stage) && teams.size() > 1) {
            phase = Phase.DUEL;
            duel = new DuelPhase(this, stage);
        } else {
            nextStage();
        }
    }

    private void nextStage() {
        members.forEach(m -> Drops.hold(m.fighter, false));
        toLobby();
        if (duel != null) duel.close();
        duel = null;
        if (stage >= rules.stages) {
            finish();
            return;
        }
        stage++;
        phase = Phase.PREPARE;
    }

    List<Team> ranking() { return teams.stream().sorted(Team.BY_SCORE).toList(); }

    private void finish() {
        phase = Phase.END;
        phaseEnds = Combat.now() + END_SECONDS * 20L;
        finished = true;
        List<Team> rank = ranking();
        Bukkit.broadcast(Text.of("===== 최종 순위 =====", Text.MAIN));
        for (int i = 0; i < rank.size(); i++) {
            Team t = rank.get(i);
            Bukkit.broadcast(Text.of((i + 1) + "위 " + t.name(), i == 0 ? Text.MAIN : Text.INFO)
                    .append(Text.of("  " + t.wins + "승 · 처치 " + t.kills, Text.INFO)));
        }
        titleAll(Text.of("우승: " + rank.getFirst().name(), Text.MAIN),
                Text.of(END_SECONDS + "초 뒤 정리합니다", Text.INFO), 6);
        online().forEach(m -> m.player().playSound(m.player(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1, 1));
    }

    private void titleAll(Component title, Component sub, double seconds) {
        online().forEach(m -> Text.title(m.player(), title, sub, seconds));
    }

    /** 기록을 남기고 모두 정리한다. Game.stop()으로만 부른다. */
    void close() {
        buildId++;
        log.finish(ranking(), finished);
        abortPhase();
        DamageText.clear();
        for (Member m : members) {
            Fighter f = m.fighter;
            f.onChanged = () -> {};
            m.offers.clear();
            f.dispose();
            Drops.clear(f);
            Combat.unregister(f.uuid);
            Player p = m.player();
            if (p == null) continue;
            resetPlayer(p);
            Sidebar.hide(p);
            m.teleport(Arena.lobby());
        }
    }

    /** 하던 스테이지나 결투를 버리고 모두 온전한 상태로 돌린다. */
    private void abortPhase() {
        if (phase == Phase.STAGE) runs.forEach(TeamRun::end);
        Mobs.removeAll();
        duel = null;
        for (Member m : members) {
            Drops.hold(m.fighter, false);
            m.endBattle(1);
            m.revive(1);
            ghost(m, false);
        }
    }

    /** 관리자용. 지금 하던 것을 버리고 그 스테이지로 간다. */
    void jump(int to) {
        abortPhase();
        stage = to;
        phase = Phase.PREPARE;
        build(to);
    }

    /** 관리자용. only가 null이면 모든 팀. */
    void skip(Team only) {
        if (phase == Phase.DUEL) duel.skip();
        if (phase == Phase.STAGE) for (TeamRun r : runs) if (only == null || r.team == only) r.skip();
    }

    // ---- 플레이어에게 일어난 일 ----

    private void onChanged(Member m) {
        if (m.player() == null) return;
        TeamRun r = run(m.team);
        log.trackItems(m, stage, r == null ? 0 : r.room);
        Hud.refresh(m.fighter);
    }

    private void onDeath(Member m) {
        TeamRun r = run(m.team);
        if (r != null) r.onDeath(m);
        else if (phase == Phase.DUEL) duel.onDeath(m);
        else m.revive(1);
    }

    /** 몬스터에게 직접 맞은 횟수만 센다. */
    void onDamage(DamageInfo d) {
        if (phase == Phase.STAGE && d.isDirect() && d.source instanceof MobUnit && d.target instanceof Fighter f)
            runs.get(f.team).hits++;
    }

    void onQuit(Member m) {
        m.offers.pause();
        if (duel != null) duel.onQuit(m);
    }

    /** 다시 들어왔다. 팀이 있는 곳으로 보낸다. */
    void onJoin(Member m) {
        resetPlayer(m.player());
        returnToPlace(m);
        if (duel != null && m.fighter.dead) ghost(m, true);
        Hud.refresh(m.fighter);
    }

    /** 지금 있어야 할 자리로 보낸다. */
    void returnToPlace(Member m) {
        TeamRun r = run(m.team);
        Location at = r != null ? r.home() : duel != null ? duel.home(m) : null;
        m.teleport(at == null ? Arena.lobby() : at);
    }

    /** 결투에서 쓰러진 사람을 다른 사람에게 보이지 않게 한다. */
    void ghost(Member m, boolean on) {
        Player p = m.player();
        if (p == null) return;
        if (!on) DeathCam.stop(p);
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o == p) continue;
            if (on) o.hideEntity(plugin, p);
            else o.showEntity(plugin, p);
        }
    }

    // ---- 점수판 ----

    private List<Component> sidebar(Member m) {
        List<Component> l = new ArrayList<>();
        l.add(Text.of("스테이지 " + stage + "/" + rules.stages, Text.MAIN));
        TeamRun r = run(m.team);
        if (r != null) {
            long left = Math.max(0, phaseEnds - Combat.now()) / 20;
            l.add(Text.of(r.label(), Text.INFO));
            l.add(Text.of("남은 시간 " + Text.time(left), left <= 60 ? Text.BAD : Text.INFO));
            l.add(Text.of("남은 몬스터 " + r.monstersLeft(), Text.INFO));
        } else {
            l.add(Text.of(switch (phase) {
                case PREPARE -> choosing() ? "고르는 사람을 기다리는 중" : "방을 준비하는 중";
                case CHOICE -> "보상을 고르는 중";
                case DUEL -> duel.status(m.team);
                default -> "게임 종료";
            }, Text.INFO));
        }
        l.add(Component.empty());
        l.add(Text.of("이긴 횟수 " + m.team.wins, Text.GOOD));
        l.add(Text.of("돈 " + m.fighter.money, Text.MAIN));
        if (r != null) {
            l.add(Component.empty());
            if (r.hasNoHitChest())
                l.add(Text.of("맞은 횟수 " + r.hits + " (상자 " + rules.noHitChance(r.hits) + "%)", Text.INFO));
            l.add(Text.of("처치 " + r.kills, Text.INFO));
        }
        return l;
    }
}
