package io.github.dbstjr3377.dungeontrain.game;

import io.github.dbstjr3377.dungeontrain.arena.Arena;
import io.github.dbstjr3377.dungeontrain.arena.RoomArea;
import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.DamageInfo;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.Fx;
import io.github.dbstjr3377.dungeontrain.mob.MobDef;
import io.github.dbstjr3377.dungeontrain.mob.MobUnit;
import io.github.dbstjr3377.dungeontrain.mob.Mobs;
import io.github.dbstjr3377.dungeontrain.ui.Features;
import io.github.dbstjr3377.dungeontrain.ui.Foods;
import io.github.dbstjr3377.dungeontrain.ui.Rewards;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/**
 * 한 팀이 스테이지 하나를 지나가는 과정.
 * WALK(다음 방으로 걸어감) -> FIGHT(문이 닫히고 싸움) -> WALK ... -> 추가 방에서 FIGHT와 REST를 되풀이.
 */
final class TeamRun {
    private enum Phase { WALK, FIGHT, REST }

    static final int DINER_ROOM = 4;
    static final int RANDOM_ROOM = 7;
    static final int BOSS_ROOM = 8;
    static final int REST_ROOM = 9;
    static final int CHEST_ROOM = 10;
    static final int EXTRA_ROOM = 11;

    final Team team;
    final int stage;
    private final Rules rules;
    private final Features.Kind randomKind;
    private final long startedAt = Combat.now();

    private Phase phase = Phase.WALK;
    /** 마지막으로 들어간 방. 아직 1번방에 들어가지 않았으면 0. */
    int room;
    /** 보상까지 다 받았다. 이제 추가 방에서 기다린다. */
    boolean finished;
    private boolean ended;
    /** 몬스터에게 직접 맞은 횟수(팀 합산). */
    int hits;
    int kills;
    private int chests;

    private final Set<MobUnit> alive = new LinkedHashSet<>();
    private final List<Runnable> onWin = new ArrayList<>();
    private long walkFrom;
    private long fightStartedAt;
    private long nextWaveAt;
    private long noticeAt;

    // 기록용
    int finishSeconds = -1;
    final Map<Integer, Double> roomSeconds = new LinkedHashMap<>();
    int noHitChance = -1;
    boolean noHitChest;
    boolean killChest;

    TeamRun(Team team, int stage, Rules rules, Features.Kind randomKind) {
        this.team = team;
        this.stage = stage;
        this.rules = rules;
        this.randomKind = randomKind;
    }

    private RoomArea area(int r) { return Arena.room(team.index, r); }

    /** 지금 있어야 할 자리. */
    Location home() { return area(Math.max(1, room)).entrance(); }

    /** 점수판에 보이는 지금 위치. */
    String label() {
        return switch (room) {
            case 0 -> "시작 전";
            case DINER_ROOM -> "방 4 식당";
            case RANDOM_ROOM -> "방 7 " + randomKind.label;
            case BOSS_ROOM -> "방 8 보스";
            case REST_ROOM -> "방 9 휴식";
            case CHEST_ROOM -> "보상 방";
            case EXTRA_ROOM -> "추가 몬스터 방";
            default -> "방 " + room;
        };
    }

    int monstersLeft() { return alive.size(); }

    int killGoal() { return rules.killChestCount * team.members.size(); }

    /** 3인 모드에는 안 맞기 상자가 없다. */
    boolean hasNoHitChest() { return rules.teamSize < 3; }

    /** 다른 팀을 기다리게 하지 않는 상태인지. 모두 나간 팀은 끝난 것으로 친다. */
    boolean done() { return finished || team.absent(); }

    void begin() {
        walkFrom = Combat.now() + 40;
        team.members.forEach(m -> m.teleport(home()));
    }

    void tick() {
        long now = Combat.now();
        if (team.absent()) {
            if (phase == Phase.FIGHT) abandon();
            return;
        }
        for (Member m : team.online())
            if (m.respawnAt != 0 && now >= m.respawnAt) respawn(m);
        switch (phase) {
            case WALK -> {
                if (now >= walkFrom) tryEnter(); // 돌진으로 지나칠 수 있어 매 틱 본다
            }
            case FIGHT -> {
                alive.removeIf(m -> m.dead || m.entity() == null || !m.entity().isValid());
                if (alive.isEmpty()) win();
            }
            case REST -> {
                if (now >= nextWaveAt && !team.choosing()) startFight(Mobs.roomMobs(stage, EXTRA_ROOM, team.members.size()), 1);
            }
        }
        if (now % 10 == 0) keepInside();
    }

    // ---- 방 이동 ----

    private void tryEnter() {
        int next = room + 1;
        RoomArea a = area(next);
        if (team.online().stream().noneMatch(m -> m.active() && a.contains(m.player().getLocation(), 1))) return;
        if (isFightRoom(next) && team.choosing()) {
            if (Combat.now() >= noticeAt) {
                noticeAt = Combat.now() + 60;
                for (Member m : team.online())
                    Text.title(m.player(), Component.empty(), Text.of("아이템을 고르는 팀원을 기다리는 중", Text.INFO), 2);
            }
            return;
        }
        enter(next);
    }

    private static boolean isFightRoom(int r) {
        return r != DINER_ROOM && r != RANDOM_ROOM && r != REST_ROOM && r != CHEST_ROOM;
    }

    private void enter(int next) {
        if (room > 0) Features.clear(area(room));
        room = next;
        for (Member m : team.members)
            m.fighter.satiety = Math.max(0, m.fighter.satiety - Foods.DIGEST_PER_ROOM - m.fighter.digest);
        switch (next) {
            case DINER_ROOM, RANDOM_ROOM -> openNext();
            case REST_ROOM -> {
                judgeChests();
                openNext();
            }
            case CHEST_ROOM -> {
                finished = true;
                finishSeconds = (int) ((Combat.now() - startedAt) / 20);
                team.tell(Text.of("스테이지 클리어! 다른 팀이 끝날 때까지 추가 몬스터 방에서 파밍할 수 있습니다.", Text.GOOD));
                if (chests > 0) {
                    giveChests();
                    openNext();
                } else {
                    room = EXTRA_ROOM;
                    team.members.forEach(m -> m.teleport(home()));
                    restBeforeWave();
                }
            }
            case BOSS_ROOM -> {
                MobDef boss = Mobs.boss(stage);
                startFight(boss == null ? List.of() : List.of(boss),
                        1 + rules.bossHpPerMember * (team.members.size() - 1));
                for (Member m : team.online())
                    Text.title(m.player(), Text.of(boss == null ? "보스" : boss.name(), Text.BAD), Component.empty(), 1.5);
            }
            default -> startFight(Mobs.roomMobs(stage, next, team.members.size()), 1);
        }
    }

    private static boolean hasFeature(int r) { return r == DINER_ROOM || r == RANDOM_ROOM || r == REST_ROOM; }

    /** 다음 방을 준비하고 문을 연다. */
    private void openNext() {
        int next = room + 1;
        if (hasFeature(next)) {
            Features.Kind kind = next == DINER_ROOM ? Features.Kind.DINER
                    : next == REST_ROOM ? Features.Kind.REST : randomKind;
            Features.place(kind, area(next), new FeatureHost(next));
        }
        Arena.openDoor(team.index, room);
        phase = Phase.WALK;
    }

    // ---- 전투 ----

    private void startFight(List<MobDef> defs, double hpMult) {
        phase = Phase.FIGHT;
        fightStartedAt = Combat.now();
        gather();
        Arena.closeDoor(team.index, room - 1);
        Arena.closeDoor(team.index, room);
        team.members.forEach(Member::startBattle);
        spawn(defs, hpMult);
    }

    /**
     * 팀원 모두를 방 입구로 옮긴다. 문이 두 겹이라 통로에 남으면 갇히므로 문을 닫기 전에,
     * 몬스터는 가까운 팀을 노리므로 소환하기 전에 부른다.
     */
    private void gather() {
        RoomArea a = area(room);
        for (Member m : team.online()) {
            Location to = a.entrance().clone();
            Location now = m.player().getLocation();
            if (a.contains(now, 1)) { // 스스로 들어온 사람은 보던 방향을 지킨다
                to.setYaw(now.getYaw());
                to.setPitch(now.getPitch());
            }
            m.player().closeInventory();
            m.teleport(to);
        }
    }

    private void spawn(List<MobDef> defs, double hpMult) {
        RoomArea a = area(room);
        List<Location> spots = new ArrayList<>(a.spawns());
        if (spots.isEmpty()) spots.add(a.center());
        Collections.shuffle(spots);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < defs.size(); i++) {
            MobDef def = defs.get(i);
            Location at = def.boss() ? a.center().clone() : spots.get(i % spots.size()).clone();
            if (i >= spots.size()) at.add(r.nextDouble(-1, 1), 0, r.nextDouble(-1, 1));
            MobUnit m = Mobs.spawn(def, at, stage, hpMult);
            m.onDeath = d -> onMobDeath(m, d);
            alive.add(m);
        }
    }

    /** 피해 계산 도중에 불리므로 방 정리는 다음 tick에서 한다. */
    private void onMobDeath(MobUnit mob, DamageInfo last) {
        if (!alive.remove(mob)) return;
        kills++;
        team.kills++;
        int money = rules.killMoney(stage);
        for (Member m : team.online()) {
            m.fighter.addMoney(money);
            m.player().playSound(m.player(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.3f, 1.4f);
        }
        if (last == null || !(last.source instanceof Fighter f)) return;
        for (Member m : team.online()) if (m.fighter == f) drop(m);
    }

    private void drop(Member m) {
        if (!m.active()) return;
        Player p = m.player();
        Location head = p.getLocation().add(0, 1.8, 0);
        if (Combat.chance(rules.foodChance)) {
            double healed = m.fighter.heal(m.fighter.maxHp() * rules.foodHeal);
            p.sendMessage(Text.of("음식: 체력 +" + Math.round(healed), Text.GOOD));
            Fx.burst(head, Particle.HEART, 4, 0.3);
            Fx.sound(head, Sound.ENTITY_GENERIC_EAT, 0.7, 1);
        }
        if (Combat.chance(rules.potionChance)) {
            Member.Potion potion = m.drinkRandomPotion(rules.potionSeconds);
            p.sendMessage(Text.of(potion.label + " 포션: " + potion.stat.format(potion.value)
                    + " (" + Math.round(rules.potionSeconds) + "초)", Text.MAIN));
            Fx.burst(head, Particle.HAPPY_VILLAGER, 8, 0.4);
            Fx.sound(head, Sound.ENTITY_GENERIC_DRINK, 0.7, 1);
        }
    }

    private void win() {
        if (room != EXTRA_ROOM) roomSeconds.merge(room, (Combat.now() - fightStartedAt) / 20.0, Double::sum);
        removeMobs();
        team.members.forEach(m -> m.endBattle(rules.respawnHealth));
        List<Runnable> callbacks = List.copyOf(onWin);
        onWin.clear();
        if (room == EXTRA_ROOM) {
            giveMoney("extra");
            restBeforeWave();
        } else if (hasFeature(room)) {
            Arena.openDoor(team.index, room - 1);
            Arena.openDoor(team.index, room);
            phase = Phase.WALK;
            callbacks.forEach(Runnable::run);
        } else {
            if (room == BOSS_ROOM) giveBossReward();
            else giveRoomReward();
            openNext();
        }
        for (Member m : team.online()) m.player().playSound(m.player(), Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 1.5f);
    }

    private void restBeforeWave() {
        phase = Phase.REST;
        nextWaveAt = Combat.now() + rules.extraDelay * 20L;
    }

    /** 모두 나갔다. 몬스터를 치우고, 돌아오면 앞 방에서 다시 들어간다. */
    private void abandon() {
        removeMobs();
        onWin.clear();
        team.members.forEach(m -> m.endBattle(rules.respawnHealth));
        if (room == EXTRA_ROOM) {
            restBeforeWave();
            return;
        }
        Arena.openDoor(team.index, room - 1);
        if (hasFeature(room)) Arena.openDoor(team.index, room);
        else room--;
        phase = Phase.WALK;
    }

    /** 이 방의 몬스터를 보상 없이 없앤다. 보스가 부른 몬스터도 포함한다. */
    private void removeMobs() {
        alive.forEach(MobUnit::remove);
        alive.clear();
        if (room == 0) return;
        RoomArea a = area(room);
        for (Combatant c : Combat.units())
            if (c instanceof MobUnit m && m.entity() != null && a.contains(m.location(), -3)) m.remove();
    }

    /** 스테이지가 끝났다(시간 초과 포함). */
    void end() {
        ended = true;
        removeMobs();
        if (room > 0) Features.clear(area(room));
        if (hasFeature(room + 1)) Features.clear(area(room + 1));
        for (Member m : team.members) {
            if (m.fighter.dead) m.revive(rules.respawnHealth);
            m.endBattle(rules.respawnHealth);
        }
    }

    /** 관리자용. 싸우는 중이면 몬스터를 모두 죽이고, 아니면 다음 방으로 보낸다. */
    void skip() {
        if (team.absent()) return;
        if (phase == Phase.FIGHT) {
            for (MobUnit m : List.copyOf(alive)) {
                m.remove();
                onMobDeath(m, null);
            }
        } else if (phase == Phase.WALK && !team.choosing()) {
            int next = room + 1;
            team.members.forEach(m -> m.teleport(area(next).entrance()));
            enter(next);
        }
    }

    // ---- 죽음과 위치 ----

    void onDeath(Member m) {
        m.deaths++;
        m.freeze(true);
        m.respawnAt = Combat.now() + rules.respawnSeconds * 20L;
        int lost = room == EXTRA_ROOM ? 0 : (int) Math.round(m.fighter.money * rules.deathMoneyLoss);
        if (lost > 0) m.fighter.spend(lost);
        if (m.player() == null) return;
        Text.title(m.player(), Text.of("쓰러졌습니다", Text.BAD),
                Text.of(rules.respawnSeconds + "초 뒤 부활" + (lost > 0 ? " · 돈 -" + lost : ""), Text.INFO),
                rules.respawnSeconds);
        Fx.sound(m.player().getLocation(), Sound.ENTITY_PLAYER_DEATH, 1, 1);
    }

    private void respawn(Member m) {
        m.teleport(home());
        m.revive(rules.respawnHealth);
        if (m.inBattle) m.grace(1);
    }

    /** 떨어지거나 방을 벗어난 플레이어와 몬스터를 되돌린다. */
    private void keepInside() {
        Location home = home();
        RoomArea a = area(Math.max(1, room));
        boolean fight = phase == Phase.FIGHT;
        for (Member m : team.online()) {
            Location l = m.player().getLocation();
            if (l.getWorld() != home.getWorld() || l.getY() < home.getY() - 6 || fight && !a.contains(l, -3)) m.teleport(home);
        }
        if (!fight) return;
        for (MobUnit m : alive)
            if (!a.contains(m.location(), -3)) m.entity().teleport(a.center());
    }

    // ---- 보상 ----

    private void giveMoney(String name) {
        int money = rules.money(name, stage);
        for (Member m : team.online()) m.fighter.addMoney(money);
    }

    /** 몬스터 방을 깨면 가운데에 상자가 나온다. 한 사람이 한 번씩 연다. */
    private void giveRoomReward() {
        Features.place(Features.Kind.CHEST, area(room), new FeatureHost(room));
    }

    private void giveBossReward() {
        giveMoney("boss");
        for (Member m : team.members) {
            if (m.player() != null) m.fighter.heal(m.fighter.maxHp() * rules.bossHeal);
            for (int i = 1; i <= 2; i++)
                m.offers.item("보스 보상 " + i + "/2", () -> Rewards.recommended(m.fighter, stage));
        }
    }

    private void judgeChests() {
        if (hasNoHitChest()) {
            noHitChance = rules.noHitChance(hits);
            noHitChest = Combat.chance(noHitChance);
            team.tell(Text.of("안 맞기 상자: " + hits + "대 맞음, 확률 " + noHitChance + "% ", Text.INFO).append(result(noHitChest)));
        }
        killChest = kills >= killGoal();
        team.tell(Text.of("처치 상자: " + kills + "/" + killGoal() + "마리 ", Text.INFO).append(result(killChest)));
        chests = (noHitChest ? 1 : 0) + (killChest ? 1 : 0);
        team.tell(Text.of(chests > 0 ? "다음 방에서 상자 " + chests + "개를 받습니다."
                : "받을 상자가 없습니다. 다음 문으로 나가면 추가 몬스터 방으로 갑니다.", Text.MAIN));
    }

    private static Component result(boolean ok) { return ok ? Text.of("획득!", Text.GOOD) : Text.of("실패", Text.BAD); }

    /** 상자마다 팀원 모두 돈과 고르기 1번. 2인 이상이면 무작위 한 명이 한 번 더 고른다. */
    private void giveChests() {
        for (int i = 0; i < chests; i++) {
            giveMoney("chest");
            for (Member m : team.members) offerChest(m);
            if (team.members.size() > 1)
                offerChest(team.members.get(ThreadLocalRandom.current().nextInt(team.members.size())));
        }
        for (Member m : team.online()) m.player().playSound(m.player(), Sound.BLOCK_CHEST_OPEN, 1, 1);
    }

    private void offerChest(Member m) {
        m.offers.item("상자 보상", () -> Rewards.random(m.fighter, stage, 3));
    }

    // ---- 파밍 요소가 부르는 전투 ----

    private final class FeatureHost implements Features.Host {
        private final int at;

        FeatureHost(int at) { this.at = at; }

        @Override public int stage() { return stage; }

        @Override public List<Fighter> fighters() { return team.online().stream().map(m -> m.fighter).toList(); }

        @Override public int chestMoney() { return rules.money("room", stage); }

        @Override public int chestItems() { return Combat.chance(rules.roomExtraItemChance) ? 2 : 1; }

        @Override public void fight(int count, Runnable win) {
            if (!ended && room == at - 1 && phase == Phase.WALK) enter(at); // 문턱에서 눌렀을 때
            if (ended || room != at) return;
            List<MobDef> pool = Mobs.roomMobs(stage, at, team.members.size());
            List<MobDef> defs = new ArrayList<>();
            for (int i = 0; i < count && !pool.isEmpty(); i++) defs.add(pool.get(i % pool.size()));
            onWin.add(win);
            if (phase == Phase.FIGHT) spawn(defs, 1);
            else startFight(defs, 1);
        }
    }
}
