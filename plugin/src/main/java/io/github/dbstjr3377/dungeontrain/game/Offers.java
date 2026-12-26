package io.github.dbstjr3377.dungeontrain.game;

import io.github.dbstjr3377.dungeontrain.core.Combat;
import io.github.dbstjr3377.dungeontrain.core.ItemDef;
import io.github.dbstjr3377.dungeontrain.core.ItemInstance;
import io.github.dbstjr3377.dungeontrain.ui.Menus;
import io.github.dbstjr3377.dungeontrain.ui.Rewards;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.function.Supplier;

/** 한 사람이 받을 고르기 보상을 줄 세워 하나씩 연다. 전투 중이거나 나가 있으면 기다린다. */
final class Offers {
    private final class Offer {
        final String title;
        /** null이면 증강. 앞의 것을 고른 뒤에 후보를 뽑아야 하므로 열 때 부른다. */
        final Supplier<List<ItemDef>> source;
        final int stage;
        List<ItemDef> options;

        Offer(String title, Supplier<List<ItemDef>> source, int stage) {
            this.title = title;
            this.source = source;
            this.stage = stage;
        }
    }

    private final Member member;
    private final Deque<Offer> queue = new ArrayDeque<>();
    private Offer open;
    private long openUntil;

    Offers(Member member) { this.member = member; }

    void item(String title, Supplier<List<ItemDef>> options) { queue.add(new Offer(title, options, 0)); }

    void augment(int stage) { queue.add(new Offer("증강", null, stage)); }

    boolean pending() { return open != null || !queue.isEmpty(); }

    void tick(Rules rules) {
        if (open != null) {
            if (Combat.now() >= openUntil) expire();
        } else if (!queue.isEmpty() && !member.inBattle && !member.fighter.dead) {
            open(rules);
        }
    }

    private void open(Rules rules) {
        Offer o = queue.poll();
        open = o;
        Runnable done = () -> { if (open == o) open = null; };
        if (o.source == null) {
            openUntil = Combat.now() + rules.augmentChoiceSeconds * 20L;
            Rewards.offerAugment(member.fighter, o.stage, done);
            return;
        }
        openUntil = Combat.now() + rules.choiceSeconds * 20L;
        if (o.options == null) o.options = o.source.get();
        if (o.options.isEmpty()) open = null;
        else Rewards.offer(member.fighter, o.title, o.options, done);
    }

    /** 시간이 지났다. 아이템은 첫 번째를 주고 증강은 넘어간다. */
    private void expire() {
        Offer o = open;
        open = null;
        Menus.cancel(member.player());
        if (o.source == null) {
            member.player().sendMessage(Text.of("시간이 지나 증강을 고르지 못했습니다.", Text.BAD));
            return;
        }
        ItemDef first = o.options.getFirst();
        member.fighter.obtain(new ItemInstance(first));
        member.player().sendMessage(Text.of("시간이 지나 첫 번째 아이템을 받았습니다: " + first.name, Text.BAD));
    }

    /** 남은 고르기를 모두 끝낸다. 접속해 있을 때만 부른다. */
    void flush(Rules rules) {
        while (pending()) {
            if (open == null) open(rules);
            if (open != null) expire();
        }
    }

    /** 나갈 때. 열려 있던 것은 다시 들어오면 같은 후보로 연다. */
    void pause() {
        if (open == null) return;
        queue.addFirst(open);
        open = null;
        if (member.player() != null) Menus.cancel(member.player());
    }

    /** 열린 메뉴까지 모두 버린다. */
    void clear() {
        queue.clear();
        open = null;
        if (member.player() != null) Menus.cancel(member.player());
    }
}
