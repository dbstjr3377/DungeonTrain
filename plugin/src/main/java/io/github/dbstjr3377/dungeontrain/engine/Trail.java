package io.github.dbstjr3377.dungeontrain.engine;

/**
 * 방금 잃은 체력을 보여주는 노란 막대. 피해를 입으면 0.1초 기다렸다가 0.2초 동안 easeOutSine으로 체력까지 줄어든다.
 * 그리는 것은 셰이더(core/text.vsh)가 월드 시간을 보고 매 프레임 하고, 여기서는 언제 어디서 시작했는지만 정한다.
 */
final class Trail {
    /** 셰이더의 TRAIL_WAIT, TRAIL_TICKS와 같다. */
    private static final int WAIT = 2, TICKS = 4;

    private double from, to = -1;
    private long start;

    /** 지금 체력을 알려준다. time은 월드 시간. */
    void update(double hp, long time) {
        double now = at(time);
        if (to < 0 || hp >= now) reset(hp);
        else if (hp < to - 0.01) { // 줄어드는 중에 또 맞으면 지금 자리에서 다시 시작한다
            from = now;
            to = hp;
            start = time;
        } else to = hp;
    }

    void reset(double hp) { from = to = hp; }

    private double at(long time) {
        double p = Math.clamp((time - start - WAIT) / (double) TICKS, 0, 1);
        return from + (to - from) * Math.sin(p * Math.PI / 2);
    }

    boolean active(long time) { return from > to && time - start <= WAIT + TICKS; }

    /** 셰이더에 보낼 값. full은 막대 전체에 해당하는 체력. */
    int code(double full) {
        int a = Math.clamp(Math.round(255 * from / full), 0, 255), b = Math.clamp((int) (31 * to / full), 0, 31);
        return 1 << 17 | a << 9 | b << 4 | (int) (start & 15);
    }
}
