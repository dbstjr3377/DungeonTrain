package io.github.dbstjr3377.dungeontrain.core;

/**
 * 지금 무엇 때문에 피해나 회복이 생기는지. 판 기록에서 아이템별 피해량을 나누는 데만 쓰고 게임 규칙에는 영향이 없다.
 * 값은 아이템이나 증강 id, 스킬이면 "무기id:스킬 이름", 평타면 null이다.
 */
public final class Trace {
    private static String now;

    private Trace() {}

    public static String now() { return now; }

    public static void with(String source, Runnable r) {
        String before = now;
        now = source;
        try { r.run(); } finally { now = before; }
    }

    /** 나중에 실행할 것을 지금의 출처로 감싼다. */
    public static Runnable keep(Runnable r) {
        String source = now;
        return () -> with(source, r);
    }
}
