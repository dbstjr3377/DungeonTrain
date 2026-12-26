package io.github.dbstjr3377.dungeontrain.game;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;

/** 한 판 동안 이어지는 팀 정보. index는 팀 번호이자 줄(lane) 번호. */
final class Team {
    /** 이긴 횟수, 처치 수가 많은 순. */
    static final Comparator<Team> BY_SCORE =
            Comparator.comparingInt((Team t) -> t.wins).thenComparingInt(t -> t.kills).reversed();

    final int index;
    final List<Member> members = new ArrayList<>();
    int wins;
    int kills;
    /** 결투에서 만난 팀 번호. */
    final Set<Integer> met = new HashSet<>();
    int byes;

    Team(int index) { this.index = index; }

    List<Member> online() { return members.stream().filter(m -> m.player() != null).toList(); }

    boolean absent() { return online().isEmpty(); }

    /** 고르기를 끝내지 않은 팀원이 있는지. 나간 사람은 기다리지 않는다. */
    boolean choosing() { return online().stream().anyMatch(m -> m.offers.pending()); }

    String name() { return members.stream().map(m -> m.fighter.name).collect(Collectors.joining(", ")); }

    void tell(Component c) { online().forEach(m -> m.player().sendMessage(c)); }
}
