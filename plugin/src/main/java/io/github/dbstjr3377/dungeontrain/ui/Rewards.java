package io.github.dbstjr3377.dungeontrain.ui;

import io.github.dbstjr3377.dungeontrain.core.Fighter;
import io.github.dbstjr3377.dungeontrain.core.ItemDef;
import java.util.List;

/** 아이템과 증강을 고르게 한다. */
public final class Rewards {
    private Rewards() {}

    /** 추천 방식 후보 3개: 태그 점수가 높은 2개 + 완전 랜덤 1개. 가진 아이템은 빼고 겹치지 않게. */
    public static List<ItemDef> recommended(Fighter f, int stage) { return List.of(); }

    /** 등급 확률대로 뽑은 후보 n개. */
    public static List<ItemDef> random(Fighter f, int stage, int n) { return List.of(); }

    /** 후보 중 하나를 고르면 지급하고 done을 부른다. */
    public static void offer(Fighter f, String title, List<ItemDef> options, Runnable done) { done.run(); }

    /** 증강 3개 중 1개. 최대 개수에 찼으면 바로 done. */
    public static void offerAugment(Fighter f, int stage, Runnable done) { done.run(); }
}
