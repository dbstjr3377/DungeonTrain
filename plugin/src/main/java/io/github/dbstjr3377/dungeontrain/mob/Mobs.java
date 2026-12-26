package io.github.dbstjr3377.dungeontrain.mob;

import java.util.List;
import org.bukkit.Location;
import org.bukkit.plugin.java.JavaPlugin;

public final class Mobs {
    private Mobs() {}

    /** 리스너 등록과 매 틱 AI 시작. */
    public static void start(JavaPlugin plugin) {}

    /** 스테이지에 맞는 체력과 피해로 소환한다. hpMult는 인원수 보정 등. */
    public static MobUnit spawn(MobDef def, Location at, int stage, double hpMult) { return new MobUnit(def); }

    /** 몬스터 방 하나에 나올 몬스터들. room은 1,2,3,5,6 또는 추가 방(11 이상). */
    public static List<MobDef> roomMobs(int stage, int room, int teamSize) { return List.of(); }

    public static MobDef boss(int stage) { return null; }

    /** 남아 있는 몬스터를 모두 없앤다. */
    public static void removeAll() {}
}
