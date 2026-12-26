package io.github.dbstjr3377.dungeontrain.game;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.Combatant;
import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.Stat;
import io.github.dbstjr3377.dungeontrain.core.Status;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/** 참가자 한 명. 전투 정보는 Fighter에 있고 여기에는 판 진행에 필요한 것만 둔다. */
final class Member {
    enum Potion {
        POWER("힘", Stat.POWER, 20), HASTE("신속", Stat.ATTACK_SPEED, 20),
        SWIFT("질주", Stat.MOVE_SPEED, 20), IRON("단단함", Stat.DEFENSE, 15);

        final String label;
        final Stat stat;
        final double value;

        Potion(String label, Stat stat, double value) {
            this.label = label;
            this.stat = stat;
            this.value = value;
        }
    }

    final Fighter fighter;
    final Team team;
    final Offers offers = new Offers(this);
    final Sidebar sidebar = new Sidebar();
    /** 전투 중일 때만 피해를 받는다. */
    boolean inBattle;
    /** 제자리에서 움직이지 못한다. */
    boolean frozen;
    /** 0이 아니면 이 틱에 부활한다. */
    long respawnAt;
    int deaths;
    private long graceUntil;
    private final Map<Potion, Long> potions = new EnumMap<>(Potion.class);

    Member(Fighter fighter, Team team) {
        this.fighter = fighter;
        this.team = team;
        fighter.invulnerable = true;
    }

    /** 나가 있으면 null. */
    Player player() { return fighter.player(); }

    /** 접속해 있고 쓰러지지 않았는지. */
    boolean active() { return player() != null && !fighter.dead; }

    void teleport(Location l) {
        Player p = player();
        if (p == null || l == null) return;
        p.setFallDistance(0);
        Combat.teleport(p, l);
    }

    void tick(Rules rules) {
        if (player() == null) return;
        if (graceUntil != 0 && Combat.now() >= graceUntil) {
            graceUntil = 0;
            fighter.invulnerable = !inBattle;
        }
        offers.tick(rules);
    }

    // ---- 전투 ----

    void startBattle() {
        inBattle = true;
        fighter.invulnerable = false;
        if (player() == null) return;
        clearTemporary();
        fighter.fire(e -> e.onBattleStart(fighter));
    }

    /** 전투를 끝낸다. 쓰러져 있으면 일으킨다. */
    void endBattle(double reviveHealth) {
        if (!inBattle) return;
        inBattle = false;
        graceUntil = 0;
        if (fighter.dead) revive(reviveHealth);
        fighter.invulnerable = true;
        if (player() == null) return;
        fighter.fire(e -> e.onBattleEnd(fighter));
        clearTemporary();
    }

    /** 임시 효과를 지운다. 포션은 시간이 남았으면 이어진다. */
    private void clearTemporary() {
        fighter.clearTemporary();
        potions.forEach((p, until) -> {
            double left = (until - Combat.now()) / 20.0;
            if (left > 0) applyPotion(p, left);
        });
    }

    void revive(double health) {
        respawnAt = 0;
        fighter.revive(health);
        freeze(false);
    }

    /** 부활 직후 잠깐 맞지 않게 한다. */
    void grace(double seconds) {
        fighter.invulnerable = true;
        graceUntil = Combat.now() + Math.round(seconds * 20);
    }

    /** 움직임은 GameListener가 막고, 공격과 스킬은 기절 상태로 막는다. */
    void freeze(boolean on) {
        frozen = on;
        if (!on) {
            fighter.clear(Status.STUN);
            return;
        }
        Combatant.StatusState s = new Combatant.StatusState();
        s.stacks = 1;
        s.until = Long.MAX_VALUE;
        fighter.statuses.put(Status.STUN, s);
    }

    Potion drinkRandomPotion(double seconds) {
        Potion p = Potion.values()[ThreadLocalRandom.current().nextInt(Potion.values().length)];
        potions.put(p, Combat.now() + Math.round(seconds * 20));
        applyPotion(p, seconds);
        return p;
    }

    private void applyPotion(Potion p, double seconds) {
        fighter.buff("game_potion_" + p.name(), p.stat, p.value, seconds, 1);
    }
}
