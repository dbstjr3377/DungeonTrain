package io.github.dbstjr3377.dungeontrain.engine;

/**
 * 방금 잃은 체력을 보여주는 노란 막대. 피해를 입으면 0.1초 기다렸다가 0.2초 동안 easeOutSine으로 체력까지 줄어든다.
 * 그리는 것은 셰이더(core/text.vsh)가 월드 시간을 보고 매 프레임 하고, 여기서는 언제 어디서 시작했는지만 정한다.
 * <p>잇달아 맞아도 막대가 떨리지 않으려면 새 곡선이 옛 곡선보다 높아지는 때가 없어야 한다. 그러면 패킷이 늦게 와도 막대는 내려가기만 한다.
 * <ul>
 * <li>기다리는 중에 또 맞으면 시작한 자리와 시각은 그대로 두고 목표만 낮춘다.</li>
 * <li>줄어드는 중에 또 맞으면 지금 자리에서 기다리지 않고 바로 이어 간다.</li>
 * <li>체력이 차도 목표를 올리지 않는다. 체력 막대가 위에서 덮는다.</li>
 * <li>셰이더에 보낼 만큼만 정밀하게 내림한 값으로 계산해서 화면과 여기의 곡선이 똑같다.</li>
 * </ul>
 */
final class Trail {
    /** 셰이더의 TRAIL_WAIT, TRAIL_TICKS와 같다. */
    private static final int WAIT = 2, TICKS = 4;

    /** 모두 막대 전체에 대한 비율. hp는 마지막으로 본 체력. */
    private double from = -1, to, hp, full;
    private long start;

    /** 지금 체력을 알려준다. max는 막대 전체에 해당하는 체력, time은 월드 시간. */
    void update(double health, double max, long time) {
        if (from >= 0 && full != max) {
            from *= full / max;
            to *= full / max;
            hp *= full / max;
        }
        full = max;
        double now = at(time), next = Math.clamp(health / max, 0, 1);
        if (from < 0 || next >= now) {
            from = to = hp = next;
            return;
        }
        if (next < hp - 1e-4) {
            boolean moving = active(time);
            if (!moving || time - start > WAIT) {
                from = Math.floor(now * 255) / 255;
                start = moving ? time - WAIT : time;
            }
            double goal = Math.floor(next * 31) / 31;
            to = moving ? Math.min(to, goal) : goal;
        }
        hp = next;
    }

    void reset() { from = -1; }

    /** 그때 막대가 있는 자리(비율). */
    double at(long time) {
        double p = Math.clamp((time - start - WAIT) / (double) TICKS, 0, 1);
        return from + (to - from) * Math.sin(p * Math.PI / 2);
    }

    boolean active(long time) { return from > to && time - start <= WAIT + TICKS; }

    /** 셰이더에 보낼 값. */
    int code() {
        int a = Math.clamp((int) Math.round(from * 255), 0, 255), b = Math.clamp((int) Math.round(to * 31), 0, 31);
        return 1 << 17 | a << 9 | b << 4 | (int) (start & 15);
    }
}
